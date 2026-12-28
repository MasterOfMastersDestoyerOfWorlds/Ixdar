from pathlib import Path
import tempfile
import unittest

from ixdar_automation_cli.notes import review
from ixdar_automation_cli.review_binary import Reader, Writer


class OfflineReviewTest(unittest.TestCase):
    def test_human_acceptance_and_evidence(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "part.dslnotes"
            anchor = dict(
                revision="a",
                capture=None,
                camera=None,
                face=2,
                x=1,
                y=1,
                tags=["nose"],
                lines=[3],
            )
            note = dict(
                id="n",
                text="Move",
                status="OPEN",
                history=[],
                replies=[],
                anchor=anchor,
                attachments=[],
            )
            path.write_bytes(
                Writer().book(dict(notes=[note], sources={"a": "x"}, captures=[]))
            )
            review(path, "reply", "n", "fixed")
            review(path, "mark-needs-review", "n")
            baseline = path.read_bytes()
            for action in ("mark-needs-review", "accept"):
                with self.assertRaises(ValueError):
                    review(path, action, "n")
            with self.assertRaises(ValueError):
                review(path, "reply", "missing", "x")
            self.assertEqual(path.read_bytes(), baseline)
            current = review(path, "list")[0]
            self.assertEqual(current["replies"][0]["text"], "fixed")
            self.assertEqual(current["history"][0]["text"], "REVIEW")
            self.assertEqual(current["anchor"], note["anchor"])
            self.assertEqual(Reader(baseline).book()["sources"], {"a": "x"})
            with self.assertRaises(ValueError):
                Reader(baseline[:-1]).book()
