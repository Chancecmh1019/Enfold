"""Run the existing grant, serve and revoke entry points against synthetic data."""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from uuid import UUID
from zipfile import ZipFile

CLI = Path(__file__).resolve().parents[3] / "desktop/enfold.py"


def fixture(path):
    collection = str(UUID(int=9))
    rows = []
    for i, zone in enumerate(["personal", "work", "private", "personal", "personal", "work"], 1):
        rows.append(dict(id=str(UUID(int=i)), title="Approved" if i <= 2 else "Hidden",
                         text="票券 " + str(i), excluded=i == 4, trashed=i == 5,
                         review=json.dumps(dict(zone=zone, mcp=i != 6))))
    with ZipFile(path, "x") as z:
        z.writestr("manifest.json", json.dumps(dict(schemaVersion=6, recordCount=len(rows))))
        z.writestr("records.jsonl", "".join(json.dumps(row) + "\n" for row in rows))
        z.writestr("collections.jsonl", json.dumps(dict(id=collection, name="Synthetic")))
        z.writestr("collection-items.jsonl", "".join(json.dumps(
            dict(collectionId=collection, captureId=row["id"])) + "\n" for row in rows))
        z.writestr("review-audit.jsonl", "")
        z.writestr("ocr-versions.jsonl", "")
    return collection


class ScopeLifecycle(unittest.TestCase):
    def test_cli(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "sample.scope"
            archive = Path(tmp) / "input.zip"
            collection = fixture(archive)
            env = dict(os.environ, PYTHONUTF8="1")
            env.pop("ENFOLD_TOKEN", None)

            def call(command, *args, data=""):
                entry = [CLI, command]
                if command == "grant" and "--stock" not in sys.argv:
                    entry = [Path(__file__).with_name("grant_scope.py")]
                return subprocess.run([sys.executable, "-B", *entry, path, *args], env=env,
                                      input=data, capture_output=True, encoding="utf-8", timeout=15)

            self.assertEqual(0, call("grant", archive, collection, data="DECLINE\n").returncode)
            self.assertFalse(path.exists())
            grant = call("grant", archive, collection, data="ALLOW\n")
            self.assertEqual(0, grant.returncode)
            self.assertTrue("Approved" in grant.stdout and "Hidden" not in grant.stdout)
            before = path.read_bytes()
            self.assertNotEqual(0, call("grant", archive, collection, data="ALLOW\n").returncode)
            self.assertTrue(before == path.read_bytes())
            if os.name == "posix":
                self.assertEqual(0, path.stat().st_mode & 0o077)
            env["ENFOLD_TOKEN"] = grant.stdout.splitlines()[-1]
            requests = [("initialize", {}), ("tools/list", {}),
                        ("tools/call", dict(name="search", arguments={"query": "票券"})),
                        ("tools/call", dict(name="write", arguments={}))]
            wire = "".join(json.dumps(dict(jsonrpc="2.0", id=i, method=m, params=p)) + "\n"
                           for i, (m, p) in enumerate(requests, 1))
            response = call("serve", data=wire)
            self.assertEqual(response.returncode, 0)
            messages = [json.loads(line) for line in response.stdout.splitlines()]
            self.assertEqual([m["id"] for m in messages], [1, 2, 3, 4])
            self.assertEqual([v["name"] for v in messages[1]["result"]["tools"]], ["search"])
            result = json.loads(messages[2]["result"]["content"][0]["text"])
            self.assertEqual([row["id"] for row in result], [str(UUID(int=1)), str(UUID(int=2))])
            self.assertIn("error", messages[3])
            audit = json.loads(path.with_suffix(".audit.jsonl").read_text(encoding="utf8"))
            self.assertEqual(set(audit), {"at", "op", "count"})
            self.assertEqual(audit["count"], 2)
            self.assertEqual(0, call("revoke").returncode)
            self.assertFalse(path.exists())
            after = call("serve", data=wire)
            self.assertNotEqual(after.returncode, 0)
            self.assertFalse(after.stdout)


if __name__ == "__main__":
    unittest.main(argv=[sys.argv[0]])
