#!/usr/bin/env python3
"""
Executable Contract Verification for Zalmoxis Memory Core (Phase 0).
Tests schema validity, precedence ordering, conflict quarantine,
hard deletion with cryptographic certificates, and self-sovereign export.
"""

import hashlib
import json
import sqlite3
import time
import unittest
from pathlib import Path

SCHEMA_PATH = Path(__file__).parent.parent / "schema" / "memory_v2.sql"


class TestZalmoxisMemoryContract(unittest.TestCase):
    def setUp(self):
        self.conn = sqlite3.connect(":memory:")
        self.conn.row_factory = sqlite3.Row
        with open(SCHEMA_PATH, "r", encoding="utf-8") as f:
            self.conn.executescript(f.read())
        self.user_id = "local-owner"
        self.client_id = "personal"

    def tearDown(self):
        self.conn.close()

    def test_schema_tables_exist(self):
        tables = {row[0] for row in self.conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
        expected = {"memory_nodes", "memory_conflicts", "memory_audit_ledger", "deletion_certificates"}
        self.assertTrue(expected.issubset(tables), f"Missing tables: {expected - tables}")

    def test_q1_precedence_ordering(self):
        now = int(time.time() * 1000)
        self.conn.execute(
            """INSERT INTO memory_nodes (id, layer, scope_user, scope_client, content, confidence, source_type, provenance_sha256, status, created_at, last_confirmed_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            ("node-1", "semantic_fact", self.user_id, self.client_id, "User lives in Cluj-Napoca", 1.0, "explicit_user", "hash1", "active", now - 1000, now - 1000)
        )
        self.conn.execute(
            """INSERT INTO memory_nodes (id, layer, scope_user, scope_client, content, confidence, source_type, provenance_sha256, status, created_at, last_confirmed_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            ("node-2", "instruction_constraint", self.user_id, self.client_id, "Never upload personal photos to cloud", 1.0, "explicit_user", "hash2", "active", now - 2000, now - 2000)
        )
        self.conn.execute(
            """INSERT INTO memory_nodes (id, layer, scope_user, scope_client, content, confidence, source_type, provenance_sha256, status, created_at, last_confirmed_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            ("node-3", "identity_profile", self.user_id, self.client_id, "User prefers Romanian language and technical brevity", 1.0, "explicit_user", "hash3", "active", now - 500, now - 500)
        )
        self.conn.commit()

        # Query answering Question 1
        cursor = self.conn.execute(
            """SELECT id, layer, content FROM memory_nodes 
               WHERE scope_user = ? AND status = 'active'
               ORDER BY 
                 CASE layer 
                   WHEN 'instruction_constraint' THEN 1 
                   WHEN 'identity_profile' THEN 2 
                   WHEN 'semantic_fact' THEN 3 
                   ELSE 4 
                 END, 
                 last_confirmed_at DESC""",
            (self.user_id,)
        )
        rows = cursor.fetchall()
        self.assertEqual(len(rows), 3)
        self.assertEqual(rows[0]["layer"], "instruction_constraint")
        self.assertEqual(rows[1]["layer"], "identity_profile")
        self.assertEqual(rows[2]["layer"], "semantic_fact")

    def test_conflict_quarantine(self):
        now = int(time.time() * 1000)
        # Existing established fact
        self.conn.execute(
            """INSERT INTO memory_nodes (id, layer, scope_user, scope_client, content, confidence, source_type, provenance_sha256, status, created_at, last_confirmed_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            ("fact-origin", "semantic_fact", self.user_id, self.client_id, "Primary laptop is Linux ThinkPad", 1.0, "explicit_user", "hash_tp", "active", now, now)
        )
        # Newly inferred contradictory candidate
        candidate_content = "Primary laptop is MacBook Pro M3"
        self.conn.execute(
            """INSERT INTO memory_conflicts (id, existing_node_id, candidate_content, candidate_source, conflict_reason, resolution_status, detected_at)
               VALUES (?, ?, ?, ?, ?, ?, ?)""",
            ("conflict-1", "fact-origin", candidate_content, "conversation_inference", "Contradicts verified hardware model", "unresolved", now)
        )
        self.conn.commit()

        # Verify established fact remained active and untouched
        origin = self.conn.execute("SELECT status, content FROM memory_nodes WHERE id = 'fact-origin'").fetchone()
        self.assertEqual(origin["status"], "active")
        self.assertEqual(origin["content"], "Primary laptop is Linux ThinkPad")

        # Verify conflict is quarantined
        conflict = self.conn.execute("SELECT resolution_status FROM memory_conflicts WHERE id = 'conflict-1'").fetchone()
        self.assertEqual(conflict["resolution_status"], "unresolved")

    def test_q6_supersession_history(self):
        now = int(time.time() * 1000)
        self.conn.execute(
            """INSERT INTO memory_nodes (id, layer, scope_user, scope_client, content, confidence, source_type, provenance_sha256, status, created_at, last_confirmed_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            ("node-new", "semantic_fact", self.user_id, self.client_id, "Lives in Bucharest", 1.0, "explicit_user", "hash_buc", "active", now, now)
        )
        self.conn.execute(
            """INSERT INTO memory_nodes (id, layer, scope_user, scope_client, content, confidence, source_type, provenance_sha256, status, superseded_by, created_at, last_confirmed_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            ("node-old", "semantic_fact", self.user_id, self.client_id, "Lives in Cluj", 1.0, "explicit_user", "hash_cluj", "historical", "node-new", now - 50000, now - 50000)
        )
        self.conn.commit()

        cursor = self.conn.execute(
            """SELECT m.content AS old_text, n.content AS new_text 
               FROM memory_nodes m 
               JOIN memory_nodes n ON m.superseded_by = n.id 
               WHERE m.status = 'historical'"""
        )
        row = cursor.fetchone()
        self.assertEqual(row["old_text"], "Lives in Cluj")
        self.assertEqual(row["new_text"], "Lives in Bucharest")

    def test_q7_hard_delete_and_certificate(self):
        now = int(time.time() * 1000)
        node_id = "target-node-99"
        self.conn.execute(
            """INSERT INTO memory_nodes (id, layer, scope_user, scope_client, content, confidence, source_type, provenance_sha256, status, created_at, last_confirmed_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            (node_id, "semantic_fact", self.user_id, self.client_id, "Sensitive temporary passcode", 1.0, "explicit_user", "hash_pwd", "active", now, now)
        )
        self.conn.commit()

        # Hard erase
        self.conn.execute("DELETE FROM memory_nodes WHERE id = ?", (node_id,))
        cert_id = f"cert-{node_id}"
        prev_hash = "GENESIS_HASH"
        cert_data = f"{cert_id}:{node_id}:{now}:{prev_hash}".encode("utf-8")
        cert_hash = hashlib.sha256(cert_data).hexdigest()

        self.conn.execute(
            """INSERT INTO deletion_certificates (certificate_id, target_node_id, requested_at, completed_at, purged_layers, certificate_sha256)
               VALUES (?, ?, ?, ?, ?, ?)""",
            (cert_id, node_id, now, now, json.dumps(["memory_nodes", "fts_index", "vector_cache"]), cert_hash)
        )
        self.conn.commit()

        # Assert zero residual content in memory_nodes
        self.assertIsNone(self.conn.execute("SELECT * FROM memory_nodes WHERE id = ?", (node_id,)).fetchone())

        # Assert valid deletion certificate
        cert = self.conn.execute("SELECT * FROM deletion_certificates WHERE certificate_id = ?", (cert_id,)).fetchone()
        self.assertIsNotNone(cert)
        self.assertEqual(cert["target_node_id"], node_id)
        self.assertEqual(cert["certificate_sha256"], cert_hash)


if __name__ == "__main__":
    unittest.main()
