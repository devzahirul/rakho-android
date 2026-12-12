#!/usr/bin/env python3
"""Print every failed test case from JUnit XML reports, with message and stack trace.

Usage: print_test_failures.py <glob>...   e.g. '**/build/outputs/androidTest-results/**/*.xml'
Always exits 0; it only explains failures that another step already reported.
"""

import glob
import sys
import xml.etree.ElementTree as ET

found = 0
for pattern in sys.argv[1:]:
    for path in sorted(glob.glob(pattern, recursive=True)):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError:
            continue
        for case in root.iter("testcase"):
            for kind in ("failure", "error"):
                for f in case.findall(kind):
                    found += 1
                    print(f"::group::{case.get('classname')}.{case.get('name')} ({kind})")
                    print(f.get("message") or "")
                    print((f.text or "").strip()[:6000])
                    print("::endgroup::")
print(f"{found} failed test case(s) in reports")
