#!/usr/bin/env python3
"""Collect resolved dependency and artifact evidence, not legal clearance."""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()

def npm_inventory(lock):
    data = json.loads(lock.read_text(encoding="utf-8"))
    if not isinstance(data.get("packages"), dict):
        raise ValueError(f"No resolved package tree in {lock}")
    result = []
    for path, entry in sorted(data["packages"].items()):
        if not path:
            continue
        installed = lock.parent / path / "package.json"
        metadata = json.loads(installed.read_text(encoding="utf-8")) if installed.is_file() else {}
        notices = []
        if installed.is_file():
            for candidate in sorted(installed.parent.iterdir()):
                if candidate.is_file() and candidate.name.upper().startswith(("LICENSE", "LICENCE", "NOTICE", "COPYING")):
                    notices.append({"path": candidate.name, "sha256": sha(candidate)})
        result.append({"path": path, "name": metadata.get("name") or entry.get("name") or path.rsplit("node_modules/", 1)[-1],
                       "version": entry.get("version"), "integrity": entry.get("integrity"),
                       "license": metadata.get("license"), "notices": notices,
                       "development": bool(entry.get("dev"))})
    return result

def apk_inventory(apk):
    with zipfile.ZipFile(apk) as archive:
        entries = []
        for info in archive.infolist():
            if not info.is_dir():
                with archive.open(info) as stream:
                    digest = hashlib.file_digest(stream, "sha256").hexdigest()
                entries.append({"path": info.filename, "sha256": digest, "size": info.file_size})
        return {"sha256": sha(apk), "entries": sorted(entries, key=lambda x: x["path"])}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--npm-lock", action="append", default=[], type=Path)
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--gradle-report", type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    report = {"schema": 1, "commercial_clearance": False,
              "npm": [{"lock": str(p), "sha256": sha(p), "packages": npm_inventory(p)} for p in args.npm_lock]}
    if args.apk:
        report["apk"] = apk_inventory(args.apk)
    if args.gradle_report:
        report["gradle"] = json.loads(args.gradle_report.read_text(encoding="utf-8"))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")

if __name__ == "__main__":
    main()
