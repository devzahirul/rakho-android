#!/usr/bin/env python3
"""The app's device tests, split into parts that CI runs on separate emulators at the same time.

Usage: device_tests.py classes [1|2]   comma-separated classes of one part, or of every part
       device_tests.py check           fail unless every device test class is in exactly one part

Add a new class in app/src/androidTest to the part with the shorter run: the "Slowest device
tests" lines in each emulator job's log show the times. `check` runs in the unit test job, so a
forgotten class fails in a minute instead of silently never running.
"""

from __future__ import annotations

import pathlib
import re
import sys

PACKAGE = "app.rakho."
PARTS: dict[str, list[str]] = {
    # The smoke test comes first: it covers a first run, before other tests leave projects behind.
    # The :media module's device tests run with this part too (emulator_export.sh).
    "1": [
        "AppSmokeTest",
        "QualityChoiceDeviceTest",
        "ExportEndToEndTest",
        "TrimEndToEndTest",
        "ExportServiceEndToEndTest",
        "TimelineThumbnailsTest",
        "ReorderEndToEndTest",
        "MlKitTranslationDeviceTest",
        "MlKitSpeechDeviceTest",
        "VoskSpeechDeviceTest",
        "BanglaSpeechDeviceTest",
        "AudioEdgeExportTest",
        "CaptionExportTest",
    ],
    "2": [
        "VariableFrameRateExportTest",
        "PortraitQualityExportTest",
        "OrientationMatrixExportTest",
        "HdrExportTest",
        "SmallerFileExportTest",
    ],
}


def classes(part: str | None = None) -> list[str]:
    """Fully qualified classes of one part, or of every part. An unknown part raises KeyError."""
    names = PARTS[part] if part else [name for names in PARTS.values() for name in names]
    return [PACKAGE + name for name in names]


def declared(root: pathlib.Path) -> set[str]:
    """Classes under the app's androidTest sources that contain a @Test method."""
    found = set()
    for path in root.glob("app/src/androidTest/**/*.kt"):
        text = path.read_text(encoding="utf-8")
        package = re.search(r"^package (\S+)", text, re.M)
        if package and re.search(r"^\s*@Test\b", text, re.M):
            found.add(f"{package[1]}.{path.stem}")
    return found


def problems(listed: list[str], found: set[str]) -> list[str]:
    result = [f"{c} is in no part, so CI would never run it" for c in sorted(found - set(listed))]
    result += [f"{c} is listed but has no test" for c in sorted(set(listed) - found)]
    result += [f"{c} is listed twice" for c in sorted({c for c in listed if listed.count(c) > 1})]
    return result


def main(args: list[str]) -> int:
    if args[:1] == ["classes"] and len(args) <= 2 and (len(args) == 1 or args[1] in PARTS):
        print(",".join(classes(*args[1:])))
        return 0
    if args == ["check"]:
        found = problems(classes(), declared(pathlib.Path(__file__).resolve().parents[2]))
        for p in found:
            print(f"::error file=tools/ci/device_tests.py::{p}")
        if not found:
            print(f"all {len(classes())} device test classes are in exactly one part")
        return 1 if found else 0
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
