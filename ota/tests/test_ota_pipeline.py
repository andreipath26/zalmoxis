"""
Automated tests for Zalmoxis OTA Release Manifest & Checksum Verification.
"""

import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from verify_ota import verify_manifest


class TestOtaPipeline(unittest.TestCase):

    def test_canonical_manifest_verification(self):
        manifest_path = os.path.abspath(os.path.join(os.path.dirname(__file__), "../ota_manifest.json"))
        res = verify_manifest(manifest_path)
        self.assertTrue(res["valid"])
        self.assertEqual(res["version_name"], "0.1.0")
        self.assertEqual(res["rollout_percentage"], 100)
        self.assertTrue(res["signing_fingerprint"].startswith("SHA256:"))

    def test_apk_checksum_matching(self):
        with tempfile.NamedTemporaryFile("wb", delete=False) as f:
            f.write(b"ZALMOXIS_SYNTHETIC_APK_CONTENT_FOR_HASHING")
            tmp_apk = f.name

        import hashlib
        expected_sha = hashlib.sha256(b"ZALMOXIS_SYNTHETIC_APK_CONTENT_FOR_HASHING").hexdigest()

        with tempfile.NamedTemporaryFile("w", encoding="utf-8", delete=False) as f:
            manifest = {
                "manifest_version": 2,
                "app_id": "com.zalmoxis.app",
                "releases": [{
                    "version_code": 100005,
                    "version_name": "0.1.1",
                    "apk_sha256": expected_sha,
                    "rollout_percentage": 50,
                    "staged_rollout": {
                        "canary_percent": 10,
                        "beta_percent": 25,
                        "production_percent": 100
                    }
                }]
            }
            json.dump(manifest, f)
            tmp_manifest = f.name

        try:
            res = verify_manifest(tmp_manifest, tmp_apk)
            self.assertTrue(res["valid"])
            self.assertTrue(res["checksum_match"])
        finally:
            os.remove(tmp_apk)
            os.remove(tmp_manifest)


if __name__ == "__main__":
    unittest.main()
