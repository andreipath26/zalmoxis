"""
Automated unit tests for Zalmoxis Desktop CLI.
"""

import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../src")))
from zalmoxis_cli import ZalmoxisCLI


class TestDesktopCLI(unittest.TestCase):

    def setUp(self):
        self.tmp_dir = tempfile.TemporaryDirectory()
        self.db_path = os.path.join(self.tmp_dir.name, "test_desktop.db")
        self.cli = ZalmoxisCLI(self.db_path)

    def tearDown(self):
        self.tmp_dir.cleanup()

    def test_status_empty_and_populated(self):
        status1 = self.cli.handle_status()
        self.assertEqual(status1["status"], "active")
        self.assertEqual(status1["total_active_memories"], 0)

        # Ingest a temporary file
        doc_path = os.path.join(self.tmp_dir.name, "notes.txt")
        with open(doc_path, "w", encoding="utf-8") as f:
            f.write("Important engineering decision: use SQLite memory v2 for local storage.")

        res = self.cli.handle_ingest(doc_path)
        self.assertEqual(res["status"], "ingested")
        self.assertEqual(len(res["document_sha256"]), 64)

        status2 = self.cli.handle_status()
        self.assertEqual(status2["total_active_memories"], 1)

    def test_search_memories(self):
        doc_path = os.path.join(self.tmp_dir.name, "policy.md")
        with open(doc_path, "w", encoding="utf-8") as f:
            f.write("# Security Architecture Policy\nAll external connections must be zero-cloud authenticated.")
        self.cli.handle_ingest(doc_path)

        matches = self.cli.handle_search("Architecture")
        self.assertEqual(len(matches), 1)
        self.assertIn("Security Architecture", matches[0]["content"])

        nomatches = self.cli.handle_search("NonExistentTerm999")
        self.assertEqual(len(nomatches), 0)


if __name__ == "__main__":
    unittest.main()
