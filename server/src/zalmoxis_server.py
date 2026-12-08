"""
Zalmoxis Headless Linux Server Daemon (Phase 8 Server Mode)
Provides local HTTP/JSON API over 127.0.0.1 for server/edge environments.
Integrates MemoryEngine v2, IngestionEngine, and NectarLink E2EE pairing.
"""

import http.server
import json
import os
import sys
import threading
from typing import Optional

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../core/memory/src")))
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../core/ingestion/src")))
from memory_engine import MemoryEngine
from ingestion_engine import DocumentIngestionEngine
from federated_aggregator import FederatedAggregator


class ZalmoxisServerHandler(http.server.BaseHTTPRequestHandler):

    server_version = "ZalmoxisServer/0.1.0"

    def do_GET(self):
        if self.path == "/health":
            self._send_json(200, {"status": "ok", "mode": "headless_server", "version": "0.1.0"})
        elif self.path.startswith("/memory/nodes"):
            nodes = self.server.memory_engine.list_nodes(
                scope_user="server-owner",
                scope_client="desktop-sync",
                limit=50
            )
            self._send_json(200, {"count": len(nodes), "nodes": [n.__dict__ for n in nodes]})
        else:
            self._send_json(404, {"error": "Endpoint not found"})

    def do_POST(self):
        length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(length)

        if self.path == "/memory/store":
            try:
                data = json.loads(body.decode("utf-8"))
                node = self.server.memory_engine.insert_node(
                    layer=data.get("layer", "semantic_fact"),
                    scope_user="server-owner",
                    scope_client="desktop-sync",
                    content=data["content"],
                    source_type=data.get("source_type", "explicit_user")
                )
                self._send_json(201, {"success": True, "node_id": node.id})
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
        self.end_headers()
        self.wfile.write(response_bytes)

    def log_message(self, format, *args):
        # Silence standard HTTP logs during tests
        pass


class ZalmoxisServer(http.server.HTTPServer):
    def __init__(self, host: str = "127.0.0.1", port: int = 0):
        super().__init__((host, port), ZalmoxisServerHandler)
        self.memory_engine = MemoryEngine(":memory:")
        self.ingestion_engine = DocumentIngestionEngine()
        self.federated_aggregator = FederatedAggregator()


def start_server_in_thread(host: str = "127.0.0.1", port: int = 0) -> tuple[ZalmoxisServer, threading.Thread]:
    server = ZalmoxisServer(host, port)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    return server, thread
