"""
Automated tests for Zalmoxis Headless Linux Server Daemon.
"""

import json
import os
import sys
import unittest
import urllib.request

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../src")))
from zalmoxis_server import start_server_in_thread


class TestServerDaemon(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.server, cls.thread = start_server_in_thread(host="127.0.0.1", port=0)
        cls.port = cls.server.server_port
        cls.base_url = f"http://127.0.0.1:{cls.port}"

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def test_health_check(self):
        req = urllib.request.Request(f"{self.base_url}/health")
        with urllib.request.urlopen(req) as resp:
            self.assertEqual(resp.status, 200)
            data = json.loads(resp.read().decode("utf-8"))
            self.assertEqual(data["status"], "ok")
            self.assertEqual(data["mode"], "headless_server")

    def test_store_and_list_memory(self):
        # 1. Store node
        payload = json.dumps({"content": "Server backup scheduled nightly at 03:00 UTC", "layer": "semantic_fact"}).encode("utf-8")
        req = urllib.request.Request(f"{self.base_url}/memory/store", data=payload, headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req) as resp:
            self.assertEqual(resp.status, 201)
            res = json.loads(resp.read().decode("utf-8"))
            self.assertTrue(res["success"])
            self.assertIn("node_id", res)

        # 2. List nodes
        req_list = urllib.request.Request(f"{self.base_url}/memory/nodes")
        with urllib.request.urlopen(req_list) as resp_list:
            self.assertEqual(resp_list.status, 200)
            data = json.loads(resp_list.read().decode("utf-8"))
            self.assertTrue(data["count"] >= 1)

    def test_ingest_text_endpoint(self):
        payload = json.dumps({
            "filename": "server_invoice.txt",
            "text": "Acme Server Corp Tax Invoice #SRV-1029. Total: $450.00. Payment due by 2026-12-31."
        }).encode("utf-8")
        req = urllib.request.Request(f"{self.base_url}/ingest/text", data=payload, headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req) as resp:
            self.assertEqual(resp.status, 200)
            data = json.loads(resp.read().decode("utf-8"))
            self.assertEqual(data["document_class"], "INVOICE_BILL")
            self.assertTrue(any(a["value"] == 450.0 for a in data["amounts"]))


if __name__ == "__main__":
    unittest.main()
