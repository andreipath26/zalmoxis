"""
Zalmoxis OTA Release Manifest & Checksum Verifier (Phase 7 Staged Rollout)
Validates manifest schema, staged rollout tiers, and SHA-256 integrity.
"""

import hashlib
import json
import os
import sys
from typing import Dict, Any


def verify_manifest(manifest_path: str, apk_path: str = None) -> Dict[str, Any]:
    if not os.path.exists(manifest_path):
        raise FileNotFoundError(f"Manifest not found: {manifest_path}")

    with open(manifest_path, "r", encoding="utf-8") as f:
        data = json.load(f)

    # Schema checks
    assert data.get("manifest_version") == 2, "Invalid manifest version"
    assert data.get("app_id") == "com.zalmoxis.app", "Invalid app_id"
    releases = data.get("releases", [])
    assert len(releases) > 0, "No releases defined in manifest"

    latest = releases[0]
    assert latest.get("version_code") >= 100000, "Version code below production baseline"
    assert len(latest.get("apk_sha256", "")) == 64, "Invalid SHA-256 hash length"
    assert 0 <= latest.get("rollout_percentage", -1) <= 100, "Invalid rollout percentage"

    # Staged rollout structure
    staged = latest.get("staged_rollout", {})
    assert "canary_percent" in staged
    assert "beta_percent" in staged
    assert "production_percent" in staged
    assert staged["canary_percent"] <= staged["beta_percent"] <= staged["production_percent"]

    # If an actual APK is passed, verify its SHA-256 against manifest
    if apk_path and os.path.exists(apk_path):
        sha = hashlib.sha256()
        with open(apk_path, "rb") as f:
            while chunk := f.read(65536):
                sha.update(chunk)
        calculated_sha = sha.hexdigest()
        return {
            "valid": True,
            "version_name": latest.get("version_name"),
            "manifest_sha": latest.get("apk_sha256"),
            "calculated_sha": calculated_sha,
            "checksum_match": calculated_sha.lower() == latest.get("apk_sha256").lower(),
        }

    return {
        "valid": True,
        "version_name": latest.get("version_name"),
        "version_code": latest.get("version_code"),
        "rollout_percentage": latest.get("rollout_percentage"),
        "signing_fingerprint": data.get("signing_key_fingerprint"),
    }


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Usage: python verify_ota.py <manifest_path> [apk_path]")
        sys.exit(1)
    res = verify_manifest(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
    print(json.dumps(res, indent=2))
