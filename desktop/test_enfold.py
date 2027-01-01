import hashlib
from io import BytesIO
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import unittest
from unittest.mock import patch
from uuid import UUID, uuid4
from zipfile import ZipFile
from enfold import authorized, snapshot


class ScopeTest(unittest.TestCase):
    def test_private_and_wrong_collection(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)/"test.zip"
            chosen = str(uuid4())
            rows, links = [], []
            for zone, allowed, excluded, trash, linked in [
                ("work", True, False, False, True), ("private", True, False, False, True),
                ("work", False, False, False, True), ("work", True, True, False, True),
                ("personal", True, False, True, True), ("work", True, False, False, False)
            ]:
                key = str(uuid4())
                rows.append(dict(id=key, review=json.dumps(dict(zone=zone, mcp=allowed)),
                                 title="abc", excluded=excluded, trashed=trash))
                links.append(dict(collectionId=chosen if linked else str(uuid4()), captureId=key))
            with ZipFile(path, "w") as z:
                z.writestr("manifest.json", json.dumps(dict(schemaVersion=4, recordCount=len(rows))))
                z.writestr("collections.jsonl", json.dumps(dict(id=chosen, name="Chosen")))
                z.writestr("collection-items.jsonl", "\n".join(map(json.dumps, links)))
                z.writestr("records.jsonl", "\n".join(map(json.dumps, rows)))
            from viewer import collections
            self.assertEqual(collections(path)[0][1], chosen)
            self.assertEqual([r["id"] for r in snapshot(path, chosen)], [rows[0]["id"]])

    def test_current_exports_project_only_approved_excerpts(self):
        from viewer import collections
        chosen, other, eligible, private, denied, unrelated = [str(UUID(int=i)) for i in range(1, 7)]
        rows = [
            dict(id=key, title="Preview title", excluded=False, trashed=False,
                 kind="image", asset="a" * 64, voiceAsset="b" * 64,
                 ocrCorrection="Corrected text", ocrText="Raw text",
                 note="Not in the preview", review=json.dumps(dict(zone=zone, mcp=allowed)))
            for key, zone, allowed in [
                (eligible, "work", True), (private, "private", True),
                (denied, "personal", False), (unrelated, "work", True),
            ]
        ]
        for version in (4, 5, 6):
            with self.subTest(version=version):
                archive = BytesIO()
                with ZipFile(archive, "w") as z:
                    z.writestr("manifest.json", json.dumps(dict(schemaVersion=version, recordCount=len(rows))))
                    z.writestr("collections.jsonl", "\n".join(
                        json.dumps(dict(id=cid, name=name)) for cid, name in [(chosen, "Chosen"), (other, "Other")]
                    ))
                    z.writestr("collection-items.jsonl", "\n".join(
                        json.dumps(dict(collectionId=other if row["id"] == unrelated else chosen, captureId=row["id"]))
                        for row in rows
                    ))
                    records = [row if version == 6 else {k: v for k, v in row.items() if k != "voiceAsset"}
                               for row in rows]
                    z.writestr("records.jsonl", "\n".join(map(json.dumps, records)))
                    if version >= 5:
                        z.writestr("ocr-versions.jsonl", "ignored history")
                        z.writestr("review-audit.jsonl", "ignored audit")
                    z.writestr("assets/" + "a" * 64, b"ignored image")
                    if version == 6:
                        z.writestr("assets/" + "b" * 64, b"ignored audio")
                opened = []
                original = ZipFile.open

                def track(handle, name, *args, **kwargs):
                    opened.append(name if isinstance(name, str) else name.filename)
                    return original(handle, name, *args, **kwargs)

                with patch.object(ZipFile, "open", track):
                    self.assertEqual(collections(archive), [("Chosen", chosen), ("Other", other)])
                    self.assertEqual(snapshot(archive, chosen), [
                        dict(id=eligible, title="Preview title", excerpt="Corrected text", field="ocr", span=[0, 14])
                    ])
                self.assertLessEqual(set(opened), {
                    "manifest.json", "collections.jsonl", "collection-items.jsonl", "records.jsonl"
                })

    def test_invalid_or_incomplete_format_fails_before_showing_collection_names(self):
        from viewer import collections
        chosen = str(UUID(int=1))
        for version in (3, 4.0, True, 6, 7):
            with self.subTest(version=version):
                archive = BytesIO()
                with ZipFile(archive, "w") as z:
                    z.writestr("manifest.json", json.dumps(dict(schemaVersion=version, recordCount=0)))
                    z.writestr("collections.jsonl", json.dumps(dict(id=chosen, name="Do not show")))
                    z.writestr("collection-items.jsonl", "")
                    z.writestr("records.jsonl", "")
                with self.assertRaises(ValueError):
                    collections(archive)
                with self.assertRaises(ValueError):
                    snapshot(archive, chosen)

    def test_protocol_and_revocation(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)/"test.scope"
            path.write_text(json.dumps(dict(expires=time.time()+3600, proof=hashlib.sha256(b"test").hexdigest(),
                                            items=[dict(title="abc", excerpt="xyz")])))
            self.assertRaises(PermissionError, authorized, path, "wrong")
            env = {**os.environ, "ENFOLD_TOKEN": "test"}
            with subprocess.Popen([sys.executable, str(Path(__file__).with_name("enfold.py")), "serve", str(path)],
                                  env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True) as p:
                def send(method):
                    p.stdin.write(json.dumps(dict(jsonrpc="2.0", id=1, method=method,
                                                  params=dict(name="search", arguments=dict(query="xyz"))))+"\n")
                    p.stdin.flush()
                    return p.stdout.readline()
                self.assertIn("protocolVersion", send("initialize"))
                self.assertIn("error", send("delete"))
                self.assertIn("abc", send("tools/call"))
                path.unlink()
                self.assertEqual("", send("tools/call"))
                self.assertEqual(p.wait(timeout=5), 0)


if __name__ == "__main__":
    unittest.main()
