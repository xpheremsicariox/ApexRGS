"""Offline regression checks for the ApexRGS distribution review."""
import copy
import json
from pathlib import Path
import runpy
import struct
import tempfile
import unittest
from zipfile import ZipFile

tools = Path(__file__).parent
review = runpy.run_path(str(tools / "record-provenance.py"))
native = runpy.run_path(str(tools / "audit-native.py"))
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

    def test_android_and_gnu_build_notes(self):
        android = struct.pack("<III8sI64s64s", 8, 132, 1, b"Android", 21, b"r21d", b"6528147")
        gnu = struct.pack("<III4s4s", 4, 4, 3, b"GNU", bytes.fromhex("12345678"))
        parse = native["build_notes"]
        self.assertEqual(parse(android + gnu), {
            "android_api": 21, "ndk_version": "r21d", "ndk_build": "6528147", "gnu_build_id": "12345678",
        })
        self.assertEqual(parse(struct.pack("<III8sI", 8, 4, 1, b"Android", 23)), {"android_api": 23})
        self.assertEqual(parse(b""), {})
        with self.assertRaisesRegex(ValueError, "Truncated"):
            parse(gnu[:-1])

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
