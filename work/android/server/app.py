"""Aware accounts and optimistic-concurrency attendance sync. Deploy behind HTTPS."""
import hashlib
import hmac
import json
import os
import re
import secrets
import sqlite3
import time
import uuid
from contextlib import contextmanager
from pathlib import Path

from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import JSONResponse
from starlette.concurrency import run_in_threadpool

MAX_BODY = 4_200_000
SESSION_SECONDS = 30 * 24 * 3600


def digest(value):
    return hashlib.sha256(value.encode()).hexdigest()


def password_hash(password, salt):
    return hashlib.scrypt(password.encode(), salt=bytes.fromhex(salt), n=32768, r=8, p=1,
                          maxmem=64 * 1024 * 1024, dklen=32).hex()


class Accounts:
    def __init__(self, path):
        self.path = str(path)
        Path(path).parent.mkdir(parents=True, exist_ok=True)
        with self.db() as db:
            db.execute("PRAGMA journal_mode=WAL")
            db.executescript("""
            CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY, username TEXT UNIQUE NOT NULL,
                salt TEXT NOT NULL, password_hash TEXT NOT NULL, created INTEGER NOT NULL);
            CREATE TABLE IF NOT EXISTS sessions(token_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL,
                expires INTEGER NOT NULL, FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE);
            CREATE TABLE IF NOT EXISTS attendance(user_id TEXT PRIMARY KEY, revision INTEGER NOT NULL DEFAULT 0,
                data TEXT, updated INTEGER NOT NULL, FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE);
            CREATE TABLE IF NOT EXISTS limits(key TEXT PRIMARY KEY, count INTEGER NOT NULL, until INTEGER NOT NULL);
            """)

    @contextmanager
    def db(self):
        db = sqlite3.connect(self.path, timeout=20)
        db.row_factory = sqlite3.Row
        db.execute("PRAGMA foreign_keys=ON")
        try:
            with db:
                yield db
        finally:
            db.close()

    def limit(self, key, maximum, seconds):
        now = int(time.time())
        with self.db() as db:
            db.execute("BEGIN IMMEDIATE")
            db.execute("DELETE FROM limits WHERE until <= ?", (now,))
            row = db.execute("SELECT count FROM limits WHERE key=?", (key,)).fetchone()
            if row and row[0] >= maximum:
                raise HTTPException(429, "Too many attempts. Please try again later.")
            db.execute("INSERT INTO limits VALUES(?,1,?) ON CONFLICT(key) DO UPDATE SET count=count+1",
                       (key, now + seconds))

    def authenticate(self, body, ip, register=False):
        username, password = body.get("username"), body.get("password")
        if not isinstance(username, str) or not isinstance(password, str):
            raise HTTPException(400, "Enter a username and password.")
        username = username.strip().lower()
        if not re.fullmatch(r"[a-z0-9_]{3,24}", username) or not 10 <= len(password) <= 128:
            raise HTTPException(400, "Use a 3–24 character username (letters, numbers, underscores) and a 10–128 character password.")
        self.limit("auth-ip:" + digest(ip), 60, 900)
        self.limit("auth-user:" + digest(username), 15, 900)
        if register:
            self.limit("signup:" + digest(ip), 10, 86400)
            salt = secrets.token_hex(16)
            hashed = password_hash(password, salt)
            user_id = str(uuid.uuid4())
            try:
                with self.db() as db:
                    db.execute("INSERT INTO users VALUES(?,?,?,?,?)", (user_id, username, salt, hashed, int(time.time())))
                    db.execute("INSERT INTO attendance VALUES(?,0,NULL,?)", (user_id, int(time.time())))
            except sqlite3.IntegrityError:
                raise HTTPException(409, "That username is already taken.") from None
        else:
            with self.db() as db:
                user = db.execute("SELECT * FROM users WHERE username=?", (username,)).fetchone()
            # A missing user still incurs the same password KDF work.
            hashed = password_hash(password, user["salt"] if user else "00" * 16)
            if not user or not hmac.compare_digest(hashed, user["password_hash"]):
                raise HTTPException(401, "Incorrect username or password.")
            user_id = user["id"]
        token = secrets.token_urlsafe(32)
        expires = int(time.time()) + SESSION_SECONDS
        with self.db() as db:
            db.execute("DELETE FROM sessions WHERE expires <= ?", (int(time.time()),))
            db.execute("INSERT INTO sessions VALUES(?,?,?)", (digest(token), user_id, expires))
        return dict(user_id=user_id, username=username, token=token, expires=expires)

    def authorize(self, authorization):
        if not authorization or not authorization.startswith("Bearer ") or len(authorization) > 200:
            raise HTTPException(401, "Sign in again to sync.")
        token_hash = digest(authorization[7:])
        with self.db() as db:
            session = db.execute("SELECT user_id FROM sessions WHERE token_hash=? AND expires>?",
                                 (token_hash, int(time.time()))).fetchone()
        if not session:
            raise HTTPException(401, "Sign in again to sync.")
        return session["user_id"], token_hash

    def get(self, user_id):
        with self.db() as db:
            row = db.execute("SELECT revision,data,updated FROM attendance WHERE user_id=?", (user_id,)).fetchone()
        return dict(revision=row["revision"], data=json.loads(row["data"]) if row["data"] else None, updated=row["updated"])

    def put(self, user_id, body):
        revision, data = body.get("expected_revision"), body.get("data")
        if type(revision) is not int or revision < 0 or not isinstance(data, dict) or data.get("schema") != 1:
            raise HTTPException(400, "Invalid sync document.")
        for field, limit in (("subjects", 5000), ("periods", 2000), ("entries", 30000)):
            if not isinstance(data.get(field), list) or len(data[field]) > limit:
                raise HTTPException(400, "Invalid attendance document.")
        if type(data.get("target")) is not int or not 50 <= data["target"] <= 99:
            raise HTTPException(400, "Invalid attendance target.")
        encoded = json.dumps(data, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
        if len(encoded.encode()) > 4_000_000:
            raise HTTPException(413, "Attendance backup is too large to sync.")
        with self.db() as db:
            db.execute("BEGIN IMMEDIATE")
            current = db.execute("SELECT revision FROM attendance WHERE user_id=?", (user_id,)).fetchone()[0]
            if current != revision:
                raise HTTPException(409, "Another device has newer changes. Review before replacing them.")
            db.execute("UPDATE attendance SET data=?,revision=revision+1,updated=? WHERE user_id=?",
                       (encoded, int(time.time()), user_id))
        return dict(revision=revision + 1)


def create_app(database=None):
    service = Accounts(database or os.environ.get("AWARE_DATABASE", "data/aware.sqlite3"))
    app = FastAPI(title="Aware sync", docs_url=None, redoc_url=None, openapi_url=None)
    app.state.accounts = service

    @app.middleware("http")
    async def response_headers(request, call_next):
        response = await call_next(request)
        response.headers["Cache-Control"] = "no-store"
        response.headers["X-Content-Type-Options"] = "nosniff"
        return response

    async def payload(request, maximum=MAX_BODY):
        raw = bytearray()
        async for chunk in request.stream():
            if len(raw) + len(chunk) > maximum:
                raise HTTPException(413, "Request is too large.")
            raw.extend(chunk)
        try:
            result = json.loads(raw, parse_constant=lambda _: (_ for _ in ()).throw(ValueError()))
            if not isinstance(result, dict):
                raise ValueError()
            return result
        except (ValueError, RecursionError):
            raise HTTPException(400, "Invalid JSON request.") from None

    async def owner(request):
        result = await run_in_threadpool(service.authorize, request.headers.get("Authorization"))
        await run_in_threadpool(service.limit, "api:" + result[0], 180, 60)
        return result

    @app.get("/health")
    def health():
        return {"status": "ok", "protocol": 1}

    @app.post("/v1/register")
    async def register(request: Request):
        body = await payload(request, 4096)
        return await run_in_threadpool(service.authenticate, body, request.client.host if request.client else "unknown", True)

    @app.post("/v1/login")
    async def login(request: Request):
        body = await payload(request, 4096)
        return await run_in_threadpool(service.authenticate, body, request.client.host if request.client else "unknown")

    @app.post("/v1/logout")
    async def logout(request: Request):
        _, token_hash = await owner(request)
        def revoke():
            with service.db() as db:
                db.execute("DELETE FROM sessions WHERE token_hash=?", (token_hash,))
        await run_in_threadpool(revoke)
        return {"signed_out": True}

    @app.get("/v1/attendance")
    async def get_attendance(request: Request):
        user_id, _ = await owner(request)
        return await run_in_threadpool(service.get, user_id)

    @app.put("/v1/attendance")
    async def put_attendance(request: Request):
        user_id, _ = await owner(request)
        return await run_in_threadpool(service.put, user_id, await payload(request))

    return app
