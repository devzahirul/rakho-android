#!/usr/bin/env python3
"""Checks every offline speech model Rakho offers can be downloaded (issues #112, #42).

Reads vosk-models.json (one archive per model) and sherpa-models.json (separate files) in
app/src/main/assets and sends a HEAD request for each file. Fails if any answers other than 200,
or if a separate file isn't exactly the size the app expects; archives' real sizes are printed
next to the size the app shows. Usage: check_vosk_models.py [catalog.json]
"""
from __future__ import annotations

import json
import sys
import urllib.request
from pathlib import Path

CATALOG = Path(__file__).resolve().parents[2] / "app/src/main/assets/vosk-models.json"
SHERPA = CATALOG.with_name("sherpa-models.json")


def urls(catalog: dict) -> list[tuple[str, str, int]]:
    base = catalog["base"]
    return [(m["locale"], f"{base}{m['name']}.zip", int(m["mb"])) for m in catalog["models"]]


def files(catalog: dict) -> list[tuple[str, str, int]]:
    return [(m["locale"], m["base"] + f["path"], int(f["bytes"])) for m in catalog["models"] for f in m["files"]]


def head(url: str) -> tuple[int, int | None]:
    request = urllib.request.Request(url, method="HEAD", headers={"User-Agent": "rakho-ci"})
    try:
        with urllib.request.urlopen(request, timeout=30) as r:
            size = r.headers.get("Content-Length")
            return r.status, int(size) if size else None
    except urllib.error.HTTPError as e:
        return e.code, None


def main() -> int:
    catalog = json.loads(Path(sys.argv[1] if len(sys.argv) > 1 else CATALOG).read_text("utf-8"))
    failed = 0
    print("| Language | Model | Shown | Actual | |\n|---|---|---|---|---|")
    for locale, url, mb in urls(catalog):
        status, size = head(url)
        actual = f"{size / 1_000_000:.0f} MB" if size else "?"
        ok = status == 200
        failed += not ok
        print(f"| {locale} | {url.rsplit('/', 1)[-1]} | {mb} MB | {actual} | {'ok' if ok else f'HTTP {status}'} |")
    for locale, url, expected in files(json.loads(SHERPA.read_text("utf-8"))):
        status, size = head(url)
        ok = status == 200 and size in (None, expected)
        failed += not ok
        print(f"| {locale} | {url.rsplit('/', 1)[-1]} | {expected} B | {size} B | {'ok' if ok else f'HTTP {status}'} |")
    if failed:
        print(f"::error::{failed} speech model(s) can't be downloaded")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
