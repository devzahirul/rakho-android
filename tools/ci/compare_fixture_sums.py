#!/usr/bin/env python3
"""Report whether a regenerated fixture matches the recorded checksums.

Byte differences are expected with a different ffmpeg build and are reported, not failed:
the verifier, not the checksum, is the authority on frame content.
Usage: compare_fixture_sums.py <generated SHA256SUMS> <recorded SHA256SUMS-rN.txt>
"""

import sys


def read(path: str) -> dict[str, str]:
    out = {}
    for line in open(path, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        digest, name = line.split(None, 1)
        out.setdefault(name.strip(), digest)
    return out


generated, recorded = read(sys.argv[1]), read(sys.argv[2])
print("| File | Matches recorded r1 |\n| --- | --- |")
for name, digest in generated.items():
    print(f"| {name} | {'yes' if recorded.get(name) == digest else 'no (different encoder build?)'} |")
