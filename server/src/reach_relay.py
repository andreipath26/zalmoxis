"""Optional read-only relay for an independently installed Agent Reach executable.
Run behind a TLS reverse proxy, in an unprivileged dedicated account/container.
No browser-session importing, login, arbitrary command execution or transcription API keys.
"""
import hmac
import json
import os
import re
import shutil
import subprocess
import tempfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit, parse_qs

CHANNELS = frozenset({"web", "github", "youtube", "reddit", "bilibili", "v2ex"})

def command(channel, action, query):
    if action == "search" and channel in CHANNELS and 3 <= len(query) <= 160 and not query.startswith("-") and not any(ord(c) < 32 or ord(c) == 127 for c in query):
        return [channel, "search", query, "--timeout", "15"]
    if channel == "youtube" and action == "subtitle" and re.fullmatch(r"[A-Za-z0-9_-]{11}", query):
        return ["youtube", "subtitle", query, "--timeout", "15"]
    raise ValueError("Unsupported read-only request")

def run_reach(args):
    executable = shutil.which("agent-reach")
    if not executable:
        raise RuntimeError("Agent Reach not installed")
    with tempfile.TemporaryFile() as output:
        result = subprocess.run([executable, *args], stdin=subprocess.DEVNULL, stdout=output,
                                stderr=subprocess.DEVNULL, timeout=20, check=False)
        output.seek(0)
        raw = output.read(512 * 1024 + 1)
    if len(raw) > 512 * 1024 or result.returncode:
        raise RuntimeError("Connector unavailable")
    data = json.loads(raw)
    if not data.get("ok"):
        raise RuntimeError("Connector unavailable")
    items = []
    for item in data.get("items", [])[:8]:
        if not isinstance(item, dict):
            continue
        items.append({key: str(item.get(key) or "")[:limit] for key, limit in
                      (("title",160),("url",2048),("text",16000),("published_at",80))})
    return {"ok": True, "items": items}

class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass
    def reply(self, status, value):
        raw = json.dumps(value, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type","application/json")
        self.send_header("Cache-Control","no-store")
        self.send_header("Content-Length",str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)
    def do_GET(self):
        token = os.environ.get("REACH_RELAY_TOKEN","")
        if len(token)<32 or not hmac.compare_digest(self.headers.get("Authorization",""),"Bearer "+token):
            return self.reply(401,{"ok":False})
        parsed = urlsplit(self.path)
        if parsed.path != "/v1/research" or len(self.path)>2048:
            return self.reply(404,{"ok":False})
        try:
            q = parse_qs(parsed.query,strict_parsing=True,max_num_fields=3)
            if set(q)!={"channel","action","q"} or any(len(v)!=1 for v in q.values()):
                raise ValueError()
            args = command(q["channel"][0],q["action"][0],q["q"][0])
        except ValueError:
            return self.reply(400,{"ok":False})
        try:
            return self.reply(200,run_reach(args))
        except (RuntimeError, ValueError, OSError, subprocess.SubprocessError):
            return self.reply(502,{"ok":False})

if __name__ == "__main__":
    if len(os.environ.get("REACH_RELAY_TOKEN","")) < 32:
        raise SystemExit("Set REACH_RELAY_TOKEN (at least 32 characters)")
    # Serial server bounds concurrent subprocesses.
    from http.server import HTTPServer
    HTTPServer(("127.0.0.1",8765),Handler).serve_forever()
