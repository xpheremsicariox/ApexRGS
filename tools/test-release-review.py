"""Offline regression checks for the ApexRGS distribution review."""
import copy
import json
from pathlib import Path
import runpy
import tempfile
import unittest
from zipfile import ZipFile

tools = Path(__file__).parent
review = runpy.run_path(str(tools / "record-provenance.py"))
notices = runpy.run_path(str(tools / "verify-notices.py"))
inventory = json.loads(review["INVENTORY"].read_text())


class ReviewTests(unittest.TestCase):
    def setUp(self):
        self.rows = [
            {"file": f"lib/{abi}/lib{name}_libretro_android.so", "abi": abi, "sha256": digest}
            for name, core in inventory["cores"].items()
            for abi, digest in core["binary_sha256"].items()
        ]

    def test_missing_extra_duplicate_and_changed_libraries(self):
        check = review["check_core_set"]
        check(self.rows, inventory)
        for rows in (self.rows[1:], self.rows + self.rows[:1],
                     self.rows + [dict(self.rows[0], file="libunknown_libretro_android.so")],
                     [dict(self.rows[0], sha256="0" * 64)] + self.rows[1:]):
            with self.assertRaises(ValueError):
                check(rows, inventory)

    def test_missing_checks_and_abbreviated_commit_stay_blocked(self):
        record = copy.deepcopy(inventory)
        del record["release_checks"]["complete_corresponding_source"]
        record["cores"]["stella"].update(status="verified", source_revision="749a21f65")
        blockers = review["release_blockers"](record)
        self.assertIn("complete_corresponding_source", blockers)
        self.assertIn("core:stella", blockers)

    def test_packaged_notices_must_match_source(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / "fixture.zip"
            for changed in (False, True):
                with ZipFile(apk, "w") as bundle:
                    for path in notices["NOTICES"].glob("*.txt"):
                        body = path.read_bytes()
                        if changed and path.name == "Upstream-fbneo.txt":
                            body = body[:-1]
                        bundle.writestr("assets/licenses/" + path.name, body)
                if changed:
                    with self.assertRaisesRegex(ValueError, "modified notice"):
                        notices["verify"](apk)
                else:
                    notices["verify"](apk)


if __name__ == "__main__":
    unittest.main()
