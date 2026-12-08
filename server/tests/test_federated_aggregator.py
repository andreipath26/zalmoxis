import json
import os
import sys
import unittest
import urllib.request

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../src")))
from zalmoxis_server import start_server_in_thread


class TestFederatedAggregatorServer(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server, _ = start_server_in_thread("127.0.0.1", 0)
        cls.port = cls.server.server_address[1]

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def _post(self, path: str, payload: dict):
        req = urllib.request.Request(
            f"http://127.0.0.1:{self.port}{path}",
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))

    def test_submit_aggregate_and_checkpoint(self):
        st1, r1 = self._post("/federated/submit", {"adapter_id": "router_v1", "delta": [0.2, 0.4]})
        self.assertEqual(st1, 200)
        self.assertTrue(r1["accepted"])

        st2, r2 = self._post("/federated/submit", {"adapter_id": "router_v1", "delta": [0.4, 0.6]})
        self.assertEqual(st2, 200)
        self.assertEqual(r2["queued_updates"], 2)

        st3, ckpt = self._post("/federated/checkpoint", {"adapter_id": "router_v1", "version_code": 2})
        self.assertEqual(st3, 200)
        self.assertEqual(ckpt["contributor_count"], 2)
        self.assertAlmostEqual(ckpt["weights"][0], 0.3, places=5)
        self.assertEqual(len(ckpt["checkpoint_sha256"]), 64)


if __name__ == "__main__":
    unittest.main()
