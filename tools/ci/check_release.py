#!/usr/bin/env python3
"""Fail if a release APK contains test hooks or is debuggable.

The QA guide requires that no failure-injection mechanism ships in a release build. Debug
builds include app.rakho.debug.FaultInjection; release builds must not reference it.

Usage: python3 tools/ci/check_release.py app-release.apk
"""

import glob
import os
import shutil
import subprocess
import sys
import zipfile

FORBIDDEN = [b"app/rakho/debug/FaultInjection", b"rakho.fault", b"RAKHO_FAULT_AT_FRAME"]


def aapt2() -> str | None:
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if home:
        found = sorted(glob.glob(os.path.join(home, "build-tools", "*", "aapt2")))
        if found:
            return found[-1]
    return shutil.which("aapt2")


def main(apk: str) -> int:
    problems = []
    with zipfile.ZipFile(apk) as z:
        dexes = [n for n in z.namelist() if n.endswith(".dex")]
        if not dexes:
            problems.append("no classes.dex found")
        for name in dexes:
            data = z.read(name)
            for needle in FORBIDDEN:
                if needle in data:
                    problems.append(f"{name} contains {needle.decode()}")
    tool = aapt2()
    if tool:
        out = subprocess.run([tool, "dump", "xmltree", "--file", "AndroidManifest.xml", apk],
                             capture_output=True, text=True, check=True).stdout
        if "android:debuggable" in out and "=true" in out.split("android:debuggable", 1)[1].splitlines()[0]:
            problems.append("release manifest is debuggable")
    else:
        print("aapt2 not found; skipped the debuggable check", file=sys.stderr)
    for p in problems:
        print(f"::error::{p}")
    print("release checks " + ("failed" if problems else "passed") + f" for {os.path.basename(apk)}")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
