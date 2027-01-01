import io
import json
import unittest
from unittest.mock import patch
import lab


class LabTest(unittest.TestCase):
    def setUp(self):
        self.ok = dict(checks=dict.fromkeys(lab.CHECKS, True), revision="a" * 40, sha256="b" * 64, low_ram="unset")

    def test_literal_booleans(self):
        lab.validate(self.ok)
        for value in (False, 1, "true", None):
            self.ok["checks"]["restart"] = value
            with self.assertRaises(ValueError):
                lab.validate(self.ok)

    def test_schema(self):
        for bad in (dict(self.ok, log="data"), dict(self.ok, checks={}), dict(self.ok, sha256="x" * 64)):
            with self.assertRaises(ValueError):
                lab.validate(bad)
        with self.assertRaises(ValueError):
            json.loads('{"checks":true,"checks":false}', object_pairs_hook=lab.unique)

    def test_missing_cases(self):
        with self.assertRaises(ValueError):
            lab.migrations(io.StringIO('<testsuite name="com.enfold.studio.MigrationTest" '
                                       'tests="6" skipped="0" failures="0" errors="0"/>'))

    @patch.object(lab, "migrations", return_value=True)
    @patch.object(lab, "adb", return_value="Other\nOK")
    def test_wrong_avd(self, adb, migrations):
        with self.assertRaises(ValueError):
            lab.run(lab.Path(__file__), "c" * 40, None)
        adb.assert_called_once_with("emu", "avd", "name")


if __name__ == "__main__":
    unittest.main()
