"""Little Often sync server: one journal per user account.

Stdlib only. Endpoints (JSON):
  GET  /healthz                 -> "ok"
  POST /v1/signup  {username, password} -> 200 {username, token}   (403 when ALLOW_SIGNUP=false, 409 if taken)
  POST /v1/login   {username, password} -> 200 {username, token}   (401 wrong credentials, 429 too many attempts)
  POST /v1/logout                       -> 200 {}                  (revokes the session token used)
  GET  /v1/journal                      -> {"revision": n, "data": {...} | null}
  PUT  /v1/journal {baseRevision, data} -> 200 {"revision": n+1} | 409 {"revision", "data"} when stale
Authenticated endpoints need `Authorization: Bearer <token>` from signup/login.

Passwords are stored as salted scrypt hashes; session tokens only as SHA-256 hashes.
The last KEEP_REVISIONS versions of each journal are kept as a safety net.

Admin CLI (inside the container: docker compose exec sync python app.py ...):
  users                 list accounts
  adduser <name>        create an account (prompts for a password)
  passwd <name>         set a new password and sign out all devices
  deluser <name>        delete an account and its journal
"""
import getpass
import hashlib
import hmac
import json
import os
import re
import secrets
import sqlite3
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DB_PATH = os.environ.get("DB_PATH", "/data/little-often.db")
PORT = int(os.environ.get("PORT", "8080"))
ALLOW_SIGNUP = os.environ.get("ALLOW_SIGNUP", "true").lower() in ("1", "true", "yes")
KEEP_REVISIONS = int(os.environ.get("KEEP_REVISIONS", "50"))
MAX_BODY = 6_000_000
USERNAME = re.compile(r"^[a-z0-9._-]{3,32}$")

lock = threading.Lock()
db = sqlite3.connect(DB_PATH, check_same_thread=False, isolation_level=None)
db.execute("PRAGMA journal_mode=WAL")
db.execute("PRAGMA foreign_keys=ON")
db.executescript("""
CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY, username TEXT UNIQUE NOT NULL, password TEXT NOT NULL, created_at INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS sessions (token_hash TEXT PRIMARY KEY, user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE, created_at INTEGER NOT NULL, last_used INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS journals (user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE, revision INTEGER NOT NULL, data TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY (user_id, revision));
""")


# --- passwords and sessions -------------------------------------------------
def hash_password(password, salt=None):
    salt = salt or secrets.token_bytes(16)
    digest = hashlib.scrypt(password.encode(), salt=salt, n=2**14, r=8, p=1, dklen=32)
    return f"scrypt${salt.hex()}${digest.hex()}"


def check_password(password, stored):
    _, salt, _ = stored.split("$")
    return hmac.compare_digest(hash_password(password, bytes.fromhex(salt)), stored)


DUMMY_HASH = hash_password(secrets.token_hex(8))  # equalises timing for unknown usernames


def token_hash(token):
    return hashlib.sha256(token.encode()).hexdigest()


def new_session(user_id):
    token = secrets.token_urlsafe(32)
    now = int(time.time())
    db.execute("INSERT INTO sessions VALUES (?, ?, ?, ?)", (token_hash(token), user_id, now, now))
    return token


def validate_credentials(username, password):
    if not isinstance(username, str) or not isinstance(password, str):
        return "Enter a username and password."
    if not USERNAME.match(username):
        return "Usernames are 3–32 characters: letters, numbers, dots, dashes or underscores."
    if not 8 <= len(password) <= 200:
        return "Use a password of at least 8 characters."
    return None


# --- brute-force protection: 10 failures per IP or username per 15 minutes ----
failures = {}
WINDOW, LIMIT = 900, 10


def blocked(*keys):
    now = time.time()
    with lock:
        return any(len([t for t in failures.get(k, []) if now - t < WINDOW]) >= LIMIT for k in keys)


def record_failure(*keys):
    now = time.time()
    with lock:
        for k in keys:
            failures[k] = [t for t in failures.get(k, []) if now - t < WINDOW] + [now]


# --- journals -----------------------------------------------------------------
def current(user_id):
    row = db.execute("SELECT revision, data FROM journals WHERE user_id = ? ORDER BY revision DESC LIMIT 1", (user_id,)).fetchone()
    return (row[0], json.loads(row[1])) if row else (0, None)


class Handler(BaseHTTPRequestHandler):
    server_version = "LittleOftenSync/2"
    sys_version = ""

    def log_message(self, fmt, *args):  # no bodies, passwords or tokens in logs
        print(f"{self.command} {self.path.split('?')[0]} {args[1] if len(args) > 1 else ''}", flush=True)

    def send(self, status, payload):
        body = payload.encode() if isinstance(payload, str) else json.dumps(payload, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "text/plain" if isinstance(payload, str) else "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def client_ip(self):
        return self.headers.get("CF-Connecting-IP") or self.client_address[0]

    def body(self, limit=MAX_BODY):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0 or length > limit:
            return None
        try:
            value = json.loads(self.rfile.read(length))
            return value if isinstance(value, dict) else None
        except ValueError:
            return None

    def user(self):
        """Returns (user_id, token_hash) for a valid session, or sends 401 and returns None."""
        header = self.headers.get("Authorization", "")
        if header.startswith("Bearer "):
            hashed = token_hash(header[7:])
            row = db.execute("SELECT user_id FROM sessions WHERE token_hash = ?", (hashed,)).fetchone()
            if row:
                db.execute("UPDATE sessions SET last_used = ? WHERE token_hash = ?", (int(time.time()), hashed))
                return row[0], hashed
        self.send(401, {"error": "Please log in again."})
        return None

    def do_GET(self):
        if self.path == "/healthz":
            return self.send(200, "ok")
        if self.path != "/v1/journal":
            return self.send(404, {"error": "not found"})
        auth = self.user()
        if not auth:
            return
        with lock:
            revision, data = current(auth[0])
        self.send(200, {"revision": revision, "data": data})

    def do_POST(self):
        if self.path == "/v1/logout":
            auth = self.user()
            if auth:
                db.execute("DELETE FROM sessions WHERE token_hash = ?", (auth[1],))
                self.send(200, {})
            return
        if self.path not in ("/v1/login", "/v1/signup"):
            return self.send(404, {"error": "not found"})
        body = self.body(limit=10_000)
        if body is None:
            return self.send(400, {"error": "Enter a username and password."})
        username = str(body.get("username", "")).strip().lower()
        password = body.get("password", "")
        ip = "ip:" + self.client_ip()
        if self.path == "/v1/signup":
            if not ALLOW_SIGNUP:
                return self.send(403, {"error": "New accounts can't be created on this server. Ask its owner for an account."})
            if blocked("signup:" + ip):
                return self.send(429, {"error": "Too many attempts. Try again in 15 minutes."})
            problem = validate_credentials(username, password)
            if problem:
                return self.send(400, {"error": problem})
            record_failure("signup:" + ip)  # counts every attempt: at most 10 sign-ups per IP per 15 minutes
            with lock:
                if db.execute("SELECT 1 FROM users WHERE username = ?", (username,)).fetchone():
                    return self.send(409, {"error": "That username is taken."})
                cur = db.execute("INSERT INTO users (username, password, created_at) VALUES (?, ?, ?)", (username, hash_password(password), int(time.time())))
                token = new_session(cur.lastrowid)
            print(f"signup {username}", flush=True)
            return self.send(200, {"username": username, "token": token})
        # login
        if blocked(ip, "user:" + username):
            return self.send(429, {"error": "Too many attempts. Try again in 15 minutes."})
        row = db.execute("SELECT id, password FROM users WHERE username = ?", (username,)).fetchone()
        ok = check_password(str(password), row[1] if row else DUMMY_HASH) and row is not None
        if not ok:
            record_failure(ip, "user:" + username)
            return self.send(401, {"error": "Wrong username or password."})
        with lock:
            token = new_session(row[0])
        self.send(200, {"username": username, "token": token})

    def do_PUT(self):
        if self.path != "/v1/journal":
            return self.send(404, {"error": "not found"})
        auth = self.user()
        if not auth:
            return
        body = self.body()
        if body is None:
            return self.send(400, {"error": "expected {baseRevision, data}"})
        base, data = body.get("baseRevision"), body.get("data")
        if not isinstance(base, int) or not isinstance(data, dict) or data.get("format") != "little-often-journal":
            return self.send(400, {"error": "expected {baseRevision, data: little-often-journal}"})
        user_id = auth[0]
        with lock:
            revision, existing = current(user_id)
            if base != revision:
                return self.send(409, {"revision": revision, "data": existing})
            if data == existing:
                return self.send(200, {"revision": revision})
            db.execute("BEGIN IMMEDIATE")
            db.execute("INSERT INTO journals VALUES (?, ?, ?, ?)", (user_id, revision + 1, json.dumps(data, separators=(",", ":")), int(time.time())))
            db.execute("DELETE FROM journals WHERE user_id = ? AND revision <= ?", (user_id, revision + 1 - KEEP_REVISIONS))
            db.execute("COMMIT")
        self.send(200, {"revision": revision + 1})


def cli(args):
    def ask_password():
        password = getpass.getpass("Password: ")
        if getpass.getpass("Repeat: ") != password:
            sys.exit("Passwords don't match.")
        return password
    command, name = args[0], (args[1].strip().lower() if len(args) > 1 else None)
    if command == "users":
        for username, created in db.execute("SELECT username, created_at FROM users ORDER BY username"):
            print(username, time.strftime("%Y-%m-%d", time.localtime(created)))
    elif command == "adduser" and name:
        password = ask_password()
        problem = validate_credentials(name, password)
        if problem:
            sys.exit(problem)
        db.execute("INSERT INTO users (username, password, created_at) VALUES (?, ?, ?)", (name, hash_password(password), int(time.time())))
        print(f"Created {name}.")
    elif command == "passwd" and name:
        row = db.execute("SELECT id FROM users WHERE username = ?", (name,)).fetchone() or sys.exit("No such user.")
        password = ask_password()
        problem = validate_credentials(name, password)
        if problem:
            sys.exit(problem)
        db.execute("UPDATE users SET password = ? WHERE id = ?", (hash_password(password), row[0]))
        db.execute("DELETE FROM sessions WHERE user_id = ?", (row[0],))
        print(f"Password changed for {name}; all their devices must log in again.")
    elif command == "deluser" and name:
        if input(f"Delete {name} and their journal permanently? Type the username to confirm: ").strip().lower() != name:
            sys.exit("Cancelled.")
        db.execute("DELETE FROM users WHERE username = ?", (name,))
        print(f"Deleted {name}.")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    if len(sys.argv) > 1:
        cli(sys.argv[1:])
    else:
        print(f"Little Often sync listening on :{PORT} (sign-up {'open' if ALLOW_SIGNUP else 'closed'})", flush=True)
        ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
