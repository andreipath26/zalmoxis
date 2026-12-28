"""
Zalmoxis Headless Linux Server Daemon (Phase 8 Server Mode)
Provides local HTTP/JSON API over 127.0.0.1 for server/edge environments.
Integrates MemoryEngine v2, IngestionEngine, and NectarLink E2EE pairing.
"""

import hashlib
import hmac
import http.server
import json
import os
import sys
import threading
import urllib.parse
from typing import Optional

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../core/memory/src")))
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../core/ingestion/src")))
from memory_engine import MemoryEngine
from ingestion_engine import DocumentIngestionEngine
from federated_aggregator import FederatedAggregator

MAX_REQUEST_BODY_BYTES = 2 * 1024 * 1024
MAX_READ_LIMIT = 50
ALLOWED_LOOPBACK_HOSTS = {"127.0.0.1", "localhost", "[::1]", "::1"}


def _host_without_port(host_header: Optional[str]) -> str:
    if not host_header:
        return ""
    raw = host_header.strip().lower()
    if raw.startswith("["):
        end = raw.find("]")
        return raw[: end + 1] if end != -1 else raw
    return raw.split(":", 1)[0]


def _encapsulate_untrusted_clip(title: str, url: str, excerpt: str) -> str:
    clean_excerpt = "".join(
        ch for ch in excerpt if ch >= " " or ch in ("\n", "\r", "\t")
    ).strip()
    body = f"Title: {title.strip()}\nURL: {url.strip()}\n\n{clean_excerpt}".strip()
    return f"<untrusted_content source='browser_clipper' tainted='true'>\n{body}\n</untrusted_content>"


def _read_query_ints(query: dict, *, limit_default: int, offset_default: int = 0) -> tuple[int, int]:
    """Parse bounded read pagination once, so every read endpoint fails consistently."""
    try:
        limit = int(query.get("limit", [str(limit_default)])[0])
        offset = int(query.get("offset", [str(offset_default)])[0])
    except (TypeError, ValueError):
        raise ValueError("limit and offset must be integers")
    if not 1 <= limit <= MAX_READ_LIMIT:
        raise ValueError(f"limit must be between 1 and {MAX_READ_LIMIT}")
    if offset < 0:
        raise ValueError("offset must be non-negative")
    return limit, offset


class ZalmoxisServerHandler(http.server.BaseHTTPRequestHandler):

    server_version = "ZalmoxisServer/0.2.0"

    def _validate_request_guard(self, require_auth: bool = True) -> bool:
        host = _host_without_port(self.headers.get("Host"))
        if host and host not in ALLOWED_LOOPBACK_HOSTS:
            self._send_json(403, {"error": f"Forbidden Host header '{host}' (DNS rebinding guard)"})
            return False

        expected_token = getattr(self.server, "auth_token", None)
        if require_auth and expected_token:
            supplied = self.headers.get("Authorization", "")
            prefix = "Bearer "
            if not supplied.startswith(prefix):
                self._send_json(401, {"error": "Unauthorized: missing Bearer token"})
                return False
            token_value = supplied[len(prefix):]
            if not hmac.compare_digest(token_value.encode("utf-8"), expected_token.encode("utf-8")):
                self._send_json(401, {"error": "Unauthorized: invalid Bearer token"})
                return False
        return True

    def _read_bounded_body(self) -> Optional[bytes]:
        raw_len = self.headers.get("Content-Length", "0")
        try:
            length = int(raw_len)
        except ValueError:
            self._send_json(400, {"error": "Invalid Content-Length header"})
            return None
        if length < 0 or length > MAX_REQUEST_BODY_BYTES:
            self._send_json(413, {"error": "Payload too large (max 2 MiB)"})
            return None
        return self.rfile.read(length)

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path == "/health":
            if not self._validate_request_guard(require_auth=False):
                return
            self._send_json(200, {"status": "ok", "mode": "headless_server", "version": "0.2.0"})
            return

        if not self._validate_request_guard(require_auth=True):
            return

        if parsed.path == "/memory/nodes":
            try:
                limit, offset = _read_query_ints(
                    urllib.parse.parse_qs(parsed.query), limit_default=50
                )
            except ValueError as e:
                self._send_json(400, {"error": str(e)})
                return
            nodes = self.server.memory_engine.list_nodes(
                scope_user="server-owner",
                scope_client="desktop-sync",
                limit=limit,
                offset=offset,
            )
            self._send_json(200, {
                "count": len(nodes),
                "limit": limit,
                "offset": offset,
                "has_more": len(nodes) == limit,
                "nodes": [n.__dict__ for n in nodes],
            })
        elif parsed.path == "/memory/search":
            qs = urllib.parse.parse_qs(parsed.query)
            query = qs.get("q", [""])[0].strip()
            if not query:
                self._send_json(400, {"error": "Missing query parameter 'q'"})
                return
            try:
                limit, offset = _read_query_ints(qs, limit_default=10)
            except ValueError as e:
                self._send_json(400, {"error": str(e)})
                return
            hits = []
            for node, score in self.server.memory_engine.search_semantic(
                query, scope_user="server-owner", scope_client="desktop-sync", top_k=limit, offset=offset
            ):
                d = dict(node.__dict__)
                d["score"] = round(float(score), 4)
                hits.append(d)
            if not hits:
                q_lower = query.lower()
                for node in self.server.memory_engine.list_nodes(
                    "server-owner", "desktop-sync", limit=limit, offset=offset
                ):
                    if q_lower in node.content.lower():
                        d = dict(node.__dict__)
                        d["score"] = 1.0
                        hits.append(d)
            self._send_json(200, {
                "count": len(hits),
                "limit": limit,
                "offset": offset,
                "has_more": len(hits) == limit,
                "matches": hits,
            })
        else:
            self._send_json(404, {"error": "Endpoint not found"})

    def do_DELETE(self):
        if not self._validate_request_guard(require_auth=True):
            return
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path.startswith("/memory/nodes/"):
            node_id = parsed.path[len("/memory/nodes/"):].strip("/")
            if not node_id:
                self._send_json(400, {"error": "Missing node id"})
                return
            try:
                cert = self.server.memory_engine.hard_delete_node(
                    node_id, scope_user="server-owner", scope_client="desktop-sync"
                )
                self._send_json(
                    200,
                    {
                        "deleted": True,
                        "node_id": node_id,
                        "certificate_id": cert.certificate_id,
                        "certificate_sha256": cert.certificate_sha256,
                    },
                )
            except ValueError as e:
                self._send_json(404, {"error": str(e)})
            except Exception as e:
                self._send_json(400, {"error": str(e)})
        else:
            self._send_json(404, {"error": "Endpoint not found"})

    def do_POST(self):
        if not self._validate_request_guard(require_auth=True):
            return
        body = self._read_bounded_body()
        if body is None:
            return

        if self.path == "/memory/store":
            try:
                data = json.loads(body.decode("utf-8"))
                node = self.server.memory_engine.insert_node(
                    layer=data.get("layer", "semantic_fact"),
                    scope_user="server-owner",
                    scope_client="desktop-sync",
                    content=data["content"],
                    source_type=data.get("source_type", "explicit_user"),
                )
                self.server.memory_engine.store_node_embedding(node.id, node.content)
                self._send_json(201, {"success": True, "node_id": node.id})
            except Exception as e:
                self._send_json(400, {"error": str(e)})

        elif self.path == "/clip":
            try:
                data = json.loads(body.decode("utf-8"))
                url = str(data.get("url", "")).strip()
                title = str(data.get("title", url)).strip()
                excerpt = str(data.get("excerpt", title)).strip()
                if not url.startswith("https://"):
                    self._send_json(400, {"error": "Clipped URL must use HTTPS."})
                    return
                encapsulated = _encapsulate_untrusted_clip(title, url, excerpt)
                node = self.server.memory_engine.insert_node(
                    layer="episodic_event",
                    scope_user="server-owner",
                    scope_client="desktop-sync",
                    content=encapsulated,
                    source_type="document_import",
                    source_uri=url,
                )
                self.server.memory_engine.store_node_embedding(node.id, node.content)
                self._send_json(201, {"success": True, "node_id": node.id, "tainted": True})
            except Exception as e:
                self._send_json(400, {"error": str(e)})

        elif self.path == "/ingest/text":
            try:
                data = json.loads(body.decode("utf-8"))
                filename = data.get("filename", "server_document.txt")
                text = data.get("text", "")
                result = self.server.ingestion_engine.ingest_bytes(text.encode("utf-8"), filename)
                self._send_json(200, result.to_dict())
            except Exception as e:
                self._send_json(400, {"error": str(e)})

        elif self.path == "/federated/submit":
            try:
                data = json.loads(body.decode("utf-8"))
                res = self.server.federated_aggregator.submit_delta(data["adapter_id"], data["delta"])
                self._send_json(200, res)
            except Exception as e:
                self._send_json(400, {"error": str(e)})

        elif self.path == "/federated/checkpoint":
            try:
                data = json.loads(body.decode("utf-8"))
                ckpt = self.server.federated_aggregator.publish_checkpoint(
                    data["adapter_id"], int(data.get("version_code", 1))
                )
                self._send_json(200, ckpt)
            except Exception as e:
                self._send_json(400, {"error": str(e)})
        else:
            self._send_json(404, {"error": "Endpoint not found"})

    def _send_json(self, status_code: int, payload: dict):
        response_bytes = json.dumps(payload).encode("utf-8")
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(response_bytes)))
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Security-Policy", "default-src 'none'")
        self.end_headers()
        self.wfile.write(response_bytes)

    def log_message(self, format, *args):
        # Silence standard HTTP logs during tests
        pass


class ZalmoxisServer(http.server.ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, host: str = "127.0.0.1", port: int = 0, auth_token: Optional[str] = None):
        self.auth_token = auth_token
        self.memory_engine = MemoryEngine(":memory:")
        self.ingestion_engine = DocumentIngestionEngine()
        self.federated_aggregator = FederatedAggregator()
        super().__init__((host, port), ZalmoxisServerHandler)


def start_server_in_thread(
    host: str = "127.0.0.1", port: int = 0, auth_token: Optional[str] = None
) -> tuple[ZalmoxisServer, threading.Thread]:
    server = ZalmoxisServer(host, port, auth_token=auth_token)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    return server, thread
