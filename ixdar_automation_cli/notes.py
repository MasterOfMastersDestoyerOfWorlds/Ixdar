"""Offline review. Only the viewer may accept or reopen a note."""

import argparse
import datetime
import fcntl
import os
from pathlib import Path
import tempfile

from ixdar_automation_cli.review_binary import Reader, Writer


def review(path, action, note_id=None, message=None):
    path = path.resolve().with_suffix(".dslnotes")
    with Path(str(path) + ".lock").open("a") as lock:
        fcntl.lockf(lock, fcntl.LOCK_EX)
        document = Reader(path.read_bytes()).book()
        notes = document["notes"]
        if action == "list":
            return notes
        matches = [note for note in notes if note["id"] == note_id]
        if len(matches) != 1:
            raise ValueError("Unknown or ambiguous note ID")
        note = matches[0]
        now = datetime.datetime.now(datetime.timezone.utc).isoformat()
        if action == "reply" and message and message.strip():
            note["replies"].append({"time": now, "text": message.strip()})
        elif action == "mark-needs-review" and note["status"] == "OPEN":
            note["status"] = "REVIEW"
            note["history"].append({"time": now, "text": "REVIEW"})
        else:
            raise ValueError("Expected a nonempty reply or an open note")
        with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as temp:
            try:
                temp.write(Writer().book(document))
                temp.flush()
                os.fsync(temp.fileno())
                os.replace(temp.name, path)
            finally:
                Path(temp.name).unlink(missing_ok=True)
        return note


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    for action in ("list", "reply", "mark-needs-review"):
        command = commands.add_parser(action)
        command.add_argument("model", type=Path)
        if action != "list":
            command.add_argument("id")
        if action == "reply":
            command.add_argument("message")
    args = parser.parse_args()
    try:
        result = review(
            args.model,
            args.action,
            getattr(args, "id", None),
            getattr(args, "message", None),
        )
    except (OSError, KeyError, TypeError, ValueError) as error:
        parser.error(str(error))
    for note in result if args.action == "list" else [result]:
        anchor = note["anchor"]
        target = ", ".join(anchor["tags"]) or "General"
        print(f'{note["id"]}  {note["status"]}  {target}')
        print(note["text"])
        if anchor["lines"]:
            print("  DSL lines", ", ".join(map(str, anchor["lines"])))
        for image in note["attachments"]:
            print("  Image", image)
        for reply in note["replies"]:
            print("  Reply", reply["time"], reply["text"])


if __name__ == "__main__":
    main()
