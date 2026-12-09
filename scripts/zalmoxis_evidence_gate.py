#!/usr/bin/env python3
"""Distinguish ledger integrity from release readiness. Never infer test success."""
import argparse
import json
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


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
        summary = {key: counts[status] for key, status in (
            ("verified", "verified"), ("partial", "partial"),
            ("notStarted", "not started"), ("externallyBlocked", "externally blocked"))}
        roadmap = unchecked_requirements((root / "ROADMAP.md").read_text(encoding="utf-8"))
        extra = addenda["rows"]
        tracked = [(row["section"], row["requirement"]) for row in extra]
        checks = {
            "unique_baseline": len(expected) == len(set(expected)),
            "exact_baseline_coverage": Counter(expected) == Counter(actual),
            "summary_consistency": ledger["summary"] == summary and ledger["totalRows"] == len(rows) and sum(summary.values()) == len(rows),
            "addenda_coverage": Counter(roadmap) == Counter(tracked),
            "unique_addenda_ids": len({row["id"] for row in extra}) == len(extra),
            "project_state_present": (root / "PROJECT-STATE.md").is_file(),
            "valid_addenda_status": all(row["status"] == "unverified" for row in extra),
        }
        missing = [row["id"] for row in rows if row["status"] == "verified" and
                   (not row.get("sourceFiles") or not row.get("requiredTests"))]
        invalid = [row["id"] for row in rows if row["status"] == "verified" and
                   row.get("sourceFiles") and row.get("requiredTests") and
                   any(not valid_repo_file(root, ref) for ref in
                       row["sourceFiles"] + row["requiredTests"])]
        integrity = all(checks.values())
        return {"gate": "zalmoxis-evidence-gate-02", "passed": integrity,
                "checks": checks, "recorded_summary": summary,
                "verified_without_explicit_source_or_test_refs": missing,
                "verified_with_invalid_file_refs": invalid,
                "unchecked_addenda": len(extra),
                "release_ready": False,
                "release_blockers": ["Independent runtime and release evidence is not evaluated by this structural gate.",
                                     f"{len(rows) - counts['verified']} baseline entries not recorded verified.",
                                     f"{len(extra)} unchecked roadmap entries.",
                                     f"{len(missing)} recorded verified entries lack source or test references.",
                                     f"{len(invalid)} recorded verified entries contain invalid file references."]}
    except (OSError, ValueError, KeyError, TypeError) as error:
        return {"gate": "zalmoxis-evidence-gate-02", "passed": False,
                "release_ready": False, "error": str(error)}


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
