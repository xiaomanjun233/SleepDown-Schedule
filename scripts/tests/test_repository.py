"""Exercise CI decisions with temporary files, without contacting GitHub."""
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path[:0] = [str(ROOT / "scripts"), str(ROOT / ".github/scripts")]
import check_repository as repository
import pr_scope
import test_summary


class RepositoryChecks(unittest.TestCase):
    def test_android_scope_includes_all_build_inputs(self):
        for path in (
            "third_party/coui-kit/src/main/Kit.kt", "sleepdown-backdrop/build.gradle.kts",
            "agent-runtime/src/main/kotlin/Run.kt", "schedule-domain/src/main/kotlin/ScheduleDateRules.kt",
            "app/src/test/java/Test.kt", "coloros-wakeup-proxy/build.gradle.kts",
            "gradle/verification-metadata.xml", ".github/scripts/test_summary.py",
        ):
            self.assertTrue(pr_scope.android_change(path), path)
        for path in ("docs/README.md", "sleepdown-site/privacy.html"):
            self.assertFalse(pr_scope.android_change(path), path)

    def test_only_ordinary_source_prs_omit_apk_assembly(self):
        source = ["app/src/main/java/a/App.kt", "app/src/test/java/a/Test.java", "docs/README.md"]
        self.assertEqual((True, False), pr_scope.android_tasks(source, pull_request=True))
        self.assertEqual((True, True), pr_scope.android_tasks(source, pull_request=False))
        for path in (
            "app/src/main/AndroidManifest.xml", "app/src/main/res/values/strings.xml",
            "app/src/main/assets/snippet.kt", "app/src/main/jniLibs/arm64-v8a/lib.so",
            "app/proguard-rules.pro", "gradle/libs.versions.toml", "agent-runtime/build.gradle.kts",
            "buildSrc/src/main/kotlin/Plugin.kt", ".github/workflows/pr-checks.yml",
            "third_party/coui-kit/src/main/java/a/Dependency.kt", "app/unknown-input",
        ):
            self.assertEqual((True, True), pr_scope.android_tasks(source + [path], pull_request=True), path)
        for pull in (True, False):
            self.assertEqual((False, False), pr_scope.android_tasks(["docs/README.md"], pull_request=pull))

    def test_range_distinguishes_push_from_pr_and_rejects_non_commit_arguments(self):
        a, b = "a" * 40, "b" * 40
        pull = {"pull_request": {"base": {"sha": a}, "head": {"sha": b}}}
        self.assertEqual((a + "..." + b, False), pr_scope.resolve_diff_range(pull))
        self.assertEqual((a + ".." + b, False), pr_scope.resolve_diff_range({"before": a, "after": b}))
        self.assertEqual((None, True), pr_scope.resolve_diff_range({"before": "0" * 40, "after": b}))
        pull["pull_request"]["head"]["sha"] = "--stat"
        with self.assertRaises(ValueError):
            pr_scope.resolve_diff_range(pull)

    def test_private_artifacts_are_rejected_but_room_schemas_are_allowed(self):
        for path in ("SleepDown-Server/file", "app/build/file", "app/backup.sleepdown", "backup.db-wal",
                     "tmp/test.xml", "signing.KEYSTORE", ".env", "ui.xml", "docs/AI_HANDOFF.md", "ai_handoff.md"):
            self.assertTrue(pr_scope.forbidden_path(path), path)
        self.assertFalse(pr_scope.forbidden_path("app/schemas/db/53.json"))

    def test_links_are_case_sensitive_and_pages_exclude_working_files(self):
        files = {repository.SITE + name for name in repository.PAGES}
        files.update({"README.md", "docs/images/readme/dark.png", "sleepdown-site/DESIGN.md",
                      "sleepdown-site/scripts/helper.py", "sleepdown-site/assets/logo.webp"})
        with TemporaryDirectory() as directory:
            root = Path(directory)
            for path in files:
                file = root / path
                file.parent.mkdir(parents=True, exist_ok=True)
                file.touch()
            (root / "README.md").write_text('<source srcset="docs/images/readme/dark.png">', encoding="utf-8")
            (root / "sleepdown-site/styles.css").write_text('img[src^="assets/"] { background: url("assets/logo.webp?v=1") }')
            public, errors = repository.check(root, files)
            self.assertEqual([], errors)
            self.assertEqual(repository.PAGES | {"assets/logo.webp"}, public)
            (root / "sleepdown-site/index.html").write_text('<a href="DESIGN.md">Notes</a>')
            (root / "README.md").write_text("![dark](docs/images/readme/Dark.png)")
            self.assertCountEqual([
                "README.md: missing docs/images/readme/Dark.png",
                "docs/images/readme/dark.png: unused README image",
                "index.html: missing or unpublished DESIGN.md",
            ], repository.check(root, files)[1])

    def test_summary_cannot_pass_when_migrations_were_skipped(self):
        with TemporaryDirectory() as directory, redirect_stdout(StringIO()) as output:
            root = Path(directory)
            for module, task in test_summary.SUITES.items():
                results = root / module / "build/test-results" / task
                results.mkdir(parents=True)
                (results / "TEST-basic.xml").write_text('<testsuite><testcase classname="example.Test"/></testsuite>')
            migrations = root / "app/build/test-results/testDebugUnitTest/TEST-sql.xml"
            suite = '<testsuite><testcase classname="example.DatabaseMigrationExecutionTest">{}</testcase></testsuite>'
            for outcome, expected in [("<skipped/>", False), ("<failure>private-input</failure>", False), ("", True)]:
                migrations.write_text(suite.format(outcome))
                self.assertEqual(expected, test_summary.summarize(root))
            self.assertNotIn("private-input", output.getvalue())
            self.assertIn("example.DatabaseMigrationExecutionTest", output.getvalue())
