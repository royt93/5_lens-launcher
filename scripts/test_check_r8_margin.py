#!/usr/bin/env python3
"""Tests for check_r8_margin.py using small synthetic bundles."""
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import check_r8_margin as m  # noqa: E402

MB = 1024 * 1024


def bundle(directory: Path, dex_mb: float, no_pct: float, with_json: bool = True, name: str = "app.aab") -> Path:
    path = directory / name
    with zipfile.ZipFile(path, "w") as z:
        z.writestr("base/dex/classes.dex", b"\0" * int(dex_mb * MB))
        if with_json:
            stats = {f: no_pct for f in m.FIELDS.values()}
            z.writestr(m.R8_JSON, json.dumps({"stats": stats}))
    return path


class CheckR8MarginTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def run_verdict(self, **kwargs) -> int:
        return m.verdict(m.analyse(bundle(self.dir, **kwargs)))

    def test_comfortable_bundle_passes(self):
        self.assertEqual(0, self.run_verdict(dex_mb=6.0, no_pct=70.0))

    def test_score_under_the_line_fails(self):
        self.assertEqual(1, self.run_verdict(dex_mb=6.0, no_pct=76.0))

    def test_score_exactly_on_the_line_is_only_a_warning(self):
        self.assertEqual(2, self.run_verdict(dex_mb=6.0, no_pct=75.0))

    def test_dex_close_to_the_floor_warns_even_with_good_scores(self):
        self.assertEqual(2, self.run_verdict(dex_mb=9.6, no_pct=70.0))

    def test_dex_just_under_the_warning_line_is_fine(self):
        self.assertEqual(0, self.run_verdict(dex_mb=8.9, no_pct=70.0))

    def test_dex_exactly_on_the_warning_line_warns(self):
        self.assertEqual(2, self.run_verdict(dex_mb=9.0, no_pct=70.0))

    def test_missing_r8_json_is_unreadable_not_ok(self):
        self.assertEqual(3, self.run_verdict(dex_mb=6.0, no_pct=70.0, with_json=False))

    def test_scores_are_one_hundred_minus_the_stored_share(self):
        self.assertEqual({"shrinking": 26.5, "optimization": 26.5, "obfuscation": 26.5}, m.analyse(bundle(self.dir, 1, 73.5))["scores"])

    def test_dex_size_counts_every_dex_file_uncompressed(self):
        path = self.dir / "two.aab"
        with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("base/dex/classes.dex", b"\0" * (2 * MB))
            z.writestr("base/dex/classes2.dex", b"\0" * (3 * MB))
            z.writestr(m.R8_JSON, json.dumps({"stats": {f: 70.0 for f in m.FIELDS.values()}}))
        self.assertEqual(5.0, m.analyse(path)["dex_mb"])

    def test_main_reports_a_missing_file(self):
        self.assertEqual(3, m.main(["x", str(self.dir / "nope.aab")]))

    def test_real_bundle_if_present_is_readable(self):
        found = sorted(Path(__file__).resolve().parents[1].glob("app/build/outputs/bundle/*Release/*.aab"))
        if not found:
            self.skipTest("no release bundle built here")
        self.assertIn(m.verdict(m.analyse(found[-1])), (0, 2))


if __name__ == "__main__":
    unittest.main()
