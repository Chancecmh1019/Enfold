"""Exercise the real Tk widgets against local, synthetic exports under Xvfb."""

import faulthandler
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import tkinter as tk
import unittest
from unittest.mock import patch
from uuid import UUID
from zipfile import ZipFile

from viewer import DesktopViewer


def identifier(number):
    return str(UUID(int=number))


def artifact_directory():
    location = os.getenv("ENFOLD_DESKTOP_REVIEW")
    return Path(location) if location else None


def evidence(root, name):
    destination = artifact_directory()
    if destination is None:
        return
    destination.mkdir(parents=True, exist_ok=True)
    capture = shutil.which("import")
    if capture:
        subprocess.run([capture, "-silent", "-window", hex(root.winfo_id()),
                        str(destination / f"{name}.png")], check=True, timeout=15)


class DesktopWindowTest(unittest.TestCase):
    def setUp(self):
        self.root = tk.Tk()
        self.addCleanup(self.root.destroy)
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.work = Path(self.temp.name)
        dialogs = patch("viewer.messagebox.showerror")
        self.rejected = dialogs.start()
        self.addCleanup(dialogs.stop)
        self.app = DesktopViewer(self.root)
        self.root.update()
        self.root.focus_force()

    def shown(self):
        return self.app.view.get("1.0", "end")

    def fixture_json(self):
        export = self.work / "Very long Enfold desktop specimen with a large sample file name.json"
        export.write_text(json.dumps({
            "format": "enfold-desktop-excerpts", "schemaVersion": 1, "collectionId": identifier(1), "items": [
                {"id": identifier(2), "title": "Field checklist", "excerpt": "Bring a paper map and water.",
                 "field": "text", "expires": ""},
                {"id": identifier(3), "title": "臺南踏查", "excerpt": "下午三點在校門口集合。",
                 "field": "ocr", "expires": ""},
                {"id": identifier(4), "title": "Expired specimen", "excerpt": "Never render expired data.",
                 "field": "text", "expires": "2000-01-01"},
            ],
        }), encoding="utf-8")
        return export

    def fixture_zip(self):
        export = self.work / "Two selected collections.zip"
        collections = [(identifier(1), "Field notes"), (identifier(2), "Meeting notes")]
        with ZipFile(export, "w") as z:
            z.writestr("manifest.json", json.dumps({"schemaVersion": 6, "recordCount": 3}))
            z.writestr("ocr-versions.jsonl", "")
            z.writestr("review-audit.jsonl", "")
            z.writestr("collections.jsonl", "\n".join(
                json.dumps({"id": cid, "name": name}) for cid, name in collections))
            z.writestr("collection-items.jsonl", "\n".join(json.dumps({"collectionId": cid, "captureId": item}) for
                       cid, item in ((identifier(1), identifier(3)), (identifier(2), identifier(4)),
                                     (identifier(2), identifier(5)))))
            z.writestr("records.jsonl", "\n".join(json.dumps({
                "id": identifier(i), "title": title, "text": "Approved line" if i < 5 else "Private original",
                "review": json.dumps({"mcp": True, "zone": "work" if i < 5 else "private"}),
                "excluded": False, "trashed": False,
            }) for i, title in ((3, "First collection"), (4, "Second collection"), (5, "Private title"))))
        return export

    def settle(self, width, height):
        self.root.geometry(f"{width}x{height}+0+0")
        self.root.update_idletasks()
        self.root.update()
        self.root.update_idletasks()

    @staticmethod
    def rect(widget):
        return [widget.winfo_rootx(), widget.winfo_rooty(), widget.winfo_width(), widget.winfo_height()]

    def test_open_search_resize_and_close_without_modifying_the_export(self):
        export = self.fixture_json()
        original = hashlib.sha256(export.read_bytes()).hexdigest()
        with patch("viewer.filedialog.askopenfilename", return_value=str(export)) as picker:
            self.app.open_button.invoke()
            picker.assert_called_once()
        self.root.update()
        self.rejected.assert_not_called()
        self.assertIn("Field checklist", self.shown())
        self.assertIn("臺南踏查", self.shown())
        self.assertNotIn("Expired specimen", self.shown())
        self.assertEqual(str(self.app.view.cget("state")), "disabled")
        self.assertEqual(self.app.count.get(), "2／2 則片段")

        # Search using the keyboard shortcut; then preserve the query and focus while resizing.
        self.root.focus_force()
        self.app.open_button.focus_force()
        self.app.open_button.event_generate("<Control-f>")
        self.root.update()
        self.assertIs(self.root.focus_get(), self.app.search_entry)
        self.app.search_entry.insert(0, "臺南")
        self.assertNotIn("Field checklist", self.shown())
        measurements = {}
        for width, height, wide in ((470, 390, False), (1250, 760, True), (380, 368, False)):
            with self.subTest(width=width):
                self.settle(width, height)
                self.assertEqual(self.app.layout, wide)
                controls = self.rect(self.app.filters)
                results = self.rect(self.app.results)
                left_top = self.rect(self.root)
                if wide:
                    self.assertLessEqual(controls[0] + controls[2], results[0])
                else:
                    self.assertLessEqual(controls[1] + controls[3], results[1])
                self.assertLessEqual(results[0] + results[2], left_top[0] + left_top[2])
                self.assertLessEqual(results[1] + results[3], left_top[1] + left_top[3])
                self.assertGreaterEqual(self.app.view.winfo_height(), 32)
                self.assertEqual(self.app.query.get(), "臺南")
                self.assertIn("下午三點", self.shown())
                self.assertEqual(self.app.count.get(), "1／2 則片段")
                self.assertIs(self.root.focus_get(), self.app.search_entry)
                name = f"viewer-{width}x{height}"
                evidence(self.root, name)
                measurements[name] = {"window": left_top, "controls": controls, "results": results, "wide": wide}
        destination = artifact_directory()
        if destination is not None:
            (destination / "layout.json").write_text(json.dumps(measurements, indent=2) + "\n", encoding="utf-8")

        self.app.language_button.invoke()
        self.assertEqual(self.app.count.get(), "1 / 2 excerpts")
        self.app.query.set("no match")
        self.assertIn("No excerpts match this search.", self.shown())
        self.app.close_button.invoke()
        self.assertIn("Open an Enfold export", self.shown())
        self.assertNotIn("臺南", self.shown())
        self.assertTrue(self.app.search_entry.instate(["disabled"]))
        self.assertEqual(hashlib.sha256(export.read_bytes()).hexdigest(), original)

    def test_collection_switch_clipboard_and_invalid_file(self):
        export = self.fixture_zip()
        self.assertTrue(self.app.load_path(export))
        self.rejected.assert_not_called()
        self.assertIn("First collection", self.shown())
        self.app.selector.current(1)
        self.app.selector.event_generate("<<ComboboxSelected>>")
        self.root.update()
        self.assertIn("Second collection", self.shown())
        self.assertNotIn("First collection", self.shown())
        self.assertNotIn("Private", self.shown())
        self.app.copy_button.invoke()
        self.assertEqual(self.root.clipboard_get(), identifier(2))
        bad = self.work / "wrong.json"
        bad.write_text('{"format": "invalid"}', encoding="utf-8")
        self.assertFalse(self.app.load_path(bad))
        self.rejected.assert_called_once()
        self.assertIs(self.app.path, export)
        self.assertIn("Second collection", self.shown())
        self.assertNotIn("Private", self.shown())


if __name__ == "__main__":
    faulthandler.dump_traceback_later(25, repeat=True)
    unittest.main(verbosity=2)
