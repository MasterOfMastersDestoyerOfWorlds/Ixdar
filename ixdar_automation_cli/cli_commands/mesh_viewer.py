"""Launch Ixdar mesh-viewer, optionally load a reference OBJ overlay, and capture a screenshot.

Usage:
    uv run mesh-viewer-compare --dsl hand.dsl --overlay ~/Blends/Hand/Hand.obj
    uv run mesh-viewer-compare --overlay ~/Blends/Hand/Hand.obj --screenshot /tmp/compare.png
    uv run mesh-viewer-compare  # just launch with default skull.dsl
"""

import os
import sys
import time

from ..automation_client import AutomationClient
from ..cli_registry import CliCommandResult, cli_command
from . import run_scene
from .stop_scene import stop_sessions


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
    result = {"ok": True}
    if not no_launch:
        result = run_scene.run(scene="mesh-viewer", property=[f"ixdar.model={dsl}"] if dsl else [],
                               timeout=timeout, keep_alive=True)
        if not result.get("ok"):
            return result
        client = AutomationClient(pid=result["pid"])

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

    if not keep_alive and not no_launch:
        stop_sessions(result["pid"])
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
