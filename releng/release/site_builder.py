"""Generate complete Pages snapshots from independently reviewed release digests."""
import argparse
import json
import re
import shutil
import subprocess
import sys

import tempfile
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from p2 import ROOT, OUT, VERSION, assets, require, sha, validate, verify

HOST = "https://shubhampatel9395.github.io/envsync/"
CATALOG = HERE / "catalog.json"
INDEX = ("version=1\nmetadata.repository.factory.order=compositeContent.xml,\\!\n"
         "artifact.repository.factory.order=compositeArtifacts.xml,\\!\n")
KINDS = {"Content": "metadata", "Artifacts": "artifact"}


def catalog(data):
    entries = {}
    for item in data["releases"]:
        v = item["version"]
        require(re.fullmatch(VERSION, v) and v not in entries, "Only unique stable versions are allowed")
        require(re.fullmatch("[a-f0-9]{64}", item["sha256"]) and
                re.fullmatch("[a-f0-9]{40}", item["commit"]) and type(item["active"]) is bool,
                "Invalid release identity")
        entries[v] = item
    return entries


def preserve(old, new):
    for v, item in old.items():
        require(v in new and all(new[v][k] == item[k] for k in ("sha256", "commit")),
                "Release removed or replaced: " + v)
    if old:
        for v in new.keys() - old.keys():
            require(key(v) > max(map(key, old)), "New versions must advance")


def key(version):
    return tuple(map(int, version.split(".")))


def locations(entries):
    return ["releases/" + v + "/" for v in sorted(entries, key=key) if entries[v]["active"]]


def descriptor(kind, timestamp, children):
    family = KINDS[kind]
    name = "Metadata" if kind == "Content" else "Artifact"
    root = ET.Element("repository", name="EnvSync", version="1.0.0",
                      type=f"org.eclipse.equinox.internal.p2.{family}.repository.Composite{name}Repository")
    props = ET.SubElement(root, "properties", size="1")
    ET.SubElement(props, "property", name="p2.timestamp", value=str(timestamp))
    cl = ET.SubElement(root, "children", size=str(len(children)))
    for child in children:
        ET.SubElement(cl, "child", location=child)
    ET.indent(root)
    return (f"<?xml version='1.0' encoding='UTF-8'?>\n<?composite{name}Repository version='1.0.0'?>\n"
            + ET.tostring(root, encoding="unicode") + "\n").encode()


def validate_site(site, entries, timestamp):
    update = site / "update"
    require((update / "p2.index").read_text() == INDEX, "Wrong composite index")
    expected = locations(entries)
    for kind in KINDS:
        raw = (update / f"composite{kind}.xml").read_bytes()
        root = ET.fromstring(raw)
        require([c.get("location") for c in root.findall("./children/child")] == expected
                and int(root.find("children").get("size")) == len(expected)
                and raw == descriptor(kind, timestamp, expected), "Composite mismatch")
    for version in entries:
        folder = update / "releases" / version
        files = {p.relative_to(folder).as_posix(): p.read_bytes() for p in folder.rglob("*") if p.is_file()}
        validate(files, version)


def build(destination, entries, sources, previous=None, preview=False):
    require(not destination.exists(), "Refusing to overwrite an existing Pages tree")
    if previous is not None:
        preserve(catalog(previous), entries)
    require(bool(entries), "No releases selected")
    timestamp = time.time_ns() // 1_000_000
    if previous is not None:
        require(timestamp > previous["timestamp"], "Stale deployment")
    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=destination.parent) as tmp:
        site = Path(tmp) / "site"
        update = site / "update"
        update.mkdir(parents=True)
        for v, item in entries.items():
            folder, label = sources[v]
            require(label == v or (preview and label.startswith(v + "-rc.")), "Release label mismatch")
            files, _ = verify(folder, label, item["commit"])
            require(sha(assets(folder, label)[0].read_bytes()) == item["sha256"], "Unapproved ZIP")
            for name, data in files.items():
                p = update / "releases" / v / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_bytes(data)
        for kind in KINDS:
            (update / f"composite{kind}.xml").write_bytes(descriptor(kind, timestamp, locations(entries)))
        (update / "p2.index").write_bytes(INDEX.encode())
        manifest = dict(timestamp=timestamp, releases=list(entries.values()), preview=preview)
        (site / "catalog.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf8")
        page = (HERE / "index.html").read_text(encoding="utf8")
        status = "Local rehearsal only" if preview else "Stable downloads temporarily unavailable"
        if locations(entries) and not preview:
            latest = max((v for v in entries if entries[v]["active"]), key=key)
            status = "Stable version " + latest
        (site / "index.html").write_text(page.replace("@STATUS@", status), encoding="utf8")
        shutil.copyfile(ROOT / "docs/envsync.svg", site / "envsync.svg")
        shutil.copyfile(ROOT / "docs/screenshots/02-environment-manager.png", site / "environment-manager.png")
        validate_site(site, entries, timestamp)
        site.rename(destination)


def fetch(path):
    with urllib.request.urlopen(HOST + path, timeout=45) as response:
        require(response.geturl() == HOST + path, "Unexpected redirect")
        return response.read()


def live_check(path):
    for file in path.rglob("*"):
        if file.is_file():
            name = file.relative_to(path).as_posix()
            require(fetch(name) == file.read_bytes(), "Unexpected public bytes for " + name)


def check_approval(old, new, approved_version):
    """One approval covers one new or restored version, never a batch."""
    preserve(old, new)
    require(approved_version in new, "Missing version approval for this catalog")
    for version, item in new.items():
        # Even an inactive new child is downloadable by its direct URL.
        if version not in old or (item["active"] and not old[version]["active"]):
            require(version == approved_version, "Missing version approval for " + version)


def prepare(bootstrap):
    data = json.loads(CATALOG.read_bytes())
    entries = catalog(data)
    approvals = json.loads((HERE / "approval.json").read_bytes())
    require(isinstance(approvals, dict), "Distribution gated")
    require(all(approvals.get(k) is True for k in
                ("r1_accepted", "distribution_approved", "unsigned_risk_accepted")),
            "Distribution gated")
    approved_version = approvals.get("version")
    require(isinstance(approved_version, str) and re.fullmatch(VERSION, approved_version),
            "A stable version approval is required")
    try:
        previous = json.loads(fetch("catalog.json"))
        require(not bootstrap and previous.get("preview") is False, "Cannot bootstrap existing site")
    except urllib.error.HTTPError as exc:
        if exc.code != 404 or not bootstrap:
            raise
        require(len(entries) == 1 and locations(entries), "Bootstrap requires one active release")
        previous = None
    check_approval(catalog(previous) if previous is not None else {}, entries, approved_version)
    sources = {}
    for v, item in entries.items():
        folder = ROOT / "target/downloads" / v
        folder.mkdir(parents=True, exist_ok=False)
        tag = "v" + v
        info = json.loads(subprocess.check_output(["gh", "release", "view", tag,
                            "--json", "tagName,isDraft,isPrerelease"]))
        require(info == {"tagName": tag, "isDraft": False, "isPrerelease": False}, "Not a stable release")
        commit = subprocess.check_output(["gh", "api", "repos/shubhampatel9395/envsync/commits/" + tag,
                                          "--jq", ".sha"], text=True).strip()
        require(commit == item["commit"], "Tag moved")
        command = ["gh", "release", "download", tag, "--dir", str(folder)]
        for asset in assets(folder, v):
            command.extend(["--pattern", asset.name])
        subprocess.run(command, check=True)
        sources[v] = folder, v
    build(ROOT / "target/pages", entries, sources, previous)


def smoke():
    # Use the actual selected ZIP. Rollback to an empty composite has no installable IU.
    entries = catalog(json.loads(CATALOG.read_bytes()))
    selected = sorted((v for v in entries if entries[v]["active"]), key=key)
    if not selected:
        require(bool(entries), "Empty catalog")
        print("Withdrawal of all versions. No active feature to provision.")
        return
    latest = selected[-1]
    work = ROOT / "target"
    args = [sys.executable, str(HERE / "runtime.py"), latest, "--provision-only",
            "--dist", str(work / "downloads" / latest), "--composite", str(work / "pages/update")]
    if len(selected) > 1:
        args.extend(["--previous", str(work / "pages/update/releases" / selected[-2])])
    subprocess.run(args, check=True)


def preview(label):
    v = label.split("-")[0]
    archive, _, info = assets(OUT, label)
    require("-rc." in label, "Preview requires an RC")
    item = dict(version=v, active=True, commit=json.loads(info.read_bytes())["commit"],
                sha256=sha(archive.read_bytes()))
    build(ROOT / "target/preview", {v: item}, {v: (OUT, label)}, preview=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=["preview", "prepare", "check-live", "smoke"])
    parser.add_argument("--label")
    parser.add_argument("--bootstrap", action="store_true")
    args = parser.parse_args()
    if args.command == "preview":
        preview(args.label)
    elif args.command == "smoke":
        smoke()
    elif args.command == "prepare":
        prepare(args.bootstrap)
    else:
        path = ROOT / "target/pages"
        require((path / "index.html").is_file(), "Missing expected site")
        live_check(path)
