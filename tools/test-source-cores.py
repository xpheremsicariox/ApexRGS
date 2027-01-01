#!/usr/bin/env python3
"""Offline regression tests for source inputs and Android candidate reports."""
import hashlib
from pathlib import Path
import runpy
import tempfile
import unittest

HERE = Path(__file__).resolve().parent
verify_source = runpy.run_path(str(HERE / "build-source-cores.py"))["verify_source"]
check_entry = runpy.run_path(str(HERE / "collect-core-notices.py"))["check_entry"]
review = runpy.run_path(str(HERE / "verify-source-reports.py"))
cores, jni, cmake = (review[n] for n in ("CORES", "JNI", "CMAKE"))


class Inputs(unittest.TestCase):
    def test_coverage(self):
        self.assertFalse(set(jni) & set(cmake))
        self.assertEqual(set(jni) | set(cmake), set(cores))
        self.assertEqual(sum(len(c["binary_sha256"]) for c in cores.values()), 69)
        for name, spec in jni.items():
            ref = cores[name]
            self.assertEqual("https://github.com/" + spec["repository"], ref["candidate_source"])
            self.assertIn("/blob/" + spec["revision"] + "/", ref["license_url"])
            self.assertRegex(spec["sha256"], r"^[0-9a-f]{64}$")

    def test_source_must_match_both_pins(self):
        with tempfile.TemporaryDirectory() as folder:
            archive = Path(folder) / "test"
            archive.write_bytes(b"source")
            spec = dict(jni["handy"], sha256=hashlib.sha256(b"source").hexdigest())
            verify_source("handy", spec, {"cores": cores}, archive)
            with self.assertRaises(ValueError):
                verify_source("handy", dict(spec, revision="1"*40), {"cores": cores}, archive)
            archive.write_bytes(b"unexpected")
            with self.assertRaises(ValueError):
                verify_source("handy", spec, {"cores": cores}, archive)

    def test_notice_must_match_path_and_bytes(self):
        core = cores["handy"]
        path = core["license_url"].split("/blob/")[1].split("/", 1)[1]
        row = dict(file=path, upstream=core["license_url"],
                   blob=hashlib.sha1(b"blob 4\0text").hexdigest(), sha256=hashlib.sha256(b"text").hexdigest())
        check_entry(row, core, b"text")
        with self.assertRaises(ValueError):
            check_entry(row, core, b"other")
        with self.assertRaises(ValueError):
            check_entry(dict(row, file="../" + path), core, b"text")

    def test_incomplete_or_unrelated_build(self):
        with tempfile.TemporaryDirectory() as folder, self.assertRaises(ValueError):
            review["verify"](Path(folder))
        ndk = review["NDK"]
        record = dict(status="candidate", ndk=ndk, source=jni["handy"],
                      builder_sha256=hashlib.sha256((HERE / "build-source-cores.py").read_bytes()).hexdigest(),
                      library=dict(abi="arm64-v8a", file="lib/arm64-v8a/libhandy_libretro_android.so",
                                   elf_16k_aligned=True, bytes=1, sha256="a"*64,
                                   build_notes=dict(ndk_build=ndk.split(".")[-1], android_api=21)))
        review["check"]("handy", record)
        with self.assertRaises(ValueError):
            review["check"]("handy", dict(record, builder_sha256="0"*64))
        with self.assertRaises(ValueError):
            review["check"]("handy", dict(record, status="verified"))


if __name__ == "__main__":
    unittest.main()
