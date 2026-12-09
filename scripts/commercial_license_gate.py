#!/usr/bin/env python3
"""Require an authorized review record bound to the exact release artifact."""
import argparse
import json
import re
from pathlib import Path
from license_inventory import sha

REQUIRED = ("source_rights", "prior_grants", "dependencies", "native_code",
            "models_and_assets", "notices", "consumer_terms", "trademark",
            "release_channel_policy")

def evaluate(record, artifact_digest, inventory_digest, revision):
    if not isinstance(record, dict):
        return ["Invalid clearance record."]
    errors = []
    if record.get("schema") != 1:
        errors.append("Invalid schema.")
    for name, value in (("artifact_sha256", artifact_digest),
                        ("inventory_sha256", inventory_digest), ("source_revision", revision)):
        if not isinstance(value, str) or not re.fullmatch(r"[a-f0-9]{40}" if name == "source_revision" else r"[a-f0-9]{64}", value) or record.get(name) != value:
            errors.append("Missing or mismatched " + name)
    for field in ("approved_by", "approval_date", "approval_reference"):
        if not isinstance(record.get(field), str) or not record[field].strip():
            errors.append("Missing " + field)
    checks = record.get("checks")
    if not isinstance(checks, dict):
        checks = {}
    for key in REQUIRED:
        check = checks.get(key)
        if not isinstance(check, dict) or check.get("status") != "cleared" or not isinstance(check.get("evidence"), str) or not check["evidence"].strip():
            errors.append("Uncleared: " + key)
    return errors

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--record", required=True, type=Path)
    parser.add_argument("--artifact", required=True, type=Path)
    parser.add_argument("--inventory", required=True, type=Path)
    parser.add_argument("--revision", required=True)
    args = parser.parse_args()
    try:
        errors = evaluate(json.loads(args.record.read_text(encoding="utf-8")), sha(args.artifact), sha(args.inventory), args.revision)
    except (OSError, ValueError, TypeError):
        errors = ["Missing or unreadable clearance input."]
    if errors:
        print("Commercial license clearance: BLOCKED")
        for error in errors:
            print("-", error)
        return 1
    print("Authorized clearance record matches artifact and inventory. This check is not independent legal validation.")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
