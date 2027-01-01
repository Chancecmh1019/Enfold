from datetime import date, datetime, time as day_time, timedelta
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

    def scope_fixture(self, directory, first_expiry=""):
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
                             note="Local-only note",
                             review=json.dumps(dict(zone=zone, mcp=opt_in, expires=first_expiry if key == ids[0] else "",
                                                    state="draft", action="Unapproved action", pin=True)),
                             excluded=excluded, trashed=trashed))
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

    def modern_rpc(self, ident, method, params=None, version="2026-07-28"):
        return self.rpc(ident, method, {**(params or {}), "_meta": {
            "io.modelcontextprotocol/protocolVersion": version,
            "io.modelcontextprotocol/clientCapabilities": {},
        }})

    def test_current_mcp_discovers_and_calls_without_legacy_session(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            archive, chosen, ids = self.scope_fixture(directory)
            path = directory / "modern.scope"
            granted = self.cli("grant", path, archive, chosen, "--allow", "list", "--allow", "excerpt", data="ALLOW\n")
            self.assertEqual(granted.returncode, 0, granted.stderr)
            token = granted.stdout.splitlines()[-1]
            requests = self.modern_rpc(1, "tools/call", {"name": "excerpt", "arguments": {"id": ids[0]}})
            requests += self.modern_rpc(2, "server/discover")
            requests += self.modern_rpc(3, "tools/list")
            requests += self.modern_rpc(4, "tools/list", version="2099-01-01")
            requests += self.rpc(5, "tools/list", {"_meta": {"io.modelcontextprotocol/protocolVersion": "2026-07-28"}})
            requests += self.modern_rpc(6, "tools/call", {"name": "actions", "arguments": {"id": ids[0]}})
            requests += self.modern_rpc(7, "resources/read", {"uri": "file:///not-authorized"})
            requests += self.modern_rpc(8, "tools/call", {"name": "excerpt", "arguments": {"id": ids[1]}})
            requests += self.modern_rpc(9, "tools/call", {"name": "list", "arguments": {"offset": 1}})
            requests += self.rpc(10, "tools/list")
            wire = self.cli("serve", path, token=token, data=requests)
            self.assertEqual(wire.returncode, 0, wire.stderr)
            replies = [json.loads(line) for line in wire.stdout.splitlines()]
            self.assertEqual([reply["id"] for reply in replies], list(range(1, 11)))
            excerpt = replies[0]["result"]
            self.assertEqual(excerpt["resultType"], "complete")
            item = excerpt["structuredContent"]["items"][0]
            self.assertEqual(item, dict(id=ids[0], excerpt="𠮷屋" * 120, field="ocr",
                                        codePoints=[0, 240], utf16=[0, 360]))
            self.assertEqual(excerpt["_meta"], {"io.modelcontextprotocol/serverInfo": dict(name="enfold-local", version="0.0.1")})
            discover = replies[1]["result"]
            self.assertEqual(discover["supportedVersions"], ["2026-07-28", "2025-11-25", "2025-06-18"])
            self.assertEqual(discover["capabilities"], {"tools": {}})
            listing = replies[2]["result"]
            self.assertEqual((listing["ttlMs"], listing["cacheScope"]), (0, "private"))
            self.assertEqual([tool["name"] for tool in listing["tools"]], ["excerpt", "list"])
            self.assertEqual([reply["error"]["code"] for reply in replies[3:8]], [-32022, -32602, -32602, -32601, -32602])
            self.assertEqual(replies[3]["error"]["data"]["requested"], "2099-01-01")
            self.assertEqual(replies[8]["result"]["structuredContent"]["items"],
                             [dict(id=ids[6], title="Approved empty correction")])
            self.assertEqual(replies[9]["error"]["code"], -32600)
            self.assertNotIn("Unapproved action", wire.stdout + path.read_text())
            self.assertNotIn("Local-only note", wire.stdout + path.read_text())
            self.assertNotIn("Hidden", wire.stdout + path.read_text())
            audits = [json.loads(line) for line in path.with_suffix(".audit.jsonl").read_text().splitlines()]
            self.assertEqual([(entry["op"], entry["count"]) for entry in audits], [("excerpt", 1), ("list", 1)])

    def test_incomplete_and_overlong_frames_do_not_disclose(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            archive, chosen, ids = self.scope_fixture(directory)
            path = directory / "framing.scope"
            granted = self.cli("grant", path, archive, chosen, "--allow", "excerpt", data="ALLOW\n")
            self.assertEqual(granted.returncode, 0, granted.stderr)
            token = granted.stdout.splitlines()[-1]
            frame = self.modern_rpc(1, "tools/call", {"name": "excerpt", "arguments": {"id": ids[0]}})
            for data in (frame.rstrip("\n"), " " * 16384 + frame):
                with self.subTest(characters=len(data)):
                    stopped = self.cli("serve", path, token=token, data=data)
                    self.assertEqual((stopped.returncode, stopped.stdout), (0, ""))
            self.assertFalse(path.with_suffix(".audit.jsonl").exists())

    def test_legacy_mcp_negotiates_and_waits_for_initialized(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            archive, chosen, _ = self.scope_fixture(directory)
            path = directory / "legacy-negotiation.scope"
            granted = self.cli("grant", path, archive, chosen, data="ALLOW\n")
            self.assertEqual(granted.returncode, 0, granted.stderr)
            token = granted.stdout.splitlines()[-1]
            for version in ("2025-06-18", "2025-11-25", "1900-01-01"):
                with self.subTest(version=version):
                    data = self.rpc(1, "initialize", dict(protocolVersion=version, capabilities={},
                                                        clientInfo=dict(name="localhost test", version="1")))
                    data += self.rpc(2, "tools/list")
                    data += '{"jsonrpc":"2.0","method":"notifications/initialized"}\n'
                    data += self.rpc(3, "tools/list")
                    wire = self.cli("serve", path, token=token, data=data)
                    self.assertEqual(wire.returncode, 0, wire.stderr)
                    first, pre, after = [json.loads(line) for line in wire.stdout.splitlines()]
                    self.assertEqual(first["result"]["protocolVersion"], "2025-11-25" if version == "1900-01-01" else version)
                    self.assertEqual(pre["error"]["code"], -32600)
                    self.assertEqual([tool["name"] for tool in after["result"]["tools"]], ["search"])
                    self.assertNotIn("resultType", after["result"])

    def test_expired_or_ambiguous_item_is_not_granted_and_client_disconnects(self):
        with tempfile.TemporaryDirectory() as tmp:
            parent = Path(tmp)
            for expiry in ((date.today() - timedelta(days=1)).isoformat(), "unknown", None):
                with self.subTest(expiry=expiry), tempfile.TemporaryDirectory(dir=parent) as case:
                    directory = Path(case)
                    archive, chosen, ids = self.scope_fixture(directory, first_expiry=expiry)
                    path = directory / "bounded.scope"
                    granted = self.cli("grant", path, archive, chosen, "--allow", "excerpt", data="ALLOW\n")
                    self.assertEqual(granted.returncode, 0, granted.stderr)
                    self.assertNotIn(ids[0], granted.stdout)
                    scope = json.loads(path.read_text())
                    self.assertEqual([item["id"] for item in scope["items"]], [ids[6]])
                    midnight = datetime.combine(date.today() + timedelta(days=1), day_time.min).timestamp()
                    self.assertLessEqual(scope["expires"], midnight)
                    token = granted.stdout.splitlines()[-1]
                    stopped = self.cli("serve", path, token=token, data="")
                    self.assertEqual((stopped.returncode, stopped.stdout), (0, ""))
                    self.assertFalse(path.with_suffix(".audit.jsonl").exists())

    def test_metadata_only_export_grants_exact_fields_without_a_zip(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            source, path = directory / "approved.json", directory / "approved.scope"
            choice, active, expired = (str(UUID(int=i)) for i in range(1, 4))
            items = [dict(id=active, title="Approved", excerpt="𠮷屋", field="ocr", expires=""),
                     dict(id=expired, title="Expired", excerpt="Not granted", field="text",
                          expires=(date.today() - timedelta(days=1)).isoformat())]
            envelope = dict(format="enfold-desktop-excerpts", schemaVersion=1, collectionId=choice, items=items)
            source.write_text(json.dumps(envelope), encoding="utf-8")
            rejected = self.cli("grant", path, source, str(UUID(int=4)), data="ALLOW\n")
            self.assertNotEqual(rejected.returncode, 0)
            self.assertFalse(path.exists())
            granted = self.cli("grant", path, source, "--allow", "excerpt", data="ALLOW\n")
            self.assertEqual(granted.returncode, 0, granted.stderr)
            self.assertNotIn("Not granted", granted.stdout)
            self.assertNotIn(expired, path.read_text())
            token = granted.stdout.splitlines()[-1]
            served = self.cli("serve", path, token=token, data=self.modern_rpc(
                1, "tools/call", {"name": "excerpt", "arguments": {"id": active}}))
            self.assertEqual(served.returncode, 0, served.stderr)
            self.assertEqual(json.loads(served.stdout)["result"]["structuredContent"]["items"],
                             [dict(id=active, excerpt="𠮷屋", field="ocr", codePoints=[0, 2], utf16=[0, 3])])
            from viewer import collections
            self.assertEqual(collections(source), [(choice, choice)])

    def test_metadata_only_export_rejects_wider_or_malformed_fields(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            source, path = directory / "invalid.json", directory / "invalid.scope"
            row = dict(id=str(UUID(int=1)), title="Approved", excerpt="Proof", field="text", expires="")
            base = dict(format="enfold-desktop-excerpts", schemaVersion=1, collectionId=str(UUID(int=2)), items=[row])
            for malformed in (dict(base, schemaVersion=True), dict(base, items=[row, row]),
                              dict(base, items=[dict(row, asset="not an approved field")]),
                              dict(base, items=[dict(row, expires="tomorrow")]),
                              dict(base, items=[dict(row, excerpt="x" * 241)]),
                              dict(base, items=[dict(row, field="transcript")]),
                              dict(base, notes="Not a scope field")):
                with self.subTest(malformed=malformed):
                    source.write_text(json.dumps(malformed), encoding="utf-8")
                    rejected = self.cli("grant", path, source, data="ALLOW\n")
                    self.assertNotEqual(rejected.returncode, 0)
                    self.assertFalse(rejected.stdout)
                    self.assertFalse(path.exists())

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
                        p.stdin.write(self.modern_rpc(1, "server/discover"))
                        p.stdin.flush()
                        self.assertIn("supportedVersions", p.stdout.readline())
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
                        wire = self.modern_rpc(2, "tools/call", {"name": "excerpt", "arguments": {"id": ids[0]}})
                        stdout, stderr = p.communicate(wire, timeout=8)
                        self.assertEqual(p.returncode, 0, stderr)
                        self.assertFalse(stdout)


if __name__ == "__main__":
    unittest.main()
