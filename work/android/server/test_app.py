import json
import sqlite3
import tempfile
import time
import unittest
from pathlib import Path

from fastapi.testclient import TestClient
from app import create_app, digest


def attendance(name="Alex"):
    return dict(schema=1, target=75, profile={"name": name}, subjects=[], periods=[], entries=[])


class AccountTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.path = Path(self.temp.name) / "aware.sqlite3"
        self.app = create_app(self.path)
        self.client = TestClient(self.app)

    def tearDown(self):
        self.client.close()
        self.temp.cleanup()

    def register(self, name="student_one"):
        response = self.client.post("/v1/register", json={"username": name, "password": "Long-unique-password!"})
        self.assertEqual(200, response.status_code, response.text)
        return response.json()

    def headers(self, session):
        return {"Authorization": "Bearer " + session["token"]}

    def test_registration_login_and_password_hashing(self):
        session = self.register("Student_One")
        self.assertEqual("student_one", session["username"])
        login = self.client.post("/v1/login", json={"username": "STUDENT_ONE", "password": "Long-unique-password!"})
        self.assertEqual(session["user_id"], login.json()["user_id"])
        self.assertNotEqual(session["token"], login.json()["token"])
        with sqlite3.connect(self.path) as db:
            hashed = db.execute("SELECT password_hash FROM users").fetchone()[0]
            tokens = [row[0] for row in db.execute("SELECT token_hash FROM sessions")]
        db.close()
        self.assertNotEqual("Long-unique-password!", hashed)
        self.assertNotIn(session["token"], tokens)
        duplicate = self.client.post("/v1/register", json={"username": "student_one", "password": "Another-password!"})
        self.assertEqual(409, duplicate.status_code)

    def test_accounts_cannot_read_or_modify_each_other(self):
        a, b = self.register(), self.register("student_two")
        put = self.client.put("/v1/attendance", headers=self.headers(a), json={"expected_revision": 0, "data": attendance()})
        self.assertEqual(1, put.json()["revision"])
        self.assertIsNone(self.client.get("/v1/attendance", headers=self.headers(b)).json()["data"])
        self.assertEqual(401, self.client.get("/v1/attendance").status_code)
        self.assertEqual(401, self.client.get("/v1/attendance", headers={"Authorization": "Bearer forged"}).status_code)

    def test_two_devices_detect_conflict_and_preserve_cloud(self):
        a = self.register()
        b = self.client.post("/v1/login", json={"username": a["username"], "password": "Long-unique-password!"}).json()
        self.assertEqual(200, self.client.put("/v1/attendance", headers=self.headers(a), json={"expected_revision": 0, "data": attendance("First")}).status_code)
        self.assertEqual(409, self.client.put("/v1/attendance", headers=self.headers(b), json={"expected_revision": 0, "data": attendance("Stale")}).status_code)
        cloud = self.client.get("/v1/attendance", headers=self.headers(b)).json()
        self.assertEqual("First", cloud["data"]["profile"]["name"])
        self.assertEqual(200, self.client.put("/v1/attendance", headers=self.headers(b), json={"expected_revision": cloud["revision"], "data": attendance("Reviewed")}).status_code)

    def test_logout_and_expiration_revoke_access(self):
        a = self.register()
        self.assertEqual(200, self.client.post("/v1/logout", headers=self.headers(a)).status_code)
        self.assertEqual(401, self.client.get("/v1/attendance", headers=self.headers(a)).status_code)
        b = self.client.post("/v1/login", json={"username": a["username"], "password": "Long-unique-password!"}).json()
        with sqlite3.connect(self.path) as db:
            db.execute("UPDATE sessions SET expires=? WHERE token_hash=?", (int(time.time()) - 1, digest(b["token"])))
        db.close()
        self.assertEqual(401, self.client.get("/v1/attendance", headers=self.headers(b)).status_code)

    def test_bad_password_and_unknown_username_share_error(self):
        self.register()
        known = self.client.post("/v1/login", json={"username": "student_one", "password": "Wrong-password!"})
        unknown = self.client.post("/v1/login", json={"username": "unknown_user", "password": "Wrong-password!"})
        self.assertEqual(401, known.status_code)
        self.assertEqual(known.json(), unknown.json())
        self.assertNotIn("Wrong-password!", known.text)

    def test_validation_and_request_limits_do_not_replace_data(self):
        a = self.register()
        for data in ({"schema": 2}, {**attendance(), "target": 100}, {**attendance(), "periods": [None] * 2001}):
            self.assertEqual(400, self.client.put("/v1/attendance", headers=self.headers(a), json={"expected_revision": 0, "data": data}).status_code)
        self.assertEqual(413, self.client.post("/v1/login", content=b"x" * 4097).status_code)
        self.assertEqual(400, self.client.post("/v1/login", content="not json").status_code)
        self.assertEqual(0, self.client.get("/v1/attendance", headers=self.headers(a)).json()["revision"])

    def test_rate_limit_survives_service_recreation(self):
        self.app.state.accounts.limit("test", 1, 60)
        second = create_app(self.path).state.accounts
        with self.assertRaises(Exception) as caught:
            second.limit("test", 1, 60)
        self.assertEqual(429, caught.exception.status_code)

    def test_snapshot_survives_server_restart(self):
        a = self.register()
        self.client.put("/v1/attendance", headers=self.headers(a), json={"expected_revision": 0, "data": attendance()})
        with TestClient(create_app(self.path)) as second:
            result = second.get("/v1/attendance", headers=self.headers(a))
            self.assertEqual(attendance(), result.json()["data"])
            self.assertEqual("no-store", result.headers["cache-control"])


if __name__ == "__main__":
    unittest.main()
