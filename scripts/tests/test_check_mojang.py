import hashlib
import io
import json
import sys
import unittest
from contextlib import redirect_stderr, redirect_stdout
from unittest.mock import patch

from scripts.production import check_mojang as checker


def manifest(version="1.21.1", asset="17", library="a", server="b"):
    return json.dumps({
        "id": version,
        "assetIndex": {"id": asset, "sha1": "d" * 40},
        "libraries": [{"name": "example:lib:1", "downloads": {"artifact": {"sha1": library * 40}}}],
        "downloads": {"client": {"sha1": "c" * 40}, "server": {"sha1": server * 40}},
    }).encode()


class MojangRevisionTest(unittest.TestCase):
    def compare(self, published, *args, corrupt=None):
        pinned = manifest()
        old = hashlib.sha1(pinned).hexdigest()
        new = hashlib.sha1(published).hexdigest()
        release = checker.production.MC_1_21_1._replace(base_sha1=old)
        responses = {checker.INDEX: json.dumps({"versions": [
            {"id": "another", "sha1": old}, {"id": release.minecraft, "sha1": new},
        ]}).encode()}
        for name, digest, data in (("old", old, pinned), ("new", new, published)):
            url = f"https://piston-meta.mojang.com/v1/packages/{digest}/{release.minecraft}.json"
            responses[url] = b"{}" if corrupt == name else data

        output = io.StringIO()
        with (patch.object(checker.production, "MC_1_21_1", release),
              patch.object(sys, "argv", ["scripts.production.check_mojang", "--minecraft", release.minecraft, *args]),
              patch("urllib.request.urlopen", side_effect=lambda url, timeout: io.BytesIO(responses[url])),
              redirect_stdout(output), redirect_stderr(output)):
            status = checker.main()
            self.assertEqual(checker.production.MC_1_21_1.base_sha1, old)
        return status, output.getvalue()

    def test_same_version_revision_shows_what_changed_and_how_to_review_it(self):
        status, report = self.compare(manifest(asset="18", library="e", server="f"))
        self.assertEqual(status, 1, report)
        for text in ("1.21.1", "assetIndex", '"17"', '"18"', "libraries", "a" * 40, "e" * 40,
                     "downloads.client: unchanged", "downloads.server", "b" * 40, "f" * 40,
                     "base_sha1", "production/releases.py", "--track 26.4.1+1.21.1"):
            self.assertIn(text, report)

    def test_ci_warns_even_when_only_other_metadata_changes(self):
        status, report = self.compare(manifest() + b"\n", "--warn-on-revision")
        self.assertEqual(status, 0, report)
        self.assertIn("WARNING", report)
        self.assertIn("assetIndex: unchanged", report)

    def test_ci_rejects_corruption_on_either_side_and_wrong_version(self):
        for corrupt in ("old", "new"):
            with self.subTest(corrupt=corrupt):
                status, report = self.compare(manifest(asset="18"), "--warn-on-revision", corrupt=corrupt)
                self.assertEqual(status, 2, report)
                self.assertIn("Hash mismatch", report)
        status, report = self.compare(manifest(version="1.21.2"), "--warn-on-revision")
        self.assertEqual(status, 2, report)
        self.assertIn("1.21.2", report)

    def test_matching_pin_passes_without_warning(self):
        status, report = self.compare(manifest())
        self.assertEqual(status, 0, report)
        self.assertNotIn("WARNING", report)


if __name__ == "__main__":
    unittest.main()
