import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from commercial_license_gate import REQUIRED, evaluate

class CommercialGateTest(unittest.TestCase):
    def setUp(self):
        self.artifact = "a" * 64
        self.inventory = "b" * 64
        self.revision = "c" * 40
        self.record = {
            "schema": 1, "artifact_sha256": self.artifact,
            "inventory_sha256": self.inventory, "source_revision": self.revision,
            "approved_by": "Test reviewer", "approval_date": "2026-12-09",
            "approval_reference": "Synthetic test record",
            "checks": {key: {"status": "cleared", "evidence": "test fixture"} for key in REQUIRED},
        }

    def check(self):
        return evaluate(self.record, self.artifact, self.inventory, self.revision)

    def test_matching_record(self):
        self.assertEqual(self.check(), [])

    def test_missing_check(self):
        del self.record["checks"]["source_rights"]
        self.assertTrue(self.check())

    def test_pending_check(self):
        self.record["checks"]["models_and_assets"]["status"] = "pending"
        self.assertTrue(self.check())

    def test_missing_evidence(self):
        self.record["checks"]["dependencies"]["evidence"] = ""
        self.assertTrue(self.check())

    def test_artifact_changed(self):
        self.record["artifact_sha256"] = "d" * 64
        self.assertTrue(self.check())

    def test_inventory_changed(self):
        self.record["inventory_sha256"] = "e" * 64
        self.assertTrue(self.check())

    def test_revision_changed(self):
        self.record["source_revision"] = "f" * 40
        self.assertTrue(self.check())

    def test_invalid_checks(self):
        self.record["checks"] = []
        self.assertTrue(self.check())

    def test_missing_approval(self):
        del self.record["approval_reference"]
        self.assertTrue(self.check())

if __name__ == "__main__":
    unittest.main()
