"""Build, launch, observe and shut down an Ixdar scene in one command.

Driving a scene by hand takes four separately-approved privileged invocations — ``setsid java`` to
launch, a ``curl`` health-poll loop, ``ixdar-cli stop-scene <pid>``, and ``pgrep``/``kill`` to clean up — and
one of them is a trap: ``pkill -f IxdarWindow`` also matches the *invoking shell*, whose command line
contains that string, so it kills the caller. This command replaces the whole loop.

Usage:
    uv run ixdar-cli run-scene --scene embedded-tmesh
    uv run ixdar-cli run-scene --scene embedded-tmesh --timeout 400 \
        --property embeddedTMesh.off=path/to/mesh.off --property embeddedTMesh.contractFail=true
    uv run ixdar-cli run-scene --scene embedded-tmesh --coverage \
        --key "C=contracted to fixed point" --key "M=flip-surface uploaded|cannot show flips"
    uv run ixdar-cli run-scene --scene mesh-viewer --key ESCAPE --key SHIFT+P --screenshot out.png
"""

import os
import re
import signal
import socket
import subprocess
import sys
import time

from ..automation_client import (
    CLI_LAUNCHER,
    LAUNCHER_PROPERTY,
    LOOPBACK_HOST,
    RECORD_SUFFIX,
    AutomationClient,
    forget_scene,
    read_port_file,
    records_directory,
    refuse_second_scene,
    register_launch,
)
from .. import scene_sources
from ..checkout import checkout_root
from ..scene_host import SceneHost, collect_remote_outputs, scene_host, signal_remote_scene
from ..build_state import (
    CLASSES_DIR,
    IXDAR_APP_DIR,
    REPO_DIR,
    SOURCES_DIR,
    ensure_build,
    exclusive_launch,
    launch_classpath,
)
from ..cli_registry import CliCommandResult, cli_command
from ..jacoco_coverage import DEFAULT_PACKAGE_FILTER, agent_argument, build_report, format_coverage
from ..mesh_catalog import MODEL_PROPERTY, mesh_size, resolve_mesh, resolve_scene_properties
from ..run_logs import mesh_label, next_log_path, point_latest
from .link_profiler import capture_path, profiler_agent_argument
from .profile_report import profile_report

DEFAULT_COVERAGE_PATH = os.path.join(REPO_DIR, "jacoco.exec")
COVERAGE_XML_PATH = os.path.join(REPO_DIR, "target", "jacoco", "coverage.xml")
COVERAGE_HTML_DIR = os.path.join(REPO_DIR, "target", "jacoco", "html")
AUTOMATION_PORT_PROPERTY = "ixdar.automation.port"


def free_port() -> int:
    """Pick a loopback port nothing is listening on, so parallel worktrees never collide.

    This is only a request: if something takes the port between here and the JVM's bind, the
    scene falls back to a free one and publishes that instead, and
    :func:`_adopt_published_port` follows it.

    :return: A currently-free TCP port.
    """
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as probe:
        probe.bind((LOOPBACK_HOST, 0))
        return probe.getsockname()[1]


# The /input/key route settles on rendered frames before it answers, so a key with no regex needs
# no extra pause at all; this stays as an escape hatch for work the scene neither logs nor renders.
DEFAULT_KEY_SETTLE_SECONDS = 0.0


# The two heaps a scene may ask for; a scene needing more is a bug in what it loads.
HEAP_SIZES = ("4g", "8g")


def _java_command(
    scene: str,
    properties: list[str],
    profiler_argument: str,
    coverage_path: str,
    heap: str = "",
) -> list[str]:
    """Assemble the JVM command line for a scene.

    A fresh JVM is used rather than ``exec:java`` because ``exec:java`` runs in Maven's own process,
    which would attach the profiler agent to Maven instead of the scene. The scene always runs on
    the off-screen (headless) platform so it never pops a window onto the desktop; the headless
    platform still loads textures and fonts, so screenshots render text.

    :param scene: Scene id, passed to IxdarWindow as its argument.
    :param properties: ``key=value`` system properties.
    :param profiler_argument: The ``-agentpath`` from :func:`profiler_agent_argument`, empty only
        when async-profiler is not installed.
    :param coverage_path: JaCoCo ``.exec`` output path, or empty to run without coverage.
    :param heap: Maximum heap, one of :data:`HEAP_SIZES`, or empty for the JVM's default.
    :return: The full argv.
    """
    command = ["java", "-Dixdar.headless=true"]
    if heap:
        command.append(f"-Xmx{heap}")
    if sys.platform == "darwin":
        # GLFW refuses to initialise unless main() is on the process's first thread, and the JVM
        # otherwise starts main() on a spawned one. Headless still goes through GLFW.
        command.append("-XstartOnFirstThread")
    command.extend(f"-D{prop}" for prop in properties)
    if profiler_argument:
        command.append(profiler_argument)
    if coverage_path:
        command.append(agent_argument(coverage_path))
    command.extend([
        f"-XX:ErrorFile={os.path.join(IXDAR_APP_DIR, 'target', 'hs_err_pid%p.log')}",
        "-cp",
        launch_classpath(),
        "ixdar.platform.gl.lwjgl.IxdarWindow",
        scene,
    ])
    return command


CRASH_MARKER = "Exception in thread \"main\""

CRASH_TRACE_LINES = 40


def _crash_trace(log_path: str) -> list[str]:
    """Return the scene's fatal stack trace from its log, or an empty list if it has not thrown.

    Only ``main`` counts. A worker thread dying is survivable and routine; the scene's own thread
    dying is the end of the run, and is the case that otherwise masquerades as a slow scene.

    :param log_path: Path the JVM's output is being written to.
    :return: The trace lines, capped, or ``[]``.
    """
    if not os.path.exists(log_path):
        return []
    with open(log_path, encoding="utf-8", errors="replace") as handle:
        lines = handle.read().splitlines()
    for index, line in enumerate(lines):
        if line.startswith(CRASH_MARKER):
            return [entry.rstrip() for entry in lines[index:index + CRASH_TRACE_LINES]]
    return []


def _await_scene(client: AutomationClient, process: subprocess.Popen, log_path: str,
                 await_log: str, timeout: float) -> dict:
    """Wait until the scene reports ready, the log shows a marker, or the process exits.

    ``sceneReady`` is what makes this honest: the automation server starts in the ``Scene``
    constructor, so the port answers while ``initGL`` is still building the scene. Treating a healthy
    port as "ready" drives — or shuts down — a half-built scene.

    A scene that throws is also watched for, because it does not otherwise look like a failure. The
    exception kills the scene's thread, not the process, and the automation server keeps answering
    health checks that report the scene as never having become ready — so a crash and a slow scene
    are indistinguishable until the timeout expires, and the caller is then told the wrong one. The
    log is the only place the truth appears, so it is scanned for a Java stack trace and the wait
    ends the moment one shows up.

    Readiness is required, not merely one of several exits: a run that returned as soon as
    ``--await-log`` matched handed back a scene too young to screenshot or to drive, which is
    what made ``--keep-alive`` callers pad every call with a sleep.

    :param client: Automation client for health polling.
    :param process: The launched JVM.
    :param log_path: Path the JVM's output is being written to.
    :param await_log: Optional regex; the wait also runs until a line matches it.
    :param timeout: Seconds to wait.
    :return: ``{"ready": bool, "exited": bool, "matched": [...], "waited": float, "crash": [...]}``
    """
    pattern = re.compile(await_log) if await_log else None
    matched: list[str] = []
    deadline = time.monotonic() + timeout
    started = time.monotonic()
    ready = False
    while time.monotonic() < deadline:
        if process.poll() is not None:
            return {"ready": ready, "exited": True, "matched": matched, "crash": _crash_trace(log_path),
                    "waited": round(time.monotonic() - started, 1)}
        crash = _crash_trace(log_path)
        if crash:
            return {"ready": ready, "exited": False, "matched": matched, "crash": crash,
                    "waited": round(time.monotonic() - started, 1)}
        if pattern and os.path.exists(log_path):
            with open(log_path, encoding="utf-8", errors="replace") as handle:
                matched = [line.rstrip() for line in handle if pattern.search(line)]
        _adopt_published_port(client, process)
        try:
            ready = ready or bool(client.call("health").get("sceneReady"))
        except Exception:
            pass
        if ready and (pattern is None or matched):
            record = getattr(client, "target", {})
            if record.get("host") and any("%p" in path for path in record.get("outputs", [])):
                # The session PID belongs to the tunnel. The profiler expands %p in the JVM.
                host = SceneHost.from_record(record)
                remote_pid = host.ssh('cat "$1"', record["remotePidFile"]).strip()
                if not remote_pid.isdecimal():
                    raise SceneHostError("The scene supervisor did not publish its JVM PID.")
                record["jvmPid"] = int(remote_pid)
                record["outputs"] = [capture_path(path, int(remote_pid)) for path in record["outputs"]]
                register_launch(process.pid, record["scene"], record["headless"], remote=record)
            return {"ready": True, "exited": False, "matched": matched, "crash": [],
                    "waited": round(time.monotonic() - started, 1)}
        time.sleep(1.0)
    return {"ready": ready, "exited": False, "matched": matched, "crash": _crash_trace(log_path),
            "waited": round(time.monotonic() - started, 1)}


def _adopt_published_port(client: AutomationClient, process: subprocess.Popen) -> None:
    """Retarget the client at the port the scene actually bound.

    The port this command picked is only a request: another process can take it in the moment
    between the pick and the JVM's bind, and the scene then falls back to a free one. The port
    file is the authority, and its pid is what proves the file belongs to this scene rather than
    to a previous one or to another scene of the same checkout.

    :param client: Automation client to retarget in place; its target becomes the scene's record.
    :param process: The launched JVM, whose pid names its record.
    """
    published = read_port_file(os.path.join(records_directory(), f"{process.pid}{RECORD_SUFFIX}"))
    port = published.get("port")
    if not port or published.get("pid") != process.pid:
        return
    base_url = f"http://{LOOPBACK_HOST}:{port}"
    if client.base_url != base_url:
        print(f"  scene bound {base_url} instead; following it", file=sys.stderr)
    client.base_url = base_url
    client.target = {**published, "baseUrl": base_url}


def _await_log_beyond(log_path: str, pattern: re.Pattern, offset: int,
                      process: subprocess.Popen, timeout: float) -> tuple[str, int]:
    """Wait for a regex to appear in the scene log past a byte offset.

    Matching only past the offset is what makes a repeated key honest: pressing C twice would
    otherwise re-match the first press's log line and return instantly.

    :param log_path: Path the JVM's output is being written to.
    :param pattern: Regex to look for.
    :param offset: Byte offset to start reading from.
    :param process: The launched JVM, so a dead scene ends the wait.
    :param timeout: Seconds to wait.
    :return: ``(matched line or "", new offset)``.
    """
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if os.path.exists(log_path):
            with open(log_path, "rb") as handle:
                handle.seek(offset)
                chunk = handle.read()
            consumed = 0
            for raw_line in chunk.split(b"\n")[:-1]:
                consumed += len(raw_line) + 1
                line = raw_line.decode("utf-8", "replace")
                if pattern.search(line):
                    return line.rstrip(), offset + consumed
            offset += consumed
        if process.poll() is not None:
            return "", offset
        time.sleep(0.5)
    return "", offset


def _drive_keys(client: AutomationClient, process: subprocess.Popen, log_path: str,
                key_specs: list[str], settle: float, timeout: float) -> list[dict]:
    """Send keypresses to the ready scene, waiting for each one's work to land.

    The route already waits for the key to be drawn, so a plain key needs no pause. What it cannot
    wait for is work the render thread starts and finishes later — a contraction on a real mesh runs
    for a minute — so a spec may carry a regex the scene logs when that key's work is done.

    :param client: Automation client used to synthesize the key events.
    :param process: The launched JVM.
    :param log_path: Path the JVM's output is being written to.
    :param key_specs: ``KEY`` or ``KEY=REGEX`` entries, applied in order; ``KEY`` is a name with
        optional modifiers, such as ``ESCAPE``, ``P`` or ``SHIFT+P``.
    :param settle: Extra seconds to pause after a key that carries no regex.
    :param timeout: Seconds to wait for a key's regex before moving on.
    :return: One result dict per key, with whether a handler consumed it and what was matched.
    """
    results: list[dict] = []
    offset = os.path.getsize(log_path) if os.path.exists(log_path) else 0
    for spec in key_specs:
        name, separator, expression = spec.partition("=")
        key = name.strip().upper()
        print(f"  key {key}" + (f" → awaiting /{expression}/" if separator else ""), file=sys.stderr)
        response = client.call("key", key=key)
        entry: dict = {"key": key, "consumed": response.get("consumed")}
        if not response.get("ok", False):
            entry["error"] = response.get("error", "the key route refused the key")
            results.append(entry)
            break
        if separator and expression:
            matched, offset = _await_log_beyond(
                log_path, re.compile(expression), offset, process, timeout)
            entry["matched"] = matched
            if not matched:
                entry["error"] = "regex never appeared; the key's work may be unfinished"
        else:
            if settle > 0:
                time.sleep(settle)
            offset = os.path.getsize(log_path) if os.path.exists(log_path) else offset
        results.append(entry)
        if process.poll() is not None:
            entry["error"] = "the scene exited while driving keys"
            break
    return results


# Windows: no console of its own and not in the caller's process group, so the JVM outlives both.
WINDOWS_DETACHED = (getattr(subprocess, "DETACHED_PROCESS", 0x00000008)
                    | getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0x00000200))


def start_scene(command: list[str], cwd: str, log_handle, scene: str, port: int,
                host: SceneHost | None, root: str = "", headless: bool = True,
                detached: bool = False) -> subprocess.Popen:
    """Start a scene's JVM, here or on the checkout's scene host, and record it.

    :param command: The JVM argv as it would run here.
    :param cwd: Its working directory here.
    :param log_handle: The open log its output goes to.
    :param scene: Scene id or launch entry name for the record.
    :param port: The automation port the command asks for.
    :param host: The checkout's scene host, or None to run locally.
    :param root: Checkout root; empty uses the checkout this call was made from.
    :param headless: Whether the JVM runs off-screen, as the scene's record says.
    :param detached: Whether the JVM must outlive this command: on Windows it gets no console and its
        own process group, elsewhere its own session. Only for a local scene.
    :return: The local process: the JVM, or the ssh session carrying a remote one.
    :raises SceneHostError: When the scene host cannot take the build or a path.
    """
    root = root or (host.root if host else checkout_root())
    model = next((arg.partition("=")[2] for arg in command if arg.startswith("-Dixdar.model=")), "")
    state = scene_sources.snapshot(root, "model", {"path": model}, cwd)
    if host is None:
        env = None
        if sys.platform == "win32":
            # On Windows another native library has already brought in LLVM's libomp140 by the time
            # MKL loads libiomp5md for PARDISO, and Intel's runtime aborts the JVM on the second
            # OpenMP copy unless told to allow it.
            env = {**os.environ, "KMP_DUPLICATE_LIB_OK": "TRUE"}
        detaching = ({"creationflags": WINDOWS_DETACHED} if detached and sys.platform == "win32"
                     else {"start_new_session": True})
        process = subprocess.Popen(command, cwd=cwd, env=env, stdout=log_handle,
                                   stderr=subprocess.STDOUT, **detaching)
        register_launch(process.pid, scene, headless=headless, root=root)
    else:
        if state:
            host.push(list(state["files"]))
        process, fields = host.start(command, cwd, port, log_handle)
        register_launch(process.pid, scene, headless=headless, root=root, remote=fields)
    if state:
        scene_sources.remember(root, process.pid, state)
    return process


def _terminate(process: subprocess.Popen, client: AutomationClient) -> None:
    """Shut the scene down cleanly, then by PID — never by name.

    async-profiler flushes its HTML at JVM exit, so an orderly shutdown is what makes a profiled run
    usable. Falls back to signalling the process group this command created, which is safe because it
    targets a captured PID rather than a command-line pattern; a remote scene's JVM is killed on its
    host first. Once the process is gone, what a remote scene wrote is copied back and its record
    leaves the checkout's registry.

    :param process: The launched JVM, or the ssh session carrying a remote one.
    :param client: Automation client used to request shutdown.
    """
    record = read_port_file(os.path.join(records_directory(), f"{process.pid}{RECORD_SUFFIX}"))
    if process.poll() is None:
        try:
            client.call("request-exit")
        except Exception:
            pass
        try:
            process.wait(timeout=30)
        except subprocess.TimeoutExpired:
            # Windows has no SIGKILL (its SIGTERM already calls TerminateProcess) and no process groups.
            signal_remote_scene(record, getattr(signal, "SIGKILL", signal.SIGTERM))
            try:
                os.killpg(os.getpgid(process.pid), signal.SIGTERM)
                process.wait(timeout=10)
            except Exception:
                process.kill()
                try:
                    process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    pass
    if process.poll() is not None:
        collect_remote_outputs(record)
        forget_scene(process.pid)


CRASH_EXCEPTION_PREFIX = "Exception in thread \"main\" "

MATCHED_LINES_REPORTED = 10

KEEP_ALIVE_HINT = ("switch a model scene's mesh with `ixdar-cli model <name>`, then `ixdar-cli screenshot`; stop with `ixdar-cli stop-scene`")


def crash_headline(crash: list[str]) -> str:
    """Condense a stack trace into the one line a caller needs: what threw, and where.

    Naming the exception and its first frame inline is what removes the second round trip
    the old ``the scene threw; see crash`` forced — the log had to be opened to learn anything.

    :param crash: Trace lines as captured from the scene log.
    :return: ``"<exception>: <message> (at <frame>)"``, or ``""`` when the trace is empty.
    """
    if not crash:
        return ""
    headline = crash[0]
    if headline.startswith(CRASH_EXCEPTION_PREFIX):
        headline = headline[len(CRASH_EXCEPTION_PREFIX):]
    frame = next((line.strip() for line in crash[1:] if line.strip().startswith("at ")), "")
    return f"{headline} ({frame})" if frame else headline


def summary_line(result: dict) -> str:
    """Render the one-line digest of a run, so a caller reads a line instead of grepping JSON.

    :param result: The run result being summarized.
    :return: A single line naming the outcome, scene, mesh, port, screenshot and log.
    """
    parts = ["ok" if result.get("ok") else "FAILED", f"scene={result['scene']}"]
    mesh = result.get("mesh")
    if mesh:
        parts.append(f"mesh={mesh.get('name', '?')}")
        if mesh.get("vertices"):
            parts.append(f"V={mesh['vertices']} F={mesh['faces']}")
    parts.append(f"port={result.get('port', '?')}")
    screenshot = (result.get("screenshot") or {}).get("path", "")
    if screenshot:
        parts.append(f"screenshot={screenshot}")
    if result.get("log"):
        parts.append(f"log={result['log']}")
    if result.get("error"):
        parts.append(f"error={result['error']}")
    return " ".join(parts)


def _ensure_log_directory(log_path: str) -> None:
    """Create the directory a log is about to be written into.

    :param log_path: Path the JVM's output will be written to.
    """
    directory = os.path.dirname(os.path.abspath(log_path))
    os.makedirs(directory, exist_ok=True)


def _mesh_summary(client: AutomationClient, mesh_name: str) -> dict:
    """Name and size the mesh a run was given, preferring what the scene itself loaded.

    Only the mesh viewer reports its geometry over ``ui/state``; every other scene falls back to
    the catalogued counts of the file it was handed, which is enough to tell two runs apart.

    :param client: Automation client for the ready scene.
    :param mesh_name: The name the caller asked for, or empty when the scene chose its own model.
    :return: ``{"name", "vertices", "faces"}``, or ``{}`` when neither source knows anything.
    """
    try:
        mesh = client.call("ui-state").get("mesh") or {}
    except Exception:
        mesh = {}
    vertices = mesh.get("vertexCount", 0)
    faces = mesh.get("faceCount", 0)
    if not vertices and mesh_name:
        vertices, faces = mesh_size(mesh_name)
    if not vertices and not mesh_name:
        return {}
    return {"name": mesh_name or "scene default", "vertices": vertices, "faces": faces}


@exclusive_launch
def run(
    scene: str,
    property: list[str] | None = None,
    mesh: str = "",
    profile_path: str = "",
    profile_event: str = "cpu",
    coverage: bool = False,
    coverage_path: str = "",
    coverage_filter: str = DEFAULT_PACKAGE_FILTER,
    key: list[str] | None = None,
    key_settle: float = DEFAULT_KEY_SETTLE_SECONDS,
    await_log: str = "",
    timeout: float = 120.0,
    screenshot: str = "",
    multiview: str = "",
    log: str = "",
    skip_build: bool = False,
    keep_alive: bool = False,
    top: int = 25,
    heap: str = "",
) -> dict:
    """Build, launch, observe and shut down a scene on a port it picks for itself.

    :return: Summary dict: outcome, scene, mesh, port, base URL, screenshot and log excerpts.
    :raises SceneResolutionError: When this checkout already has a live headless scene.
    :raises SceneHostError: When the checkout's scene host is unreachable or refuses a step.
    :raises ValueError: When ``heap`` is not one of :data:`HEAP_SIZES`.
    """
    if heap and heap not in HEAP_SIZES:
        raise ValueError(f"--heap {heap} is not one of {', '.join(HEAP_SIZES)}")
    refuse_second_scene("run-scene")
    host = scene_host()
    if host:
        host.prepare()
    properties = resolve_scene_properties(list(property or []))
    if mesh:
        properties.append(f"{MODEL_PROPERTY}={resolve_mesh(mesh)}")
    key_specs = list(key or [])
    profiler_argument, profile_pattern = profiler_agent_argument(scene, profile_event, profile_path)
    resolved_coverage = ((coverage_path or DEFAULT_COVERAGE_PATH)
                         if (coverage or coverage_path) else "")
    log_path = os.path.abspath(log) if log else next_log_path(
        scene, mesh_label(mesh, list(property or []), MODEL_PROPERTY))
    _ensure_log_directory(log_path)
    point_latest(scene, log_path)
    print(f"log: {log_path}", file=sys.stderr)

    synced = ensure_build(skip_build)

    port = free_port()
    base_url = f"http://{LOOPBACK_HOST}:{port}"
    properties.append(f"{AUTOMATION_PORT_PROPERTY}={port}")
    properties.append(f"{LAUNCHER_PROPERTY}={CLI_LAUNCHER}")
    client = AutomationClient(base_url=base_url)
    command = _java_command(scene, properties, profiler_argument, resolved_coverage, heap)
    print(f"Launching: {' '.join(command[:4])} … {scene}", file=sys.stderr)
    print(f"  automation: {base_url}", file=sys.stderr)

    with open(log_path, "w", encoding="utf-8") as log_handle:
        process = start_scene(command, IXDAR_APP_DIR, log_handle, scene, port, host)
        try:
            status = _await_scene(client, process, log_path, await_log, timeout)
            jvm_pid = client.target.get("jvmPid", process.pid)
            profile = capture_path(profile_pattern, jvm_pid) if profiler_argument else ""
            result: dict = {
                "ok": status["ready"],
                "scene": scene,
                "port": int(client.base_url.rsplit(":", 1)[1]),
                "pid": process.pid,
                "baseUrl": client.base_url,
                "log": log_path,
                "waitedSeconds": status["waited"],
            }
            if profile:
                # Named up front so a kept-alive scene's caller knows where `stop-scene` will leave it.
                result["profile"] = profile
            else:
                result["profileError"] = f"run unprofiled: {profile_pattern}"
            if synced:
                result["syncedResources"] = len(synced)
            if status["matched"]:
                result["matched"] = status["matched"][-MATCHED_LINES_REPORTED:]
            if status.get("crash"):
                result["crash"] = status["crash"]
            if not status["ready"]:
                if status.get("crash"):
                    result["error"] = crash_headline(status["crash"])
                elif status["exited"]:
                    result["error"] = "process exited before the scene was ready"
                else:
                    result["error"] = "scene did not become ready within timeout"

            if status["ready"]:
                result["mesh"] = _mesh_summary(client, mesh)
                if key_specs:
                    result["keys"] = _drive_keys(
                        client, process, log_path, key_specs, key_settle, timeout)
                if screenshot:
                    result["screenshot"] = client.call("screenshot", path=os.path.abspath(screenshot))
                if multiview:
                    result["multiview"] = client.call("multiview", path=os.path.abspath(multiview))
        except BaseException:
            _terminate(process, client)
            raise

        if not keep_alive or not status["ready"]:
            _terminate(process, client)
        else:
            result["next"] = KEEP_ALIVE_HINT

    if profile and not keep_alive:
        if os.path.exists(profile):
            # The profile-report command, not its parsing library: one code path means a profiled run
            # and a re-read of the same capture can never print different numbers.
            result["hotMethods"] = profile_report(path=profile, top=top).payload["report"]
        else:
            result["profileError"] = "async-profiler wrote no file (was the JVM shut down cleanly?)"

    if resolved_coverage and not keep_alive:
        result["coverage"] = resolved_coverage
        if os.path.exists(resolved_coverage):
            os.makedirs(os.path.dirname(COVERAGE_XML_PATH), exist_ok=True)
            build_report([resolved_coverage], CLASSES_DIR, SOURCES_DIR,
                         COVERAGE_XML_PATH, COVERAGE_HTML_DIR)
            result["coverageHtml"] = os.path.join(COVERAGE_HTML_DIR, "index.html")
            result["coverageReport"] = format_coverage(
                COVERAGE_XML_PATH, package_filter=coverage_filter, top=top,
                html_dir=COVERAGE_HTML_DIR).splitlines()
        else:
            result["coverageError"] = "JaCoCo wrote no exec file (was the JVM shut down cleanly?)"
    result["summary"] = summary_line(result)
    return result


@cli_command(name="run-scene")
def run_scene(
    scene: str = "embedded-tmesh",
    property: list[str] | None = None,
    mesh: str = "",
    profile_path: str = "",
    profile_event: str = "cpu",
    coverage: bool = False,
    coverage_path: str = "",
    coverage_filter: str = DEFAULT_PACKAGE_FILTER,
    key: list[str] | None = None,
    key_settle: float = DEFAULT_KEY_SETTLE_SECONDS,
    await_log: str = "",
    timeout: float = 120.0,
    screenshot: str = "",
    multiview: str = "",
    log: str = "",
    skip_build: bool = False,
    keep_alive: bool = False,
    top: int = 25,
    heap: str = "",
) -> CliCommandResult:
    """Build, launch, profile, wait for, optionally screenshot, then shut down a scene.

    The scene binds a free port of its own and publishes it in its own ``tmp/automation/<pid>.json``
    record under this checkout, so parallel scenes never collide; while it is the checkout's one
    headless scene, no other command needs a ``--base-url``.
    A window can stay open alongside one headless scene. A second headless launch is refused
    from the moment the first JVM starts. Use ``ixdar-cli stop-scene <PID>`` to stop just that scene.
    A persistent viewer refreshes imported DSL files and GLSL on the next capture.
    Every run is profiled with async-profiler into its own ``tmp/profiles/<scene>-<time>-<pid>.html``,
    named in the output as ``profile``; a run that shuts its scene down ends with that capture's
    self-time top-N table, and a kept-alive scene's capture is written when ``stop-scene`` stops it.
    When the checkout's ``tmp/scene-host.json`` names a scene host (``ixd wt new`` writes it), the
    JVM runs there behind an ssh tunnel with the same output, paths and exit codes, and an
    unreachable host is refused rather than run locally.

    :param scene: Scene id passed to IxdarWindow (see @SceneAnnotation ids).
    :param property: Repeatable ``key=value`` JVM system property; a ``*.off`` or ``ixdar.model``
        value may be a mesh name such as ``fertility``, and a relative ``*.save`` value resolves
        against the module resources directory.
    :param mesh: Mesh name, alias or path to load as ``ixdar.model`` (see list-meshes).
    :param profile_path: Capture path instead of the per-run one under tmp/profiles; ``%p`` is the pid.
    :param profile_event: async-profiler event: ``cpu`` for time, ``alloc`` to attribute GC pressure
        to allocation sites.
    :param coverage: Record JaCoCo line coverage and report which code the run never executed.
    :param coverage_path: Coverage exec output path (default: jacoco.exec at the repo root).
    :param coverage_filter: Dotted package prefix the coverage summary is restricted to.
    :param key: Repeatable ``KEY`` or ``KEY=REGEX`` keypress to send once the scene is ready. ``KEY``
        is a name with optional modifiers — ``ESCAPE``, ``GRAVE``, ``RIGHT_BRACKET``, ``P``,
        ``SHIFT+P``, ``CTRL+SHIFT+S``; raw GLFW codes are rejected. The regex is awaited in the scene
        log before the next key, since a key's work can run on the render thread long after the
        press returns.
    :param key_settle: Extra seconds to pause after a key that carries no regex; the route already
        waits for the key to be drawn, so this is only for work the scene neither logs nor renders.
    :param await_log: Regex to wait for in the scene log, in addition to readiness.
    :param timeout: Seconds to wait for the scene to become ready.
    :param screenshot: Capture a screenshot to this path once ready.
    :param multiview: Capture an 8-angle multiview composite to this path once ready.
    :param log: Log path (default: next free tmp/logs/<scene>-<mesh>-<n>.log; latest-<scene>.log links the newest).
    :param skip_build: Launch the classes on disk even if stale, after syncing newer resources; by default the build state decides.
        Without it the launch runs no Maven when nothing changed since the last successful build,
        syncs resources, compiles, or clean-compiles, with the reason on one ``build:`` line.
    :param keep_alive: Leave the scene running, returning only once it reports ready; stop it with ``ixdar-cli stop-scene``.
    :param top: How many profile-report hot methods or partly-covered classes to report.
    :param heap: Maximum JVM heap, ``4g`` or ``8g``, for a model that needs it; default is the JVM's own.
    """
    payload = run(
        scene=scene,
        property=property,
        mesh=mesh,
        profile_path=profile_path,
        profile_event=profile_event,
        coverage=coverage,
        coverage_path=coverage_path,
        coverage_filter=coverage_filter,
        key=key,
        key_settle=key_settle,
        await_log=await_log,
        timeout=timeout,
        screenshot=screenshot,
        multiview=multiview,
        log=log,
        skip_build=skip_build,
        keep_alive=keep_alive,
        top=top,
        heap=heap,
    )
    return CliCommandResult(payload=payload, exit_code=0 if payload.get("ok") else 1)
