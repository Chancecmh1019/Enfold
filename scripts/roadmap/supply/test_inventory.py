import io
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

    def test_surface(self):
        root = ET.Element("manifest", package=inv.APP)
        app = ET.SubElement(root, "application", {inv.ANDROID + "allowBackup": "false"})
        for permission in ["android.permission.RECORD_AUDIO", inv.APP + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"]:
            ET.SubElement(root, "uses-permission", {inv.ANDROID + "name": permission})
        for tag, name, permission in inv.SURFACE:
            item = ET.SubElement(app, tag, {inv.ANDROID + "name": name, inv.ANDROID + "exported": "true"})
            if permission:
                item.set(inv.ANDROID + "permission", permission)
        self.assertEqual(len(inv.manifest(root)), 2)
        ET.SubElement(app, "service", {inv.ANDROID + "exported": "true"})
        with self.assertRaises(ValueError):
            inv.manifest(root)
        ET.SubElement(root, "uses-permission", {inv.ANDROID + "name": "android.permission.INTERNET"})
        with self.assertRaises(ValueError):
            inv.manifest(root)


if __name__ == "__main__":
    unittest.main()
