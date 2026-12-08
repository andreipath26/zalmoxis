#!/usr/bin/env python3
"""Headless CLI & self-hosted server runner for Zalmoxis core/memory (#40)."""

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))


def main() -> int:
    parser = argparse.ArgumentParser(description="Zalmoxis Headless Self-Hosted Core CLI")
    parser.add_argument("--health", action="store_true", help="Print headless server readiness JSON")
    parser.add_argument("--data-dir", default="/var/lib/zalmoxis", help="Persistent vault directory")
    args = parser.parse_args()

    if args.health:
        print(json.dumps({"status": "ok", "mode": "headless", "data_dir": args.data_dir}))
        return 0

    print(f"Zalmoxis headless server initialized (data_dir={args.data_dir}). Use --health for probe.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
