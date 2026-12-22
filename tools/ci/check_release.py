#!/usr/bin/env python3
"""Fail if a release APK contains test hooks, is debuggable, or lost names native code needs.

The QA guide requires that no failure-injection mechanism ships in a release build. Debug
builds include app.rakho.debug.FaultInjection; release builds must not reference it.

The speech engines find Java fields by name from C. Shrinking once renamed them, which no debug
build or device test shows (issue #42), so the names are checked in the shrunk APK itself.

Usage: python3 tools/ci/check_release.py app-release.apk
"""

import glob
import os
import shutil
import struct
import subprocess
import sys
import zipfile

FORBIDDEN = [b"app/rakho/debug/FaultInjection", b"rakho.fault", b"RAKHO_FAULT_AT_FRAME"]

# "class->field" as the native code asks for them: one or more from each library and each side.
NEEDED_FIELDS = {
    "Lcom/sun/jna/Pointer;->peer",
    "Lcom/sun/jna/Structure;->memory",
    "Lcom/k2fsa/sherpa/onnx/OnlineRecognizerConfig;->modelConfig",
    "Lcom/k2fsa/sherpa/onnx/OnlineModelConfig;->transducer",
    "Lcom/k2fsa/sherpa/onnx/OnlineTransducerModelConfig;->encoder",
    "Lcom/k2fsa/sherpa/onnx/EndpointRule;->minTrailingSilence",
    "Lcom/k2fsa/sherpa/onnx/OnlineRecognizerResult;->timestamps",
}

# Classes a library creates by reflection, which must keep a constructor (issue #44).
NEEDED_CONSTRUCTORS = {
    "Lcom/google/mlkit/common/internal/CommonComponentRegistrar;",
    "Lcom/google/mlkit/nl/translate/NaturalLanguageTranslateRegistrar;",
}


def dex_constructors(data: bytes) -> set[str]:
    """Every class whose constructor a dex file declares or calls."""
    return {owner for owner, name in dex_members(data, 0x58) if name == "<init>"}


def dex_fields(data: bytes) -> set[str]:
    """Every "class->field" a dex file refers to."""
    return {f"{owner}->{name}" for owner, name in dex_members(data, 0x50)}


def dex_members(data: bytes, table: int) -> set[tuple[str, str]]:
    """(class, name) of every entry in the field (0x50) or method (0x58) table the header points to."""
    (n_str, o_str, n_type, o_type) = struct.unpack_from("<4I", data, 0x38)
    (count, start) = struct.unpack_from("<2I", data, table)

    def string(i: int) -> str:
        at = struct.unpack_from("<I", data, o_str + 4 * i)[0]
        while data[at] & 0x80:  # the length, a variable-size number
            at += 1
        at += 1
        return data[at:data.index(0, at)].decode("utf-8", "replace")

    types = struct.unpack_from(f"<{n_type}I", data, o_type)
    found = set()
    for i in range(count):
        owner, _, name = struct.unpack_from("<HHI", data, start + 8 * i)
        found.add((string(types[owner]), string(name)))
    return found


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
        fields: set[str] = set()
        constructors: set[str] = set()
        if not dexes:
            problems.append("no classes.dex found")
        for name in dexes:
            data = z.read(name)
            fields |= dex_fields(data)
            constructors |= dex_constructors(data)
            for needle in FORBIDDEN:
                if needle in data:
                    problems.append(f"{name} contains {needle.decode()}")
        problems += [f"the shrinker removed or renamed {f}" for f in sorted(NEEDED_FIELDS - fields)]
        problems += [f"the shrinker removed the constructor of {c}" for c in sorted(NEEDED_CONSTRUCTORS - constructors)]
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
