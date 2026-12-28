"""Run a checkout's scene JVMs on another machine when the checkout says so.

``ixd wt new`` writes ``tmp/scene-host.json`` (``{"host": "user@machine", "directory":
"ixd-scenes/<worktree>"}``) into a worktree when the machine's ``ixd setup --scene-host`` names a
host. Every ixdar-cli command that starts, drives, screenshots or stops a scene then works on a JVM
on that host with nothing else changed: the build is shipped there (delta copies after the first),
the JVM runs under a supervisor that kills it when its ssh session dies, its output streams back
into the usual local log, its automation port is tunnelled to the same local port, path arguments
are mapped onto the host's copy of the checkout, and what the scene writes under ``tmp/`` or the
module resources is copied back after every command that can write. An unreachable host is a
refusal, never a local run.

Copies go over rsync where this machine has it. Where it has none (Windows), each side lists the
selected files' sizes and modification times, and only the files that differ travel, as a ``tar``
stream over the same ssh; the receiving tar keeps the modification times, so the next listing
matches. A file a launch names outside the checkout, the jars and the data root (a DSL in another
repository) is shipped under the host copy's ``external/`` folder, keyed by its absolute path.

The host is a macOS machine: the classpath carries the ``macos-aarch64`` profile's LWJGL natives
(and no MKL, so the solver falls back to Accelerate or EJML there) and the JVM gets
``-XstartOnFirstThread``. Headless scenes need no GUI session; ``launchctl asuser``, which a
windowed one would need, requires root, so remote checkouts refuse windowed launches.
"""

import hashlib
import glob
import json
import os
import posixpath
import re
import shlex
import shutil
import signal
import subprocess
import sys
import tempfile
import time
from pathlib import Path

from .build_state import BUILD_OUTPUTS, CLASSPATH_FILE, REPO_DIR, RESOURCES_INPUT
from .checkout import MODULE_DIRECTORY, POM_FILE, checkout_root, run_maven
from .cli_commands.sculpt_dsl import snapshot_assets

SCENE_HOST_FILE = os.path.join("tmp", "scene-host.json")
DEFAULT_REMOTE_PARENT = "ixd-scenes"
# Shared by every worktree on the host: a jar is immutable at its version, so one copy serves all.
REMOTE_JARS_DIRECTORY = posixpath.join(DEFAULT_REMOTE_PARENT, "m2")
LOCAL_JARS_DIRECTORY = os.path.join(os.path.expanduser("~"), ".m2", "repository")
CLASSPATH_INPUT = os.path.relpath(CLASSPATH_FILE, REPO_DIR)
MAC_CLASSPATH_INPUT = os.path.join(MODULE_DIRECTORY, "target", "CP-macos-arm64")
MAC_PROFILES = "!linux,!windows,macos-aarch64"
# The reactor sibling a launch replaces with this checkout's annotations/target/classes.
REACTOR_ANNOTATIONS_JAR = os.path.join("IXDAR", "annotations") + os.sep
REMOTE_PROFILER_LINK = posixpath.join(".profiler", "libasyncProfiler")
CLASSPATH_FLAGS = ("-cp", "-classpath", "--class-path")
AGENT_PATH_FLAG = "-agentpath:"
JAVA_AGENT_FLAG = "-javaagent:"
AGENT_OUTPUT_OPTION = re.compile(r"(?:^|,)(?:dest)?file=([^,]+)")
FIRST_THREAD_FLAG = "-XstartOnFirstThread"
DATA_ROOT_VARIABLE = "IXDAR_DATA_ROOT"
RECORD_DIRECTORY = posixpath.join("tmp", "automation")
SSH_FAILURE = 255
SSH_TIMEOUT_SECONDS = 60
SSH_OPTIONS = (
    "-o", "BatchMode=yes",
    "-o", "ConnectTimeout=10",
    "-o", "ServerAliveInterval=15",
    "-o", "ServerAliveCountMax=4",
    "-o", "LogLevel=ERROR",
)
# Files the scene reads from the checkout besides its classpath: the poms mark the checkout root
# for AutomationPortFile, and the resources hold the shaders scenes hot-reload by relative path.
SHIPPED_PATHS = (*BUILD_OUTPUTS, RESOURCES_INPUT, POM_FILE, os.path.join(MODULE_DIRECTORY, POM_FILE))
# Where a scene writes: copied back after every command that can write, the records aside.
PULLED_PATHS = ("tmp", RESOURCES_INPUT)
PULL_EXCLUDED = "/" + RECORD_DIRECTORY + "/"
# Files outside every mapped root, keyed by their absolute local path (drive letter as a folder).
EXTERNAL_DIRECTORY = "external"
CASE_INSENSITIVE_PATHS = os.name == "nt"
# Prints "size<TAB>mtime<TAB>path" for every file below each argument, relative to the first one;
# perl is on every macOS and Linux host, where stat flags differ between BSD and GNU.
REMOTE_LISTING = """cd "$1" 2>/dev/null || exit 0
shift
exec perl -MFile::Find -e '
for my $top (@ARGV) {
  next unless -e $top;
  find({no_chdir => 1, wanted => sub {
    return unless -f $_;
    my @s = stat(_);
    (my $name = $_) =~ s{^\\./}{};
    print "$s[7]\\t$s[9]\\t$name\\n";
  }}, $top);
}' "$@"
"""
# Reads "md5<TAB>mtime<TAB>path" lines: a file whose content matches takes the local mtime, so the
# next listing agrees, and the path of every file that differs is printed. A rebuild rewrites every
# class with a new mtime, mostly with the same bytes, so content decides what travels.
REMOTE_RECONCILE = """cd "$1" || exit 1
exec perl -MDigest::MD5 -e '
while (my $line = <STDIN>) {
  chomp $line;
  my ($sum, $mtime, $name) = split /\\t/, $line, 3;
  my $same = 0;
  if (open my $handle, "<", $name) {
    binmode $handle;
    $same = Digest::MD5->new->addfile($handle)->hexdigest eq $sum;
    close $handle;
  }
  if ($same) { utime $mtime, $mtime, $name; } else { print "$name\\n"; }
}'
"""
REMOTE_UNPACK ='mkdir -p "$1" && cd "$1" && exec tar -xf -'
REMOTE_PACK = 'cd "$1" && exec tar -cf - -T -'
REMOTE_DELETE = 'cd "$1" || exit 0\nwhile IFS= read -r name; do rm -f -- "$name"; done'
MEGABYTE = 1 << 20
LISTING_ARGUMENT_LIMIT = 8000
# Windows: the ssh session carrying a scene has no console and leaves the caller's process group,
# so a kept-alive scene outlives the command that started it.
WINDOWS_DETACHED = (getattr(subprocess, "DETACHED_PROCESS", 0x00000008)
                    | getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0x00000200))

SUPERVISOR_FILE = ".ixd-scene-supervisor.sh"
# Run once before each launch: the checkout's folder, the supervisor script, the profiler link the
# launch entries load, and the two roots paths map onto, $HOME and the host's data root.
REMOTE_PREPARE = """set -e
root="$HOME/$1"
mkdir -p "$root/tmp/automation" "$root/tmp/profiles" "$root/.profiler" "$HOME/$2"
printf '%s' "$3" > "$root/$4"
for library in /opt/homebrew/lib/libasyncProfiler.dylib /usr/local/lib/libasyncProfiler.dylib; do
  if [ -e "$library" ]; then ln -sfn "$library" "$root/.profiler/libasyncProfiler"; break; fi
done
printf '%s\\n%s\\n' "$HOME" "${IXDAR_DATA_ROOT:-$HOME}"
"""

# The scene's parent on the host: it refuses a port something there already holds (the tunnel
# would reach that instead), records the JVM's pid for a forced stop, and kills the JVM once the
# ssh session that carries its log and tunnel is gone, which reparents this shell to launchd.
REMOTE_SUPERVISOR = """cd "$1" || exit 1
pid_file=$2
port=$3
shift 3
exec 2>&1
if lsof -nP -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1; then
  echo "scene host: port $port is already taken there; run the command again for another"
  exit 75
fi
"$@" &
scene=$!
echo "$scene" > "$pid_file"
trap 'kill "$scene" 2>/dev/null' HUP INT TERM
while kill -0 "$scene" 2>/dev/null; do
  if [ "$(ps -o ppid= -p $$ | tr -d ' ')" = 1 ]; then kill "$scene" 2>/dev/null; fi
  sleep 2
done
wait "$scene"
status=$?
rm -f "$pid_file"
exit $status
"""


class SceneHostError(RuntimeError):
    """The scene host could not be reached or refused a step; never answered by running locally."""


def local_data_root() -> str:
    """This machine's data root, by MeshLoader's rule: ``IXDAR_DATA_ROOT``, else the home directory.

    :return: Absolute path.
    """
    return os.path.abspath(os.environ.get(DATA_ROOT_VARIABLE) or os.path.expanduser("~"))


def _under(path: str, root: str) -> bool:
    """Whether a path is a root or lies inside it.

    :param path: Absolute path.
    :param root: Absolute directory.
    :return: True when ``path`` is ``root`` or below it.
    """
    path, root = (os.path.normcase(os.path.normpath(each)) for each in (path, root))
    return path == root or path.startswith(root.rstrip(os.sep) + os.sep)


def local_listing(base: str, paths: list[str]) -> dict[str, tuple[int, int]]:
    """Size and whole-second modification time of every file below the given paths.

    :param base: Directory the paths are relative to.
    :param paths: Relative files or directories; missing ones are skipped.
    :return: ``{posix relative path: (size, mtime)}``.
    """
    listing: dict[str, tuple[int, int]] = {}

    def add(full: str) -> None:
        try:
            status = os.stat(full)
        except OSError:
            return  # a dangling link, such as a latest-<scene>.log whose run is gone
        listing[os.path.relpath(full, base).replace(os.sep, "/")] = (status.st_size,
                                                                     int(status.st_mtime))

    for path in paths:
        full = os.path.join(base, path)
        if os.path.isfile(full):
            add(full)
        for directory, _subdirectories, files in os.walk(full):
            for name in files:
                add(os.path.join(directory, name))
    return listing


def parse_listing(text: str) -> dict[str, tuple[int, int]]:
    """Read :data:`REMOTE_LISTING`'s output.

    :param text: Its standard output.
    :return: ``{posix relative path: (size, mtime)}``.
    """
    listing = {}
    for line in text.splitlines():
        size, mtime, name = line.split("\t", 2)
        listing[name] = (int(size), int(mtime))
    return listing


def use_rsync() -> bool:
    """Whether copies go over rsync: where it is installed, outside Windows (whose ports want
    ``/cygdrive`` paths); everywhere else the listing-and-tar transport carries them.

    :return: True to use rsync.
    """
    return os.name != "nt" and shutil.which("rsync") is not None


def _md5(path: str) -> str:
    """The MD5 of a file's bytes, as :data:`REMOTE_RECONCILE` computes it on the host.

    :param path: Local file.
    :return: Hex digest.
    """
    digest = hashlib.md5()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(MEGABYTE), b""):
            digest.update(block)
    return digest.hexdigest()


def _name_file(names: list[str]) -> str:
    """Write a tar ``-T`` name list to a temporary file.

    :param names: Posix relative paths.
    :return: The file's path; the caller removes it.
    """
    handle, path = tempfile.mkstemp(prefix="ixd-scene-names-", suffix=".txt")
    with os.fdopen(handle, "w", encoding="utf-8", newline="\n") as listing:
        listing.write("".join(name + "\n" for name in names))
    return path


def external_relative(path: str) -> str:
    """Where a file outside every mapped root lives below the host copy's ``external/`` folder.

    :param path: Absolute local path.
    :return: A posix path relative to ``external/``: the drive letter, if any, then the rest.
    """
    drive, rest = os.path.splitdrive(os.path.abspath(path))
    parts = [part for part in rest.replace("\\", "/").split("/") if part]
    return posixpath.join(*([drive.rstrip(":")] if drive else []), *parts)


def rsync_filters(paths: list[str]) -> list[str]:
    """The rsync filter rules that transfer exactly these checkout-relative paths, files or trees.

    macOS's openrsync rejects the ``/./`` marker of ``--relative``, so a selection is expressed as
    include rules on the checkout root instead: every parent directory, then the path itself and
    everything below it, then an exclude of the rest. Excluded files are never deleted.

    :param paths: Paths relative to the checkout root.
    :return: ``--include``/``--exclude`` arguments.
    """
    rules: list[str] = []
    for path in paths:
        parts = path.strip(os.sep).split(os.sep)
        for depth in range(1, len(parts)):
            rule = "--include=/" + "/".join(parts[:depth]) + "/"
            if rule not in rules:
                rules.append(rule)
        rules.extend(["--include=/" + "/".join(parts), "--include=/" + "/".join(parts) + "/***"])
    return rules + ["--exclude=*"]


class SceneHost:
    """The machine a checkout's scenes run on, and the mapping between its copy and this one."""

    def __init__(self, host: str, directory: str, root: str, remote_home: str = "",
                 remote_data_root: str = ""):
        """Name the host and the folder under its home that mirrors this checkout.

        :param host: ``user@machine`` as ssh takes it.
        :param directory: The mirror's path relative to the host's home.
        :param root: This checkout's root.
        :param remote_home: The host's home directory, once :meth:`prepare` has asked.
        :param remote_data_root: The host's data root, once :meth:`prepare` has asked.
        """
        self.host = host
        self.directory = directory
        self.root = root
        self.remote_home = remote_home
        self.remote_data_root = remote_data_root

    @property
    def remote_root(self) -> str:
        """The host's copy of this checkout, as an absolute path there."""
        return posixpath.join(self.remote_home, self.directory)

    @property
    def remote_jars(self) -> str:
        """The host's shared copy of the dependency jars, laid out as ``~/.m2/repository`` is."""
        return posixpath.join(self.remote_home, REMOTE_JARS_DIRECTORY)

    @classmethod
    def from_record(cls, record: dict, root: str = "") -> "SceneHost":
        """Rebuild the host a scene record names, with the roots its launch learned.

        :param record: A ``tmp/automation/<pid>.json`` record carrying ``host``.
        :param root: Checkout root; empty uses :func:`checkout_root`.
        :return: The host, ready to map paths without asking it anything.
        """
        root = root or checkout_root()
        if Path(root).parent.name == "worktrees":
            configured = scene_host(root)
            if not configured or (record["host"], record["remoteDirectory"]) != (configured.host, configured.directory):
                raise SceneHostError("The session does not match this checkout's scene host. Check tmp/scene-host.json.")
        return cls(record["host"], record["remoteDirectory"], root,
                   record["remoteHome"], record["remoteDataRoot"])

    def ssh_command(self, script: str, *arguments: str, compress: bool = False) -> list[str]:
        """The ssh argv that runs a shell script on the host.

        :param script: ``sh`` script text.
        :param arguments: Its positional arguments.
        :param compress: Compress the session, for a tar stream of class files.
        :return: The argv.
        """
        remote = " ".join(shlex.quote(part) for part in ("sh", "-c", script, "sh", *arguments))
        return ["ssh", *SSH_OPTIONS, *(["-C"] if compress else []), self.host, remote]

    def ssh(self, script: str, *arguments: str, stdin: str = "") -> str:
        """Run a shell script on the host and return its output.

        :param script: ``sh`` script text.
        :param arguments: Its positional arguments.
        :param stdin: Text the script reads on standard input; empty gives it none.
        :return: Standard output.
        :raises SceneHostError: When ssh cannot reach the host or the script fails, with the reason.
        """
        # Bytes, not text: a Windows text pipe would end every input line with \r\n.
        feed = {"input": stdin.encode("utf-8")} if stdin else {"stdin": subprocess.DEVNULL}
        try:
            completed = subprocess.run(self.ssh_command(script, *arguments), capture_output=True,
                                       timeout=SSH_TIMEOUT_SECONDS, **feed)
        except subprocess.TimeoutExpired as expired:
            raise SceneHostError(f"scene host {self.host} did not answer within "
                                 f"{SSH_TIMEOUT_SECONDS} s; nothing was run locally instead") from expired
        for stream in ("stdout", "stderr"):
            value = getattr(completed, stream)
            if isinstance(value, bytes):
                setattr(completed, stream, value.decode("utf-8", errors="replace"))
        if completed.returncode == SSH_FAILURE:
            raise SceneHostError(f"scene host {self.host} (tmp/scene-host.json) is unreachable: "
                                 f"{completed.stderr.strip() or 'ssh failed'}; nothing was run "
                                 "locally instead")
        if completed.returncode != 0:
            raise SceneHostError(f"scene host {self.host} refused: "
                                 f"{(completed.stderr or completed.stdout).strip()}")
        return completed.stdout

    def rsync(self, *arguments: str) -> None:
        """Run rsync over the same ssh options.

        :param arguments: rsync arguments after the shell option.
        :raises SceneHostError: When the copy fails, with rsync's message.
        """
        command = ["rsync", "-a", "-e", " ".join(("ssh", *SSH_OPTIONS)), *arguments]
        completed = subprocess.run(command, capture_output=True, text=True)
        if completed.returncode != 0:
            raise SceneHostError(f"copying to or from scene host {self.host} failed: "
                                 f"{(completed.stderr or completed.stdout).strip()}")

    def remote_listing(self, remote_base: str, paths: list[str]) -> dict[str, tuple[int, int]]:
        """Size and modification time of every file below the given paths of a host directory.

        :param remote_base: Absolute directory on the host.
        :param paths: Relative files or directories; missing ones are skipped.
        :return: ``{posix relative path: (size, mtime)}``.
        """
        return parse_listing(self.ssh(REMOTE_LISTING, remote_base, *paths))

    def send(self, base: str, paths: list[str], remote_base: str, delete: bool = False,
             size_only: bool = False) -> None:
        """Make the host's copy of the given paths below a directory match this machine's.

        :param base: Local directory the paths are relative to.
        :param paths: Relative files or directories.
        :param remote_base: The host directory that mirrors ``base``.
        :param delete: Remove host files below the paths that are gone here.
        :param size_only: Treat a file of the same size as current (a versioned jar never changes).
        :raises SceneHostError: When the copy fails.
        """
        if not paths:
            return
        started = time.monotonic()
        sources = any(path.endswith((".dsl", ".glsl")) for path in paths)
        if use_rsync():
            self.rsync(*(["--checksum"] if sources else []), *(["--delete"] if delete else []), *(["--size-only"] if size_only else []),
                       *rsync_filters(paths), base + os.sep, f"{self.host}:{remote_base}/")
            print(f"  rsync to {remote_base} in {time.monotonic() - started:.1f} s", file=sys.stderr)
            return
        posix_paths = [path.replace(os.sep, "/") for path in paths]
        local = local_listing(base, paths)
        # Hundreds of jar paths would overrun Windows' command line; list the whole folder then.
        scope = posix_paths if sum(len(path) + 3 for path in posix_paths) < LISTING_ARGUMENT_LIMIT \
            else ["."]
        remote = self.remote_listing(remote_base, scope)
        changed = [name for name, (size, _mtime) in local.items()
                   if name not in remote or remote[name][0] != size]
        touched = [name for name, (size, mtime) in local.items() if not size_only
                   and name in remote and remote[name][0] == size and (sources or remote[name][1] != mtime)]
        if touched:
            changed += self.ssh(REMOTE_RECONCILE, remote_base, stdin="".join(
                f"{_md5(os.path.join(base, name))}\t{local[name][1]}\t{name}\n"
                for name in touched)).splitlines()
        stale = [name for name in remote if name not in local and any(
            name == path or name.startswith(path + "/") for path in posix_paths)] if delete else []
        if stale:
            self.ssh(REMOTE_DELETE, remote_base, stdin="".join(name + "\n" for name in stale))
        if changed:
            names = _name_file(changed)
            try:
                with subprocess.Popen(["tar", "-cf", "-", "-T", names], cwd=base,
                                      stdout=subprocess.PIPE) as pack:
                    unpack = subprocess.run(self.ssh_command(REMOTE_UNPACK, remote_base,
                                                             compress=True),
                                            stdin=pack.stdout, capture_output=True)
            finally:
                os.remove(names)
            if pack.returncode != 0 or unpack.returncode != 0:
                raise SceneHostError(f"copying to scene host {self.host} failed: "
                                     f"{unpack.stderr.decode(errors='replace').strip()}")
        sent = sum(local[name][0] for name in changed)
        print(f"  sent {len(changed)} of {len(local)} files ({sent / MEGABYTE:.1f} MB) to "
              f"{remote_base}, {len(touched)} rebuilt ones compared by content, removed "
              f"{len(stale)}, in {time.monotonic() - started:.1f} s", file=sys.stderr)

    def receive(self, paths: list[str]) -> None:
        """Copy files the host has newer, or this checkout lacks, below the given checkout paths.

        Only files newer on the host replace local ones, so a local edit made since the launch
        survives; the scene records under ``tmp/automation`` stay where they are.

        :param paths: Paths relative to the checkout root.
        :raises SceneHostError: When the copy fails.
        """
        if use_rsync():
            self.rsync("--update", f"--exclude={PULL_EXCLUDED}", "--exclude=*.dsl", "--exclude=*.glsl",
                       "--exclude=/tmp/scene-host.json", *rsync_filters(paths),
                       f"{self.host}:{self.remote_root}/", self.root + os.sep)
            return
        remote = self.remote_listing(self.remote_root, [path.replace(os.sep, "/") for path in paths])
        local = local_listing(self.root, paths)
        wanted = [name for name, (size, mtime) in remote.items()
                  if not ("/" + name).startswith(PULL_EXCLUDED)
                  and not name.lower().endswith((".dsl", ".glsl")) and name != "tmp/scene-host.json"
                  and (name not in local or mtime > local[name][1]
                       or (mtime == local[name][1] and size != local[name][0]))]
        if not wanted:
            return
        names = _name_file(wanted)
        try:
            with open(names, "rb") as listing, \
                    subprocess.Popen(self.ssh_command(REMOTE_PACK, self.remote_root), stdin=listing,
                                     stdout=subprocess.PIPE, stderr=subprocess.DEVNULL) as pack:
                unpack = subprocess.run(["tar", "-xf", "-"], cwd=self.root, stdin=pack.stdout,
                                        capture_output=True)
        finally:
            os.remove(names)
        if pack.returncode != 0 or unpack.returncode != 0:
            raise SceneHostError(f"copying back from scene host {self.host} failed: "
                                 f"{unpack.stderr.decode(errors='replace').strip()}")

    def prepare(self) -> None:
        """Reach the host, create the checkout's folder and profiler link, and learn its roots.

        :raises SceneHostError: When the host is unreachable.
        """
        lines = self.ssh(REMOTE_PREPARE, self.directory, REMOTE_JARS_DIRECTORY, REMOTE_SUPERVISOR,
                         SUPERVISOR_FILE).splitlines()
        self.remote_home, self.remote_data_root = lines[0], lines[1]

    def mac_classpath(self) -> list[str]:
        """The dependency jars a macOS JVM needs, from the ``macos-aarch64`` profile's resolution.

        Resolved once per build: it is refreshed whenever ixdar-app's compile has rewritten the
        Linux classpath file since. The reactor's own annotations jar is left out, since a launch
        puts this checkout's ``annotations/target/classes`` in its place.

        :return: Local jar paths, in classpath order.
        :raises SceneHostError: When a jar lies outside ``~/.m2/repository``.
        """
        mac_classpath = os.path.join(self.root, MAC_CLASSPATH_INPUT)
        if (not os.path.exists(mac_classpath) or os.path.getmtime(mac_classpath)
                < os.path.getmtime(os.path.join(self.root, CLASSPATH_INPUT))):
            run_maven(["-q", "dependency:build-classpath", "-P", MAC_PROFILES,
                       "-Dmdep.outputFile=" + os.path.relpath(MAC_CLASSPATH_INPUT, MODULE_DIRECTORY)],
                      "Resolving the macOS classpath for the scene host", cwd=self.root)
        with open(mac_classpath, encoding="utf-8") as handle:
            entries = [entry for entry in handle.read().strip().split(os.pathsep) if entry]
        jars = []
        for entry in entries:
            if not _under(entry, LOCAL_JARS_DIRECTORY):
                raise SceneHostError(f"classpath entry {entry} is outside {LOCAL_JARS_DIRECTORY}, "
                                     "so it cannot be shipped to the scene host")
            if os.path.relpath(entry, LOCAL_JARS_DIRECTORY).startswith(REACTOR_ANNOTATIONS_JAR):
                continue
            jars.append(entry)
        return jars

    def source_copy(self, path: str) -> bool:
        """Sources in sibling projects need a private mirror even below the default data root."""
        return path.lower().endswith((".dsl", ".glsl")) and not _under(path, self.root)

    def remote_path(self, path: str) -> str:
        """Map one absolute local path onto the host, or refuse a path the host has no copy of.

        An existing file outside the checkout, the jars and the data root maps to the host copy's
        ``external/`` folder, where :meth:`ship` and :meth:`push` put it.

        :param path: Absolute local path.
        :return: The host's path for it.
        :raises SceneHostError: When the path is outside the checkout, the jars and the data root
            and names nothing here that could be shipped.
        """
        if self.source_copy(path):
            return posixpath.join(self.remote_root, EXTERNAL_DIRECTORY, external_relative(path))
        for local, remote in ((self.root, self.remote_root),
                              (LOCAL_JARS_DIRECTORY, self.remote_jars),
                              (local_data_root(), self.remote_data_root)):
            if _under(path, local):
                relative = os.path.relpath(path, local)
                return remote if relative == os.curdir else posixpath.join(
                    remote, *relative.split(os.sep))
        if os.path.exists(path):
            return posixpath.join(self.remote_root, EXTERNAL_DIRECTORY, external_relative(path))
        raise SceneHostError(f"{path} is outside this checkout and the data root "
                             f"({local_data_root()}), so scene host {self.host} has no copy of it")

    def external(self, path: str) -> bool:
        """Whether a path is an existing local file the host only has under ``external/``.

        :param path: Absolute local path.
        :return: True when it lies outside the checkout, the jars and the data root and exists.
        """
        return (os.path.isabs(path) and os.path.exists(path)
                and (self.source_copy(path) or not any(_under(path, root) for root in (
                    self.root, LOCAL_JARS_DIRECTORY, local_data_root()))))

    def send_external(self, paths: list[str]) -> None:
        """Copy files from outside every mapped root to the host copy's ``external/`` folder.

        :param paths: Absolute local paths for which :meth:`external` holds.
        :raises SceneHostError: When a copy fails.
        """
        by_drive: dict[str, list[str]] = {}
        for path in paths:
            drive = os.path.splitdrive(os.path.abspath(path))[0]
            by_drive.setdefault(drive, []).append(path)
        for drive, files in by_drive.items():
            base = drive + os.sep
            self.send(base, [os.path.relpath(path, base) for path in files],
                      posixpath.join(self.remote_root, EXTERNAL_DIRECTORY, *(
                          [drive.rstrip(":")] if drive else [])))

    def remote_value(self, value: str) -> str:
        """Map a string handed to the scene: an absolute path moves to the host, anything else stays.

        :param value: A property value or route parameter.
        :return: The value the host's JVM should see.
        :raises SceneHostError: When it names a local file the host has no copy of.
        """
        return self.remote_path(value) if os.path.isabs(value) else value

    def remote_java_command(self, command: list[str], jars: list[str], cwd: str = "") -> list[str]:
        """Rewrite a local JVM command line for the host.

        The classpath becomes the host's copy of both modules' classes and its jars, the profiler
        agent loads the host's own ``.profiler`` link, every occurrence of the checkout or the jar
        directory in an argument moves to the host's copy, and an absolute ``-D`` value maps by
        :meth:`remote_path`, so a scan under the data root is the host's own copy of it.

        :param command: The local argv, ``java`` first.
        :param jars: The jars :meth:`mac_classpath` resolved.
        :param cwd: The JVM's local working directory, against which a relative ``-D`` value that
            leaves every mapped root is resolved and moved to ``external/``.
        :return: The host's argv.
        :raises SceneHostError: When an argument names a local file the host has no copy of.
        """
        classpath = ":".join([self.remote_path(os.path.join(self.root, output))
                              for output in BUILD_OUTPUTS] + [self.remote_path(jar) for jar in jars])
        remote = [command[0]]
        if FIRST_THREAD_FLAG not in command:
            remote.append(FIRST_THREAD_FLAG)
        after_classpath = False
        for argument in command[1:]:
            if after_classpath:
                remote.append(classpath)
                after_classpath = False
                continue
            after_classpath = argument in CLASSPATH_FLAGS
            if argument.startswith(AGENT_PATH_FLAG):
                _library, separator, options = argument[len(AGENT_PATH_FLAG):].partition("=")
                argument = (AGENT_PATH_FLAG + posixpath.join(self.remote_root, REMOTE_PROFILER_LINK)
                            + separator + options)
            for local, remote_prefix in ((self.root, self.remote_root),
                                         (LOCAL_JARS_DIRECTORY, self.remote_jars)):
                # The path below the root runs to the next list or option separator; a Windows
                # tail's backslashes become the host's slashes.
                argument = re.sub(re.escape(local) + r"(?P<tail>(?:[\\/][^\\/,;=:]*)*)(?=$|[=,:;])",
                                  lambda match, prefix=remote_prefix: prefix
                                  + match.group("tail").replace("\\", "/"), argument,
                                  flags=re.IGNORECASE if CASE_INSENSITIVE_PATHS else 0)
            key, separator, value = argument.partition("=")
            relative = os.path.normpath(os.path.join(cwd, value)) if cwd and value else ""
            if argument.startswith("-D") and separator and not os.path.isabs(value) \
                    and relative and self.external(relative):
                value = relative  # a relative path leaving every mapped root names an external
            if argument.startswith("-D") and separator and os.path.isabs(value) \
                    and not value.startswith(self.remote_home):
                argument = key + separator + self.remote_path(value)
            remote.append(argument)
        return remote

    def exit_outputs(self, command: list[str]) -> list[str]:
        """The files a JVM's agents write at exit, the profiler's and JaCoCo's, to copy back after.

        :param command: The local argv.
        :return: Absolute local paths named by an agent's ``file=`` or ``destfile=`` option.
        """
        outputs = []
        for argument in command:
            if argument.startswith((AGENT_PATH_FLAG, JAVA_AGENT_FLAG)):
                options = argument.partition("=")[2]
                outputs.extend(match.group(1) for match in AGENT_OUTPUT_OPTION.finditer(options))
        return outputs

    def input_paths(self, command: list[str], cwd: str = "") -> tuple[list[str], list[str]]:
        """The files a launch names in its ``-D`` values, which must reach the host first.

        :param command: The local argv.
        :param cwd: The JVM's local working directory, against which a relative value is read
            (a launch entry's ``-Dixdar.model=../tmp/x.dsl``); empty takes absolute values only.
        :return: ``(checkout-relative paths, absolute external paths)`` of existing files or
            directories; a value under the jars or the data root is the host's own copy.
        """
        inputs, externals = [], []
        for argument in command:
            _key, separator, value = argument.partition("=")
            if not (argument.startswith("-D") and separator and value):
                continue
            if not os.path.isabs(value):
                value = os.path.normpath(os.path.join(cwd, value)) if cwd else ""
                if not os.path.isfile(value):
                    continue
            if not os.path.exists(value):
                continue
            if _under(value, self.root):
                inputs.append(os.path.relpath(value, self.root))
                inputs.extend(os.path.relpath(asset, self.root) for asset in snapshot_assets(value))
                if value.endswith(".dsl"):
                    sidecar = os.path.splitext(value)[0] + ".dslnotes"
                    if os.path.isfile(sidecar):
                        inputs.append(os.path.relpath(sidecar, self.root))
                        for image in glob.glob(glob.escape(value) + ".*.png"):
                            inputs.append(os.path.relpath(image, self.root))
            elif self.external(value):
                externals.append(value)
                externals.extend(snapshot_assets(value))
        return inputs, externals

    def ship(self, command: list[str], cwd: str = "") -> list[str]:
        """Copy what the scene reads to the host: classes, resources, poms, named inputs and jars.

        :param command: The local argv, whose ``-D`` inputs under the checkout or outside every
            mapped root are copied too.
        :param cwd: The JVM's local working directory, for relative ``-D`` inputs.
        :return: The jars on the host's classpath.
        :raises SceneHostError: When a copy fails.
        """
        jars = self.mac_classpath()
        inputs, externals = self.input_paths(command, cwd)
        print(f"  shipping the build to {self.host}:{self.remote_root}", file=sys.stderr)
        self.send(self.root, [*SHIPPED_PATHS, *inputs], self.remote_root, delete=True)
        self.send(LOCAL_JARS_DIRECTORY, [os.path.relpath(jar, LOCAL_JARS_DIRECTORY) for jar in jars],
                  self.remote_jars, size_only=True)
        self.send_external(externals)
        return jars

    def launch_command(self, command: list[str], cwd: str, port: int, jars: list[str],
                       pid_file: str) -> list[str]:
        """The local ssh command that runs a scene on the host and carries its log and tunnel.

        :param command: The local JVM argv.
        :param cwd: The local working directory the JVM would have had.
        :param port: The automation port, the same on both ends of the tunnel.
        :param jars: The jars :meth:`ship` copied.
        :param pid_file: Where the supervisor records the JVM's pid on the host.
        :return: The ssh argv.
        """
        remote = ["sh", posixpath.join(self.remote_root, SUPERVISOR_FILE), self.remote_path(cwd),
                  pid_file, str(port), *self.remote_java_command(command, jars, cwd)]
        forward = f"127.0.0.1:{port}:127.0.0.1:{port}"
        return ["ssh", *SSH_OPTIONS, "-o", "ExitOnForwardFailure=yes", "-T", "-L", forward,
                self.host, " ".join(shlex.quote(part) for part in remote)]

    def start(self, command: list[str], cwd: str, port: int,
              log_handle) -> tuple[subprocess.Popen, dict]:
        """Ship the build and start the scene on the host, its output streaming into the local log.

        The local process is the ssh session: it lives exactly as long as the JVM, so every
        liveness check and the scene limit work on its pid as on a local JVM's.

        :param command: The local JVM argv.
        :param cwd: The local working directory the JVM would have had.
        :param port: The automation port, the same on both ends of the tunnel.
        :param log_handle: The open local log the JVM's output goes to.
        :return: ``(ssh process, record fields)``: the port, the host, the roots, the supervisor's
            pid file and the local paths the JVM's agents write at exit.
        :raises SceneHostError: When the host cannot take the build or a path.
        """
        jars = self.ship(command, cwd)
        pid_file = posixpath.join(self.remote_root, RECORD_DIRECTORY, f"{port}.pid")
        detaching = ({"creationflags": WINDOWS_DETACHED} if sys.platform == "win32"
                     else {"start_new_session": True})
        process = subprocess.Popen(self.launch_command(command, cwd, port, jars, pid_file),
                                   stdout=log_handle, stderr=subprocess.STDOUT,
                                   stdin=subprocess.DEVNULL, **detaching)
        print(f"  scene host: {self.host}, automation tunnelled to 127.0.0.1:{port}",
              file=sys.stderr)
        return process, {"port": port, "host": self.host, "remoteDirectory": self.directory,
                         "remoteHome": self.remote_home, "remoteDataRoot": self.remote_data_root,
                         "remotePidFile": pid_file, "outputs": self.exit_outputs(command)}

    def localize(self, payload):
        """Map the host's paths in a route's answer back onto this machine.

        :param payload: Decoded JSON.
        :return: The same structure with every host path replaced by its local one.
        """
        if isinstance(payload, dict):
            return {key: self.localize(value) for key, value in payload.items()}
        if isinstance(payload, list):
            return [self.localize(value) for value in payload]
        if isinstance(payload, str):
            external = posixpath.join(self.remote_root, EXTERNAL_DIRECTORY) + "/"
            if payload.startswith(external):
                parts = payload[len(external):].split("/")
                if os.name == "nt":
                    return os.path.join(parts[0] + ":" + os.sep, *parts[1:])
                return os.path.join(os.sep, *parts)
            for remote, local in ((self.remote_root, self.root),
                                  (self.remote_data_root, local_data_root())):
                if payload == remote or payload.startswith(remote + "/"):
                    return local + payload[len(remote):].replace("/", os.sep)
        return payload

    def named_paths(self, payload) -> list[str]:
        """The checkout paths a localized answer names, such as the file a screenshot was saved to.

        A route given an explicit output path may write outside ``tmp/``, so :meth:`pull` copies
        these back too; the checkout root itself is never named.

        :param payload: Decoded JSON already passed through :meth:`localize`.
        :return: Absolute local paths under the checkout.
        """
        if isinstance(payload, dict):
            return [path for value in payload.values() for path in self.named_paths(value)]
        if isinstance(payload, list):
            return [path for value in payload for path in self.named_paths(value)]
        if isinstance(payload, str) and payload != self.root and _under(payload, self.root):
            return [payload]
        return []

    def remove_missing(self, files):
        """Remove vanished inputs only from this scene's private mirror."""
        stale = []
        for path in files:
            if not os.path.exists(path):
                name = posixpath.relpath(self.remote_path(path), self.remote_root)
                if not name.startswith("../") and "\n" not in name and name.endswith((".dsl", ".glsl")):
                    stale.append(name)
        if stale:
            self.ssh(REMOTE_DELETE, self.remote_root, stdin="".join(name + "\n" for name in stale))

    def push(self, paths: list[str]) -> None:
        """Copy local files a route is about to read to the host: checkout files to its copy of the
        checkout, files outside every mapped root to ``external/``; the jars and the data root are
        the host's own.

        :param paths: Absolute local paths.
        :raises SceneHostError: When the copy fails.
        """
        paths = [*paths, *(asset for path in paths for asset in snapshot_assets(path))]
        existing = [os.path.relpath(path, self.root) for path in paths
                    if _under(path, self.root) and os.path.exists(path)]
        self.send(self.root, existing, self.remote_root)
        self.send_external([path for path in paths if self.external(path)])

    def pull(self, paths: list[str] = ()) -> None:
        """Copy back what the scene wrote under ``tmp/`` and the resources, and any named paths.

        Only files newer on the host replace local ones, so a local edit made since the launch
        survives.

        :param paths: Further absolute local paths under the checkout, such as a profile output.
        :raises SceneHostError: When the copy fails.
        """
        self.receive([*PULLED_PATHS, *(os.path.relpath(path, self.root) for path in paths
                                       if _under(path, self.root))])


def scene_host(root: str = "") -> SceneHost | None:
    """The host this checkout's scenes run on, from ``tmp/scene-host.json``, or None to run locally.

    :param root: Checkout root; empty uses :func:`checkout_root`.
    :return: The host, not yet contacted, or None when the checkout has no setting.
    :raises SceneHostError: When the setting is unreadable or names no host.
    """
    root = root or checkout_root()
    path = os.path.join(root, SCENE_HOST_FILE)
    linked = Path(root).parent.name == "worktrees" and Path(root).parent.parent.name in (".ixd", ".claude")
    machine = Path.home() / ".config" / "ixd" / "machine.json"
    try:
        expected = json.loads(machine.read_text(encoding="utf-8")).get("sceneHost") if linked and machine.exists() else None
        if not os.path.exists(path) and not expected:
            return None
        setting = json.loads(Path(path).read_text(encoding="utf-8"))
        host = setting["host"].strip()
        directory = posixpath.join(DEFAULT_REMOTE_PARENT, os.path.basename(root))
        if not host or (expected and host != expected) or setting.get("directory", None if linked else directory) != directory:
            raise ValueError("unexpected host or checkout directory")
    except (OSError, ValueError, KeyError, AttributeError, TypeError) as error:
        raise SceneHostError(f"Check {path} against ixd setup --scene-host ({error}). No scene started.") from error
    if os.environ.get("IXDAR_VERIFICATION"):
        directory += "/.verification"
    return SceneHost(host, directory, root)


def signal_remote_scene(record: dict, signal_number: int, root: str = "") -> None:
    """Signal the host JVM behind a scene record; a local scene's record is left to its caller.

    The local pid of a remote scene is its ssh session, whose end makes the supervisor stop the
    JVM; signalling the JVM directly as well is what makes a forced stop certain.

    :param record: The scene's record.
    :param signal_number: ``SIGTERM`` or ``SIGKILL``.
    :param root: Checkout root; empty uses :func:`checkout_root`.
    """
    if not record.get("host"):
        return
    host = SceneHost.from_record(record, root)
    name = signal.Signals(signal_number).name.removeprefix("SIG")
    try:
        host.ssh('[ -f "$1" ] && kill -' + name + ' "$(cat "$1")" 2>/dev/null; exit 0',
                 record["remotePidFile"])
    except SceneHostError as unreachable:
        print(f"  {unreachable}; its supervisor stops the JVM once the session ends",
              file=sys.stderr)


def collect_remote_outputs(record: dict, root: str = "") -> None:
    """Copy back what a remote scene wrote, once its JVM is gone, the record's outputs included.

    :param record: The scene's record; a local one is ignored.
    :param root: Checkout root; empty uses :func:`checkout_root`.
    """
    if not record.get("host"):
        return
    try:
        SceneHost.from_record(record, root).pull(record.get("outputs", []))
    except SceneHostError as failed:
        print(f"  {failed}", file=sys.stderr)
