import hashlib
import json
from pathlib import Path
import sys
import tempfile
import time
import unittest
from unittest.mock import Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[3] / "desktop"))
from enfold import authorized
from scope_projection import project, query


class ProjectionTest(unittest.TestCase):
    def setUp(self):
        self.key = "00000000-0000-4000-8000-000000000001"
        self.row = dict(id=self.key, title="Ticket", excerpt="𠮷屋", field="ocr", span=[0, 2])

    def test_projection(self):
        rows = [self.row]
        self.assertEqual(project(rows, "list", {"offset": 0}), [{"id": self.key, "title": "Ticket"}])
        value = project(rows, "excerpt", {"id": self.key})[0]
        self.assertEqual(value["utf16"], [0, 3])
        self.assertEqual(value["codePoints"], [0, 2])

    def test_malformed(self):
        for arguments in ({"offset": True}, {"offset": -1}, {"offset": 0, "path": "anything"}):
            with self.assertRaises(ValueError):
                project([self.row], "list", arguments)
        for rows in ([self.row, self.row], [dict(self.row, span=[0, 5])], [dict(self.row, asset="binary")]):
            with self.assertRaises(ValueError):
                project(rows, "list", {"offset": 0})
        with self.assertRaises(ValueError):
            project([self.row], "asset", {"id": self.key})
        with self.assertRaises(ValueError):
            project([], "excerpt", {"id": self.key})

    def test_recheck(self):
        audit = Mock()
        with self.assertRaises(PermissionError):
            query(Mock(side_effect=[[self.row], []]), "excerpt", {"id": self.key}, audit)
        audit.assert_called_once_with("excerpt", 1)

    def test_existing_authorization(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "fixture.scope"
            token = "synthetic-only"
            data = dict(items=[self.row], expires=time.time() + 60,
                        proof=hashlib.sha256(token.encode()).hexdigest())
            path.write_text(json.dumps(data), encoding="utf-8")

            def load(operation):
                if operation != "list":
                    raise PermissionError()
                return authorized(path, token)

            self.assertEqual(len(query(load, "list", {"offset": 0}, Mock())), 1)
            with self.assertRaises(PermissionError):
                query(load, "excerpt", {"id": self.key}, Mock())
            data["expires"] = 0
            path.write_text(json.dumps(data), encoding="utf-8")
            with self.assertRaises(PermissionError):
                query(load, "list", {"offset": 0}, Mock())


if __name__ == "__main__":
    unittest.main()
