"""Regression and mutation tests for the structural & digest-pinned evidence gate."""
import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location(
    "gate", Path(__file__).resolve().parents[1] / "scripts/zalmoxis_evidence_gate.py"
)
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)


class EvidenceGateTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.progress = self.root / "docs/progress"
        self.progress.mkdir(parents=True)
        (self.root / "ROADMAP.md").write_text("# Roadmap\n### UX\n- [ ] Verify first use\n", encoding="utf-8")
        (self.root / "PROJECT-STATE.md").touch()
        self.write("baseline-lock.json", {"groups": [{"items": [{"id": "a"}, {"id": "b"}]}]})
        self.rows = [{"id": "a", "status": "verified"}, {"id": "b", "status": "partial"}]
        self.ledger = {
            "rows": self.rows,
            "totalRows": 2,
            "summary": {"verified": 1, "partial": 1, "notStarted": 0, "externallyBlocked": 0},
        }
        self.write("execution-ledger.json", self.ledger)
        self.addenda = {
            "rows": [
                {
                    "id": "ADD-001",
                    "section": "Roadmap / UX",
                    "requirement": "Verify first use",
                    "status": "unverified",
                }
            ]
        }
        self.write("addendum-ledger.json", self.addenda)

    def write(self, name, value):
        (self.progress / name).write_text(json.dumps(value), encoding="utf-8")

    def test_valid_integrity_does_not_imply_release(self):
        report = gate.run_evidence_gate(self.root)
        self.assertTrue(report["passed"])
        self.assertFalse(report["release_ready"])
        self.assertEqual(report["verified_without_explicit_source_or_test_refs"], ["a"])

    def test_nonexistent_reference_is_reported(self):
        self.rows[0].update(sourceFiles=["missing.kt"], requiredTests=["missing_test.py"])
        self.write("execution-ledger.json", self.ledger)
        self.assertEqual(gate.run_evidence_gate(self.root)["verified_with_invalid_file_refs"], ["a"])

    def test_existing_references_are_not_invalid(self):
        (self.root / "source.kt").touch()
        (self.root / "test.py").touch()
        self.rows[0].update(sourceFiles=["source.kt"], requiredTests=["test.py"])
        self.write("execution-ledger.json", self.ledger)
        report = gate.run_evidence_gate(self.root)
        self.assertEqual(report["verified_with_invalid_file_refs"], [])
        self.assertFalse(report["release_ready"])

    def test_reference_cannot_escape_checkout(self):
        self.assertFalse(gate.valid_repo_file(self.root, "../outside"))
        self.assertFalse(gate.valid_repo_file(self.root, str(self.root / "ROADMAP.md")))
        self.assertFalse(gate.valid_repo_file(self.root, "docs"))
        self.assertFalse(gate.valid_repo_file(self.root, None))

    def test_duplicate_masks_missing_id(self):
        self.rows[1]["id"] = "a"
        self.write("execution-ledger.json", self.ledger)
        self.assertFalse(gate.run_evidence_gate(self.root)["passed"])

    def test_false_summary(self):
        self.ledger["summary"]["verified"] = 2
        self.write("execution-ledger.json", self.ledger)
        self.assertFalse(gate.run_evidence_gate(self.root)["passed"])

    def test_new_untracked_requirement(self):
        with (self.root / "ROADMAP.md").open("a", encoding="utf-8") as file:
            file.write("- [ ] Another requirement\n")
        self.assertFalse(gate.run_evidence_gate(self.root)["passed"])

    def test_missing_ledger(self):
        (self.progress / "execution-ledger.json").unlink()
        self.assertFalse(gate.run_evidence_gate(self.root)["passed"])

    def test_fabricated_addendum_completion(self):
        self.addenda["rows"][0]["status"] = "verified"
        self.write("addendum-ledger.json", self.addenda)
        self.assertFalse(gate.run_evidence_gate(self.root)["passed"])

    def test_verified_addendum_with_real_files_and_fresh_digest_passes(self):
        (self.root / "src_ux.kt").write_text("class FirstRun", encoding="utf-8")
        (self.root / "test_ux.kt").write_text("class FirstRunTest", encoding="utf-8")
        digest = gate.compute_evidence_digest(self.root, ["src_ux.kt"], ["test_ux.kt"])
        self.addenda["rows"][0].update(
            status="verified",
            sourceFiles=["src_ux.kt"],
            requiredTests=["test_ux.kt"],
            evidenceDigest=digest,
        )
        self.write("addendum-ledger.json", self.addenda)
        report = gate.run_evidence_gate(self.root)
        self.assertTrue(report["passed"])
        self.assertEqual(report["unchecked_addenda"], 0)
        self.assertEqual(report["verified_addenda_with_stale_or_missing_evidence"], [])

    def test_mutating_source_file_invalidates_execution_evidence_digest(self):
        (self.root / "source.kt").write_text("v1", encoding="utf-8")
        (self.root / "test.py").write_text("t1", encoding="utf-8")
        digest = gate.compute_evidence_digest(self.root, ["source.kt"], ["test.py"])
        self.rows[0].update(
            sourceFiles=["source.kt"],
            requiredTests=["test.py"],
            evidenceDigest=digest,
        )
        self.write("execution-ledger.json", self.ledger)
        self.assertTrue(gate.run_evidence_gate(self.root)["passed"])

        (self.root / "source.kt").write_text("v2-mutated", encoding="utf-8")
        mutated = gate.run_evidence_gate(self.root)
        self.assertFalse(mutated["passed"])
        self.assertEqual(mutated["verified_with_stale_digest"], ["a"])

    def test_mutating_source_file_invalidates_addendum_evidence_digest(self):
        (self.root / "src_ux.kt").write_text("v1", encoding="utf-8")
        (self.root / "test_ux.kt").write_text("t1", encoding="utf-8")
        digest = gate.compute_evidence_digest(self.root, ["src_ux.kt"], ["test_ux.kt"])
        self.addenda["rows"][0].update(
            status="verified",
            sourceFiles=["src_ux.kt"],
            requiredTests=["test_ux.kt"],
            evidenceDigest=digest,
        )
        self.write("addendum-ledger.json", self.addenda)
        self.assertTrue(gate.run_evidence_gate(self.root)["passed"])

        (self.root / "src_ux.kt").write_text("v2-mutated", encoding="utf-8")
        mutated = gate.run_evidence_gate(self.root)
        self.assertFalse(mutated["passed"])
        self.assertEqual(mutated["verified_addenda_with_stale_or_missing_evidence"], ["ADD-001"])

    def test_verified_addendum_missing_digest_fails_gate(self):
        (self.root / "src_ux.kt").write_text("v1", encoding="utf-8")
        (self.root / "test_ux.kt").write_text("t1", encoding="utf-8")
        self.addenda["rows"][0].update(
            status="verified",
            sourceFiles=["src_ux.kt"],
            requiredTests=["test_ux.kt"],
        )
        self.write("addendum-ledger.json", self.addenda)
        report = gate.run_evidence_gate(self.root)
        self.assertFalse(report["passed"])
        self.assertEqual(report["verified_addenda_with_stale_or_missing_evidence"], ["ADD-001"])


if __name__ == "__main__":
    unittest.main()
