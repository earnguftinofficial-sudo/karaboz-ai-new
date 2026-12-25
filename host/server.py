#!/usr/bin/env python3
"""Private ZARU OpenAI-compatible API gateway.

Run a local llama.cpp server on 127.0.0.1:8081, then start this gateway
with ZARU_API_KEY set. Never commit the key to Git.
"""
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

HOST = os.environ.get("ZARU_HOST", "0.0.0.0")
PORT = int(os.environ.get("ZARU_PORT", "8080"))
API_KEY = os.environ.get("ZARU_API_KEY", "")
UPSTREAM = os.environ.get("ZARU_UPSTREAM", "http://127.0.0.1:8081").rstrip("/")
MAX_BODY = 4 * 1024 * 1024

if not API_KEY:
    raise SystemExit("Set ZARU_API_KEY before starting. Do not put secrets in source code.")

class Handler(BaseHTTPRequestHandler):
    server_version = "ZARU-API/1.0"

    def send_json(self, status, data):
        raw = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        if self.path == "/health":
            return self.send_json(200, {"ok": True, "server": "Zaru API"})
        return self.send_json(404, {"error": {"message": "Not found"}})

    def do_POST(self):
        if self.path != "/v1/chat/completions":
            return self.send_json(404, {"error": {"message": "Not found"}})

        supplied = self.headers.get("Authorization", "")
        if supplied != "Bearer " + API_KEY:
            return self.send_json(401, {"error": {"message": "Unauthorized"}})

        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            return self.send_json(400, {"error": {"message": "Invalid Content-Length"}})
        if length < 1 or length > MAX_BODY:
            return self.send_json(413, {"error": {"message": "Request body must be 1 byte to 4 MiB"}})

        body = self.rfile.read(length)
        try:
            payload = json.loads(body.decode("utf-8"))
            if not isinstance(payload, dict) or not isinstance(payload.get("messages"), list):
                return self.send_json(400, {"error": {"message": "Expected JSON with a messages array"}})
        except (UnicodeDecodeError, json.JSONDecodeError):
            return self.send_json(400, {"error": {"message": "Invalid JSON"}})

        req = Request(
            UPSTREAM + "/v1/chat/completions",
            data=body,
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urlopen(req, timeout=180) as response:
                result = response.read(MAX_BODY + 1)
                if len(result) > MAX_BODY:
                    return self.send_json(502, {"error": {"message": "AI response too large"}})
                self.send_response(response.status)
                self.send_header("Content-Type", response.headers.get("Content-Type", "application/json"))
                self.send_header("Content-Length", str(len(result)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(result)
        except HTTPError as exc:
            detail = exc.read(4096).decode("utf-8", "replace")
            return self.send_json(502, {"error": {"message": "Local AI engine error", "detail": detail}})
        except (URLError, TimeoutError, OSError) as exc:
            return self.send_json(503, {"error": {"message": "Local AI engine is not reachable", "detail": str(exc)}})

    def log_message(self, fmt, *args):
        # Do not log request bodies, prompts, headers, or API keys.
        print("%s - %s" % (self.address_string(), fmt % args))

print(f"ZARU API listening on {HOST}:{PORT}; upstream={UPSTREAM}")
ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()
