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

    def test_staged_rollout_bucket_and_multi_client_selection(self):
        from verify_ota import is_device_in_rollout_bucket, select_client_release
        staged = {"canary_percent": 10, "beta_percent": 50, "production_percent": 100}
        self.assertTrue(is_device_in_rollout_bucket("dev-1", "production", staged))
        self.assertFalse(is_device_in_rollout_bucket("dev-1", "unknown", staged))
        manifest = {
            "releases": [
                {"version_name": "0.2.0", "platforms": ["android", "desktop-linux"]},
            ]
        }
        rel = select_client_release(manifest, "desktop-linux")
        self.assertEqual(rel["version_name"], "0.2.0")


if __name__ == "__main__":
    unittest.main()



class TestOtaPipelineHardening(unittest.TestCase):
    def _write_manifest(self, tmp_dir, overrides=None, payload_bytes=b"fake-apk-bytes"):
        import hashlib, hmac, json, pathlib

        root = pathlib.Path(tmp_dir)
        apk_path = root / "zalmoxis-test.apk"
        apk_path.write_bytes(payload_bytes)
        apk_sha = hashlib.sha256(payload_bytes).hexdigest()

        manifest = {
            "manifest_version": 2,
            "app_id": "com.zalmoxis.app",
            "channel": "stable",
            "expires_at": "2030-01-01T00:00:00Z",
            "releases": [
                {
                    "version_code": 200000,
                    "version_name": "2.0.0",
                    "min_sdk": 26,
                    "target_sdk": 36,
                    "apk_sha256": apk_sha,
                    "size_bytes": len(payload_bytes),
                    "rollout_percentage": 100,
                    "staged_rollout": {
                        "canary_percent": 5,
                        "beta_percent": 25,
                        "production_percent": 100,
                    },
                    "download_url": "https://example.invalid/zalmoxis-test.apk",
                }
            ],
            "signing_key_fingerprint": "SHA256:00:11:22",
        }
        if overrides:
            for k, v in overrides.items():
                manifest[k] = v

        secret = b"ota-test-hmac-secret"
        rel = manifest["releases"][0]
        canonical_payload = json.dumps(
            {
                "app_id": manifest["app_id"],
                "version_code": rel["version_code"],
                "apk_sha256": rel["apk_sha256"],
            },
            sort_keys=True,
            separators=(",", ":"),
        ).encode("utf-8")
        manifest["hmac_sha256"] = hmac.new(secret, canonical_payload, hashlib.sha256).hexdigest()

        manifest_path = root / "ota_manifest.json"
        manifest_path.write_text(json.dumps(manifest), encoding="utf-8")
        return str(manifest_path), str(apk_path), secret

    def _find_android_sdk_tools(self):
        import os, pathlib

        sdk_roots = [
            os.environ.get("ANDROID_HOME"),
            os.environ.get("ANDROID_SDK_ROOT"),
            "/opt/android-sdk",
            "/usr/local/lib/android/sdk",
        ]
        for raw_root in sdk_roots:
            if not raw_root:
                continue
            sdk_root = pathlib.Path(raw_root)
            build_tools_dir = sdk_root / "build-tools"
            platforms_dir = sdk_root / "platforms"
            if not build_tools_dir.is_dir() or not platforms_dir.is_dir():
                continue
            bt_versions = sorted(
                [p for p in build_tools_dir.iterdir() if p.is_dir()],
                key=lambda p: p.name,
                reverse=True,
            )
            pl_versions = sorted(
                [p for p in platforms_dir.iterdir() if p.is_dir() and (p / "android.jar").is_file()],
                key=lambda p: p.name,
                reverse=True,
            )
            for bt in bt_versions:
                aapt2 = bt / "aapt2"
                apksigner = bt / "apksigner"
                if aapt2.is_file() and apksigner.is_file() and pl_versions:
                    return str(aapt2), str(apksigner), str(pl_versions[0] / "android.jar")
        return None, None, None

    def test_checksum_mismatch_marks_valid_false(self):
        import tempfile
        from ota.verify_ota import verify_manifest

        with tempfile.TemporaryDirectory() as td:
            m_path, apk_path, secret = self._write_manifest(td, payload_bytes=b"original-apk")
            with open(apk_path, "wb") as fh:
                fh.write(b"tampered-apk")
            res = verify_manifest(m_path, apk_path=apk_path, signing_secret=secret)
            self.assertFalse(res["valid"])
            self.assertFalse(res["checksum_match"])

    def test_expired_manifest_and_downgrade_rejected(self):
        import tempfile
        from ota.verify_ota import verify_manifest

        with tempfile.TemporaryDirectory() as td:
            m_expired, apk_path, secret = self._write_manifest(td, overrides={"expires_at": "2020-01-01T00:00:00Z"})
            with self.assertRaises(AssertionError) as ctx_exp:
                verify_manifest(m_expired, apk_path=apk_path, signing_secret=secret)
            self.assertIn("expired", str(ctx_exp.exception).lower())

            m_ok, apk_ok, secret_ok = self._write_manifest(td)
            with self.assertRaises(AssertionError) as ctx_downgrade:
                verify_manifest(
                    m_ok, apk_path=apk_ok, min_version_code=999999, signing_secret=secret_ok
                )
            self.assertIn("downgrade", str(ctx_downgrade.exception).lower())

    def test_hmac_signature_tamper_rejected(self):
        import tempfile
        from ota.verify_ota import verify_manifest

        with tempfile.TemporaryDirectory() as td:
            m_path, apk_path, secret = self._write_manifest(td)
            res_ok = verify_manifest(m_path, apk_path=apk_path, signing_secret=secret)
            self.assertTrue(res_ok["valid"])
            self.assertTrue(res_ok["checksum_match"])

            with self.assertRaises(AssertionError) as ctx_hmac:
                verify_manifest(m_path, apk_path=apk_path, signing_secret=b"wrong-secret")
            self.assertIn("hmac", str(ctx_hmac.exception).lower())

    def test_repo_ota_manifest_marked_template_fixture(self):
        import json, pathlib
        from ota.verify_ota import verify_manifest

        manifest_path = pathlib.Path(__file__).resolve().parents[1] / "ota_manifest.json"
        data = json.loads(manifest_path.read_text(encoding="utf-8"))
        self.assertEqual(data.get("status"), "template_fixture_not_published")
        res = verify_manifest(str(manifest_path))
        self.assertTrue(res["valid"])

    def test_ephemeral_keytool_and_apksigner_roundtrip(self):
        import shutil, subprocess, tempfile, pathlib
        from ota.verify_ota import verify_manifest

        keytool = shutil.which("keytool")
        aapt2, apksigner, android_jar = self._find_android_sdk_tools()
        if not keytool or not aapt2 or not apksigner or not android_jar:
            self.fail("keytool, aapt2, apksigner, and android.jar must be present in environment")

        with tempfile.TemporaryDirectory() as td:
            root = pathlib.Path(td)
            manifest_xml = root / "AndroidManifest.xml"
            manifest_xml.write_text(
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android"\n'
                '    package="com.zalmoxis.app"\n'
                '    android:versionCode="200000"\n'
                '    android:versionName="2.0.0">\n'
                '  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />\n'
                '  <application android:label="ZalmoxisTest" />\n'
                '</manifest>\n',
                encoding="utf-8",
            )
            keystore = root / "ephemeral.jks"
            unsigned_apk = root / "unsigned.apk"
            signed_apk = root / "signed.apk"

            subprocess.run(
                [aapt2, "link", "-o", str(unsigned_apk), "-I", android_jar, "--manifest", str(manifest_xml)],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )
            subprocess.run(
                [
                    keytool,
                    "-genkeypair",
                    "-v",
                    "-keystore",
                    str(keystore),
                    "-storepass",
                    "testpass123",
                    "-alias",
                    "zalmoxistest",
                    "-keyalg",
                    "RSA",
                    "-keysize",
                    "2048",
                    "-validity",
                    "1",
                    "-dname",
                    "CN=ZalmoxisTest, O=Local, C=US",
                ],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )
            subprocess.run(
                [
                    apksigner,
                    "sign",
                    "--ks",
                    str(keystore),
                    "--ks-pass",
                    "pass:testpass123",
                    "--out",
                    str(signed_apk),
                    str(unsigned_apk),
                ],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )
            verify_res = subprocess.run(
                [apksigner, "verify", "--print-certs", str(signed_apk)],
                check=True,
                capture_output=True,
                text=True,
            )
            self.assertEqual(verify_res.returncode, 0)
            self.assertIn("CN=ZalmoxisTest", verify_res.stdout)

            m_path, _, secret = self._write_manifest(td, payload_bytes=signed_apk.read_bytes())
            ota_res = verify_manifest(m_path, apk_path=str(signed_apk), signing_secret=secret)
            self.assertTrue(ota_res["valid"])
            self.assertTrue(ota_res["checksum_match"])
