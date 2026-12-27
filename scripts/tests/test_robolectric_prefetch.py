"""Exercise SDK cache recovery without contacting a Maven server."""
import hashlib
import io
import os
from contextlib import ExitStack, redirect_stderr, redirect_stdout
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from urllib.error import HTTPError

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / ".github/scripts"))
import prefetch_robolectric_sdks as sdk


class RobolectricPrefetchTest(unittest.TestCase):
    def setUp(self):
        stack = ExitStack()
        self.addCleanup(stack.close)
        directory = stack.enter_context(TemporaryDirectory())
        stack.enter_context(patch.dict(os.environ, MAVEN_REPO_LOCAL=directory))
        stack.enter_context(redirect_stdout(io.StringIO()))
        self.errors = stack.enter_context(redirect_stderr(io.StringIO()))
        self.path = sdk.jar_destination("fixture")
        self.path.parent.mkdir(parents=True)
        self.content = b"verified SDK"
        self.checksum = hashlib.sha256(self.content).hexdigest()

    def test_verified_cache_never_uses_network(self):
        self.path.write_bytes(self.content)
        with patch.object(sdk.urllib.request, "urlopen") as request:
            sdk.fetch_jar("fixture", self.checksum)
            request.assert_not_called()

    def test_bad_cache_and_rate_limit_switch_origins_without_waiting(self):
        self.path.write_bytes(b"partial")
        responses = [
            HTTPError("https://example.org", 429, "Too Many Requests", {}, None),
            io.BytesIO(b"incomplete"),
            io.BytesIO(self.content),
        ]
        with (
            patch.object(sdk.urllib.request, "urlopen", side_effect=responses) as request,
            patch.object(sdk.time, "sleep") as sleep,
        ):
            sdk.fetch_jar("fixture", self.checksum)
            self.assertEqual(
                list(sdk.MIRRORS),
                [call.args[0].full_url.split("/org/")[0] for call in request.call_args_list],
            )
            sleep.assert_not_called()
        self.assertEqual(self.content, self.path.read_bytes())
        self.assertIn("429", self.errors.getvalue())
        self.assertIn("SHA-256 mismatch", self.errors.getvalue())

    def test_all_mirrors_return_corrupt_content_and_no_jar_is_published(self):
        with (
            patch.object(sdk.urllib.request, "urlopen", side_effect=lambda *_a, **_kw: io.BytesIO(b"bad")),
            patch.object(sdk.time, "sleep") as sleep,
        ):
            with self.assertRaisesRegex(SystemExit, "fixture"):
                sdk.fetch_jar("fixture", self.checksum)
            self.assertEqual(2, sleep.call_count)
        self.assertEqual([], list(self.path.parent.iterdir()))
