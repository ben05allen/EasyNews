"""Private, read-only Easy News feed for a single Tailscale user."""

import html
import ipaddress
import json
import logging
import os
import re
import ssl
import threading
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from email.utils import parsedate_to_datetime
from html.parser import HTMLParser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs
from urllib.request import Request, urlopen

FEED = "https://nhkeasier.com/feed/"
CACHE = Path("stories.json")
ARTICLE = re.compile(r"https://(?:www3\.nhk\.or\.jp|news\.web\.nhk)/news/easy/([A-Za-z0-9_-]+)/\1\.html")
MAX_BYTES = 4 * 1024 * 1024
REFRESH = 30 * 60


class ArticleParser(HTMLParser):
    """Keep paragraphs and Japanese ruby text. Exclude feed navigation and media."""

    def __init__(self):
        super().__init__()
        self.story_id = None
        self.paragraphs = []
        self.text = []
        self.current = None
        self.plain = []
        self.reading = False

    def handle_starttag(self, tag, attrs):
        if tag == "a":
            match = ARTICLE.fullmatch(dict(attrs).get("href") or "")
            if match:
                self.story_id = match.group(1)
        if tag == "p":
            self.current = []
            self.plain = []
            self.reading = False
        elif self.current is not None and tag in ("ruby", "rt", "rp", "rb", "br"):
            self.current.append(f"<{tag}>")
            if tag in ("rt", "rp"):
                self.reading = True

    def handle_endtag(self, tag):
        if self.current is None:
            return
        if tag == "p":
            plain = "".join(self.plain).strip()
            if plain:
                self.paragraphs.append("<p>" + "".join(self.current) + "</p>")
                self.text.append(plain)
            self.current = None
        elif tag in ("ruby", "rt", "rp", "rb"):
            self.current.append(f"</{tag}>")
            if tag in ("rt", "rp"):
                self.reading = False

    def handle_data(self, data):
        if self.current is not None:
            self.current.append(html.escape(data))
            if not self.reading:
                self.plain.append(data)


def parse_feed(data):
    stories = {}
    for item in ET.fromstring(data).findall("./channel/item"):
        title = item.findtext("title", "").strip()
        content = ArticleParser()
        content.feed(item.findtext("description", ""))
        content.close()
        key = content.story_id
        if not (key and title and content.paragraphs):
            continue
        try:
            date = parsedate_to_datetime(item.findtext("pubDate", ""))
            if date.tzinfo is None:
                continue
        except (ValueError, TypeError, OverflowError):
            continue
        stories[key] = dict(
            newsId=key, title=title, outline=content.text[0],
            body="".join(content.paragraphs), bodyWithoutHtml="\n".join(content.text),
            publishedAtUtc=date.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            url=f"https://news.web.nhk/news/easy/{key}/{key}.html",
            source=item.findtext("link", ""),
        )
    if not stories:
        raise ValueError("No complete stories in feed")
    return sorted(stories.values(), key=lambda row: row["publishedAtUtc"], reverse=True)


def refresh():
    request = Request(FEED, headers={"User-Agent": "EasyNews/0.3 (personal RSS reader)"})
    with urlopen(request, timeout=25) as response:
        data = response.read(MAX_BYTES + 1)
    if len(data) > MAX_BYTES:
        raise ValueError("Feed exceeded size limit")
    stories = parse_feed(data)
    temp = CACHE.with_suffix(".tmp")
    temp.write_text(json.dumps(stories, ensure_ascii=False), encoding="utf-8")
    temp.replace(CACHE)
    logging.info("Cached %d complete stories", len(stories))


def sync_loop():
    while True:
        try:
            if CACHE.exists():
                age = time.time() - CACHE.stat().st_mtime
                if 0 <= age < REFRESH:
                    time.sleep(REFRESH - age)
            refresh()
        except Exception:
            logging.exception("Feed refresh failed, retaining last successful copy")
            time.sleep(300)


def date_range(query):
    params = parse_qs(query)
    start, end = (datetime.fromisoformat(params[name][0]) for name in ("startDate", "endDate"))
    if start.tzinfo is None or end.tzinfo is None or not timedelta(0) <= end - start <= timedelta(days=30):
        raise ValueError("Expected timezone-aware dates up to 30 days apart")
    return start, end


class Handler(BaseHTTPRequestHandler):
    def reply(self, status, payload):
        data = json.dumps(payload, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "private, no-store")
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        path, _, query = self.path.partition("?")
        if path not in ("/health", "/news"):
            return self.reply(404, {"error": "Unknown path"})
        try:
            rows = json.loads(CACHE.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            return self.reply(503, {"error": "Feed not ready"})
        if path == "/health":
            return self.reply(200, {"stories": len(rows), "latest": rows[0]["publishedAtUtc"],
                                    "cacheAgeSeconds": int(time.time() - CACHE.stat().st_mtime)})
        try:
            start, end = date_range(query)
        except (ValueError, KeyError, OverflowError):
            return self.reply(400, {"error": "Invalid startDate or endDate"})
        self.reply(200, [row for row in rows if start <= datetime.fromisoformat(row["publishedAtUtc"]) <= end])


class PrivateServer(ThreadingHTTPServer):
    def verify_request(self, request, address):
        allowed = address[0] in self.allowed
        if not allowed:
            logging.warning("Rejected connection from %s", address[0])
        return allowed

    def process_request_thread(self, request, client_address):
        request.settimeout(15)
        try:
            secure = self.tls.wrap_socket(request, server_side=True)
        except OSError as error:
            logging.warning("HTTPS handshake failed: %s", error)
            request.close()
            return
        super().process_request_thread(secure, client_address)


def main():
    logging.basicConfig(level=logging.INFO)
    host, phone = (ipaddress.IPv4Address(os.environ[key]) for key in ("SERVER_IP", "PHONE_IP"))
    tailnet = ipaddress.IPv4Network("100.64.0.0/10")
    if host not in tailnet or phone not in tailnet:
        raise ValueError("Expected Tailscale IPv4 addresses")
    with PrivateServer((str(host), 8081), Handler) as server:
        server.allowed = {str(host), str(phone)}
        server.tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        server.tls.load_cert_chain("server.crt", "server.key")
        threading.Thread(target=sync_loop, daemon=True).start()
        server.serve_forever()


if __name__ == "__main__":
    main()
