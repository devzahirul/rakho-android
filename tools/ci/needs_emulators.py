#!/usr/bin/env python3
"""Decide whether a change can affect the app on a device. Reads changed paths, one per line.

Usage: git diff --name-only --no-renames BASE HEAD | needs_emulators.py

Prints "emulators=false" only when every path is on the list below, which nothing in the app or
its device tests is built from. Anything else, unknown paths and an empty list included, prints
"emulators=true": when in doubt, the emulators run. Every other check always runs.
"""

from __future__ import annotations

import fnmatch
import sys

# fnmatch's * also matches "/".
NOT_ON_DEVICE = [
    "docs/*",
    "design/*",
    "README.md",
    "CONTRIBUTING.md",
    "package.json",  # the design tools; the app has no JavaScript
    "package-lock.json",
    "tools/verify.cjs",
    "tools/archives.cjs",
    ".github/ISSUE_TEMPLATE/*",
    ".github/dependabot.yml",
    "*/src/test/*",  # JVM tests and screenshots: the Robolectric job runs them
]


def needed(paths: list[str]) -> bool:
    return not paths or any(not any(fnmatch.fnmatchcase(p, pattern) for pattern in NOT_ON_DEVICE) for p in paths)


if __name__ == "__main__":
    changed = [line.strip() for line in sys.stdin if line.strip()]
    print(f"emulators={'true' if needed(changed) else 'false'}")
