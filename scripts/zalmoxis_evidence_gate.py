#!/usr/bin/env python3
"""Distinguish ledger integrity from release readiness. Never infer test success."""
import argparse
import hashlib
import json
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ALLOWED_EXEC_STATUSES = ("verified", "partial", "not started", "externally blocked")
ALLOWED_ADDENDA_STATUSES = ("unverified", "partial", "externally blocked", "verified")


def unchecked_requirements(text):
    headings, result = [], []
    for line in text.splitlines():
        heading = re.match(r"^(#{1,6}) (.*)$", line)
        if heading:
            level = len(heading[1])
            headings = (headings + [""] * level)[:level]
            headings[level - 1] = heading[2]
        task = re.match(r"^\s*[-*] \[ \] (.*)$", line)
        if task:
            result.append((" / ".join(filter(None, headings)), task[1]))
    return result


def valid_repo_file(root, value):
    """Only existing regular files inside the checkout count as references."""
    if not isinstance(value, str) or not value.strip():
        return False
    candidate = Path(value)
    if candidate.is_absolute() or ".." in candidate.parts:
        return False
    try:
        resolved = (root / candidate).resolve(strict=True)
        return resolved.is_relative_to(root.resolve()) and resolved.is_file()
    except (OSError, RuntimeError, ValueError):
        return False


def compute_evidence_digest(root, source_files, required_tests):
    """Compute canonical SHA-256 digest over sorted unique source + test file contents."""
    combined = list(source_files or []) + list(required_tests or [])
    if not combined:
        return ""
    for ref in combined:
        if not valid_repo_file(root, ref):
            return None
    digest = hashlib.sha256()
    for rel in sorted(set(combined)):
        file_sha = hashlib.sha256((root / rel).read_bytes()).hexdigest()
        digest.update(f"{rel}:{file_sha}\n".encode("utf-8"))
    return digest.hexdigest()


def _validate_addendum_row(root, row):
    status = row.get("status")
    if status not in ALLOWED_ADDENDA_STATUSES:
        return False
    if status == "externally blocked":
        blockers = row.get("blockers")
        return isinstance(blockers, list) and any(isinstance(b, str) and b.strip() for b in blockers)
    if status == "verified":
        srcs = row.get("sourceFiles")
        tests = row.get("requiredTests")
        recorded_digest = row.get("evidenceDigest")
        if not isinstance(srcs, list) or not srcs or not isinstance(tests, list) or not tests:
            return False
        if any(not valid_repo_file(root, ref) for ref in srcs + tests):
            return False
        if not isinstance(recorded_digest, str) or not recorded_digest.strip():
            return False
        expected_digest = compute_evidence_digest(root, srcs, tests)
        return expected_digest is not None and recorded_digest == expected_digest
    return True


def run_evidence_gate(root=ROOT):
    def read(name):
        return json.loads((root / "docs/progress" / name).read_text(encoding="utf-8"))

    try:
        baseline = read("baseline-lock.json")
        ledger = read("execution-ledger.json")
        addenda = read("addendum-ledger.json")
        expected = [item["id"] for group in baseline["groups"] for item in group["items"]]
        rows = ledger["rows"]
        actual = [row["id"] for row in rows]
        counts = Counter(row["status"] for row in rows)
        summary = {
            key: counts[status]
            for key, status in (
                ("verified", "verified"),
                ("partial", "partial"),
                ("notStarted", "not started"),
                ("externallyBlocked", "externally blocked"),
            )
        }
        roadmap = unchecked_requirements((root / "ROADMAP.md").read_text(encoding="utf-8"))
        extra = addenda["rows"]
        tracked = [(row["section"], row["requirement"]) for row in extra]

        missing = [
            row["id"]
            for row in rows
            if row["status"] == "verified" and (not row.get("sourceFiles") or not row.get("requiredTests"))
        ]
        invalid = [
            row["id"]
            for row in rows
            if row["status"] == "verified"
            and row.get("sourceFiles")
            and row.get("requiredTests")
            and any(not valid_repo_file(root, ref) for ref in row["sourceFiles"] + row["requiredTests"])
        ]

        stale_execution_digests = []
        for row in rows:
            if row["status"] == "verified" and "evidenceDigest" in row and row.get("evidenceDigest") is not None:
                expected_digest = compute_evidence_digest(
                    root, row.get("sourceFiles"), row.get("requiredTests")
                )
                if not expected_digest or row.get("evidenceDigest") != expected_digest:
                    stale_execution_digests.append(row["id"])

        invalid_or_stale_addenda = [
            row["id"]
            for row in extra
            if row.get("status") == "verified" and not _validate_addendum_row(root, row)
        ]

        addenda_counts = Counter(row.get("status") for row in extra)
        addenda_summary = {
            "verified": addenda_counts["verified"],
            "partial": addenda_counts["partial"],
            "externallyBlocked": addenda_counts["externally blocked"],
            "unverified": addenda_counts["unverified"],
        }
        unchecked_addenda_count = sum(1 for row in extra if row.get("status") != "verified")

        checks = {
            "unique_baseline": len(expected) == len(set(expected)),
            "exact_baseline_coverage": Counter(expected) == Counter(actual),
            "summary_consistency": (
                ledger["summary"] == summary
                and ledger["totalRows"] == len(rows)
                and sum(summary.values()) == len(rows)
            ),
            "addenda_coverage": Counter(roadmap) == Counter(tracked),
            "unique_addenda_ids": len({row["id"] for row in extra}) == len(extra),
            "project_state_present": (root / "PROJECT-STATE.md").is_file(),
            "valid_addenda_status": all(_validate_addendum_row(root, row) for row in extra),
            "fresh_evidence_digests": (
                len(stale_execution_digests) == 0 and len(invalid_or_stale_addenda) == 0
            ),
        }

        integrity = all(checks.values())
        return {
            "gate": "zalmoxis-evidence-gate-02",
            "passed": integrity,
            "checks": checks,
            "recorded_summary": summary,
            "addenda_summary": addenda_summary,
            "verified_without_explicit_source_or_test_refs": missing,
            "verified_with_invalid_file_refs": invalid,
            "verified_with_stale_digest": stale_execution_digests,
            "verified_addenda_with_stale_or_missing_evidence": invalid_or_stale_addenda,
            "unchecked_addenda": unchecked_addenda_count,
            "release_ready": False,
            "release_blockers": [
                "Independent physical-device Android benchmarks (Snapdragon/Wear OS/Keystore) are not evaluated by CI.",
                "Production Android release signing secrets and Google Play/GitHub Release custody remain external owner actions.",
                "Live hosted Cloudflare OAuth/D1 deployment and DeepSeek/provider OAuth round-trips require external credentials.",
                f"{len(rows) - counts['verified']} baseline entries not recorded verified.",
                f"{unchecked_addenda_count} addendum entries not recorded verified.",
                f"{len(missing)} recorded verified entries lack source or test references.",
                f"{len(invalid)} recorded verified entries contain invalid file references.",
                f"{len(stale_execution_digests) + len(invalid_or_stale_addenda)} verified entries have stale or missing evidence digests.",
            ],
        }
    except (OSError, ValueError, KeyError, TypeError) as error:
        return {
            "gate": "zalmoxis-evidence-gate-02",
            "passed": False,
            "release_ready": False,
            "error": str(error),
        }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--json", action="store_true")
    parser.add_argument("--require-release-ready", action="store_true")
    args = parser.parse_args()
    report = run_evidence_gate()
    if args.json:
        print(json.dumps(report, indent=2))
    else:
        print("Ledger integrity:", "PASS" if report["passed"] else "FAIL")
        print("Release readiness: NOT ESTABLISHED")
        for reason in report.get("release_blockers", []):
            print("-", reason)
    return 0 if report["passed"] and (not args.require_release_ready or report["release_ready"]) else 1


if __name__ == "__main__":
    raise SystemExit(main())
