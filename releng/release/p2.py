"""Fail closed on an inconsistent EnvSync repository. Python 3.11+, stdlib only."""
import hashlib
import io
import json
import lzma
import re
import sys
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SITE = ROOT / "releng/com.envsync.repository/target/repository"
OUT = ROOT / "target/dist"
FEATURE = "com.envsync.feature"
BUNDLES = ("com.envsync.core", "com.envsync.eclipse")
GROUP = FEATURE + ".feature.group"
IDS = (*BUNDLES, FEATURE)
VERSION = r"(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)"
LABEL = VERSION + r"(?:-rc\.[1-9]\d*)?"


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def read_zip(data):
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        result = {}
        require(len(z.infolist()) < 1000 and sum(i.file_size for i in z.infolist()) < 50_000_000,
                "Unexpected archive size")
        for info in z.infolist():
            name = info.filename
            if info.is_dir():
                continue
            require(name not in result and not name.startswith("/") and "\\" not in name
                    and ":" not in name and ".." not in name.split("/"), "Unsafe ZIP entry")
            result[name] = z.read(info)
        return result


def manifest(raw):
    lines = raw.decode().replace("\r\n", "\n").replace("\n ", "").split("\n\n")[0]
    return dict(line.split(": ", 1) for line in lines.splitlines() if ": " in line)


def metadata(files, name):
    raw = read_zip(files[name + ".jar"])[name + ".xml"]
    require(lzma.decompress(files[name + ".xml.xz"]) == raw, name + " encodings disagree")
    return ET.fromstring(raw)


def validate(files, version, current=False):
    require(re.fullmatch(LABEL, version), "Invalid product version")
    base = version.split("-")[0]
    expected = {"p2.index", "content.jar", "artifacts.jar", "content.xml.xz", "artifacts.xml.xz"}
    index = files["p2.index"].decode()
    for key in ("content", "artifacts"):
        require(key + ".xml.xz" in index, "Missing p2 repository factory")
    content = metadata(files, "content")
    artifacts = metadata(files, "artifacts")
    units = {u.get("id"): u for u in content.findall("./units/unit")}
    qualified = units[GROUP].get("version")
    require(re.fullmatch(re.escape(base) + r"\.v\d{14}", qualified), "Unexpected qualifier")
    required = {r.get("name"): r.get("range") for r in units[GROUP].findall("./requires/required")}
    for name in (*BUNDLES, FEATURE + ".feature.jar"):
        require(units[name].get("version") == qualified and required[name] == f"[{qualified},{qualified}]",
                "Feature does not pin " + name)
    require(any(r.get("name") == GROUP for r in content.findall(".//required")), "Missing category")
    entries = artifacts.findall("./artifacts/artifact")
    require(len(entries) == 3 and {e.get("id") for e in entries} == set(IDS), "Unexpected artifacts")
    for entry in entries:
        name = entry.get("id")
        folder = "features" if name == FEATURE else "plugins"
        path = f"{folder}/{name}_{qualified}.jar"
        expected.add(path)
        raw = files[path]
        require(entry.get("version") == qualified, "Artifact version mismatch")
        props = {p.get("name"): p.get("value") for p in entry.findall("./properties/property")}
        require(props["download.checksum.sha-256"] == sha(raw) and
                props["download.checksum.sha-512"] == hashlib.sha512(raw).hexdigest(), "Bad p2 digest")
        jar = read_zip(raw)
        if name == FEATURE:
            feature = ET.fromstring(jar["feature.xml"])
            require(feature.get("id") == FEATURE and feature.get("version") == qualified,
                    "Feature descriptor mismatch")
            require({(p.get("id"), p.get("version")) for p in feature.findall("plugin")}
                    == {(b, qualified) for b in BUNDLES}, "Feature plugins mismatch")
            require("Exhibit A" in feature.findtext("license", ""), "Incomplete EPL")
        else:
            mf = manifest(jar["META-INF/MANIFEST.MF"])
            require(mf["Bundle-SymbolicName"].split(";")[0] == name and mf["Bundle-Version"] == qualified,
                    "Bundle identity mismatch")
            require(not any(x.endswith(".jar") or (x.endswith(".class") and
                        not x.startswith(name.replace(".", "/") + "/")) for x in jar), "Unexpected library")
            for doc in ("LICENSE", "NOTICE"):
                require(jar[doc] and (not current or jar[doc] == (ROOT / doc).read_bytes()), "Missing " + doc)
            if name == BUNDLES[1]:
                descriptor = ET.fromstring(jar["plugin.xml"])
                require({d.get("id") for d in descriptor.iter("launchDelegate")} ==
                        {name + ".launch.java", name + ".launch.springBoot"}, "Missing delegate")
                require(b"syncToEnv" not in jar["plugin.xml"], "Legacy export is registered")
    require(set(files) == expected, "Unexpected repository contents")
    return qualified


def source_version():
    v = ET.parse(ROOT / "pom.xml").findtext("{*}version")
    require(v.endswith("-SNAPSHOT") and re.fullmatch(VERSION, v[:-9]), "Unexpected reactor version")
    for module in ET.parse(ROOT / "pom.xml").findall("{*}modules/{*}module"):
        require(ET.parse(ROOT / module.text / "pom.xml").findtext("{*}parent/{*}version") == v,
                "Parent mismatch in " + module.text)
    return v[:-9]


def assets(folder, version):
    require(re.fullmatch(LABEL, version), "Invalid version")
    archive = folder / f"envsync-p2-repo-{version}.zip"
    return archive, archive.with_suffix(".zip.sha256"), folder / f"envsync-{version}.json"


def verify(folder, version, commit=None):
    archive, checksum, record = assets(folder, version)
    data = archive.read_bytes()
    digest = sha(data)
    require(checksum.read_text() == f"{digest}  {archive.name}\n", "Checksum mismatch")
    files = read_zip(data)
    qualified = validate(files, version)
    manifest_data = json.loads(record.read_bytes())
    require(manifest_data["version"] == version and manifest_data["sha256"] == digest
            and manifest_data["osgi"] == qualified and manifest_data["files"] ==
            {k: sha(v) for k, v in files.items()}, "Provenance mismatch")
    if commit:
        require(manifest_data["commit"] == commit, "Unexpected source commit")
    return files, qualified


def package(version, commit, qualifier=None):
    require(version.split("-")[0] == source_version(), "Version differs from Maven")
    require(commit == "LOCAL-UNCOMMITTED" or re.fullmatch("[0-9a-f]{40}", commit), "Invalid source")
    files = {x.relative_to(SITE).as_posix(): x.read_bytes() for x in SITE.rglob("*") if x.is_file()}
    qualified = validate(files, version, True)
    if qualifier:
        require(qualified == source_version() + "." + qualifier, "Wrong build qualifier")
    archive, checksum, record = assets(OUT, version)
    data = (SITE.parent / f"com.envsync.repository-{source_version()}-SNAPSHOT.zip").read_bytes()
    require(read_zip(data) == files, "Tycho archive differs from assembled repository")
    OUT.mkdir(parents=True, exist_ok=True)
    digest = sha(data)
    meta = dict(commit=commit, version=version, osgi=qualified, sha256=digest,
                files={k: sha(v) for k, v in files.items()})
    for path, payload in [(archive, data), (checksum, f"{digest}  {archive.name}\n".encode()),
                          (record, (json.dumps(meta, sort_keys=True, indent=2) + "\n").encode())]:
        with path.open("xb") as f:
            f.write(payload)
    verify(OUT, version, commit)
    print(archive.name, digest, qualified)


if __name__ == "__main__":
    if sys.argv[1] == "package":
        package(*sys.argv[2:])
    elif sys.argv[1] == "verify":
        print(verify(Path(sys.argv[2]), *sys.argv[3:])[1])
    else:
        raise SystemExit("Use package VERSION COMMIT [QUALIFIER] or verify DIRECTORY VERSION [COMMIT]")
