"""The Ixdar checkout a command acts on, and the one way to run Maven against it.

Every path the CLI builds starts at :func:`checkout_root`, and every Maven invocation goes through
:func:`run_maven` (or :func:`maven_executable` for a process that outlives the call), so the
executable is found on ``PATH`` the same way on every platform: ``mvn`` on Linux and macOS,
``mvn.cmd`` on Windows.
"""

import os
import shutil
import subprocess
import sys

PACKAGE_ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), ".."))
MODULE_DIRECTORY = "ixdar-app"
POM_FILE = "pom.xml"
MAVEN_FAILURE_TAIL_LINES = 25
GIT_ENTRY = ".git"
WORKTREES_DIRECTORY = tuple(os.path.join(root, "worktrees") for root in (".ixd", ".claude"))


def _is_ixdar_checkout(directory: str) -> bool:
    """Whether a directory is the root of an Ixdar checkout: ``pom.xml`` beside ``ixdar-app``."""
    return (os.path.isfile(os.path.join(directory, POM_FILE))
            and os.path.isdir(os.path.join(directory, MODULE_DIRECTORY)))


def _is_git_checkout(directory: str) -> bool:
    """Whether a directory is a repository's root: it holds ``.git``, a file in a linked worktree."""
    return os.path.exists(os.path.join(directory, GIT_ENTRY))


def _nearest_ancestor(holds) -> str:
    """The working directory or its nearest ancestor for which ``holds`` is true, or ``""``."""
    current = os.path.abspath(os.getcwd())
    while True:
        if holds(current):
            return current
        parent = os.path.dirname(current)
        if parent == current:
            return ""
        current = parent


def workspace_root() -> str:
    """The checkout the working directory sits in, Ixdar's or another repository's.

    It is what VS Code opens as the workspace, so its ``.vscode/launch.json`` is the one F5 runs and
    its root is ``${workspaceFolder}``. From a cromwell_movie worktree that is the worktree, not Ixdar.

    :return: The nearest ancestor holding ``.git`` (a linked worktree holds a file of that name),
        or :func:`checkout_root` when the working directory is in no repository.
    """
    return _nearest_ancestor(_is_git_checkout) or checkout_root()


def checkout_root() -> str:
    """The Ixdar checkout this call belongs to, so parallel worktrees never share a scene or a build.

    The working directory wins over the installed package, which is what makes a globally
    installed CLI still talk to the worktree it is invoked from. From another repository's linked
    worktree (a film ticket's ``cromwell_movie/.claude/worktrees/<ticket>``) the Ixdar worktree of
    the same name is the checkout, as ``ixd wt`` pairs a ticket's worktrees.

    :return: Absolute path to the nearest ancestor of the working directory holding ``pom.xml``
        and ``ixdar-app``; else the Ixdar worktree named like the working directory's worktree;
        else the checkout this package lives in.
    """
    return _nearest_ancestor(_is_ixdar_checkout) or _paired_ixdar_worktree() or PACKAGE_ROOT


def _paired_ixdar_worktree() -> str:
    """The Ixdar worktree named like the linked worktree holding the working directory, or ``""``.

    :return: ``<Ixdar main checkout>/.claude/worktrees/<name>`` when the working directory is in a
        worktree ``<repo>/.claude/worktrees/<name>`` and that Ixdar worktree exists.
    """
    workspace = _nearest_ancestor(_is_git_checkout)
    if not workspace or not os.path.dirname(workspace).endswith(WORKTREES_DIRECTORY):
        return ""
    ixdar_main = PACKAGE_ROOT
    if os.path.dirname(PACKAGE_ROOT).endswith(WORKTREES_DIRECTORY):
        ixdar_main = os.path.dirname(os.path.dirname(os.path.dirname(PACKAGE_ROOT)))
    for directory in WORKTREES_DIRECTORY:
        paired = os.path.join(ixdar_main, directory, os.path.basename(workspace))
        if _is_ixdar_checkout(paired):
            return paired
    return ""


def dsl_path(path: str) -> str:
    """A file path as the DSL string parser reads it: forward slashes, since a backslash starts an escape.

    :param path: a path as the operating system writes it
    :return: the same path with every backslash turned into a forward slash
    """
    return path.replace("\\", "/")


def maven_executable() -> str:
    """Find Maven on ``PATH``, honouring Windows' ``PATHEXT`` so ``mvn.cmd`` is found there.

    :return: Absolute path to the Maven launcher.
    :raises FileNotFoundError: When no ``mvn`` is on ``PATH``.
    """
    executable = shutil.which("mvn")
    if not executable:
        raise FileNotFoundError("mvn is not on PATH; install Maven and put its bin directory on PATH")
    return executable


def run_maven(args: list[str], description: str, cwd: str = "", echo: bool = False,
              check: bool = True, env: dict | None = None,
              timeout: float | None = None) -> subprocess.CompletedProcess:
    """Run Maven in the checkout, announcing the step on stderr so the CLI's JSON stdout stays clean.

    :param args: Maven arguments after the executable.
    :param description: Step name, printed before the run and named in a failure.
    :param cwd: Working directory; empty uses :func:`checkout_root`.
    :param echo: Stream the combined output to stderr line by line as Maven prints it, for a long
        build a person watches; the result's ``stdout`` then holds both streams and ``timeout``
        is not applied.
    :param check: Raise when Maven exits non-zero.
    :param env: Environment for Maven; ``None`` inherits this process's.
    :param timeout: Seconds before a captured run is killed.
    :return: The completed run, its output captured as text.
    :raises RuntimeError: With ``check``, when Maven fails, carrying the last
        :data:`MAVEN_FAILURE_TAIL_LINES` lines of its output.
    """
    print(f"{description}...", file=sys.stderr)
    command = [maven_executable(), *args]
    directory = cwd or checkout_root()
    if echo:
        lines: list[str] = []
        with subprocess.Popen(command, cwd=directory, env=env, stdout=subprocess.PIPE,
                              stderr=subprocess.STDOUT, text=True, errors="replace") as process:
            for line in process.stdout:
                print(line, end="", file=sys.stderr)
                lines.append(line)
        completed = subprocess.CompletedProcess(command, process.returncode, "".join(lines), "")
    else:
        completed = subprocess.run(command, cwd=directory, env=env, capture_output=True, text=True,
                                   timeout=timeout)
    if check and completed.returncode != 0:
        tail = (completed.stdout + completed.stderr).strip().splitlines()[-MAVEN_FAILURE_TAIL_LINES:]
        raise RuntimeError(f"{description} failed (maven exit {completed.returncode}):\n"
                           + "\n".join(tail))
    return completed
