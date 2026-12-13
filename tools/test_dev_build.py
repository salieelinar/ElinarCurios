"""Regression checks for the local and GitHub dev build contract."""

import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import dev_build as dev


class BuildTests(unittest.TestCase):
    def test_only_an_explicit_new_request_can_publish(self):
        previous = "publish 1.0.4 23"
        self.assertEqual(dev.validate_change(previous, previous), "")
        self.assertEqual(dev.validate_change(previous, "verify 1.0.4 24"), "verify")
        self.assertEqual(dev.validate_change(previous, "publish 1.0.5 25"), "publish")

    def test_reject_downgrade_or_reused_number(self):
        for value in ("publish 1.0.3 25", "verify 1.0.4 23", "publish 1.0.5 1"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                dev.validate_change("publish 1.0.4 23", value)
        self.assertEqual(dev.validate_change("verify 1.0.9 1", "verify 1.0.10 2"), "verify")

    def test_reject_malformed_request(self):
        for value in ("verify 1.0.4", "publish 1.0.4 1\nmode=publish", "release 1.0.4 12", "verify 1.0 1"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                dev.parse_request(value)

    def test_reject_stale_override(self):
        with patch.dict(os.environ, {"VERSION": "v1.0.3-dev-wand-long", "GITHUB_ACTIONS": "false"}), \
                patch.object(dev, "git", side_effect=["", "", "verify 1.0.4 20", "f" * 40]), \
                patch.object(dev, "require_ancestor"), patch.object(dev, "request", return_value="verify 1.0.4 21"):
            with self.assertRaisesRegex(ValueError, "v1.0.4-dev-ffffffffffff"):
                dev.guard()

    def test_reject_dirty_checkout(self):
        with patch.object(dev, "git", return_value="M src/Example.java"), self.assertRaises(ValueError):
            dev.require_clean()

    def test_reject_stale_checkout(self):
        with patch.object(dev.subprocess, "run") as run:
            run.return_value.returncode = 1
            with self.assertRaisesRegex(ValueError, "latest dev"):
                dev.require_ancestor(dev.UPSTREAM)

    def test_metadata_and_both_class_constants_must_match(self):
        expected = "v1.0.4-dev-0123456789ab"
        with tempfile.TemporaryDirectory() as scratch:
            jar = Path(scratch) / "test.jar"
            for invalid in (None, "metadata", "ElinarCurios", "common/Reference"):
                with self.subTest(invalid=invalid):
                    with ZipFile(jar, "w") as out:
                        value = "v1.0.3" if invalid == "metadata" else expected
                        out.writestr("mcmod.info", json.dumps([{"modid": "elinarcurios", "version": value}]))
                        for name in ("ElinarCurios", "common/Reference"):
                            token = (expected + ("-wrong" if invalid == name else "")).encode()
                            out.writestr(f"elinarcurios/{name}.class", b"\x01" + len(token).to_bytes(2, "big") + token)
                    if invalid:
                        with self.assertRaises(ValueError):
                            dev.verify_jar(jar, expected)
                    else:
                        dev.verify_jar(jar, expected)


if __name__ == "__main__":
    unittest.main()
