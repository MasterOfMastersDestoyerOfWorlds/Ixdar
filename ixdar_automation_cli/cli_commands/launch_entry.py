"""Run a ``.vscode/launch.json`` entry the way F5 runs it, headless, and report what came up.

A launch entry is the only definition of how a scene is meant to start on the desktop — its
``vmArgs`` (profiler agent included), its arguments, its working directory — and until now nothing
could exercise one except a person pressing F5. That made a launch entry the one part of a change
an agent could write but never check. This command reads the entry, launches exactly it with two
differences, the off-screen platform instead of a window and a profiler agent writing this run's
own capture (added when the entry carries none), waits for the scene to report ready, and
hands back the opening log lines and a screenshot. Headless is deliberate: a window opened from an
agent session is never shown on the desktop, so it never receives frame callbacks and the run
stalls; off-screen, the same main class, arguments and JVM flags run to the same ready state, and
a crash on this path is a crash F5 would show.

Usage:
    uv run ixdar-cli launch "Mesh Node Viewer"
    uv run ixdar-cli launch "Quad Layout" --screenshot tmp/quad-layout.png
    uv run ixdar-cli launch --list-entries
"""

import json
import os
import re
import sys
import tempfile
import zipfile
from typing import Annotated

from ..automation_client import (
    CLI_LAUNCHER,
    LAUNCHER_PROPERTY,
    LOOPBACK_HOST,
    AutomationClient,
    refuse_second_scene,
)
from ..build_state import ANNOTATIONS_CLASSES, CLASSES_DIR, CLASSPATH_FILE, IXDAR_APP_DIR, ensure_build, exclusive_launch
from ..checkout import checkout_root, workspace_root
from ..cli_registry import CliCommandResult, CliOption, cli_command
from ..run_logs import next_log_path, point_latest
from ..scene_host import SceneHost, SceneHostError, scene_host
from .link_profiler import capture_path, profiler_agent_argument
from .profile_report import profile_report
from .run_scene import (
    AUTOMATION_PORT_PROPERTY,
    _await_scene,
    _terminate,
    crash_headline,
    free_port,
    start_scene,
)

LAUNCH_JSON_RELATIVE = os.path.join(".vscode", "launch.json")

# LaunchProperties.HEADLESS: the off-screen platform, which run-scene uses too.
HEADLESS_PROPERTY = "ixdar.headless"

SETTINGS_JSON_RELATIVE = os.path.join(".vscode", "settings.json")

WORKSPACE_FOLDER_TOKEN = "${workspaceFolder}"

USER_HOME_TOKEN = "${userHome}"

ENVIRONMENT_TOKEN = re.compile(r"\$\{env:(?P<name>[^}]+)\}")

CONFIG_TOKEN = re.compile(r"^\$\{config:(?P<setting>[^}]+)\}$")

# An entry's own profiler agent, which the launch replaces with one writing this run's capture.
AGENT_PREFIX = "-agentpath:"
PROFILER_LIBRARY_MARK = "asyncProfiler"

# A string literal, a line comment or a block comment, whichever starts first.
JSONC_TOKEN = re.compile(r'"(?:[^"\\]|\\.)*"|//[^\n]*|/\*.*?\*/', re.DOTALL)

TRAILING_COMMA = re.compile(r",(\s*[}\]])")

JVM_WARNING_PREFIX = "WARNING: "

DEFAULT_LOG_LINES = 25

DEFAULT_LAUNCH_TIMEOUT = 180.0

# ixdar.automation.ChangedMethodProbe, attached through a jar holding only its manifest: the class
# itself is on the launch classpath already.
PROBE_AGENT_CLASS = "ixdar.automation.ChangedMethodProbe"
PROBE_AGENT_JAR = os.path.join(IXDAR_APP_DIR, "target", "changed-method-probe.jar")


def probe_agent_argument(request: str) -> str:
    """The ``-javaagent`` argument recording which changed methods a run enters.

    :param request: The request file ``ChangedMethodProbe.premain`` reads: the report path, the
        class directories and each changed source file's changed lines.
    :return: ``-javaagent:<jar>=<request>``, the manifest-only jar written first.
    """
    os.makedirs(os.path.dirname(PROBE_AGENT_JAR), exist_ok=True)
    manifest = f"Manifest-Version: 1.0\r\nPremain-Class: {PROBE_AGENT_CLASS}\r\n\r\n"
    with zipfile.ZipFile(PROBE_AGENT_JAR, "w") as jar:
        jar.writestr("META-INF/MANIFEST.MF", manifest)
    return f"-javaagent:{PROBE_AGENT_JAR}={os.path.abspath(request)}"


def remote_probe(host: SceneHost, request: str) -> tuple[str, str, str]:
    """Stage a launch-specific request without editing the local gate's input."""
    with open(request, encoding="utf-8") as source:
        rows = source.read().splitlines()
    probe_agent_argument(request)
    target = os.path.dirname(PROBE_AGENT_JAR)
    with tempfile.TemporaryDirectory(dir=target, prefix="probe-") as stage:
        staged = os.path.join(stage, "request.txt")
        remote_report = host.remote_path(os.path.join(stage, "report.tsv"))
        report = ""
        for index, row in enumerate(rows):
            key, _, path = row.partition("\t")
            if key == "report":
                report = path
                rows[index] = "report\t" + remote_report
            elif key == "classes":
                rows[index] = "classes\t" + host.remote_path(path)
        if not report:
            raise SceneHostError("probe request has no report destination")
        with open(staged, "w", encoding="utf-8", newline="\n") as output:
            output.write("\n".join(rows) + "\n")
        host.send(host.root, [os.path.relpath(path, host.root) for path in (PROBE_AGENT_JAR, staged)],
                  host.remote_root)
        return f"-javaagent:{PROBE_AGENT_JAR}={staged}", report, remote_report


def collect_probe(host: SceneHost, remote_report: str, report: str) -> None:
    """Require the current launch's report even if an earlier report still exists locally."""
    data = host.ssh('cat "$1"', remote_report)
    if not data.strip():
        raise SceneHostError("empty changed-method report from " + host.host)
    os.makedirs(os.path.dirname(os.path.abspath(report)), exist_ok=True)
    with open(report, "w", encoding="utf-8", newline="\n") as output:
        output.write(data)


def exercise_shortcut(client, key, read_hits):
    """Observe the tool transition through the same keyboard route used by run-scene."""
    before = client.call("tools")
    startup = read_hits()
    response = client.call("key", key=key)
    after = client.call("tools")
    return {
        "key": key,
        "before": before["activeTool"],
        "after": after["activeTool"],
        "sceneClass": after["sceneClass"],
        "consumed": response.get("consumed", False),
        "startup": sorted(startup),
        "during": sorted(read_hits() - startup),
    }


def strip_jsonc(text: str) -> str:
    """Turn the JSONC that VS Code accepts into JSON that ``json.loads`` accepts.

    The text is read left to right, so a URL in a value survives and a quoted word in a comment
    is no string.

    :param text: Raw ``launch.json`` or ``settings.json`` contents.
    :return: The same document with comments and trailing commas removed.
    """
    stripped = JSONC_TOKEN.sub(lambda token: token.group(0) if token.group(0).startswith('"') else "", text)
    return TRAILING_COMMA.sub(r"\1", stripped)


def read_configurations(root: str = "") -> list[dict]:
    """Read the launch configurations of a checkout.

    :param root: Checkout root; empty uses the checkout this call was made from.
    :return: The ``configurations`` array, or ``[]`` when there is no launch.json.
    """
    path = os.path.join(root or checkout_root(), LAUNCH_JSON_RELATIVE)
    try:
        with open(path, encoding="utf-8") as handle:
            document = json.loads(strip_jsonc(handle.read()))
    except (OSError, ValueError):
        return []
    return document.get("configurations", [])


def find_configuration(configurations: list[dict], entry: str) -> dict:
    """Resolve an entry name to its configuration, exact match first then case-insensitive substring.

    :param configurations: Configurations read from launch.json.
    :param entry: The name the caller typed.
    :return: The matching configuration.
    :raises ValueError: When nothing matches, or several entries do.
    """
    for configuration in configurations:
        if configuration.get("name") == entry:
            return configuration
    needle = entry.strip().lower()
    matches = [c for c in configurations if needle and needle in c.get("name", "").lower()]
    if len(matches) == 1:
        return matches[0]
    names = ", ".join(repr(c.get("name", "")) for c in configurations)
    if not matches:
        raise ValueError(f"no launch entry matches {entry!r}; entries: {names}")
    raise ValueError(f"launch entry {entry!r} is ambiguous between: "
                     + ", ".join(repr(c.get("name", "")) for c in matches))


def _settings(root: str) -> dict:
    """Read a checkout's VS Code settings, which launch entries reference through ``${config:…}``.

    :param root: Checkout root.
    :return: The settings map, or ``{}`` when there is no settings.json.
    """
    try:
        with open(os.path.join(root, SETTINGS_JSON_RELATIVE), encoding="utf-8") as handle:
            return json.loads(strip_jsonc(handle.read()))
    except (OSError, ValueError):
        return {}


def _tokens(value) -> list[str]:
    """Normalize a launch.json field that may be written as one string or as a list.

    :param value: The raw ``args`` or ``vmArgs`` field.
    :return: One list of tokens.
    """
    if isinstance(value, list):
        return [str(item) for item in value]
    return str(value or "").split()


def expand_variables(value: str, root: str) -> str:
    """Substitute the VS Code variables launch entries use: ``${workspaceFolder}``,
    ``${userHome}`` and ``${env:NAME}`` (empty when unset, as VS Code makes it).

    :param value: One launch.json string.
    :param root: Checkout root, substituted for ``${workspaceFolder}``.
    :return: The string with every such variable replaced.
    """
    value = value.replace(WORKSPACE_FOLDER_TOKEN, root).replace(USER_HOME_TOKEN, os.path.expanduser("~"))
    return ENVIRONMENT_TOKEN.sub(lambda match: os.environ.get(match.group("name"), ""), value)


def resolve_vm_arguments(configuration: dict, root: str) -> list[str]:
    """Expand a launch entry's ``vmArgs`` the way VS Code does.

    ``${config:…}`` tokens are looked up in the workspace settings and dropped when unset, which
    is what VS Code effectively does with an empty profiler-args setting. The variables of
    :func:`expand_variables` are substituted in the setting's value too, since that is where the
    profiler agent path lives.

    :param configuration: The launch configuration.
    :param root: Checkout root, substituted for ``${workspaceFolder}``.
    :return: The JVM arguments, in entry order.
    """
    resolved: list[str] = []
    settings = _settings(root)
    for token in _tokens(configuration.get("vmArgs")):
        reference = CONFIG_TOKEN.match(token)
        tokens = _tokens(settings.get(reference.group("setting"), "")) if reference else [token]
        resolved.extend(expand_variables(one, root) for one in tokens)
    return resolved


def _is_profiler_agent(argument: str) -> bool:
    """Whether a JVM argument loads the async-profiler agent."""
    return argument.startswith(AGENT_PREFIX) and PROFILER_LIBRARY_MARK in argument


def _agent_library_exists(argument: str) -> bool:
    """Whether the library an ``-agentpath:<library>=<options>`` argument names is on disk, as
    written or with the platform's shared-library suffix.

    :param argument: The ``-agentpath`` argument.
    :return: True when the JVM would find the library.
    """
    library = argument[len(AGENT_PREFIX):].split("=", 1)[0]
    return any(os.path.exists(library + suffix) for suffix in ("", ".so", ".dylib", ".dll"))


def launch_command(configuration: dict, root: str, port: int, profiler_argument: str,
                   headless: bool = True) -> list[str]:
    """Assemble the JVM command line for a launch entry.

    The classpath is this checkout's built one rather than the one the IDE computes, and the
    only arguments added are the profiler agent, the automation port, the launcher mark and the
    headless switch, so what runs is otherwise the entry verbatim, with its own ``vmArgs``. The
    entry's own async-profiler agent, if it has one, gives way to ``profiler_argument``, the same
    agent writing this run's own capture. The headless switch comes after the entry's own
    arguments so it wins over anything the entry says.

    :param configuration: The launch configuration.
    :param root: The workspace holding the launch.json, substituted for ``${workspaceFolder}``.
    :param port: Automation port for the scene to bind.
    :param profiler_argument: The ``-agentpath`` from :func:`profiler_agent_argument`, empty only
        when async-profiler is not installed (the entry's own agent is then kept if its
        library exists, and dropped if not).
    :param headless: False leaves out the off-screen switch, so the scene opens a real window.
    :return: The full argv.
    :raises ValueError: When the entry names no main class.
    """
    main_class = configuration.get("mainClass", "")
    if not main_class:
        raise ValueError(f"launch entry {configuration.get('name', '')!r} has no mainClass")
    with open(CLASSPATH_FILE, encoding="utf-8") as handle:
        classpath = handle.read().strip()
    arguments = resolve_vm_arguments(configuration, root)
    if profiler_argument:
        arguments = [argument for argument in arguments if not _is_profiler_agent(argument)]
        arguments.insert(0, profiler_argument)
    else:
        # With no async-profiler here (there is no Windows build) the entry's own agent names a
        # library that was never linked, and the JVM refuses to start over it; drop that one only.
        arguments = [argument for argument in arguments
                     if not (_is_profiler_agent(argument) and not _agent_library_exists(argument))]
    command = ["java", *arguments]
    if headless:
        command.append(f"-D{HEADLESS_PROPERTY}=true")
    command.append(f"-D{AUTOMATION_PORT_PROPERTY}={port}")
    command.append(f"-D{LAUNCHER_PROPERTY}={CLI_LAUNCHER}")
    command.extend([
        "-cp",
        os.pathsep.join((CLASSES_DIR, ANNOTATIONS_CLASSES, classpath)),
        main_class,
    ])
    command.extend(_tokens(configuration.get("args")))
    return command


def entry_scene(configuration: dict) -> str:
    """Name the scene a launch entry opens, so its log sits beside run-scene's for the same scene.

    :param configuration: The launch configuration.
    :return: The entry's first argument (the scene id IxdarWindow takes), or the entry name when
        it has no arguments.
    """
    arguments = _tokens(configuration.get("args"))
    return arguments[0] if arguments else configuration.get("name", "")


def working_directory(configuration: dict, root: str, checkout: str = "") -> str:
    """Resolve a launch entry's ``cwd``, defaulting to the app module as the entries all do.

    An entry in another repository's workspace (a film worktree) names Ixdar's module under its own
    ``${workspaceFolder}``, where no such directory exists; that path is read under the Ixdar
    checkout the scene runs from instead.

    :param configuration: The launch configuration.
    :param root: The workspace holding the launch.json, substituted for ``${workspaceFolder}``.
    :param checkout: The Ixdar checkout the scene runs from; empty when it is ``root``.
    :return: An absolute directory.
    """
    declared = expand_variables(str(configuration.get("cwd", "")), root)
    if not declared:
        return IXDAR_APP_DIR
    resolved = declared if os.path.isabs(declared) else os.path.join(root, declared)
    if os.path.isdir(resolved) or not checkout:
        return resolved
    relative = os.path.relpath(resolved, root)
    in_checkout = os.path.join(checkout, relative)
    return in_checkout if not relative.startswith(os.pardir) and os.path.isdir(in_checkout) else IXDAR_APP_DIR


@cli_command(name="launch")
@exclusive_launch
def launch(
    entry: Annotated[str, CliOption(positional=True)] = "",
    list_entries: bool = False,
    screenshot: str = "",
    timeout: float = DEFAULT_LAUNCH_TIMEOUT,
    log_lines: int = DEFAULT_LOG_LINES,
    log: str = "",
    skip_build: bool = False,
    keep_alive: bool = False,
    window: bool = False,
    probe_changes: str = "",
) -> CliCommandResult:
    """Run a .vscode/launch.json entry headless, then report its first log lines and a screenshot.

    This is the F5 path, driven: same main class, args, vmArgs and working directory, plus an
    automation port so the scene can be waited on and photographed, and the off-screen platform in
    place of a window so it runs from an agent session. It is profiled like every scene, into its
    own ``tmp/profiles/<scene>-<time>-<pid>.html``, named in the output as ``profile``.
    The entry is read from the launch.json of the checkout the command runs in, a film worktree
    included, whose root is ``${workspaceFolder}``; the app is built and run from the Ixdar checkout
    (from a film worktree, the Ixdar worktree of the same name when there is one, else this CLI's).
    A ``--window`` run stays on this desktop even when the checkout has a remote scene host.
    Like run-scene it records the JVM in ``tmp/automation/`` the moment it starts. Each checkout
    supports one CLI window and one headless scene at the same time.

    :param entry: Launch entry name, exact or a unique substring (see --list-entries).
    :param list_entries: List the launch entry names and exit.
    :param screenshot: Capture a screenshot to this path once the scene is ready.
    :param timeout: Seconds to wait for the scene to become ready.
    :param log_lines: How many opening log lines to return.
    :param log: Log path (default: next free tmp/logs/<scene>-<entry>-<n>.log; latest-<scene>.log links the newest).
    :param skip_build: Launch the classes on disk even if stale; by default the build state decides, as for run-scene.
    :param keep_alive: Leave the scene running instead of shutting it down; stop it with ``ixdar-cli stop-scene <pid>``.
    :param window: Open the entry in a real desktop window instead: the JVM is detached and keeps its automation port, and the command returns at once with its pid and port (screenshot it with ``--pid``; stop it with ``ixdar-cli stop-scene <pid>``).
    :param probe_changes: Request file for the changed-method probe from ``ixd wt done``. For entries with ``ixdInteraction``, send its key after startup and report the active tool and probe hits before and after input. The screenshot follows the key. The payload's ``modelPath`` is the model file the scene loaded, empty for a scene that loads none.
    """
    root = checkout_root()
    workspace = workspace_root()
    configurations = read_configurations(workspace)
    if list_entries or not entry:
        names = [configuration.get("name", "") for configuration in configurations]
        return CliCommandResult(
            payload={"ok": bool(names), "entries": names, "launchJson": os.path.join(workspace, LAUNCH_JSON_RELATIVE)},
            exit_code=0 if entry or list_entries else 6,
        )

    configuration = find_configuration(configurations, entry)
    if not configuration.get("mainClass"):
        raise ValueError(
            f"launch entry {configuration.get('name', '')!r} is a {configuration.get('type', 'non-java')!r} entry "
            f"with no mainClass, not an Ixdar scene; ixdar-cli launch runs java entries only")
    refuse_second_scene("launch", root, headless=not window)
    host = None if window else scene_host(root)
    if host:
        host.prepare()
    name = configuration.get("name", entry)
    scene = entry_scene(configuration)
    log_path = os.path.abspath(log) if log else next_log_path(scene, name, root)
    os.makedirs(os.path.dirname(log_path), exist_ok=True)
    point_latest(scene, log_path, root)
    print(f"log: {log_path}", file=sys.stderr)

    ensure_build(skip_build)
    port = free_port()
    base_url = f"http://{LOOPBACK_HOST}:{port}"
    client = AutomationClient(base_url=base_url)
    profiler_argument, profile_pattern = profiler_agent_argument(scene, root=root)
    command = launch_command(configuration, workspace, port, profiler_argument, headless=not window)
    if probe_changes:
        if host:
            argument, report, remote_report = remote_probe(host, probe_changes)
        else:
            argument = probe_agent_argument(probe_changes)
        command.insert(1, argument)
    cwd = working_directory(configuration, workspace, root)
    print(f"Launching entry {name!r} from {workspace} in {cwd}", file=sys.stderr)
    print(f"  automation: {base_url}", file=sys.stderr)

    with open(log_path, "w", encoding="utf-8") as log_handle:
        process = start_scene(command, cwd, log_handle, name, port, host, root,
                              headless=not window, detached=window)
        if window:
            return CliCommandResult(payload={
                "ok": True, "pid": process.pid, "port": port, "baseUrl": base_url, "entry": name,
                "cwd": cwd, "log": log_path, "window": True})
        try:
            status = _await_scene(client, process, log_path, "", timeout)
            payload: dict = {
                "port": int(client.base_url.rsplit(":", 1)[1]),
                "pid": process.pid,
                "ok": status["ready"],
                "entry": name,
                "mainClass": configuration.get("mainClass", ""),
                "args": _tokens(configuration.get("args")),
                "cwd": cwd,
                "baseUrl": client.base_url,
                "log": log_path,
                "waitedSeconds": status["waited"],
                "logLines": _opening_lines(log_path, log_lines),
            }
            if status.get("crash"):
                payload["crash"] = status["crash"]
                payload["error"] = crash_headline(status["crash"])
            elif not status["ready"]:
                payload["error"] = ("process exited before the scene was ready" if status["exited"]
                                    else "scene did not become ready within timeout")
            if status["ready"]:
                payload["modelPath"] = client.call("health").get("modelPath", "")
                if probe_changes and "ixdInteraction" in configuration:
                    def read_hits():
                        if host:
                            rows = host.ssh('cat "$1"', remote_report).splitlines()
                        else:
                            with open(probe_changes, encoding="utf-8") as request:
                                destination = next(row.split("\t", 1)[1].strip() for row in request
                                                   if row.startswith("report\t"))
                            with open(destination, encoding="utf-8") as local:
                                rows = local.read().splitlines()
                        return {int(row.split("\t")[1]) for row in rows if row.startswith("entered\t")}

                    payload["interaction"] = exercise_shortcut(client, configuration["ixdInteraction"]["key"], read_hits)
            if status["ready"] and screenshot:
                payload["screenshot"] = client.call("screenshot", path=os.path.abspath(screenshot))
            if profiler_argument:
                payload["profile"] = capture_path(profile_pattern, client.target.get("jvmPid", process.pid))
            else:
                payload["profileError"] = f"run unprofiled: {profile_pattern}"
        except BaseException:
            _terminate(process, client)
            raise
        if not keep_alive or not status["ready"]:
            _terminate(process, client)
            if profiler_argument and os.path.exists(payload["profile"]):
                payload["hotMethods"] = profile_report(path=payload["profile"]).payload["report"]
            elif profiler_argument:
                payload["profileError"] = "async-profiler wrote no file (was the JVM shut down cleanly?)"
        if host and probe_changes and status["ready"]:
            collect_probe(host, remote_report, report)
    return CliCommandResult(payload=payload, exit_code=0 if payload["ok"] else 1)


def _opening_lines(log_path: str, count: int) -> list[str]:
    """Return the first lines a launched entry printed, past the JVM's own preamble.

    Every launch opens with the same block of native-access and ``sun.misc.Unsafe`` warnings; it
    says nothing about the entry and would otherwise eat the whole excerpt.

    :param log_path: Path the JVM's output was written to.
    :param count: How many lines to keep.
    :return: The opening lines, or ``[]`` when nothing was written.
    """
    try:
        with open(log_path, encoding="utf-8", errors="replace") as handle:
            lines = [line.rstrip() for line in handle]
    except OSError:
        return []
    interesting = [line for line in lines
                   if line.strip() and not line.startswith(JVM_WARNING_PREFIX)]
    return interesting[:count]
