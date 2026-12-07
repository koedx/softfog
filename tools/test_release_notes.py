import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import release_notes as rn  # noqa: E402

SAMPLE = os.path.join(os.path.dirname(__file__), "..", "core", "src", "test", "resources", "changelog-sample.md")


class ReleaseNotesTest(unittest.TestCase):
    def setUp(self):
        with open(SAMPLE, encoding="utf-8") as f:
            self.text = f.read()

    def test_sections(self):
        secs = rn.sections(self.text)
        self.assertEqual(list(secs), ["Unreleased", "0.2.0", "0.1.0"])
        self.assertNotIn("compare", secs["0.1.0"])

    def test_dev_uses_unreleased_highlights_and_commits(self):
        out = rn.dev_notes(self.text, "0.3.0", ["abc1234def Add sheet [skip ci]", "def5678 Merge branch x", ""])
        self.assertIn("## Highlights\n- Release notes in the **updater**", out)
        self.assertIn("- Add sheet (`abc1234`)", out)
        self.assertNotIn("Merge", out)
        self.assertTrue(out.endswith(rn.END_MARKER + "\n"))

    def test_dev_falls_back_to_version_section(self):
        text = self.text.replace("### Highlights\n- Release notes in the **updater**\n- A `Changelog` screen\n", "")
        out = rn.dev_notes(text, "0.2.0", [])
        self.assertIn("First highlight", out)
        self.assertIn("No commit list", out)

    def test_stable(self):
        self.assertIsNone(rn.stable_problem(self.text, "0.2.0"))
        self.assertIn("no section", rn.stable_problem(self.text, "9.9.9"))
        self.assertIn("no `### Highlights`", rn.stable_problem(self.text, "0.1.0"))
        out = rn.stable_notes(self.text, "0.2.0")
        self.assertTrue(out.startswith("### Highlights"))
        self.assertIn("### Fixed", out)


if __name__ == "__main__":
    unittest.main()
