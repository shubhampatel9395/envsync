"""CI contract. The local candidate path has no publication capability."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from p2 import ROOT, LABEL, OUT, require, source_version, verify


def git(*args):
    return subprocess.check_output(["git", *args], text=True, cwd=ROOT).strip()


def release_gate(version, sha, ref, protected):
    require(re.fullmatch(LABEL, version) and version.split("-")[0] == source_version(), "Invalid version")
    require(ref == "refs/tags/v" + version and protected == "true", "Protected release tag required")
    require(re.fullmatch("[0-9a-f]{40}", sha) and git("rev-parse", "HEAD") == sha
            and git("rev-parse", ref + "^{commit}") == sha, "Source commit mismatch")
    subprocess.run(["git", "merge-base", "--is-ancestor", sha, "origin/main"], check=True)
    gate = json.loads((HERE / "approval.json").read_text())
    require(gate["version"] == source_version() and all(gate.get(key) is True for key in
            ("r1_accepted", "distribution_approved", "unsigned_risk_accepted")), "Approval record incomplete")


def tests():
    sources = ROOT / "bundles/com.envsync.core/src/test/java"
    reports = ROOT / "bundles/com.envsync.core/target/surefire-reports"
    total = 0
    for source in sources.rglob("*Test.java"):
        suite = ".".join(source.relative_to(sources).with_suffix("").parts)
        report = ET.parse(reports / ("TEST-" + suite + ".xml")).getroot()
        count = int(report.attrib["tests"])
        require(count > 0 and all(int(report.attrib[k]) == 0 for k in ("skipped", "errors", "failures")),
                "Incomplete test suite " + suite)
        total += count
    require(total >= 70, "Missing core tests")
    print(total, "core tests passed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=["gate", "tests", "version", "verify"])
    args = parser.parse_args()
    if args.command == "tests":
        tests()
    elif args.command == "version":
        print(source_version())
    elif args.command == "gate":
        release_gate(os.environ["VERSION"], os.environ["EXPECTED"], os.environ["GITHUB_REF"],
                     os.environ["GITHUB_REF_PROTECTED"])
    else:
        print(verify(OUT, os.environ["VERSION"], os.environ["EXPECTED"])[1])
