from io import BytesIO
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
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

    def cli(self, command, path, *args, token="", data=""):
        env = {**os.environ, "ENFOLD_TOKEN": token, "PYTHONUTF8": "1"}
        return subprocess.run([sys.executable, "-B", Path(__file__).with_name("enfold.py"), command, path, *args],
                              env=env, input=data, text=True, capture_output=True, timeout=15)

    @staticmethod
    def rpc(ident, method, params=None):
        return json.dumps(dict(jsonrpc="2.0", id=ident, method=method, params=params or {})) + "\n"

    def scope_fixture(self, directory):
        chosen, other = (str(UUID(int=i)) for i in (1, 2))
        ids = [str(UUID(int=i)) for i in range(3, 10)]
        rows, links = [], []
        for key, zone, opt_in, excluded, trashed, linked, title in [
            (ids[0], "work", True, False, False, True, "Approved ticket"),
            (ids[1], "private", True, False, False, True, "Hidden private"),
            (ids[2], "personal", True, True, False, True, "Hidden excluded"),
            (ids[3], "personal", True, False, True, True, "Hidden trash"),
            (ids[4], "work", True, False, False, False, "Hidden other"),
            (ids[5], "work", False, False, False, True, "Hidden disabled"),
            (ids[6], "personal", True, False, False, True, "Approved empty correction"),
        ]:
            correction = ("𠮷屋" * 130 if key == ids[0] else "") if title.startswith("Approved") else None
            rows.append(dict(id=key, title=title, ocrCorrection=correction, ocrText="Raw text",
                             review=json.dumps(dict(zone=zone, mcp=opt_in)), excluded=excluded, trashed=trashed))
            links.append(dict(collectionId=chosen if linked else other, captureId=key))
        archive = directory / "synthetic.zip"
        with ZipFile(archive, "x") as z:
            z.writestr("manifest.json", json.dumps(dict(schemaVersion=6, recordCount=len(rows))))
            z.writestr("collections.jsonl", "\n".join(json.dumps(dict(id=key, name="Collection"))
                                                        for key in (chosen, other)))
            z.writestr("collection-items.jsonl", "\n".join(map(json.dumps, links)))
            z.writestr("records.jsonl", "\n".join(map(json.dumps, rows)))
            z.writestr("ocr-versions.jsonl", "")
            z.writestr("review-audit.jsonl", "")
        return archive, chosen, ids

    def test_list_and_excerpt_grants_are_separate_and_source_bounded(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            archive, chosen, ids = self.scope_fixture(directory)
            path = directory / "list.scope"
            declined = self.cli("grant", path, archive, chosen, "--allow", "list", data="DECLINE\n")
            self.assertEqual(declined.returncode, 0, declined.stderr)
            self.assertFalse(path.exists())
            listed = self.cli("grant", path, archive, chosen, "--allow", "list", data="ALLOW\n")
            self.assertEqual(listed.returncode, 0, listed.stderr)
            self.assertIn("Allowed operations: list", listed.stdout)
            self.assertNotIn("𠮷", listed.stdout)
            self.assertNotIn("Hidden", listed.stdout)
            self.assertNotIn("𠮷", path.read_text(encoding="utf-8"))
            before = path.read_bytes()
            failed_overwrite = self.cli("grant", path, archive, chosen, "--allow", "excerpt", data="ALLOW\n")
            self.assertNotEqual(failed_overwrite.returncode, 0)
            self.assertEqual(before, path.read_bytes())
            if os.name == "posix":
                self.assertEqual(path.stat().st_mode & 0o077, 0)
            req = self.rpc(1, "initialize") + self.rpc(2, "tools/list")
            req += self.rpc(3, "tools/call", {"name": "list", "arguments": {"offset": 0}})
            req += self.rpc(4, "tools/call", {"name": "excerpt", "arguments": {"id": ids[0]}})
            req += self.rpc(5, "tools/call", {"name": "list", "arguments": {"offset": True}})
            response = self.cli("serve", path, token=listed.stdout.splitlines()[-1], data=req)
            self.assertEqual(response.returncode, 0, response.stderr)
            lines = [json.loads(line) for line in response.stdout.splitlines()]
            self.assertEqual([x["name"] for x in lines[1]["result"]["tools"]], ["list"])
            self.assertEqual(json.loads(lines[2]["result"]["content"][0]["text"]),
                             [dict(id=ids[0], title="Approved ticket"), dict(id=ids[6], title="Approved empty correction")])
            self.assertTrue(all("error" in x for x in lines[3:]))
            self.assertEqual(json.loads(path.with_suffix(".audit.jsonl").read_text())["op"], "list")

            path = directory / "excerpt.scope"
            grant = self.cli("grant", path, archive, chosen, "--allow", "excerpt", data="ALLOW\n")
            self.assertEqual(grant.returncode, 0, grant.stderr)
            self.assertNotIn("Approved ticket", grant.stdout)
            self.assertNotIn("Raw text", grant.stdout)
            token = grant.stdout.splitlines()[-1]
            req = self.rpc(1, "initialize") + self.rpc(2, "tools/list")
            for i, key in enumerate(ids, 3):
                req += self.rpc(i, "tools/call", {"name": "excerpt", "arguments": {"id": key}})
            response = self.cli("serve", path, token=token, data=req)
            self.assertEqual(response.returncode, 0, response.stderr)
            lines = [json.loads(line) for line in response.stdout.splitlines()]
            self.assertEqual([x["name"] for x in lines[1]["result"]["tools"]], ["excerpt"])
            found = json.loads(lines[2]["result"]["content"][0]["text"])
            self.assertEqual(found, [dict(id=ids[0], excerpt="𠮷屋" * 120, field="ocr",
                                          codePoints=[0, 240], utf16=[0, 360])])
            self.assertTrue(all("error" in x for x in lines[3:8]))
            self.assertEqual(json.loads(lines[8]["result"]["content"][0]["text"]),
                             [dict(id=ids[6], excerpt="", field="ocr", codePoints=[0, 0], utf16=[0, 0])])
            audit = [json.loads(line) for line in path.with_suffix(".audit.jsonl").read_text().splitlines()]
            self.assertEqual(len(audit), 2)
            self.assertTrue(all(set(row) == {"at", "op", "count"} and row["op"] == "excerpt" for row in audit))

    def test_legacy_search_cannot_disclose_list_or_excerpt_and_rejects_ambiguous_scope(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            archive, chosen, ids = self.scope_fixture(directory)
            path = directory / "legacy.scope"
            grant = self.cli("grant", path, archive, chosen, data="ALLOW\n")
            self.assertEqual(grant.returncode, 0, grant.stderr)
            self.assertIn("Allowed operations: search", grant.stdout)
            token = grant.stdout.splitlines()[-1]
            req = self.rpc(1, "initialize") + self.rpc(2, "tools/list")
            req += self.rpc(3, "tools/call", {"name": "search", "arguments": {"query": "𠮷"}})
            req += self.rpc(4, "tools/call", {"name": "list", "arguments": {"offset": 0}})
            req += self.rpc(5, "tools/call", {"name": "excerpt", "arguments": {"id": ids[0]}})
            legacy = json.loads(path.read_text())
            for is_legacy in (False, True):
                with self.subTest(is_legacy=is_legacy):
                    if is_legacy:
                        del legacy["scopeVersion"], legacy["operations"]
                        path.write_text(json.dumps(legacy))
                    response = self.cli("serve", path, token=token, data=req)
                    self.assertEqual(response.returncode, 0, response.stderr)
                    lines = [json.loads(line) for line in response.stdout.splitlines()]
                    self.assertEqual([t["name"] for t in lines[1]["result"]["tools"]], ["search"])
                    self.assertEqual([row["id"] for row in json.loads(lines[2]["result"]["content"][0]["text"])], [ids[0]])
                    self.assertTrue(all("error" in x for x in lines[3:]))
            legacy["operations"] = ["list"]
            path.write_text(json.dumps(legacy))
            response = self.cli("serve", path, token=token, data=req)
            self.assertNotEqual(response.returncode, 0)
            self.assertFalse(response.stdout)

    def test_live_cli_revocation_expiry_replacement_and_audit_failure_do_not_disclose(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            archive, chosen, ids = self.scope_fixture(directory)
            for condition in ("revoke", "expire", "replaced", "audit"):
                with self.subTest(condition=condition):
                    path = directory / f"{condition}.scope"
                    grant = self.cli("grant", path, archive, chosen, "--allow", "excerpt", data="ALLOW\n")
                    self.assertEqual(grant.returncode, 0, grant.stderr)
                    token = grant.stdout.splitlines()[-1]
                    self.assertRaises(PermissionError, authorized, path, "wrong")
                    env = {**os.environ, "ENFOLD_TOKEN": token, "PYTHONUTF8": "1"}
                    entry = Path(__file__).with_name("enfold.py")
                    with subprocess.Popen([sys.executable, "-B", entry, "serve", path], env=env, text=True,
                                          stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE) as p:
                        p.stdin.write(self.rpc(1, "initialize"))
                        p.stdin.flush()
                        self.assertIn("protocolVersion", p.stdout.readline())
                        if condition == "revoke":
                            self.assertEqual(self.cli("revoke", path, token=token).returncode, 0)
                            self.assertFalse(path.exists())
                        elif condition == "expire":
                            data = json.loads(path.read_text())
                            data["expires"] = 0
                            path.write_text(json.dumps(data))
                        elif condition == "replaced":
                            data = json.loads(path.read_text())
                            data["operations"].append("list")
                            path.write_text(json.dumps(data))
                        else:
                            path.with_suffix(".audit.jsonl").mkdir()
                        wire = self.rpc(2, "tools/call", {"name": "excerpt", "arguments": {"id": ids[0]}})
                        stdout, stderr = p.communicate(wire, timeout=8)
                        self.assertEqual(p.returncode, 0, stderr)
                        self.assertFalse(stdout)


if __name__ == "__main__":
    unittest.main()
