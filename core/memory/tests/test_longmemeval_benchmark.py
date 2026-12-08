import os
import tempfile
import time
import unittest
from core.memory.src.memory_engine import MemoryEngine


class TestLongMemEvalBenchmark(unittest.TestCase):
    """
    Phase 0 Validation Gate:
    - Multi-session recall & supersession
    - <200ms semantic retrieval latency at 1,200+ memories in SQLite
    - Zero cross-channel/cross-client leakage under scale
    """

    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.db_path = os.path.join(self.temp_dir.name, "longmemeval_1200.db")
        self.engine = MemoryEngine(self.db_path)

    def tearDown(self):
        self.engine.close()
        self.temp_dir.cleanup()

    def test_sqlite_semantic_retrieval_under_200ms_at_1200_memories(self):
        user = "bench_user"
        client = "bench_client"

        # Seed 1,200 memories with local embeddings inside a single transaction
        now_ts = int(time.time() * 1000)
        with self.engine.conn:
            for i in range(1200):
                content = (
                    "User's emergency backup passport number is stored in the Zurich bank vault."
                    if i == 777
                    else f"Historical session log #{i}: reviewed quarterly metrics and routine logistics."
                )
                node_id = f"node-{i:04d}"
                self.engine.conn.execute(
                    """INSERT INTO memory_nodes
                       (id, layer, scope_user, scope_client, content, confidence,
                        source_type, source_uri, provenance_sha256, status,
                        superseded_by, created_at, last_confirmed_at, revision)
                       VALUES (?, 'semantic_fact', ?, ?, ?, 1.0, 'explicit_user', NULL, ?, 'active', NULL, ?, ?, 1)""",
                    (node_id, user, client, content, f"sha-{i}", now_ts, now_ts),
                )
                vec_json = __import__("json").dumps(self.engine.compute_local_embedding(content))
                self.engine.conn.execute(
                    """INSERT OR REPLACE INTO memory_embeddings
                       (node_id, embedding_json, dimension, generated_at)
                       VALUES (?, ?, 64, ?)""",
                    (node_id, vec_json, now_ts),
                )

        # Measure retrieval latency across all 1,200 SQLite rows
        t0 = time.perf_counter()
        results = self.engine.search_semantic(
            "Where is the emergency backup passport stored?",
            scope_user=user,
            scope_client=client,
            top_k=5,
        )
        elapsed_ms = (time.perf_counter() - t0) * 1000.0

        self.assertTrue(len(results) > 0)
        self.assertEqual(results[0][0].id, "node-0777")
        self.assertLess(elapsed_ms, 200.0, f"1,200-memory SQLite retrieval took {elapsed_ms:.2f}ms (>200ms)")

    def test_multi_session_supersession_and_cross_client_isolation(self):
        # Session 1: Client A sets rule + fact
        self.engine.insert_node("instruction_constraint", "u1", "client_a", "Always reply in German")
        fact_v1 = self.engine.insert_node("semantic_fact", "u1", "client_a", "Office address is Munich")
        self.engine.store_node_embedding(fact_v1.id, fact_v1.content)

        # Session 2: User corrects fact -> v1 must become historical, v2 active
        fact_v2 = self.engine.correct_memory_node(fact_v1.id, "Office address is Vienna", "Relocated", "u1", "client_a")
        self.assertEqual(fact_v2.revision, 2)
        self.assertEqual(self.engine.get_node(fact_v1.id, "u1", "client_a").status, "historical")

        # Client B must see ZERO memories from Client A
        ctx_b = self.engine.build_interference_safe_prompt_context("u1", "client_b", "Office address")
        self.assertNotIn("German", ctx_b)
        self.assertNotIn("Vienna", ctx_b)
        self.assertNotIn("Munich", ctx_b)

        # Client A context must include rule + Vienna, NOT Munich
        ctx_a = self.engine.build_interference_safe_prompt_context("u1", "client_a", "Office address")
        self.assertIn("Always reply in German", ctx_a)
        self.assertIn("Vienna", ctx_a)
        self.assertNotIn("Munich", ctx_a)


if __name__ == "__main__":
    unittest.main()
