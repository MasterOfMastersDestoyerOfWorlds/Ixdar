"""Launch Ixdar mesh-viewer, optionally load a reference OBJ overlay, and capture a screenshot.

Usage:
    uv run mesh-viewer-compare --dsl hand.dsl --overlay ~/Blends/Hand/Hand.obj
    uv run mesh-viewer-compare --overlay ~/Blends/Hand/Hand.obj --screenshot /tmp/compare.png
    uv run mesh-viewer-compare  # just launch with default skull.dsl
"""

import json
import os
import signal
import subprocess
import sys
import time

from ..automation_client import (
    CLI_LAUNCHER,
    LAUNCHER_PROPERTY,
    AutomationClient,
    live_scenes,
    refuse_second_scene,
    register_launch,
)
from ..build_state import IXDAR_APP_DIR, ensure_build, launch_classpath
from ..cli_registry import CliCommandResult, cli_command
from .link_profiler import capture_path, profiler_agent_argument


def _wait_for_server(client: AutomationClient, known_pids: set, timeout: float = 60.0) -> bool:
    """Wait for the viewer this command launched to publish its record and answer health.

    The launched viewer is the scene whose record appears after the launch, so the client is
    pointed at it by pid rather than at whatever already holds a port in this checkout.

    :param client: Client to point at the new scene.
    :param known_pids: Pids of the scenes that were already live before the launch.
    :param timeout: Seconds to wait.
    :return: True once the new scene answers health.
    """
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        fresh = [record for record in live_scenes()
                 if record["pid"] not in known_pids and "baseUrl" in record]
        if fresh:
            client.target = fresh[0]
            client.base_url = fresh[0]["baseUrl"]
            try:
                if client.call("health").get("status") == "ok":
                    return True
            except Exception:
                pass
        time.sleep(1.0)
    return False


def _java_command(dsl: str, profiler_argument: str) -> list[str]:
    """Assemble the JVM command line for a headless mesh viewer on this checkout's classes.

    Headless like every scene the CLI starts, so it never pops a window onto the user's desktop;
    a user who wants to watch opens the scene from VS Code.

    :param dsl: Model passed as ``ixdar.model``, or empty for the viewer's default.
    :param profiler_argument: The ``-agentpath`` from :func:`profiler_agent_argument`, empty only
        when async-profiler is not installed.
    :return: The full argv.
    """
    command = ["java", "-Dixdar.headless=true", "-enableassertions", f"-D{LAUNCHER_PROPERTY}={CLI_LAUNCHER}"]
    if sys.platform == "darwin":
        # GLFW refuses to initialise unless main() is on the process's first thread.
        command.append("-XstartOnFirstThread")
    if profiler_argument:
        command.append(profiler_argument)
    if dsl:
        command.append(f"-Dixdar.model={dsl}")
    command.extend([
        f"-XX:ErrorFile={os.path.join(IXDAR_APP_DIR, 'target', 'hs_err_pid%p.log')}",
        "-cp",
        launch_classpath(),
        "ixdar.canvas.IxdarWindow",
        "mesh-viewer",
    ])
    return command


def run(
    client: AutomationClient,
    dsl: str = "",
    overlay: str = "",
    screenshot: str = "",
    timeout: float = 60.0,
    no_launch: bool = False,
    keep_alive: bool = False,
) -> dict:
    """Launch the mesh viewer (unless already running), optionally overlay an OBJ and screenshot.

    All human-readable progress goes to stderr; the returned dict is the machine-readable result.

    :param client: client for the running scene with ``no_launch``, retargeted at the launched
        viewer otherwise
    :param dsl: model the viewer opens as ``ixdar.model``: a DSL resource name, a ``.dsl`` or mesh
        path (empty uses the skull.dsl default); the shown node is the graph's last statement
    :param overlay: path to a reference OBJ to overlay
    :param screenshot: output path for the screenshot; empty uses the server default
    :param timeout: seconds to wait for server startup
    :param no_launch: skip launching Ixdar (assume already running)
    :param keep_alive: keep Ixdar running after the screenshot
    :return: ``{"ok": True, "overlay"?: ..., "screenshot"?: ...}``
    """
    proc = None
    result = {"ok": True}

    if not no_launch:
        refuse_second_scene("mesh-viewer")
        ensure_build(skip_build=False)
        known_pids = {record["pid"] for record in live_scenes()}
        print(f"Starting mesh-viewer (model: {dsl or 'default'})", file=sys.stderr)
        profiler_argument, profile_pattern = profiler_agent_argument("mesh-viewer")
        proc = subprocess.Popen(
            _java_command(dsl, profiler_argument),
            cwd=IXDAR_APP_DIR,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.PIPE,
        )
        register_launch(proc.pid, "mesh-viewer", headless=True)
        if profiler_argument:
            result["profile"] = capture_path(profile_pattern, proc.pid)
        else:
            result["profileError"] = f"run unprofiled: {profile_pattern}"

        print(f"Waiting for automation server (timeout={timeout}s)...", file=sys.stderr)
        if not _wait_for_server(client, known_pids, timeout):
            print("ERROR: Automation server did not start in time.", file=sys.stderr)
            if proc:
                proc.terminate()
            return {"ok": False, "error": "Automation server did not start in time."}
        print("Server ready.", file=sys.stderr)
        print("Waiting for mesh to load...", file=sys.stderr)
        mesh_deadline = time.monotonic() + 30.0
        while time.monotonic() < mesh_deadline:
            try:
                state = client.call("ui-state")
                mesh_info = state.get("mesh", {})
                verts = mesh_info.get("vertexCount", 0)
                if verts > 0:
                    print(f"Mesh loaded: {verts} vertices, {mesh_info.get('faceCount', 0)} faces", file=sys.stderr)
                    break
            except Exception:
                pass
            time.sleep(1.0)
        else:
            print("WARNING: Mesh did not load within 30s (may be empty or DSL error).", file=sys.stderr)

    if overlay:
        overlay_path = os.path.abspath(os.path.expanduser(overlay))
        print(f"Loading overlay: {overlay_path}", file=sys.stderr)
        try:
            overlay_result = client.call("mesh-overlay", path=overlay_path)
            result["overlay"] = overlay_result
            if not overlay_result.get("ok"):
                print(f"WARNING: overlay load returned: {overlay_result}", file=sys.stderr)
            else:
                print("Overlay loaded.", file=sys.stderr)
                time.sleep(1.0)
        except Exception as e:
            result["overlay"] = {"ok": False, "error": str(e)}
            print(f"WARNING: overlay load failed: {e}", file=sys.stderr)

    if screenshot or overlay or not no_launch:
        print("Taking screenshot...", file=sys.stderr)
        try:
            shot = client.call("screenshot", path=screenshot, inline=False)
            result["screenshot"] = shot
            print(f"Screenshot saved: {shot.get('path', '')}", file=sys.stderr)
        except Exception as e:
            result["screenshot"] = {"ok": False, "error": str(e)}
            print(f"WARNING: screenshot failed: {e}", file=sys.stderr)

    if not keep_alive and proc:
        print("Shutting down Ixdar...", file=sys.stderr)
        try:
            client.call("request-exit")
        except Exception:
            pass
        proc.wait(timeout=10)

    return result


@cli_command(name="mesh-viewer")
def mesh_viewer(
    client: AutomationClient,
    dsl: str = "",
    overlay: str = "",
    screenshot: str = "",
    timeout: float = 60.0,
    no_launch: bool = False,
    keep_alive: bool = False,
) -> CliCommandResult:
    """Launch the mesh viewer headless, optionally overlay a reference OBJ, and screenshot.

    The viewer it launches is profiled like every scene; the output names its capture under
    ``tmp/profiles/`` as ``profile``, written when the viewer exits.

    :param dsl: Model to open: a DSL resource name or a .dsl or mesh path (empty uses skull.dsl).
    :param overlay: Path to a reference OBJ to overlay.
    :param screenshot: Output path for the screenshot (empty uses the server default).
    :param timeout: Seconds to wait for server startup.
    :param no_launch: Skip launching Ixdar (assume it is already running).
    :param keep_alive: Keep Ixdar running after the screenshot.
    """
    payload = run(
        client,
        dsl=dsl,
        overlay=overlay,
        screenshot=screenshot,
        timeout=timeout,
        no_launch=no_launch,
        keep_alive=keep_alive,
    )
    return CliCommandResult(payload=payload, exit_code=0 if payload.get("ok") else 1)
