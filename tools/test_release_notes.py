import os
import sys
import tempfile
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



class NotesFolderTest(unittest.TestCase):
    GOOD = "# 0.2.10 - 2026-12-09\n\nCopy a magnet link\n\n### Highlights\n- Short\n\n### Added\n- One\n  - Detail\n- Two\n\n### Fixed\n- Three\n"

    def folder(self, **files):
        d = tempfile.TemporaryDirectory()
        self.addCleanup(d.cleanup)
        for name, text in files.items():
            with open(os.path.join(d.name, name.replace("_", ".") + ".md"), "w", encoding="utf-8") as f:
                f.write(text)
        return d.name

    def test_newest_is_by_number_and_join_reads_as_a_changelog(self):
        d = self.folder(**{"0_2_9": "# 0.2.9 - 2026-12-08\n\nOlder\n\n### Fixed\n- A\n", "0_2_10": self.GOOD})
        self.assertEqual([v for v, _ in rn.release_files(d)], ["0.2.10", "0.2.9"])
        joined = rn.join(d)
        self.assertTrue(joined.startswith("# Changelog\n\n## [0.2.10] - 2026-12-09\n\nCopy a magnet link\n"))
        self.assertEqual(list(rn.sections(joined)), ["0.2.10", "0.2.9"])
        self.assertEqual(rn.folder_problems(d, "0.2.10"), [])
        self.assertIn("no notes for 0.3.0", rn.folder_problems(d, "0.3.0")[0])

    def test_notes_start_with_highlights_or_the_summary(self):
        d = self.folder(**{"0_2_9": "# 0.2.9 - 2026-12-08\n\nOlder\n\n### Fixed\n- A\n", "0_2_10": self.GOOD})
        dev = rn.folder_notes(d, "0.2.10", ["abc1234def Add it"])
        self.assertTrue(dev.startswith("## Highlights\n- Short\n\n### Added\n- One\n"), dev)
        self.assertIn("## Changes in this build\n- Add it (`abc1234`)", dev)
        self.assertEqual(dev.count(rn.END_MARKER), 1)
        self.assertEqual(rn.folder_notes(d, "0.2.9"), "## Highlights\n- Older\n\n### Fixed\n- A\n\n" + rn.END_MARKER + "\n")

    def test_problems(self):
        def bad(old, new, version="0.2.10"):
            text = self.GOOD.replace(old, new)
            self.assertNotEqual(text, self.GOOD)
            return " / ".join(rn.file_problems(version, text))
        self.assertEqual(rn.file_problems("0.2.10", self.GOOD), [])
        self.assertIn("file name says", bad("# 0.2.10", "# 0.2.11"))
        self.assertIn("not a date", bad("12-09", "13-09"))
        self.assertIn("must be the summary", bad("Copy a magnet link\n\n", ""))
        self.assertIn("at most 100", bad("Copy", "Copy" * 30))
        self.assertIn("unknown heading", bad("### Fixed", "### Bugs"))
        self.assertIn("4 highlights", bad("- Short\n", "- Short\n" * 4))
        self.assertIn("at most 140", bad("- Short", "- " + "x" * 141))
        self.assertIn("4 changes need", bad("### Highlights\n- Short\n\n### Added\n", "### Added\n- Zero\n"))
        self.assertIn("no changes", " ".join(rn.file_problems("0.1.0", "# 0.1.0 - 2026-12-01\n\nHello\n")))


if __name__ == "__main__":
    unittest.main()
