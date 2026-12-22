#!/usr/bin/env python3
"""The last CI job: fail unless every job this change needed succeeded.

Usage: NEEDS='<toJSON(needs)>' ci_passed.py

It is the one CI check branch protection requires. A job skipped on purpose may be skipped here;
any other skipped, cancelled or failed job fails. GitHub names a skipped matrix job without its
values, so requiring the matrix jobs themselves would block a pull request that skips them.
"""

from __future__ import annotations

import json
import os
import sys

EMULATOR_JOBS = {"e2e", "android17", "shrunk"}


def problems(needs: dict) -> list[str]:
    # Runs only on pull requests, and needs code scanning on private repositories.
    may_skip = {"dependency-review"}
    if needs["changes"].get("outputs", {}).get("emulators") == "false":
        may_skip |= EMULATOR_JOBS
    return [
        f"{job}: {need['result']}"
        for job, need in needs.items()
        if need["result"] != "success" and not (need["result"] == "skipped" and job in may_skip)
    ]


if __name__ == "__main__":
    failed = problems(json.loads(os.environ["NEEDS"]))
    for f in failed:
        print(f"::error::{f}")
    if not failed:
        print("every job this change needed passed")
    sys.exit(1 if failed else 0)
