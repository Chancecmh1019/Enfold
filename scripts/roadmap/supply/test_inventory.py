import hashlib
import io
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from xml.etree import ElementTree as ET
from zipfile import ZipFile
import inventory as inv


class SupplyTest(unittest.TestCase):
    graph = "debugRuntimeClasspath - Runtime\n+--- project :shared\n|    \\--- org.example:a:1 -> 2 (*)\n" \
            "\\--- org.example:a:2\n\nBUILD SUCCESSFUL"

    def test_versions(self):
        self.assertEqual(inv.graph(self.graph, "debug"), ["org.example:a:2"])
        self.assertEqual(inv.graph(self.graph.replace(":1 ->", " ->"), "debug"), ["org.example:a:2"])
        for bad in ["", self.graph + " FAILED", self.graph.replace(":2\n", ":1.+\n")]:
            with self.assertRaises(ValueError):
                inv.graph(bad, "debug")

    def test_archive(self):
        for name in ["../notice", "wrong"]:
            with ZipFile(io.BytesIO(), "w") as archive:
                archive.writestr(name, "text")
                with self.assertRaises(ValueError):
                    inv.inventory(archive)

    def surface_fixture(self):
        root = ET.Element("manifest", package=inv.APP)
        app = ET.SubElement(root, "application", {inv.ANDROID + "allowBackup": "false"})
        for permission in ["android.permission.RECORD_AUDIO", inv.APP + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"]:
            ET.SubElement(root, "uses-permission", {inv.ANDROID + "name": permission})
        for tag, name, permission in inv.SURFACE:
            item = ET.SubElement(app, tag, {inv.ANDROID + "name": name, inv.ANDROID + "exported": "true"})
            if permission:
                item.set(inv.ANDROID + "permission", permission)
        return root

    def test_surface(self):
        root = self.surface_fixture()
        app = root.find("application")
        self.assertEqual(len(inv.manifest(root)), 2)
        item = ET.SubElement(app, "service", {inv.ANDROID + "exported": "true"})
        with self.assertRaises(ValueError):
            inv.manifest(root)
        app.remove(item)
        permission = ET.SubElement(root, "uses-permission", {inv.ANDROID + "name": "android.permission.INTERNET"})
        with self.assertRaises(ValueError):
            inv.manifest(root)
        root.remove(permission)
        for component in app:
            name = component.get(inv.ANDROID + "name")
            if name.startswith(inv.APP + "."):
                component.set(inv.ANDROID + "name", name[len(inv.APP):])
        self.assertEqual(len(inv.manifest(root)), 2)

    def test_cli_pins_revision_and_apk_digest(self):
        with tempfile.TemporaryDirectory() as tmp:
            work = Path(tmp)
            report, manifest, apk = (work / name for name in ("report.txt", "manifest.xml", "synthetic.apk"))
            report.write_text(self.graph)
            ET.ElementTree(self.surface_fixture()).write(manifest)
            entries = ("assets/dependency-licenses/license.txt", "assets/font-licenses/license.txt", "lib/x86_64/probe.so")
            with ZipFile(apk, "x") as archive:
                for name in entries:
                    archive.writestr(name, b"synthetic")
            command = [sys.executable, "-B", Path(inv.__file__), "debug", report, manifest, apk, "--source-revision"]
            result = subprocess.run(command + ["a" * 40], capture_output=True, text=True, timeout=15)
            self.assertEqual(result.returncode, 0, result.stderr)
            evidence = json.loads(result.stdout)
            self.assertEqual(evidence["sourceRevision"], "a" * 40)
            self.assertEqual(evidence["apkSha256"], hashlib.sha256(apk.read_bytes()).hexdigest())
            self.assertEqual(evidence["dependencies"], ["org.example:a:2"])
            self.assertEqual(evidence["entries"], dict.fromkeys(entries, hashlib.sha256(b"synthetic").hexdigest()))
            unpinned = subprocess.run(command + ["main"], capture_output=True, text=True, timeout=15)
            self.assertNotEqual(unpinned.returncode, 0)
            self.assertFalse(unpinned.stdout)


if __name__ == "__main__":
    unittest.main()
