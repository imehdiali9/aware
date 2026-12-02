# Aware account and attendance server

This is the prepared backend for the Android project. **It has not been deployed.** Without a configured HTTPS URL, Android shows that online accounts are unavailable and continues storing attendance locally.

## Included

- Username/password registration and login; usernames are case-insensitive and unique (3–24 ASCII letters, digits or underscores).
- Passwords of 10–128 characters, stored as salted scrypt hashes (N=32768, r=8, p=1). Passwords are never returned or logged by application code.
- Random 30-day bearer sessions; only token hashes are stored in SQLite. Logout revokes the current server session. Android encrypts its saved token with Android Keystore.
- Authenticated, per-user attendance snapshots with compare-and-swap revision numbers. Conflicting edits receive HTTP 409 instead of silently overwriting another phone.
- Database-backed authentication/API rate limits, bounded request bodies, private cache-control headers and persistent SQLite storage.

## Run and test locally

Requires Python 3.12 or newer. In this directory:

```powershell
python -m venv .venv
.venv/Scripts/python.exe -m pip install -r requirements.txt
.venv/Scripts/python.exe -m unittest -v test_app
.venv/Scripts/python.exe -m uvicorn app:create_app --factory --host 127.0.0.1 --port 8000
```

The test client runs the API in-process using temporary databases. On the Codex Windows sandbox its event loop requires an approved out-of-sandbox run because Python uses a local socket pair. No real student accounts are used in tests.

`GET /health` returns protocol 1. This local HTTP endpoint is for server development only; the Android client deliberately accepts HTTPS URLs only. TestClient currently emits a dependency deprecation warning about httpx; the tested pinned dependencies are in requirements.txt.

## Deploy with HTTPS

1. Choose a Linux host with Docker Compose and a persistent disk. Point a domain's DNS at that host; allow inbound TCP 80 and 443.
2. Copy this server directory, excluding `.venv`, test databases and local `.env` files.
3. Copy `.env.example` to `.env` and set `AWARE_DOMAIN` to your real hostname.
4. Run `docker compose up -d --build`.
5. Confirm `https://YOUR_DOMAIN/health` returns `{"status":"ok","protocol":1}` before enabling Android accounts.

Caddy terminates TLS and forwards to the private API container. **Do not publish port 8000 or attach untrusted containers to this network.** The API trusts proxy headers because only the private proxy should reach it. The Docker deployment template has not been exercised on a live host.

Use one API instance with this SQLite database. Do not scale multiple replicas across separate disks. Back up the `attendance` volume using SQLite's online backup API or while the API is stopped; copying only a live `.sqlite3` file without its WAL is not a reliable backup. Protect and restore-test backups because they contain account hashes and student attendance. A server operator must manage hosting, monitoring, upgrades and data retention.

## Connect Android Studio

In the Android project's local `gradle.properties`, add:

```properties
AWARE_API_URL=https://YOUR_DOMAIN
```

Sync Gradle and run the app. This URL is public configuration, not a server secret. Do not embed database credentials or administrator keys in Android. No URL is configured in the checked-in project.

Students can sign in from the introduction screen or **You → Account & sync**. Creating an account can optionally copy existing guest attendance; the checkbox is off by default. Guest records are retained separately. Switching accounts uses separate attendance and photo directories.

While the app is in the foreground it checks approximately every ten seconds; Sync now also runs a check. Offline changes remain local. A conflict asks the student to select a complete phone or cloud copy; automatic field-level merging is not implemented. Before replacement, both copies are also saved under that account's private `sync-recovery` directory. These safety copies currently require developer/device file access; students should use the normal Export backup option before replacing valuable records.

## Current limits and verification

- No hosted deployment, real two-phone HTTPS trial or physical-device notification delivery has been verified yet.
- Password recovery, password changes, account deletion and session-management screens are not implemented. Account creation explicitly warns that password recovery is unavailable. These need completing before a broad public rollout.
- Sync is foreground polling, not continuous background push. Photos, reminder times, theme and recent time slots remain device-local. Attendance, semester archives, timetable, working dates and days off are in the synced snapshot.
- Offline sign-out removes the token from the phone, but cannot revoke the server session until contacted; it otherwise expires after 30 days.
- The API checks document size, schema, top-level lists and target. Detailed attendance semantics are validated by the Android decoder. A malformed snapshot submitted by a custom authenticated client may require administrator recovery for that same account.
- The prepared server passed registration/login, account isolation, token expiry/logout, revision conflict, invalid request, rate-limit persistence and restart persistence tests. Android tests cover isolated local files, sync decisions, stale-response protection, HTTPS configuration and morning/afternoon reminders.

References: [FastAPI HTTPS deployment](https://fastapi.tiangolo.com/deployment/https/), [FastAPI testing](https://fastapi.tiangolo.com/tutorial/testing/), [Python scrypt](https://docs.python.org/3/library/hashlib.html#hashlib.scrypt), [Android alarm scheduling](https://developer.android.com/develop/background-work/services/alarms).
