import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import unittest
from uuid import uuid4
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
