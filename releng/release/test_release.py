"""Offline release checks. Synthetic records never enter the approved catalog."""
import json
from pathlib import Path
import shutil
import sys
import tempfile
import unittest


HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import p2
import site_builder as site
import check
import catalog as proposals
from unittest.mock import patch


def entry(version, active=True):
    return dict(version=version, active=active, commit="a" * 40, sha256="1" * 64)


class Distribution(unittest.TestCase):
    def test_no_preview_or_unsafe_paths(self):
        for v in ("1.0.0-rc.1", "../dev", "1.0.0/other", "1.00.0", "1.0.0-SNAPSHOT"):
            with self.assertRaises(ValueError):
                site.catalog({"releases": [entry(v)]})

    def test_no_erasure_or_overwrite(self):
        previous = {"1.0.0": entry("1.0.0")}
        for changed in ({}, {"1.0.0": dict(entry("1.0.0"), sha256="2"*64)},
                        {**previous, "0.9.0": entry("0.9.0")}):
            with self.assertRaises(ValueError):
                site.preserve(previous, changed)
        with self.assertRaises(ValueError):
            site.catalog({"releases": list(previous.values()) * 2})

    def test_recovery_order(self):
        entries = {v: entry(v) for v in ("1.0.10", "1.0.2")}
        self.assertEqual(site.locations(entries), ["releases/1.0.2/", "releases/1.0.10/"])
        rollback = {**entries, "1.0.10": entry("1.0.10", False)}
        site.preserve(entries, rollback)
        self.assertEqual(site.locations(rollback), ["releases/1.0.2/"])
        self.assertFalse(site.locations({"1.0.0": entry("1.0.0", False)}))

    def test_gate_rejects_branch_or_wrong_version(self):
        for v, ref, protected in (("1.0.0", "refs/heads/main", "true"),
                                  ("../bad", "refs/tags/v../bad", "true"),
                                  ("1.0.0", "refs/tags/v1.0.0", "false")):
            with self.assertRaises(ValueError):
                check.release_gate(v, "a"*40, ref, protected)

    def test_catalog_rollback_preserves_hashes(self):
        original = dict(releases=[entry("1.0.0"), entry("1.0.1")])
        withdrawn = proposals.propose(original, "withdraw", "1.0.1")
        self.assertEqual(site.locations(site.catalog(withdrawn)), ["releases/1.0.0/"])
        self.assertEqual(proposals.propose(withdrawn, "restore", "1.0.1"), original)

    def test_disabled_gate(self):
        version = p2.source_version()
        with tempfile.TemporaryDirectory() as td, patch.object(check, "HERE", Path(td)), \
                patch.object(check, "git", return_value="a"*40), patch.object(check.subprocess, "run"):
            gate = Path(td) / "approval.json"
            gate.write_text(json.dumps({"version": version, "r1_accepted": False}))
            with self.assertRaisesRegex(ValueError, "Approval record incomplete"):
                check.release_gate(version, "a"*40, "refs/tags/v" + version, "true")

    def test_pages_rejects_mismatched_bootstrap_before_download(self):
        missing = site.urllib.error.HTTPError("fixture", 404, "missing", {}, None)
        with tempfile.TemporaryDirectory() as td:
            workspace = Path(td)
            gate = workspace / "approval.json"
            gate.write_text(json.dumps(dict(version="1.0.0", r1_accepted=True,
                                            distribution_approved=True, unsigned_risk_accepted=True)))
            catalog_file = workspace / "catalog.json"
            catalog_file.write_text(json.dumps({"releases": [entry("1.0.1")]}))
            with patch.object(site, "ROOT", workspace), patch.object(site, "HERE", workspace), \
                    patch.object(site, "CATALOG", catalog_file), patch.object(site, "fetch", side_effect=missing), \
                    patch.object(site.subprocess, "check_output", side_effect=AssertionError("unexpected download")):
                with self.assertRaisesRegex(ValueError, "version approval"):
                    site.prepare(True)
            self.assertFalse((workspace / "target").exists())

    def test_pages_rejects_incomplete_approval_before_network(self):
        with tempfile.TemporaryDirectory() as td, patch.object(site, "HERE", Path(td)), \
                patch.object(site, "CATALOG", Path(td) / "catalog.json"), \
                patch.object(site, "fetch", side_effect=AssertionError("unexpected network")):
            site.CATALOG.write_text(json.dumps({"releases": [entry("1.0.0")]}))
            valid = dict(version="1.0.0", r1_accepted=True, distribution_approved=True, unsigned_risk_accepted=True)
            for field in ("r1_accepted", "distribution_approved", "unsigned_risk_accepted"):
                for value in (False, "true", 1):
                    with self.subTest(field=field, value=value):
                        (site.HERE / "approval.json").write_text(json.dumps({**valid, field: value}))
                        with self.assertRaisesRegex(ValueError, "Distribution gated"):
                            site.prepare(True)
            for version in (None, 1, "1.0.0-rc.1", "v1.0.0", ""):
                approval = dict(valid, version=version)
                if version is None:
                    del approval["version"]
                (site.HERE / "approval.json").write_text(json.dumps(approval))
                with self.subTest(version=version), self.assertRaisesRegex(ValueError, "version approval"):
                    site.prepare(True)

    def test_pages_binds_approval_to_each_new_child(self):
        old = {"1.0.0": entry("1.0.0")}
        new = {**old, "1.0.1": entry("1.0.1")}
        site.check_approval(old, new, "1.0.1")
        for proposed, version in ((new, "1.0.0"), ({**new, "1.0.2": entry("1.0.2")}, "1.0.2"),
                                  ({**old, "1.0.1": entry("1.0.1", False)}, "1.0.0")):
            with self.subTest(version=version), self.assertRaisesRegex(ValueError, "version approval"):
                site.check_approval(old, proposed, version)

    def test_pages_withdrawal_and_restore_keep_immutable_history(self):
        live = {v: entry(v) for v in ("1.0.0", "1.0.1")}
        withdrawn = {**live, "1.0.1": entry("1.0.1", False)}
        site.check_approval(live, withdrawn, "1.0.1")
        site.check_approval(withdrawn, withdrawn, "1.0.1")
        site.check_approval(withdrawn, live, "1.0.1")
        with self.assertRaisesRegex(ValueError, "version approval"):
            site.check_approval(withdrawn, live, "1.0.0")
        with self.assertRaisesRegex(ValueError, "version approval"):
            site.check_approval(live, live, "9.9.9")
        with self.assertRaisesRegex(ValueError, "removed or replaced"):
            site.check_approval(live, {**withdrawn, "1.0.0": dict(entry("1.0.0"), sha256="2"*64)}, "1.0.1")
        site.check_approval({"1.0.0": entry("1.0.0")}, {"1.0.0": entry("1.0.0", False)}, "1.0.0")

    def test_release_download_to_pages_without_network(self):
        archive = next(p2.OUT.glob("*.zip"))
        label = archive.stem.removeprefix("envsync-p2-repo-")
        version = label.split("-")[0]
        with tempfile.TemporaryDirectory() as td:
            workspace = Path(td)
            (workspace / "docs/screenshots").mkdir(parents=True)
            screenshot = Path("docs/screenshots/02-environment-manager.png")
            shutil.copyfile(p2.ROOT / screenshot, workspace / screenshot)
            shutil.copyfile(p2.ROOT / "docs/envsync.svg", workspace / "docs/envsync.svg")
            (workspace / "index.html").write_bytes((HERE / "index.html").read_bytes())
            (workspace / "approval.json").write_text(json.dumps(dict(
                version=version, r1_accepted=True, distribution_approved=True, unsigned_risk_accepted=True)))
            meta = json.loads(p2.assets(p2.OUT, label)[2].read_bytes())
            item = dict(entry(version), sha256=meta["sha256"])
            candidate = workspace / "fixture"
            candidate.mkdir()
            z, checksum, manifest = p2.assets(candidate, version)
            z.write_bytes(archive.read_bytes())
            checksum.write_bytes((item["sha256"] + "  " + z.name + chr(10)).encode())
            manifest.write_text(json.dumps(dict(meta, version=version, commit=item["commit"])))
            data = proposals.propose({"releases": []}, "add", version, candidate,
                                     item["commit"], item["sha256"])
            catalog_file = workspace / "catalog.json"
            catalog_file.write_text(json.dumps(data))

            def download(argv, check):
                self.assertEqual(argv[:4], ["gh", "release", "download", "v" + version])
                for asset in (z, checksum, manifest):
                    self.assertIn(asset.name, argv)
                    shutil.copyfile(asset, Path(argv[5]) / asset.name)

            view = json.dumps(dict(tagName="v" + version, isDraft=False, isPrerelease=False))
            missing = site.urllib.error.HTTPError("fixture", 404, "missing", {}, None)
            with patch.object(site, "ROOT", workspace), patch.object(site, "HERE", workspace), \
                    patch.object(site, "CATALOG", catalog_file), patch.object(site, "fetch", side_effect=missing), \
                    patch.object(site.subprocess, "check_output", side_effect=[view, item["commit"]]), \
                    patch.object(site.subprocess, "run", side_effect=download):
                with self.assertRaises(site.urllib.error.HTTPError):
                    site.prepare(False)
                site.prepare(True)
            pages = workspace / "target/pages"
            self.assertEqual((pages / "environment-manager.png").read_bytes(), (p2.ROOT / screenshot).read_bytes())
            self.assertIn('src="environment-manager.png"', (pages / "index.html").read_text(encoding="utf8"))
            for name, raw in p2.read_zip(archive.read_bytes()).items():
                self.assertEqual(raw, (pages / "update/releases" / version / name).read_bytes())
            with patch.object(site, "fetch", side_effect=lambda name: (pages / name).read_bytes()):
                site.live_check(pages)
            with patch.object(site, "fetch", return_value=b"wrong bytes"):
                with self.assertRaises(ValueError):
                    site.live_check(pages)

    def test_archive_and_failed_deployment(self):
        archive = next(p2.OUT.glob("*.zip"))
        version = archive.stem.removeprefix("envsync-p2-repo-")
        base = version.split("-")[0]
        files, _ = p2.verify(p2.OUT, version)
        corrupted = dict(files)
        plugin = next(n for n in files if n.startswith("plugins/"))
        corrupted[plugin] += b"bad"
        with self.assertRaises(ValueError):
            p2.validate(corrupted, version)
        with tempfile.TemporaryDirectory() as td:
            dest = Path(td)
            bad = dest / "bad"
            shutil.copytree(p2.OUT, bad)
            with (bad / archive.name).open("ab") as f:
                f.write(b"bad")
            with self.assertRaises(ValueError):
                p2.verify(bad, version)
            meta = json.loads(p2.assets(p2.OUT, version)[2].read_bytes())
            # The local archive is deliberately marked uncommitted. Simulate a
            # reviewed commit in a separate fixture without changing its ZIP.
            fixture = dest / "fixture"
            shutil.copytree(p2.OUT, fixture)
            record = dict(entry(base), sha256=meta["sha256"])
            meta["commit"] = record["commit"]
            p2.assets(fixture, version)[2].write_text(json.dumps(meta))
            sources = {base: (fixture, version)}
            site.build(dest / "good", {base: record}, sources, preview=True)
            old = json.loads((dest / "good/catalog.json").read_bytes())
            site.build(dest / "rollback", {base: dict(record, active=False)}, sources, old, True)
            for name, raw in files.items():
                self.assertEqual((dest / "rollback/update/releases" / base / name).read_bytes(), raw)
            self.assertNotIn("location=", (dest / "rollback/update/compositeContent.xml").read_text())
            with self.assertRaises(ValueError):
                site.build(dest / "failed", {base: record}, {base: (bad, version)}, preview=True)
            self.assertFalse((dest / "failed").exists())
            with self.assertRaises(ValueError):
                site.build(dest / "good", {base: record}, sources, preview=True)
            self.assertEqual(old, json.loads((dest / "good/catalog.json").read_bytes()))


if __name__ == "__main__":
    unittest.main()
