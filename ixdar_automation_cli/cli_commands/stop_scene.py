"""Stop selected CLI scenes and wait for the processes to exit."""

import os
import signal
import sys
import time
from typing import Annotated

from ..automation_client import (
    CLI_LAUNCHER,
    AutomationClient,
    SceneResolutionError,
    describe_scene,
    forget_scene,
    live_scenes,
    process_alive,
)
from ..cli_registry import CliCommandResult, CliOption, cli_command
from ..scene_host import collect_remote_outputs, signal_remote_scene
from .link_profiler import profile_capture

POLL_SECONDS = 0.2

DEFAULT_SHUTDOWN_TIMEOUT = 30.0

KILL_WAIT_SECONDS = 5.0

# A SIGTERM still runs the JVM's exit, which is when async-profiler writes its capture; a SIGKILL
# loses it, so the kill is only the last resort.
TERM_WAIT_SECONDS = 10.0


def await_exit(pid: int, timeout: float) -> tuple[bool, float]:
    """Poll a process id until it is gone.

    :param pid: Process id to watch.
    :param timeout: Seconds to wait.
    :return: ``(exited, secondsWaited)``.
    """
    started = time.monotonic()
    deadline = started + timeout
    while time.monotonic() < deadline:
        if not process_alive(pid):
            return True, round(time.monotonic() - started, 1)
        time.sleep(POLL_SECONDS)
    return not process_alive(pid), round(time.monotonic() - started, 1)


@cli_command(name="stop-scene")
def stop_scene(
    client: AutomationClient,
    scene_pid: Annotated[int, CliOption(positional=True)] = None,
    all: bool = False,
    timeout: float = DEFAULT_SHUTDOWN_TIMEOUT,
) -> CliCommandResult:
    """Stop the sole CLI scene in this checkout, a specific PID, or all CLI scenes with --all.

    With no arguments, do nothing if none are running and refuse if several are running.
    Use `stop-scene <PID>` to select one or `stop-scene --all` to stop them all.
    Repeating a stop is harmless. Windows opened with F5 are left running.
    Wait for each process to exit and collect its outputs, terminating it if it outlives the timeout.

    :param scene_pid: Positive PID returned by run-scene or launch.
    :param all: Stop all CLI scenes in this checkout.
    :param timeout: Seconds to wait before terminating an unresponsive scene.
    """
    if client.pid or client.base_url or (scene_pid is not None and all):
        raise ValueError("Use stop-scene, stop-scene <PID> or stop-scene --all, without --pid or --base-url.")
    return stop_sessions(scene_pid, timeout, stop_all=all)


def stop_sessions(scene_pid: int | None, timeout: float = DEFAULT_SHUTDOWN_TIMEOUT,
                  *, stop_all: bool = False) -> CliCommandResult:
    """Select and stop sessions from one registry snapshot."""
    if scene_pid is not None and scene_pid <= 0:
        raise ValueError("stop-scene requires a positive PID.")
    scenes = live_scenes()
    targets = [row for row in scenes if row.get("launcher") == CLI_LAUNCHER
               and (scene_pid is None or row["pid"] == scene_pid)]
    if len(targets) > 1 and not stop_all:
        raise SceneResolutionError("Multiple CLI scenes are running. Use stop-scene <PID> or stop-scene --all.",
                                   targets)
    untouched = [describe_scene(row) for row in scenes if scene_pid is None and row.get("launcher") != CLI_LAUNCHER]
    stopped = []
    for record in targets:
        entry = {"pid": record.get("pid"), "port": record.get("port"), "scene": record.get("scene")}
        if "baseUrl" not in record:
            signal_remote_scene(record, signal.SIGTERM)
            os.kill(int(record["pid"]), signal.SIGTERM)
            entry["accepted"] = False
            entry["note"] = "still starting, so sent SIGTERM"
            stopped.append(entry)
            continue
        try:
            scene_client = AutomationClient(record["baseUrl"], retries=1)
            entry["accepted"] = bool(scene_client.call("request-exit").get("accepted"))
        except Exception as unreachable:
            entry["accepted"] = False
            entry["error"] = f"no scene answered {record['baseUrl']}: {unreachable}"
        stopped.append(entry)

    deadline = time.monotonic() + timeout
    for entry, record in zip(stopped, targets):
        pid = entry["pid"]
        entry["exited"], entry["waitedSeconds"] = await_exit(
            int(pid), max(0.0, deadline - time.monotonic()))
        if not entry["exited"]:
            signal_remote_scene(record, signal.SIGTERM)
            os.kill(int(pid), signal.SIGTERM)
            entry["terminated"] = True
            entry["exited"], _ = await_exit(int(pid), TERM_WAIT_SECONDS)
        if not entry["exited"]:
            # Windows has no SIGKILL; its SIGTERM already calls TerminateProcess.
            hard_kill = getattr(signal, "SIGKILL", signal.SIGTERM)
            signal_remote_scene(record, hard_kill)
            os.kill(int(pid), hard_kill)
            entry["killed"] = True
            entry["exited"], _ = await_exit(int(pid), KILL_WAIT_SECONDS)
        if entry["exited"]:
            collect_remote_outputs(record)
            forget_scene(int(pid))
            how = ("killed after the timeout" if entry.get("killed")
                   else "terminated after the timeout" if entry.get("terminated") else "exited")
            print(f"pid {pid} ({entry['scene']}): {how}", file=sys.stderr)
            entry["profile"] = profile_capture(int(record.get("jvmPid", pid)))
            if not entry["profile"]:
                entry["profileError"] = ("no capture: the JVM was killed or crashed before it could write one"
                                         if entry.get("killed") else "no capture under tmp/profiles for this pid")
        else:
            entry["error"] = f"process {pid} still alive after {timeout}s and a SIGKILL"
            print(f"pid {pid} ({entry['scene']}): STILL ALIVE", file=sys.stderr)

    ok = all(entry["exited"] for entry in stopped)
    payload: dict = {"ok": ok, "stopped": stopped}
    if untouched:
        payload["leftRunning"] = untouched
        payload["note"] = "Scenes opened outside ixdar-cli are left running."
    return CliCommandResult(payload=payload, exit_code=0 if ok else 1)
