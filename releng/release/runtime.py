"""Provision a disposable Eclipse 4.33 SDK. Never target a developer's IDE."""
import argparse
import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from p2 import ROOT, OUT, GROUP, require, verify

SDK = {
    "win32": ("win32-x86_64.zip", "338894ccf8666dd3d75ddf8f75759cd0a4a5e2fa7d7c4189c588711dc035a793a0b165492d71637803daef577b137b4efd8bec89fc99a00092367a6c617b96e6"),
    "linux": ("linux-gtk-x86_64.tar.gz", "34e54c3bf47ec0db83d92d9538a43e1de3fae32b42d7521757d8bddfef692c33bfddd814c5d484a3f5a23c69d8d1df795794dc471c8af4d0ced3fae602916fa0")
}
BASE = "https://archive.eclipse.org/eclipse/downloads/drops4/R-4.33-202409030240/eclipse-SDK-4.33-"


def sdk_archive(path):
    suffix, expected = SDK[sys.platform]
    if not path:
        path = ROOT / "build" / ("eclipse-SDK-4.33-" + suffix)
        if not path.exists():
            path.parent.mkdir(exist_ok=True)
            subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", str(path), BASE + suffix], check=True)
    with path.open("rb") as f:
        require(hashlib.file_digest(f, "sha512").hexdigest() == expected, "Untrusted SDK archive")
    return path


def harness(sdk, work, java, qualified):
    app, fragment = work / "app", work / "tests"
    classes = ROOT / "bundles/com.envsync.eclipse/target/test-classes"
    shutil.copytree(classes, fragment)
    junit = ["junit-jupiter-api", "junit-jupiter-engine", "junit-platform-launcher",
             "junit-platform-engine", "junit-platform-commons"]
    for dest, name, extra in [
        (app, "envsync.check;singleton:=true", "Require-Bundle: org.eclipse.equinox.app,org.eclipse.core.runtime,org.eclipse.osgi"),
        (fragment, "envsync.tests", "Fragment-Host: com.envsync.eclipse\nRequire-Bundle: " + ",\n ".join(junit))
    ]:
        (dest / "META-INF").mkdir(exist_ok=True, parents=True)
        (dest / "META-INF/MANIFEST.MF").write_text(
            f"Manifest-Version: 1.0\nBundle-ManifestVersion: 2\nBundle-SymbolicName: {name}\n"
            f"Bundle-Version: 1.0.0\n{extra}\n\n", encoding="utf8")
    (app / "plugin.xml").write_text(
        '<?xml version="1.0"?>\n<?eclipse version="3.4"?>\n<plugin>'
        '<extension point="org.eclipse.core.runtime.applications" id="run">'
        '<application><run class="check.CheckApplication"/></application></extension></plugin>')
    libs = junit + ["org.eclipse.equinox.app", "org.eclipse.core.runtime", "org.eclipse.osgi", "org.apiguardian.api",
                    "org.eclipse.core.resources", "org.eclipse.equinox.common", "org.eclipse.core.jobs"]
    cp = os.pathsep.join(str(next((sdk / "plugins").glob(n + "_*.jar"))) for n in libs)
    for dest, src in [(app, "CheckApplication.java"), (fragment, "WorkspaceSuite.java")]:
        subprocess.run(["javac", "-proc:none", "-cp", cp, "-d", str(dest), str(HERE / src)], check=True)
    config = work / "config"
    info = Path("org.eclipse.equinox.simpleconfigurator/bundles.info")
    (config / info.parent).mkdir(parents=True)
    ini = (sdk / "configuration/config.ini").read_text()
    keep = ("osgi.bundles=", "osgi.bundles.defaultStartLevel=", "osgi.framework=",
            "org.eclipse.equinox.simpleconfigurator.configUrl=")
    (config / "config.ini").write_text("\n".join(l for l in ini.splitlines() if l.startswith(keep))
                                      + "\nosgi.configuration.cascaded=false\n")
    rows = (sdk / "configuration" / info).read_text()
    rows += f"\nenvsync.check,1.0.0,{app.as_uri()}/,4,false\nenvsync.tests,1.0.0,{fragment.as_uri()}/,4,false\n"
    (config / info).write_text(rows)
    report = ROOT / "target/equinox-report.txt"
    report.unlink(missing_ok=True)
    subprocess.run([java[0], f"-Dexpected.version={qualified}", f"-Dtest.classes={classes}",
                    f"-Dtest.report={report}", *java[1:], "-configuration", str(config),
                    "-data", str(work / "workspace"), "-application", "envsync.check.run"],
                   check=True, timeout=240)
    require(report.is_file(), "Missing Equinox report")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("version")
    parser.add_argument("--sdk", type=Path)
    parser.add_argument("--dist", type=Path, default=OUT)
    parser.add_argument("--previous", type=Path)
    parser.add_argument("--composite", type=Path)
    parser.add_argument("--provision-only", action="store_true")
    args = parser.parse_args()
    files, qualified = verify(args.dist, args.version)
    archive = sdk_archive(args.sdk)
    (ROOT / "target").mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="p2-", dir=ROOT / "target") as temp:
        work = Path(temp)
        sdk = work / "eclipse"
        subprocess.run(["tar", "-xf", str(archive), "-C", temp], check=True)
        launcher = next((sdk / "plugins").glob("org.eclipse.equinox.launcher_*.jar"))
        java = ["java", f"-Duser.home={work / 'home'}", "-jar", str(launcher), "-install", str(sdk),
                "-nosplash", "-consoleLog"]
        repo = work / "repository"
        for path, data in files.items():
            (repo / path).parent.mkdir(exist_ok=True, parents=True)
            (repo / path).write_bytes(data)

        def director(*options):
            proc = subprocess.run([*java, "-application", "org.eclipse.equinox.p2.director", *options],
                                  text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=300)
            print(proc.stdout[-1800:], flush=True)
            proc.check_returncode()
            return proc.stdout

        def install(site, version=None):
            prior = ["-uninstallIU", GROUP] if version else []
            director("-repository", site.resolve().as_uri(), *prior, "-installIU",
                     GROUP + ("/" + version if version else ""))
            roots = director("-listInstalledRoots")
            require(GROUP + "=" in roots or GROUP + "/" in roots, "Missing installed feature")
            if version:
                require(version in roots, "Unexpected installation version")
            return roots

        if args.previous:
            old = install(args.previous)
            old_version = next(line[len(GROUP) + 1:] for line in old.splitlines() if line.startswith(GROUP))
            def order(v):
                a, b, c, q = v.split(".", 3)
                return int(a), int(b), int(c), q
            require(order(old_version) < order(qualified), "Upgrade needs an older build")
            install(repo, qualified)
        else:
            require(qualified in install(repo), "Wrong installed version")
        if not args.provision_only:
            harness(sdk, work, java, qualified)
        director("-uninstallIU", GROUP)
        require(GROUP not in director("-listInstalledRoots"), "Uninstall failed")
        if args.composite:
            require(qualified in install(args.composite), "Wrong composite version")
            director("-uninstallIU", GROUP)
            require(GROUP not in director("-listInstalledRoots"), "Composite uninstall failed")
        print("p2 verification passed")


if __name__ == "__main__":
    main()
