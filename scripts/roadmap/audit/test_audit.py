import unittest
from pathlib import Path
from audit import build, ids


class AuditTests(unittest.TestCase):
    mapping = Path(__file__).with_name("review.psv").read_text(encoding="utf-8")

    def test_ids(self):
        self.assertEqual({"M4a-01": 2, "DEC-02": 3, "9.10": 4}, ids(
            "| V4.0 screen ID | State |\n| M4a-01 | text |\n- **DEC-02:** decision\n| 9.10 Hub | test |"))

    def test_missing(self):
        with self.assertRaisesRegex(ValueError, "Missing"):
            build(self.mapping.replace("01 M3-R02", "M3-R02", 1))

    def test_invalid(self):
        with self.assertRaisesRegex(ValueError, "Repeated"):
            build(self.mapping.replace("01 M3-R02", "01 01 M3-R02", 1))
        with self.assertRaisesRegex(ValueError, "AbsentSource"):
            build(self.mapping.replace("|Archive|", "|AbsentSource|", 1))


if __name__ == "__main__":
    unittest.main()
