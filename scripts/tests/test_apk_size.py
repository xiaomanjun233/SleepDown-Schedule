"""Unit tests for scripts/report_apk_size.py (N17 Release APK size accounting)."""
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
import json
import sys
from tempfile import TemporaryDirectory
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))
import report_apk_size as apk_size


def _make_apk(path: Path, entries: dict[str, bytes], *, compress: bool = True) -> Path:
    compression = zipfile.ZIP_DEFLATED if compress else zipfile.ZIP_STORED
    with zipfile.ZipFile(path, "w") as zf:
        for name, payload in entries.items():
            mode = zipfile.ZIP_STORED if name in ("resources.arsc",) or name.endswith(".webp") else compression
            zf.writestr(name, payload, compress_type=mode)
    return path


class ApkSizeReportTest(unittest.TestCase):
    def test_categorizes_entries_and_flags_hidden_category_growth(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            baseline_apk = _make_apk(
                root / "app-release-old.apk",
                {
                    "classes.dex": b"A" * 4000,
                    "resources.arsc": b"R" * 200_000,
                    "res/drawable-nodpi/preview.webp": b"P" * 400_000,
                    "AndroidManifest.xml": b"M" * 500,
                    "assets/note.md": b"N" * 1000,
                    "META-INF/MANIFEST.MF": b"K" * 200,
                },
            )
            # Total shrinks because preview.webp shrank by 300 KB, while resources.arsc grew by 200 KB!
            current_apk = _make_apk(
                root / "app-release-new.apk",
                {
                    "classes.dex": b"A" * 4000,
                    "resources.arsc": b"R" * 400_000,
                    "res/drawable-nodpi/preview.webp": b"P" * 100_000,
                    "AndroidManifest.xml": b"M" * 500,
                    "assets/note.md": b"N" * 1000,
                    "META-INF/MANIFEST.MF": b"K" * 200,
                },
            )

            base_report = apk_size.analyze_apk(baseline_apk)
            cur_report = apk_size.analyze_apk(current_apk)
            diff = apk_size.compare_reports(
                cur_report,
                base_report,
                warn_total_kib=256,
                warn_category_kib=128,
            )

            self.assertLess(diff.total_delta_bytes, 0)
            self.assertEqual(200_000, diff.category_deltas["resources.arsc"])
            self.assertEqual(-300_000, diff.category_deltas["res/images"])
            self.assertTrue(
                any("resources.arsc" in warning for warning in diff.warnings),
                f"Expected hidden resources.arsc growth warning, got {diff.warnings}",
            )

    def test_refuses_debug_apk_as_release_baseline(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            debug_apk = _make_apk(root / "app-debug.apk", {"classes.dex": b"x" * 100})
            with self.assertRaises(ValueError):
                apk_size.analyze_apk(debug_apk)

            multi_dex_apk = _make_apk(
                root / "app-release.apk",
                {f"classes{i}.dex": b"x" * 100 for i in range(1, 8)},
            )
            with self.assertRaises(ValueError):
                apk_size.analyze_apk(multi_dex_apk)

    def test_cli_writes_json_baseline_and_compares_markdown(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            apk = _make_apk(
                root / "app-release.apk",
                {
                    "classes.dex": b"D" * 10_000,
                    "resources.arsc": b"R" * 50_000,
                    "res/drawable-nodpi/a.webp": b"W" * 30_000,
                },
            )
            baseline_json = root / "baseline.json"
            md_out = root / "summary.md"
            with redirect_stdout(StringIO()):
                self.assertEqual(0, apk_size.main([str(apk), "--write-json", str(baseline_json), "--label", "2.1.4"]))
            saved = json.loads(baseline_json.read_text(encoding="utf-8"))
            self.assertEqual("release", saved["build_type"])
            self.assertEqual("2.1.4", saved["label"])

            with redirect_stdout(StringIO()):
                self.assertEqual(
                    0,
                    apk_size.main([str(apk), "--baseline", str(baseline_json), "--markdown-out", str(md_out)]),
                )
            md = md_out.read_text(encoding="utf-8")
            self.assertIn("Release APK Size Report", md)
            self.assertIn("`resources.arsc`", md)
            self.assertIn("Baseline (`2.1.4`)", md)


if __name__ == "__main__":
    unittest.main()
