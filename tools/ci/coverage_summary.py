#!/usr/bin/env python3
"""Print a Markdown table of line and branch coverage from Kover XML reports.

Usage: coverage_summary.py <report.xml>... (module name taken from the path)
"""

import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def pct(counter: dict, kind: str) -> str:
    missed, covered = counter.get(kind, (0, 0))
    total = missed + covered
    return "n/a" if total == 0 else f"{100 * covered / total:.1f}% ({covered}/{total})"


print("| Module | Lines | Branches |\n| --- | --- | --- |")
for path in sys.argv[1:]:
    p = Path(path)
    if not p.is_file():
        continue
    root = ET.parse(p).getroot()
    counters = {c.get("type"): (int(c.get("missed")), int(c.get("covered"))) for c in root.findall("counter")}
    module = p.parts[p.parts.index("build") - 1] if "build" in p.parts else p.stem
    print(f"| {module} | {pct(counters, 'LINE')} | {pct(counters, 'BRANCH')} |")
