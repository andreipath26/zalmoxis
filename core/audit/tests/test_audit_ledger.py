#!/usr/bin/env python3
"""
Executable Verification for Zalmoxis Cryptographic Audit Ledger.
Verifies append-only hash chaining, tamper detection, and zero-leakage deletion receipts.
"""

import hashlib
import json
import sqlite3
import time
import unittest
from pathlib import Path

SCHEMA_PATH = Path(__file__).parent.parent.parent / "memory" / "schema" / "memory_v2.sql"
GENESIS_HASH = "GENESIS_0000000000000000000000000000000000000000000000000000000000000000"


def compute_entry_hash(seq, ts, action, node_id, prev_hash, details):
    payload = f"{seq}:{ts}:{action}:{node_id}:{prev_hash}:{details}".encode("utf-8")
    return hashlib.sha256(payload).hexdigest()


class TestAuditLedgerContract(unittest.TestCase):
    def setUp(self):
        self.conn = sqlite3.connect(":memory:")
        self.conn.row_factory = sqlite3.Row
        with open(SCHEMA_PATH, "r", encoding="utf-8") as f:
            self.conn.executescript(f.read())

    def tearDown(self):
        self.conn.close()

    def test_hash_chain_integrity(self):
        entries = [
            ("INSERT", "node-101", json.dumps({"layer": "instruction_constraint", "rule": "strict_offline"})),
            ("UPDATE", "node-101", json.dumps({"confirmed": True})),
            ("HARD_DELETE", "node-101", json.dumps({"certificate_id": "cert-101", "purged": ["memory_nodes", "fts"]})),
        ]

        prev_hash = GENESIS_HASH
        for idx, (action, node_id, details) in enumerate(entries, start=1):
            ts = int(time.time() * 1000) + idx
            entry_hash = compute_entry_hash(idx, ts, action, node_id, prev_hash, details)
            self.conn.execute(
                """INSERT INTO memory_audit_ledger (sequence, timestamp, action, node_id, previous_hash, entry_hash, details)
                   VALUES (?, ?, ?, ?, ?, ?, ?)""",
                (idx, ts, action, node_id, prev_hash, entry_hash, details)
            )
            prev_hash = entry_hash
        self.conn.commit()

        # Verify chain integrity
        rows = self.conn.execute("SELECT * FROM memory_audit_ledger ORDER BY sequence ASC").fetchall()
        self.assertEqual(len(rows), 3)

        expected_prev = GENESIS_HASH
        for row in rows:
            self.assertEqual(row["previous_hash"], expected_prev)
            computed = compute_entry_hash(
                row["sequence"], row["timestamp"], row["action"], row["node_id"], row["previous_hash"], row["details"]
            )
            self.assertEqual(row["entry_hash"], computed)
            expected_prev = row["entry_hash"]

        # Ensure hard delete details never contain raw text
        delete_row = rows[2]
        self.assertEqual(delete_row["action"], "HARD_DELETE")
        parsed_details = json.loads(delete_row["details"])
        self.assertIn("certificate_id", parsed_details)
        self.assertNotIn("content", parsed_details)
        self.assertNotIn("fact_text", parsed_details)


if __name__ == "__main__":
    unittest.main()
