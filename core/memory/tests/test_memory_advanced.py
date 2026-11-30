import os
import tempfile
import unittest
from core.memory.src.memory_engine import MemoryEngine


class TestMemoryAdvancedFeatures(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.db_path = os.path.join(self.temp_dir.name, "test_memory_adv.db")
        self.engine = MemoryEngine(self.db_path)
        self.user = "user_alpha"
        self.client = "client_alpha"

    def tearDown(self):
        self.engine.close()
        self.temp_dir.cleanup()

    def test_persistent_identity_jnapakam(self):
        """Verify persistent identity profile anchoring and update behavior."""
        node1 = self.engine.set_identity_profile(
            scope_user=self.user,
            scope_client=self.client,
            profile_key="preferred_name",
            profile_value="Alexander",
        )
        self.assertEqual(node1.layer, "identity_profile")

        profile = self.engine.get_identity_profile(self.user, self.client)
        self.assertEqual(profile.get("preferred_name"), "Alexander")

        # Update preferred_name - old node must be superseded
        node2 = self.engine.set_identity_profile(
            scope_user=self.user,
            scope_client=self.client,
            profile_key="preferred_name",
            profile_value="Alex",
        )
        self.assertEqual(node2.revision, 2)

        # Check updated profile
        updated_profile = self.engine.get_identity_profile(self.user, self.client)
        self.assertEqual(updated_profile.get("preferred_name"), "Alex")

        # Verify old node is marked historical
        old_node = self.engine.get_node(node1.id, self.user, self.client)
        self.assertEqual(old_node.status, "historical")
        self.assertEqual(old_node.superseded_by, node2.id)

    def test_memory_inspection_and_correction(self):
        """Verify user memory inspection and deterministic correction with audit logging."""
        initial_node = self.engine.insert_node(
            layer="semantic_fact",
            scope_user=self.user,
            scope_client=self.client,
            content="Flight departs at 14:00 from Gate B12",
            confidence=0.85,
            source_type="document_import",
            source_uri="email://msg-101",
        )
        self.engine.store_node_embedding(initial_node.id, initial_node.content)
        self.assertEqual(initial_node.revision, 1)

        corrected = self.engine.correct_memory_node(
            node_id=initial_node.id,
            new_content="Flight departs at 15:30 from Gate C4",
            correction_reason="User confirmed gate and departure time change",
            scope_user=self.user,
            scope_client=self.client,
        )
        self.assertEqual(corrected.revision, 2)
        self.assertEqual(corrected.confidence, 1.0)
        self.assertEqual(corrected.content, "Flight departs at 15:30 from Gate C4")

        # Verify audit ledger recorded the correction
        audit = self.engine.export_audit_trail(limit=5)
        actions = [entry["action"] for entry in audit]
        self.assertIn("SUPERSEDE", actions)

    def test_emotional_retrieval_cama(self):
        """Verify emotional/affective context weighting boosts matching facts."""
        n1 = self.engine.insert_node(
            layer="semantic_fact",
            scope_user=self.user,
            scope_client=self.client,
            content="Enjoyed calming evening tea and meditation session in Kyoto",
            confidence=0.9,
            source_type="document_import",
        )
        self.engine.store_node_embedding(n1.id, n1.content)

        n2 = self.engine.insert_node(
            layer="semantic_fact",
            scope_user=self.user,
            scope_client=self.client,
            content="Urgent critical server failure during stressful deadline",
            confidence=0.9,
            source_type="document_import",
        )
        self.engine.store_node_embedding(n2.id, n2.content)

        calm_results = self.engine.query_with_affective_weight(
            query="session in Kyoto",
            scope_user=self.user,
            scope_client=self.client,
            target_emotion="calming",
        )
        self.assertTrue(len(calm_results) > 0)
        top_node, score = calm_results[0]
        self.assertIn("calming evening tea", top_node.content)


if __name__ == "__main__":
    unittest.main()
