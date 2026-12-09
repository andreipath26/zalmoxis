"""
Zalmoxis OTA Release Manifest & Checksum Verifier (Phase 7 Staged Rollout)
Validates manifest schema, staged rollout tiers, and SHA-256 integrity.
"""

import datetime
import hashlib
import hmac
import json
import os
import sys
from typing import Dict, Any, Optional


def _parse_iso_utc(raw: str) -> float:
    cleaned = raw.strip()
    if cleaned.endswith("Z"):
        cleaned = cleaned[:-1] + "+00:00"
    return datetime.datetime.fromisoformat(cleaned).timestamp()


def verify_manifest(
    manifest_path: str,
    apk_path: Optional[str] = None,
    min_version_code: int = 100000,
    signing_secret: Optional[bytes] = None,
    now_ts: Optional[float] = None,
) -> Dict[str, Any]:
    if not os.path.exists(manifest_path):
        raise FileNotFoundError(f"Manifest not found: {manifest_path}")

    with open(manifest_path, "r", encoding="utf-8") as f:
        data = json.load(f)

    # Schema checks
    assert data.get("manifest_version") == 2, "Invalid manifest version"
    assert data.get("app_id") == "com.zalmoxis.app", "Invalid app_id"
    releases = data.get("releases", [])
    assert len(releases) > 0, "No releases defined in manifest"

    expires_at = data.get("expires_at")
    if expires_at:
        current = now_ts if now_ts is not None else datetime.datetime.now(datetime.timezone.utc).timestamp()
        assert current <= _parse_iso_utc(str(expires_at)), "OTA manifest has expired"

    latest = releases[0]
    version_code = int(latest.get("version_code", 0))
    assert version_code >= 100000, "Version code below production baseline"
    assert version_code >= min_version_code, f"Version code {version_code} violates anti-downgrade floor {min_version_code}"
    assert len(latest.get("apk_sha256", "")) == 64, "Invalid SHA-256 hash length"
    assert 0 <= latest.get("rollout_percentage", -1) <= 100, "Invalid rollout percentage"

    if signing_secret is not None:
        supplied_sig = data.get("hmac_sha256", "")
        canonical = json.dumps(
            {"app_id": data.get("app_id"), "version_code": version_code, "apk_sha256": latest.get("apk_sha256")},
            sort_keys=True,
            separators=(",", ":"),
        ).encode("utf-8")
        expected_sig = hmac.new(signing_secret, canonical, hashlib.sha256).hexdigest()
        assert supplied_sig and hmac.compare_digest(supplied_sig.lower(), expected_sig.lower()), "Manifest HMAC signature verification failed"

    # Staged rollout structure
    staged = latest.get("staged_rollout", {})
    assert "canary_percent" in staged
    assert "beta_percent" in staged
    assert "production_percent" in staged
    assert staged["canary_percent"] <= staged["beta_percent"] <= staged["production_percent"]

    # If an actual APK is passed, verify its SHA-256 against manifest
    if apk_path is not None:
        if not os.path.exists(apk_path):
            raise FileNotFoundError(f"APK not found: {apk_path}")
        sha = hashlib.sha256()
        with open(apk_path, "rb") as f:
            while chunk := f.read(65536):
                sha.update(chunk)
        calculated_sha = sha.hexdigest()
        checksum_match = calculated_sha.lower() == latest.get("apk_sha256", "").lower()
        return {
            "valid": checksum_match,
            "version_name": latest.get("version_name"),
            "version_code": version_code,
            "manifest_sha": latest.get("apk_sha256"),
            "calculated_sha": calculated_sha,
            "checksum_match": checksum_match,
        }

    return {
        "valid": True,
        "status": data.get("status", "unspecified"),
        "version_name": latest.get("version_name"),
        "version_code": version_code,
        "rollout_percentage": latest.get("rollout_percentage"),
        "signing_fingerprint": data.get("signing_key_fingerprint"),
    }


def is_device_in_rollout_bucket(device_id: str, channel: str, staged_rollout: Dict[str, int]) -> bool:
    pct_key = f"{channel}_percent"
    pct = staged_rollout.get(pct_key, 0)
    if pct <= 0:
        return False
    if pct >= 100:
        return True
    bucket = int(hashlib.sha256(f"{device_id}:{channel}".encode("utf-8")).hexdigest()[:8], 16) % 100
    return bucket < pct


def select_client_release(manifest: Dict[str, Any], target_platform: str) -> Dict[str, Any]:
    for rel in manifest.get("releases", []):
        platforms = rel.get("platforms", ["android"])
        if target_platform in platforms:
            return rel
    raise ValueError(f"No release available for platform: {target_platform}")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Usage: python verify_ota.py <manifest_path> [apk_path]")
        sys.exit(1)
    res = verify_manifest(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
    print(json.dumps(res, indent=2))
