#!/usr/bin/env python3
"""Summarize the most recent regular JVM run. Gradle replaces XML on a filtered rerun."""
import argparse
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--list", action="store_true", help="also print passing tests")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    failed = False
    for module in ("cli", "smedit-service", "shared", "desktopApp"):
        counts = Counter()
        for xml in sorted((root / module / "build/test-results/jvmTest").glob("TEST-*.xml")):
            for case in ET.parse(xml).iter("testcase"):
                status = next((tag for tag in ("failure", "error", "skipped") if case.find(tag) is not None), "passed")
                counts[status] += 1
                if args.list or status != "passed":
                    print(f"  {status} {case.get('classname')}.{case.get('name')}")
        failures = counts['failure'] + counts['error']
        total = sum(counts.values())
        print(f"{module}  {total} discovered, {counts['passed']} passed, {counts['skipped']} skipped, {failures} failed")
        if failures or not counts['passed']:
            failed = True
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
