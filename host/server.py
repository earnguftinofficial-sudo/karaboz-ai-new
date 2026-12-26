#!/usr/bin/env python3
"""Karaboz private API gateway with free multi-source web research.

Requires a local llama.cpp OpenAI-compatible server at 127.0.0.1:8081.
Search is performed only for substantive user questions. No paid AI/search key
is required; public search endpoints may rate-limit or change.
"""
import json
import os
import re
from html.parser import HTMLParser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlencode
from urllib.request import Request, urlopen

HOST = os.environ.get("ZARU_HOST", "0.0.0.0")
PORT = int(os.environ.get("ZARU_PORT", "8080"))
API_KEY = os.environ.get("ZARU_API_KEY", "")
UPSTREAM = os.environ.get("ZARU_UPSTREAM", "http://127.0.0.1:8081").rstrip("/")
MAX_BODY = 4 * 1024 * 1024
SEARCH_TIMEOUT = 8
USER_AGENT = "KarabozResearch/1.0 (personal assistant; respectful public web search)"

if not API_KEY:
    raise SystemExit("Set ZARU_API_KEY before starting. Do not put secrets in source code.")

class DDGParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.items = []
        self.current = None
        self.capture = None
        self.buf = []

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        classes = a.get("class", "")
        if tag == "a" and "result__a" in classes:
            self.current = {"title": "", "url": a.get("href", "")}
            self.capture = "title"
            self.buf = []
        elif tag in ("a", "div", "td") and "result__snippet" in classes and self.current:
            self.capture = "snippet"
            self.buf = []

    def handle_data(self, data):
        if self.capture:
            self.buf.append(data)

    def handle_endtag(self, tag):
        if self.capture == "title" and tag == "a" and self.current:
            self.current["title"] = " ".join("".join(self.buf).split())
            self.capture = None
        elif self.capture == "snippet" and tag in ("a", "div", "td") and self.current:
            self.current["snippet"] = " ".join("".join(self.buf).split())
            self.capture = None
            if self.current.get("title") and self.current.get("url"):
                self.items.append(self.current)
                self.current = None

def http_json(url):
    req = Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
    with urlopen(req, timeout=SEARCH_TIMEOUT) as response:
        return json.loads(response.read(1024 * 1024).decode("utf-8", "replace"))

def research_web(query):
    """Collect a small, bounded set of results from independent public sources."""
    results = []
    # DuckDuckGo web search
    try:
        url = "https://html.duckduckgo.com/html/?" + urlencode({"q": query})
        req = Request(url, headers={"User-Agent": USER_AGENT})
        with urlopen(req, timeout=SEARCH_TIMEOUT) as response:
            html = response.read(900_000).decode("utf-8", "replace")
        parser = DDGParser()
        parser.feed(html)
        for item in parser.items[:5]:
            results.append({"source": "DuckDuckGo", **item})
    except Exception:
        pass

    # Wikipedia search (language follows query script where possible)
    try:
        lang = "ur" if re.search(r"[\u0600-\u06ff]", query) else "en"
        url = "https://" + lang + ".wikipedia.org/w/api.php?" + urlencode({
            "action": "query", "list": "search", "srsearch": query,
            "format": "json", "srlimit": 3
        })
        data = http_json(url)
        for item in data.get("query", {}).get("search", [])[:3]:
            title = item.get("title", "")
            results.append({
                "source": "Wikipedia",
                "title": title,
                "url": "https://" + lang + ".wikipedia.org/wiki/" + quote(title.replace(" ", "_")),
                "snippet": re.sub(r"<[^>]+>", "", item.get("snippet", ""))
            })
    except Exception:
        pass

    # Stack Exchange public search API
    try:
        url = "https://api.stackexchange.com/2.3/search/advanced?" + urlencode({
            "site": "stackoverflow", "q": query, "pagesize": 3, "order": "desc", "sort": "relevance"
        })
        data = http_json(url)
        for item in data.get("items", [])[:3]:
            results.append({
                "source": "Stack Exchange",
                "title": item.get("title", ""),
                "url": item.get("link", ""),
                "snippet": "Score: " + str(item.get("score", 0)) + "; answers: " + str(item.get("answer_count", 0))
            })
    except Exception:
        pass
    return results[:10]

def latest_user_text(messages):
    for item in reversed(messages):
        if isinstance(item, dict) and item.get("role") == "user":
            value = item.get("content", "")
            if isinstance(value, str):
                return value.strip()
    return ""

def should_research(query):
    if len(query) < 12:
        return False
    normalized = query.lower().strip()
    greetings = ("hi", "hello", "hey", "salam", "assalamualaikum", "السلام علیکم", "شکریہ", "thanks")
    if normalized in greetings:
        return False
    return True

class Handler(BaseHTTPRequestHandler):
    server_version = "KARABOZ-API/1.1"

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
            return self.send_json(200, {"ok": True, "server": "Karaboz API", "research": "multi-source"})
        return self.send_json(404, {"error": {"message": "Not found"}})

    def do_POST(self):
        if self.path != "/v1/chat/completions":
            return self.send_json(404, {"error": {"message": "Not found"}})
        if self.headers.get("Authorization", "") != "Bearer " + API_KEY:
            return self.send_json(401, {"error": {"message": "Unauthorized"}})
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            return self.send_json(400, {"error": {"message": "Invalid Content-Length"}})
        if length < 1 or length > MAX_BODY:
            return self.send_json(413, {"error": {"message": "Request body must be 1 byte to 4 MiB"}})
        try:
            payload = json.loads(self.rfile.read(length).decode("utf-8"))
            if not isinstance(payload, dict) or not isinstance(payload.get("messages"), list):
                return self.send_json(400, {"error": {"message": "Expected JSON with a messages array"}})
        except (UnicodeDecodeError, json.JSONDecodeError):
            return self.send_json(400, {"error": {"message": "Invalid JSON"}})

        query = latest_user_text(payload["messages"])
        if should_research(query):
            found = research_web(query)
            if found:
                source_text = "\n".join(
                    f"[{i}] {x.get('title','')} | {x.get('source','')} | {x.get('url','')}\n{x.get('snippet','')}"
                    for i, x in enumerate(found, 1)
                )
                research_instruction = (
                    "You are Karaboz. The user asked a substantive question. Use the following live web research "
                    "as supporting evidence, compare sources, distinguish facts from uncertainty, and answer in "
                    "the user's language (Urdu script for Urdu/Roman Urdu). Do not claim you checked sources that "
                    "are not listed. Cite useful sources inline as [1], [2], etc., then list their URLs under "
                    "'ذرائع'. If sources disagree, say so.\n\nLIVE WEB SOURCES:\n" + source_text
                )
                messages = payload["messages"]
                insert_at = 1 if messages and messages[0].get("role") == "system" else 0
                messages.insert(insert_at, {"role": "system", "content": research_instruction})

        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        req = Request(UPSTREAM + "/v1/chat/completions", data=body,
                      headers={"Content-Type": "application/json"}, method="POST")
        try:
            with urlopen(req, timeout=240) as response:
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
        print("%s - %s" % (self.address_string(), fmt % args))

print(f"Karaboz API listening on {HOST}:{PORT}; upstream={UPSTREAM}; multi-source research enabled")
ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()
