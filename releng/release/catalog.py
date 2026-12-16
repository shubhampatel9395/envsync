"""Propose a catalog edit on stdout. Never change approvals or published state."""
import argparse
import json
from pathlib import Path
import re
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from p2 import VERSION, assets, require, sha, verify
from site_builder import CATALOG, catalog, preserve


def propose(data, action, version, source=None, commit=None, digest=None):
    require(re.fullmatch(VERSION, version), "Stable releases only")
    old = catalog(data)
    entries = {k: dict(v) for k, v in old.items()}
    if action == "add":
        require(version not in old and source and digest and commit, "Need new version, files, commit and digest")
        verify(source, version, commit)
        require(sha(assets(source, version)[0].read_bytes()) == digest, "Review the ZIP digest again")
        entries[version] = dict(version=version, commit=commit, sha256=digest, active=True)
    else:
        require(version in old and action in ("withdraw", "restore"), "Unknown release")
        entries[version]["active"] = action == "restore"
    result = dict(releases=list(entries.values()))
    preserve(old, catalog(result))
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["add", "withdraw", "restore"])
    parser.add_argument("version")
    parser.add_argument("--source", type=Path)
    parser.add_argument("--commit")
    parser.add_argument("--digest")
    args = parser.parse_args()
    print(json.dumps(propose(json.loads(CATALOG.read_bytes()), **vars(args)), indent=2))
