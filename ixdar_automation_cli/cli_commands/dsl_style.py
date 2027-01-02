"""Format and lint model source without starting a viewer."""

import subprocess
import sys
from pathlib import Path
from typing import Annotated

from ..cli_registry import CliCommandResult, CliOption, cli_command
from ..dsl_style import diagnostics, layout


def sources(path, changed):
    if changed:
        root = Path(__file__).resolve().parents[2]
        def git(*args):
            return subprocess.check_output(["git", *args], cwd=root).decode().split("\0")
        for ref in ("master", "origin/master"):
            try:
                base = subprocess.check_output(
                    ["git", "merge-base", ref, "HEAD"], cwd=root, stderr=subprocess.DEVNULL, text=True
                ).strip()
                break
            except subprocess.CalledProcessError:
                continue
        else:
            base = None
        if base:
            names = set(git("diff", base, "--name-only", "-z", "--diff-filter=ACMR", "--", "*.dsl"))
        else:
            # A shallow checkout may have no common ancestor available.
            names = set(git("ls-files", "-z", "--", "*.dsl"))
        names.update(git("ls-files", "-z", "--others", "--exclude-standard", "--", "*.dsl"))
        paths = [root / name for name in sorted(names) if name and (root / name).is_file()]
    elif path == "-":
        yield "-", sys.stdin.read()
        return
    else:
        file = Path(path)
        paths = sorted(file.rglob("*.dsl")) if file.is_dir() else [file]
        if not paths or any(p.suffix != ".dsl" for p in paths):
            raise ValueError("Expected a .dsl file or directory containing DSL files")
    for file in paths:
        yield file, file.read_bytes().decode("utf-8")


@cli_command(name="dsl-format")
def dsl_format(path: Annotated[str, CliOption(positional=True)], write: bool=False, check: bool=False) -> CliCommandResult:
    """Format a DSL file, directory or stdin (-). Default output is formatted source.

    :param path: File, directory or - for stdin.
    :param write: Update files whose formatting differs.
    :param check: Exit nonzero for differences without writing.
    """
    if write and check or write and path == "-":
        return CliCommandResult("Choose --write for files or --check alone.", exit_code=2)
    try:
        files = list(sources(path, False))
        if not (write or check) and len(files) != 1:
            raise ValueError("Specify --check or --write for multiple files")
        updates = {}
        for file, source in files:
            try:
                formatted = layout(source)
            except ValueError as error:
                raise ValueError(f"{file}:{error}") from error
            if not (write or check):
                return CliCommandResult(formatted.removesuffix("\n"))
            if formatted != source:
                updates[file] = formatted
        if write:
            for file, text in updates.items():
                file.write_bytes(text.encode("utf-8"))
        return CliCommandResult({"files":len(files),"changed":list(map(str,updates))}, exit_code=int(check and bool(updates)))
    except (ValueError, OSError, UnicodeError) as error:
        return CliCommandResult(str(error),exit_code=2)


@cli_command(name="dsl-lint")
def dsl_lint(path: Annotated[str, CliOption(positional=True)]="", check: bool=False, changed: bool=False) -> CliCommandResult:
    """Report DSL diagnostics as JSON. Errors fail verification and modelling warnings are advisory.

    :param path: A .dsl file, directory or - for stdin.
    :param check: Include format differences as errors.
    :param changed: Check DSL changes since the merge base with master and new files. Check all DSL files if no base is available.
    """
    if bool(path) == changed:
        return CliCommandResult("Supply a path or --changed.",exit_code=2)
    findings = []
    try:
        for file, source in sources(path, changed):
            findings.extend(diagnostics(source,file,check))
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        return CliCommandResult(str(error),exit_code=2)
    return CliCommandResult({"diagnostics":findings},exit_code=int(any(item["severity"]=="error" for item in findings)))
