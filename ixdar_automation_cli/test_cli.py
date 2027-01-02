import ast
import http.server
import io
import json
import os
import shutil
import subprocess
import struct
import sys
import tempfile
import threading
import unittest
import urllib.error
import zlib
from pathlib import Path
from unittest.mock import patch

from ixdar_automation_cli import automation_client
from ixdar_automation_cli import build_state
from ixdar_automation_cli import checkout
from ixdar_automation_cli import collection_manifest
from ixdar_automation_cli import dsl_skill
from ixdar_automation_cli import ixdar_cli
from ixdar_automation_cli import mesh_catalog
from ixdar_automation_cli import quilt_mesh_fingerprint
from ixdar_automation_cli.cli_commands import gen_docs
from ixdar_automation_cli.cli_commands import install_alias
from ixdar_automation_cli.cli_commands import launch_entry
from ixdar_automation_cli.cli_commands import link_profiler
from ixdar_automation_cli.cli_commands import mesh_viewer
from ixdar_automation_cli.cli_commands import model_sweep
from ixdar_automation_cli.cli_commands import teavm_build
from ixdar_automation_cli import png_image
from ixdar_automation_cli import quilt_mesh_fingerprint
from ixdar_automation_cli import run_logs
from ixdar_automation_cli import scene_host
from ixdar_automation_cli.cli_commands import image_commands
from ixdar_automation_cli.cli_commands import new_scene
from ixdar_automation_cli.cli_commands import run_scene
from ixdar_automation_cli.cli_commands import stop_scene
from ixdar_automation_cli.cli_registry import cli_command, get_registry


def write_test_png(path, width, height, pixel, filter_type=0):
    """Write an 8-bit RGB PNG so image tests do not need a rendered screenshot or Pillow.

    :param path: file to write
    :param width: image width in pixels
    :param height: image height in pixels
    :param pixel: callable taking x and y and returning an (r, g, b) tuple
    :param filter_type: PNG row filter to encode with; 0 is none, 2 is up, 4 is Paeth
    """
    def chunk(tag, body):
        return struct.pack(">I", len(body)) + tag + body + struct.pack(">I", zlib.crc32(tag + body))

    raw = b""
    previous = bytes(width * 3)
    for y in range(height):
        row = b"".join(bytes(pixel(x, y)) for x in range(width))
        if filter_type == 0:
            encoded = row
        elif filter_type == 2:
            encoded = bytes((row[i] - previous[i]) & 0xFF for i in range(len(row)))
        else:
            raise ValueError(f"test writer does not encode filter {filter_type}")
        raw += bytes([filter_type]) + encoded
        previous = row
    with open(path, "wb") as handle:
        handle.write(
            b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw))
            + chunk(b"IEND", b"")
        )


class FakeResponse:
    def __init__(self, payload):
        self._payload = payload

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        return False

    def read(self):
        return json.dumps(self._payload).encode("utf-8")


class FakeProcess:
    """Stands in for the launched JVM: alive until told otherwise, with a pid."""

    def __init__(self, exit_code=None):
        self.exit_code = exit_code
        self.pid = 4242

    def poll(self):
        return self.exit_code

    def wait(self, timeout=0):
        return self.exit_code or 0


class FakeHealthClient:
    """An automation client whose health flips to ready after a set number of polls."""

    def __init__(self, ready_after):
        self.ready_after = ready_after
        self.polls = 0
        self.base_url = "http://127.0.0.1:47999"

    def call(self, command):
        assert command == "health", command
        self.polls += 1
        return {"status": "ok", "sceneReady": self.polls > self.ready_after}


HEADLESS_SCENE = {"port": 47960, "pid": 7001, "scene": "mesh-viewer", "headless": True,
                  "launcher": "ixdar-cli", "baseUrl": "http://127.0.0.1:47960"}


def write_scene_record(root: str, record: dict) -> str:
    """Publish a scene record the way AutomationPortFile does, under a checkout's tmp/automation.

    :param root: Checkout root.
    :param record: Record fields; ``pid`` names the file.
    :return: The record's path.
    """
    directory = automation_client.records_directory(root)
    os.makedirs(directory, exist_ok=True)
    path = os.path.join(directory, f"{record['pid']}.json")
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(record, handle)
    return path


def dead_pid() -> int:
    """A pid that named a process which has since exited.

    :return: The exited process's pid.
    """
    process = subprocess.Popen(["true"])
    process.wait()
    return process.pid


class SceneResolutionTest(unittest.TestCase):
    """Two scenes in one checkout: the F5 window and the headless scene ixdar-cli launched."""

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = make_checkout(directory.name)
        # Live pids of processes the test owns: this one and its parent stand in for two JVMs.
        self.windowed = {"port": 47970, "pid": os.getppid(), "scene": "craw-50", "headless": False}
        self.headless = {"port": 47971, "pid": os.getpid(), "scene": "craw-50", "headless": True}

    def test_two_records_in_one_checkout_resolve_to_the_headless_scene(self):
        write_scene_record(self.root, self.windowed)
        write_scene_record(self.root, self.headless)
        self.assertEqual(2, len(automation_client.live_scenes(self.root)))
        target = automation_client.resolve_target(root=self.root)
        self.assertEqual(47971, target["port"])
        self.assertEqual("http://127.0.0.1:47971", target["baseUrl"])

    def test_a_windowed_scene_alone_is_refused_and_listed(self):
        write_scene_record(self.root, self.windowed)
        with self.assertRaises(automation_client.SceneResolutionError) as refusal:
            automation_client.resolve_target(root=self.root)
        self.assertIn("port=47970", str(refusal.exception))
        self.assertIn("windowed", str(refusal.exception))
        self.assertEqual([47970], [scene["port"] for scene in refusal.exception.scenes])

    def test_a_windowed_scene_is_reached_when_named(self):
        write_scene_record(self.root, self.windowed)
        write_scene_record(self.root, self.headless)
        by_pid = automation_client.resolve_target(pid=self.windowed["pid"], root=self.root)
        self.assertEqual(47970, by_pid["port"])
        by_url = automation_client.resolve_target("http://127.0.0.1:47970", root=self.root)
        self.assertEqual(self.windowed["pid"], by_url["pid"])
        self.assertFalse(by_url["headless"])

    def test_two_headless_scenes_are_an_ambiguity_not_a_guess(self):
        write_scene_record(self.root, self.headless)
        write_scene_record(self.root, {**self.windowed, "port": 47972, "headless": True})
        with self.assertRaises(automation_client.SceneResolutionError) as refusal:
            automation_client.resolve_target(root=self.root)
        self.assertIn("2 headless scenes", str(refusal.exception))
        self.assertIn("port=47971", str(refusal.exception))
        self.assertIn("port=47972", str(refusal.exception))

    def test_a_record_of_a_dead_pid_is_dropped_and_deleted(self):
        stale = write_scene_record(self.root, {**self.headless, "port": 47973, "pid": dead_pid()})
        write_scene_record(self.root, self.headless)
        self.assertEqual([47971], [scene["port"] for scene in automation_client.live_scenes(self.root)])
        self.assertFalse(os.path.exists(stale))
        self.assertEqual(47971, automation_client.resolve_target(root=self.root)["port"])

    def test_an_empty_checkout_refuses_instead_of_falling_back_to_a_default_port(self):
        with self.assertRaisesRegex(automation_client.SceneResolutionError, "no scene is running"):
            automation_client.resolve_target(root=self.root)

    @patch("urllib.request.urlopen")
    def test_a_command_names_the_scene_it_talked_to(self, urlopen):
        write_scene_record(self.root, self.windowed)
        write_scene_record(self.root, self.headless)
        urlopen.return_value = FakeResponse({"ok": True, "azimuth": 0.5})
        output = io.StringIO()
        with patch.object(automation_client, "checkout_root", return_value=self.root), \
                patch("sys.stdout", output):
            self.assertEqual(0, ixdar_cli.main(["orbit-get"]))
        self.assertTrue(urlopen.call_args[0][0].full_url.startswith("http://127.0.0.1:47971/"))
        self.assertIn("port=47971", json.loads(output.getvalue())["target"])

    @patch("urllib.request.urlopen")
    def test_stop_all_never_stops_an_f5_window(self, urlopen):
        write_scene_record(self.root, self.windowed)
        output = io.StringIO()
        with patch.object(automation_client, "checkout_root", return_value=self.root), \
                patch("sys.stdout", output):
            self.assertEqual(0, ixdar_cli.main(["stop-scene", "--all"]))
        urlopen.assert_not_called()
        report = json.loads(output.getvalue())
        self.assertEqual([], report["stopped"])
        self.assertIn("port=47970", report["leftRunning"][0])


class SceneLifecycleTest(unittest.TestCase):
    def setUp(self):
        # Fake processes must never see or write the user's live registry.
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        registry = patch.object(automation_client, "records_directory", return_value=directory.name)
        registry.start()
        self.addCleanup(registry.stop)
        for module in (run_scene, launch_entry):
            patcher = patch.object(module, "scene_host", return_value=None)
            patcher.start()
            self.addCleanup(patcher.stop)

    def test_checkout_root_is_the_working_directory_s_checkout(self):
        with tempfile.TemporaryDirectory() as directory:
            root = os.path.realpath(directory)
            os.makedirs(os.path.join(root, "ixdar-app", "src"))
            with open(os.path.join(root, "pom.xml"), "w", encoding="utf-8") as handle:
                handle.write("<project/>")
            previous = os.getcwd()
            try:
                os.chdir(os.path.join(root, "ixdar-app", "src"))
                self.assertEqual(root, checkout.checkout_root())
            finally:
                os.chdir(previous)

    def test_a_film_worktree_pairs_with_the_ixdar_worktree_of_its_name_else_the_cli_s_checkout(self):
        with tempfile.TemporaryDirectory() as directory:
            home = os.path.realpath(directory)
            ixdar = make_checkout(os.path.join(home, "Ixdar"))
            film = os.path.join(home, "cromwell_movie", ".claude", "worktrees", "dsl-1")
            os.makedirs(os.path.join(film, "assets"))
            with open(os.path.join(film, ".git"), "w", encoding="utf-8") as handle:
                handle.write("gitdir: elsewhere\n")
            previous = os.getcwd()
            try:
                os.chdir(os.path.join(film, "assets"))
                with patch.object(checkout, "PACKAGE_ROOT", ixdar):
                    self.assertEqual(film, checkout.workspace_root())
                    self.assertEqual(ixdar, checkout.checkout_root())
                    paired = make_checkout(os.path.join(ixdar, ".claude", "worktrees", "dsl-1"))
                    self.assertEqual(paired, checkout.checkout_root())
                # A CLI installed in another Ixdar worktree still pairs through the main checkout.
                other = make_checkout(os.path.join(ixdar, ".claude", "worktrees", "tool-1"))
                with patch.object(checkout, "PACKAGE_ROOT", other):
                    self.assertEqual(paired, checkout.checkout_root())
            finally:
                os.chdir(previous)

    def test_read_port_file_accepts_json_and_a_bare_number(self):
        with tempfile.TemporaryDirectory() as directory:
            json_file = os.path.join(directory, "automation.port")
            with open(json_file, "w", encoding="utf-8") as handle:
                handle.write('{"port": 47901, "pid": 1234}\n')
            self.assertEqual({"port": 47901, "pid": 1234},
                             automation_client.read_port_file(json_file))
            with open(json_file, "w", encoding="utf-8") as handle:
                handle.write("47902\n")
            self.assertEqual({"port": 47902}, automation_client.read_port_file(json_file))
            self.assertEqual({}, automation_client.read_port_file(
                os.path.join(directory, "absent.port")))


    def test_await_scene_keeps_waiting_until_the_scene_is_ready(self):
        # A log line matching --await-log used to end the wait on its own, handing back a scene
        # too young to screenshot; readiness is now required as well.
        client = FakeHealthClient(ready_after=2)
        with tempfile.TemporaryDirectory() as directory:
            log_path = os.path.join(directory, "scene.log")
            with open(log_path, "w", encoding="utf-8") as handle:
                handle.write("layout committed\nlayout committed again\n")
            with patch("time.sleep"):
                status = run_scene._await_scene(
                    client, FakeProcess(), log_path, "layout committed", timeout=30.0)
        self.assertTrue(status["ready"])
        self.assertEqual(2, len(status["matched"]))
        self.assertEqual(3, client.polls)

    def test_await_scene_reports_a_crash_without_waiting_out_the_timeout(self):
        client = FakeHealthClient(ready_after=1000)
        with tempfile.TemporaryDirectory() as directory:
            log_path = os.path.join(directory, "scene.log")
            with open(log_path, "w", encoding="utf-8") as handle:
                handle.write('Exception in thread "main" java.lang.IllegalStateException: no layout\n'
                             "\tat ixdar.scenes.QuadLayoutScene.initGL(QuadLayoutScene.java:88)\n")
            with patch("time.sleep"):
                status = run_scene._await_scene(client, FakeProcess(), log_path, "", timeout=30.0)
        self.assertFalse(status["ready"])
        self.assertIn("IllegalStateException", status["crash"][0])

    def test_await_scene_follows_the_port_the_scene_actually_bound(self):
        # The picked port is only a request; if the JVM had to fall back, the port file is the
        # authority and its pid is what proves the file belongs to this scene.
        client = FakeHealthClient(ready_after=1)
        client.base_url = "http://127.0.0.1:47910"
        process = FakeProcess()
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "read_port_file",
                             return_value={"port": 47911, "pid": process.pid}), \
                patch("time.sleep"):
            status = run_scene._await_scene(
                client, process, os.path.join(directory, "scene.log"), "", timeout=30.0)
        self.assertTrue(status["ready"])
        self.assertEqual("http://127.0.0.1:47911", client.base_url)

    def test_await_scene_ignores_a_port_file_left_by_another_scene(self):
        client = FakeHealthClient(ready_after=0)
        client.base_url = "http://127.0.0.1:47912"
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "read_port_file",
                             return_value={"port": 47913, "pid": 1}), \
                patch("time.sleep"):
            run_scene._await_scene(
                client, FakeProcess(), os.path.join(directory, "scene.log"), "", timeout=30.0)
        self.assertEqual("http://127.0.0.1:47912", client.base_url)

    def test_crash_headline_names_the_exception_and_its_first_frame(self):
        headline = run_scene.crash_headline([
            'Exception in thread "main" java.lang.IllegalStateException: no layout',
            "\tat ixdar.scenes.QuadLayoutScene.initGL(QuadLayoutScene.java:88)",
            "\tat ixdar.canvas.Canvas3D.run(Canvas3D.java:210)",
        ])
        self.assertEqual(
            "java.lang.IllegalStateException: no layout "
            "(at ixdar.scenes.QuadLayoutScene.initGL(QuadLayoutScene.java:88))",
            headline)
        self.assertEqual("", run_scene.crash_headline([]))

    def test_summary_line_carries_outcome_scene_mesh_port_and_screenshot(self):
        line = run_scene.summary_line({
            "ok": True,
            "scene": "quad-layout",
            "port": 47904,
            "mesh": {"name": "rockerarm", "vertices": 10044, "faces": 20088},
            "screenshot": {"path": "/tmp/shot.png"},
        })
        self.assertEqual(
            "ok scene=quad-layout mesh=rockerarm V=10044 F=20088 port=47904 "
            "screenshot=/tmp/shot.png",
            line)

    def test_sync_resources_copies_only_the_files_newer_than_their_class_copy(self):
        with tempfile.TemporaryDirectory() as directory:
            resources = os.path.join(directory, "resources", "dsl")
            classes = os.path.join(directory, "classes", "dsl")
            os.makedirs(resources)
            os.makedirs(classes)
            for stem in ("fresh", "stale"):
                with open(os.path.join(resources, stem + ".dsl"), "w", encoding="utf-8") as handle:
                    handle.write("node loadMesh {}")
            with open(os.path.join(classes, "stale.dsl"), "w", encoding="utf-8") as handle:
                handle.write("node loadMesh {}")
            os.utime(os.path.join(classes, "stale.dsl"), (2 ** 31, 2 ** 31))
            with patch.object(build_state, "RESOURCES_DIR", os.path.dirname(resources)), \
                    patch.object(build_state, "CLASSES_DIR", os.path.dirname(classes)):
                copied = build_state.sync_resources()
            self.assertEqual([os.path.join("dsl", "fresh.dsl")], copied)
            self.assertTrue(os.path.exists(os.path.join(classes, "fresh.dsl")))

    def test_review_files_never_invalidate_a_build_or_sync_to_classes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            resources = root / build_state.RESOURCES_INPUT
            resources.mkdir(parents=True)
            for output in build_state.BUILD_OUTPUTS:
                (root / output).mkdir(parents=True)
            (resources / "texture.png").touch()
            baseline = build_state.build_inputs(directory)
            legacy = dict(baseline)
            for name in ("skull.dslnotes", "skull.dslnotes.lock", "skull.dsl.id.dslnotes.png", ".review123.tmp",
                         "skull.dsl.01234567-0123-0123-0123-0123456789ab.png"):
                (resources / name).touch()
                legacy[str(Path(build_state.RESOURCES_INPUT) / name)] = 1
            self.assertEqual(baseline, build_state.build_inputs(directory))
            with patch.object(build_state, "RESOURCES_DIR", str(resources)), \
                    patch.object(build_state, "CLASSES_DIR", str(root / build_state.BUILD_OUTPUTS[0])):
                self.assertEqual(["texture.png"], build_state.sync_resources())
            (root / build_state.BUILD_STAMP).write_text(json.dumps({"inputs": legacy}))
            self.assertEqual(build_state.BUILD_CURRENT, build_state.build_decision(directory, baseline)[0])
            (resources / "texture.png").unlink()
            self.assertEqual(build_state.BUILD_CLEAN,
                             build_state.build_decision(directory, build_state.build_inputs(directory))[0])

    def test_launch_lock_excludes_another_process_and_allows_nested_build(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(build_state, "REPO_DIR", directory):
            command = [sys.executable, "-c", """
from ixdar_automation_cli import build_state
import sys
build_state.REPO_DIR = sys.argv[1]
build_state.exclusive_launch(lambda: None)()
""", directory]
            with build_state._checkout_lock(directory):
                build_state.exclusive_launch(lambda: None)()
                busy = subprocess.run(command, capture_output=True, text=True)
                self.assertNotEqual(0, busy.returncode)
                self.assertIn("already in progress", busy.stderr)
                with tempfile.TemporaryDirectory() as other:
                    subprocess.run(command[:-1] + [other], check=True)
            subprocess.run(command, check=True)

    def test_build_decision_covers_every_build_state(self):
        # Each case is a fake checkout: a built tree whose stamp recorded its inputs, then one
        # change. No Maven runs; the decision reads only paths, mtimes and the stamp.
        built_at = 1_700_000_000
        files = ("pom.xml", "annotations/pom.xml", "ixdar-app/pom.xml",
                 "annotations/src/main/java/ixdar/annotations/scene/SceneRegistry.java",
                 "ixdar-app/src/main/java/ixdar/scenes/Plain.java",
                 "ixdar-app/src/main/resources/dsl/fixture.dsl",
                 "ixdar-app/target/classes/ixdar/scenes/Plain.class",
                 "annotations/target/classes/ixdar/annotations/scene/SceneRegistry.class")

        def checkout(directory, stamp=True):
            for relative in files:
                path = os.path.join(directory, relative)
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write("x")
                os.utime(path, (built_at, built_at))
            if stamp:
                with open(os.path.join(directory, build_state.BUILD_STAMP), "w", encoding="utf-8") as handle:
                    json.dump({"built": built_at, "inputs": build_state.build_inputs(directory)}, handle)

        def touch(directory, relative):
            path = os.path.join(directory, relative)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "a", encoding="utf-8") as handle:
                handle.write("y")
            os.utime(path, (built_at + 60, built_at + 60))

        def rename_keeping_mtime(directory, relative, new_relative):
            os.rename(os.path.join(directory, relative), os.path.join(directory, new_relative))

        def remove(directory, relative):
            os.remove(os.path.join(directory, relative))

        def old_copy(directory, relative):
            path = os.path.join(directory, relative)
            with open(path, "w", encoding="utf-8") as handle:
                handle.write("restored")
            os.utime(path, (built_at - 600, built_at - 600))

        source = "ixdar-app/src/main/java/ixdar/scenes/Plain.java"
        resource = "ixdar-app/src/main/resources/dsl/fixture.dsl"
        cases = [
            ("nothing changed", lambda d: None, build_state.BUILD_CURRENT, "no input changed"),
            ("resource edited", lambda d: touch(d, resource), build_state.BUILD_RESOURCES, "fixture.dsl"),
            ("resource added", lambda d: touch(d, "ixdar-app/src/main/resources/dsl/new.dsl"),
             build_state.BUILD_RESOURCES, "new.dsl"),
            ("resource removed", lambda d: remove(d, resource), build_state.BUILD_CLEAN, "resource removed"),
            ("source edited", lambda d: touch(d, source), build_state.BUILD_INCREMENTAL, "Plain.java"),
            ("source replaced by an older copy", lambda d: old_copy(d, source),
             build_state.BUILD_INCREMENTAL, "Plain.java"),
            ("source renamed with its mtime", lambda d: rename_keeping_mtime(
                d, source, "ixdar-app/src/main/java/ixdar/scenes/Renamed.java"),
             build_state.BUILD_INCREMENTAL, "2 source(s)"),
            ("source deleted", lambda d: remove(d, source), build_state.BUILD_INCREMENTAL, "Plain.java"),
            ("annotations source edited", lambda d: touch(
                d, "annotations/src/main/java/ixdar/annotations/scene/SceneRegistry.java"),
             build_state.BUILD_CLEAN, "annotations changed"),
            ("app pom edited", lambda d: touch(d, "ixdar-app/pom.xml"), build_state.BUILD_CLEAN,
             "pom changed"),
            ("parent pom edited with a source", lambda d: (touch(d, source), touch(d, "pom.xml")),
             build_state.BUILD_CLEAN, "pom changed"),
            ("classes deleted", lambda d: shutil.rmtree(os.path.join(d, "ixdar-app", "target", "classes")),
             build_state.BUILD_CLEAN, "missing"),
            ("annotations classes deleted",
             lambda d: shutil.rmtree(os.path.join(d, "annotations", "target", "classes")),
             build_state.BUILD_CLEAN, "missing"),
            ("stamp deleted by an interrupted or failed build",
             lambda d: remove(d, build_state.BUILD_STAMP), build_state.BUILD_CLEAN,
             "no successful build recorded"),
            ("stamp truncated", lambda d: open(os.path.join(d, build_state.BUILD_STAMP), "w").close(),
             build_state.BUILD_CLEAN, "no successful build recorded"),
        ]
        for name, change, mode, reason in cases:
            with self.subTest(name), tempfile.TemporaryDirectory() as directory:
                checkout(directory)
                change(directory)
                decided, why = build_state.build_decision(directory, build_state.build_inputs(directory))
                self.assertEqual(mode, decided)
                self.assertIn(reason, why)
        with tempfile.TemporaryDirectory() as directory:
            checkout(directory, stamp=False)
            self.assertEqual((build_state.BUILD_CLEAN, "no successful build recorded"),
                             build_state.build_decision(directory, build_state.build_inputs(directory)))

    def test_ensure_build_stamps_only_a_build_that_succeeded(self):
        with tempfile.TemporaryDirectory() as directory:
            for output in build_state.BUILD_OUTPUTS:
                os.makedirs(os.path.join(directory, output))
            source = os.path.join(directory, build_state.SOURCES_INPUT, "Plain.java")
            os.makedirs(os.path.dirname(source))
            with open(source, "w", encoding="utf-8") as handle:
                handle.write("class Plain {}")
            stamp = os.path.join(directory, build_state.BUILD_STAMP)
            classpath = os.path.join(directory, "CP")
            with open(classpath, "w", encoding="utf-8") as handle:
                handle.write("")
            maven_calls: list[list[str]] = []

            def failing_maven(args, description, **options):
                maven_calls.append(args)
                raise RuntimeError("Building failed")

            with patch.object(build_state, "REPO_DIR", directory), \
                    patch.object(build_state, "CLASSPATH_FILE", classpath), \
                    patch.object(build_state, "run_maven", side_effect=failing_maven):
                with self.assertRaises(RuntimeError):
                    build_state.ensure_build(skip_build=False)
            self.assertEqual(["-q", "clean", "compile"], maven_calls[0])
            self.assertFalse(os.path.exists(stamp))

            with patch.object(build_state, "REPO_DIR", directory), \
                    patch.object(build_state, "CLASSPATH_FILE", classpath), \
                    patch.object(build_state, "run_maven", side_effect=lambda *a, **k: maven_calls.append(a[0])):
                build_state.ensure_build(skip_build=False)
                self.assertTrue(os.path.exists(stamp))
                build_state.ensure_build(skip_build=False)
            self.assertEqual(2, len(maven_calls), "a current tree must not run Maven")

    def test_run_scene_puts_the_crash_inline_and_reports_its_port(self):
        crash = ['Exception in thread "main" java.lang.IllegalStateException: no layout',
                 "\tat ixdar.scenes.QuadLayoutScene.initGL(QuadLayoutScene.java:88)"]
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "_java_command", return_value=["java", "-version"]), \
                patch.object(run_scene, "free_port", return_value=47905), \
                patch.object(run_scene, "register_launch"), \
                patch.object(run_scene, "point_latest"), \
                patch.object(run_scene, "_terminate"), \
                patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                patch.object(run_scene, "_await_scene", return_value={
                    "ready": False, "exited": False, "matched": [], "crash": crash, "waited": 3.0}):
            result = run_scene.run(scene="quad-layout",
                                   log=os.path.join(directory, "scene.log"))
        self.assertFalse(result["ok"])
        self.assertEqual(47905, result["port"])
        self.assertEqual("http://127.0.0.1:47905", result["baseUrl"])
        self.assertIn("IllegalStateException", result["error"])
        self.assertIn("QuadLayoutScene.java:88", result["error"])
        self.assertIn("FAILED", result["summary"])

    def test_run_scene_mesh_sets_the_common_model_property_for_every_scene(self):
        captured: list[list[str]] = []

        def capture(scene, properties, profiler_argument, coverage_path, heap=""):
            captured.append(properties)
            return ["java", "-version"]

        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "_java_command", side_effect=capture), \
                patch.object(run_scene, "free_port", return_value=47906), \
                patch.object(run_scene, "register_launch"), \
                patch.object(run_scene, "point_latest"), \
                patch.object(run_scene, "_terminate"), \
                patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                patch.object(run_scene, "_await_scene", return_value={
                    "ready": False, "exited": True, "matched": [], "crash": [], "waited": 1.0}):
            run_scene.run(scene="cross-field-exam", mesh="fertility",
                          log=os.path.join(directory, "scene.log"))
        model = [entry for entry in captured[0] if entry.startswith("ixdar.model=")]
        self.assertEqual(1, len(model))
        self.assertTrue(model[0].endswith("fertility_in_tri.off"), model[0])
        self.assertIn("ixdar.automation.port=47906", captured[0])

    def test_run_scene_keep_alive_names_the_model_switch_command(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "_java_command", return_value=["java", "-version"]), \
                patch.object(run_scene, "free_port", return_value=47907), \
                patch.object(run_scene, "register_launch"), \
                patch.object(run_scene, "_mesh_summary", return_value={}), \
                patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                patch.object(run_scene, "_await_scene", return_value={
                    "ready": True, "exited": False, "matched": [], "crash": [], "waited": 1.0}):
            result = run_scene.run(scene="quad-layout", keep_alive=True,
                                   log=os.path.join(directory, "scene.log"))
        self.assertTrue(result["ok"])
        self.assertIn("ixdar-cli model <name>", result["next"])

    def test_run_scene_profiles_every_run_into_a_capture_named_by_its_pid(self):
        captured: list[str] = []

        def capture(scene, properties, profiler_argument, coverage_path, heap=""):
            captured.append(profiler_argument)
            return ["java", "-version"]

        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "profiler_agent_argument", return_value=(
                    "-agentpath:/lib/libasyncProfiler.so=start,event=cpu,file=/p/quad-layout-%p.html",
                    "/p/quad-layout-%p.html")), \
                patch.object(run_scene, "_java_command", side_effect=capture), \
                patch.object(run_scene, "free_port", return_value=47910), \
                patch.object(run_scene, "register_launch"), \
                patch.object(run_scene, "_mesh_summary", return_value={}), \
                patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                patch.object(run_scene, "_await_scene", return_value={
                    "ready": True, "exited": False, "matched": [], "crash": [], "waited": 1.0}):
            result = run_scene.run(scene="quad-layout", keep_alive=True,
                                   log=os.path.join(directory, "scene.log"))
        # No flag asks for it: the agent is on the command line of a plain run.
        self.assertTrue(captured[0].startswith("-agentpath:"))
        self.assertEqual(f"/p/quad-layout-{FakeProcess().pid}.html", result["profile"])

    def test_run_scene_still_starts_unprofiled_when_async_profiler_is_missing(self):
        captured: list[str] = []

        def capture(scene, properties, profiler_argument, coverage_path, heap=""):
            captured.append(profiler_argument)
            return ["java", "-version"]

        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "profiler_agent_argument",
                             return_value=("", "async-profiler library not found")), \
                patch.object(run_scene, "_java_command", side_effect=capture), \
                patch.object(run_scene, "free_port", return_value=47911), \
                patch.object(run_scene, "register_launch"), \
                patch.object(run_scene, "_mesh_summary", return_value={}), \
                patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                patch.object(run_scene, "_await_scene", return_value={
                    "ready": True, "exited": False, "matched": [], "crash": [], "waited": 1.0}):
            result = run_scene.run(scene="quad-layout", keep_alive=True,
                                   log=os.path.join(directory, "scene.log"))
        self.assertEqual("", captured[0])
        self.assertNotIn("profile", result)
        self.assertIn("not found", result["profileError"])

    def test_relative_save_property_resolves_against_the_module_resources(self):
        resolved = mesh_catalog.resolve_scene_properties(["quadLayout.save=quadlayout/probe.qlay"])
        self.assertEqual(
            ["quadLayout.save="
             + os.path.join(mesh_catalog.MODULE_RESOURCES_DIR, "quadlayout", "probe.qlay")],
            resolved)

    def test_model_property_resolves_a_mesh_name_and_leaves_other_tokens_alone(self):
        resolved = mesh_catalog.resolve_scene_properties(
            ["ixdar.model=fertility", "ixdar.model=graph:Skull"])
        self.assertTrue(resolved[0].endswith("fertility_in_tri.off"), resolved[0])
        self.assertEqual("ixdar.model=graph:Skull", resolved[1])

    def test_shutdown_returns_only_after_the_process_is_gone(self):
        alive = [True, True, False]
        scene = {**HEADLESS_SCENE, "port": 47907, "pid": 9911, "baseUrl": "http://127.0.0.1:47907"}
        with patch.object(stop_scene, "live_scenes", return_value=[scene]), \
                patch.object(stop_scene, "process_alive", side_effect=lambda pid: alive.pop(0)), \
                patch("time.sleep"), \
                patch("urllib.request.urlopen",
                      return_value=FakeResponse({"ok": True, "accepted": True})):
            exit_code = ixdar_cli.main(["stop-scene", "--all"])
        self.assertEqual(0, exit_code)
        self.assertEqual([], alive)

    def test_shutdown_kills_a_process_that_outlives_the_timeout(self):
        scene = {**HEADLESS_SCENE, "port": 47908, "pid": 9912, "baseUrl": "http://127.0.0.1:47908"}
        output = io.StringIO()
        with patch.object(stop_scene, "live_scenes", return_value=[scene]), \
                patch.object(stop_scene, "process_alive", return_value=True), \
                patch.object(stop_scene.os, "kill") as kill, \
                patch.object(stop_scene, "TERM_WAIT_SECONDS", 0.01), \
                patch.object(stop_scene, "KILL_WAIT_SECONDS", 0.01), \
                patch("time.sleep"), \
                patch("sys.stdout", output), \
                patch("urllib.request.urlopen",
                      return_value=FakeResponse({"ok": True, "accepted": True})):
            exit_code = ixdar_cli.main(["stop-scene", "--all", "--timeout", "0.01"])
        # SIGTERM first, which still lets async-profiler write its capture; the fake pid never dies,
        # even to SIGKILL, so the command says so instead of claiming it.
        self.assertEqual([(9912, stop_scene.signal.SIGTERM), (9912, stop_scene.signal.SIGKILL)],
                         [call.args for call in kill.call_args_list])
        self.assertEqual(1, exit_code)
        stopped = json.loads(output.getvalue())["stopped"][0]
        self.assertTrue(stopped["killed"])
        self.assertFalse(stopped["exited"])

    def test_no_registry_command_shadows_a_route(self):
        # A registry command named after a route used to hide it; the CLI's waiting shutdown
        # calls the route the Java side names request-exit.
        server_commands = ixdar_cli._server_commands()
        self.assertEqual(set(), set(get_registry()) & set(server_commands))
        self.assertNotIn("shutdown", get_registry())
        self.assertIn("stop-scene", get_registry())
        for route_name in ("request-exit", "terminal", "mesh-overlay"):
            self.assertIn(route_name, server_commands)


class LaunchEntryTest(unittest.TestCase):
    LAUNCH_JSON = """{
  // A launch entry, with a comment.
  "version": "0.2.0",
  "configurations": [
    {
      "name": "Mesh Node Viewer",
      "mainClass": "ixdar.platform.gl.lwjgl.IxdarWindow",
      "args": "mesh-viewer",
      "vmArgs": ["${config:java.profiler.args}", "-Xmx4g"],
      "cwd": "${workspaceFolder}/ixdar-app",
    },
    {
      "name": "Quad Layout",
      "mainClass": "ixdar.platform.gl.lwjgl.IxdarWindow",
      "args": "quad-layout",
      "vmArgs": "-enableassertions -Xmx4g"
    },
    {
      "name": "Site",
      "type": "node-terminal",
      "command": "uv run python tools/serve.py 8766"
    }
  ]
}"""

    def _checkout(self, directory: str) -> str:
        os.makedirs(os.path.join(directory, ".vscode"))
        with open(os.path.join(directory, ".vscode", "launch.json"), "w", encoding="utf-8") as handle:
            handle.write(self.LAUNCH_JSON)
        with open(os.path.join(directory, ".vscode", "settings.json"), "w", encoding="utf-8") as handle:
            handle.write('{\n  // profiler\n  "java.profiler.args":'
                         ' "-agentpath:${workspaceFolder}/.profiler/lib.so",\n}')
        return directory

    def test_strip_jsonc_removes_comments_and_trailing_commas(self):
        parsed = json.loads(launch_entry.strip_jsonc(self.LAUNCH_JSON))
        self.assertEqual(3, len(parsed["configurations"]))
        self.assertEqual("Mesh Node Viewer", parsed["configurations"][0]["name"])

    def test_a_url_inside_a_string_survives_comment_stripping(self):
        parsed = json.loads(launch_entry.strip_jsonc('{"doc": "https://example.com/a"}'))
        self.assertEqual("https://example.com/a", parsed["doc"])

    def test_a_quoted_word_inside_a_comment_is_no_string(self):
        text = '{\n  // open http://localhost:8766 and look at "Doglock pistol" (part preview).\n  "a": 1,\n}'
        self.assertEqual({"a": 1}, json.loads(launch_entry.strip_jsonc(text)))

    def test_find_configuration_matches_exactly_then_by_substring(self):
        with tempfile.TemporaryDirectory() as directory:
            configurations = launch_entry.read_configurations(self._checkout(directory))
        self.assertEqual("Quad Layout",
                         launch_entry.find_configuration(configurations, "Quad Layout")["name"])
        self.assertEqual("Mesh Node Viewer",
                         launch_entry.find_configuration(configurations, "node viewer")["name"])
        with self.assertRaisesRegex(ValueError, "no launch entry matches"):
            launch_entry.find_configuration(configurations, "Nonexistent")

    def test_shortcut_observes_tools_on_both_sides_of_normal_key_dispatch(self):
        client = unittest.mock.Mock()
        client.call.side_effect = [
            {"activeTool": "orbit"},
            {"consumed": True},
            {"sceneClass": "MeshNodeViewerScene", "activeTool": "mesh-review"},
        ]
        hits = iter([{3, 1}, {1, 3, 6, 7}])
        evidence = launch_entry.exercise_shortcut(client, "CTRL+P", lambda: next(hits))
        self.assertEqual([unittest.mock.call("tools"), unittest.mock.call("key", key="CTRL+P"),
                          unittest.mock.call("tools")], client.call.call_args_list)
        self.assertEqual({"before": "orbit", "after": "mesh-review", "sceneClass": "MeshNodeViewerScene",
                          "key": "CTRL+P", "consumed": True, "startup": [1, 3], "during": [6, 7]}, evidence)

    def test_shortcut_does_not_infer_success_from_a_claimed_key(self):
        client = unittest.mock.Mock()
        state = {"activeTool": "orbit", "sceneClass": "MeshNodeViewerScene"}
        for consumed in (True, False):
            with self.subTest(consumed=consumed):
                client.call.side_effect = [state, {"consumed": consumed, "activeTool": "other"}, state]
                evidence = launch_entry.exercise_shortcut(client, "X", set)
                self.assertEqual(evidence["before"], evidence["after"])
                self.assertEqual(consumed, evidence["consumed"])
                self.assertEqual([], evidence["during"])

    def test_launch_command_keeps_the_entry_s_vm_args_and_adds_the_port_headless(self):
        with tempfile.TemporaryDirectory() as directory:
            root = self._checkout(directory)
            classpath_file = os.path.join(directory, "CP")
            with open(classpath_file, "w", encoding="utf-8") as handle:
                handle.write("/lib/gson.jar\n")
            configurations = launch_entry.read_configurations(root)
            configuration = launch_entry.find_configuration(configurations, "Mesh Node Viewer")
            with patch.object(launch_entry, "CLASSPATH_FILE", classpath_file):
                command = launch_entry.launch_command(configuration, root, 47909, "")
            self.assertEqual(Path(root, "ixdar-app"),
                             Path(launch_entry.working_directory(configuration, root)))
            # ${workspaceFolder} is substituted inside the ${config:…} value, where the profiler
            # agent path lives; an unsubstituted token would be a fatal -agentpath.
            self.assertIn(f"-agentpath:{root}/.profiler/lib.so", command)
        self.assertIn("-Xmx4g", command)
        self.assertIn("-Dixdar.automation.port=47909", command)
        # The entry runs exactly as F5 runs it, with the off-screen platform as the one addition,
        # placed after the entry's own vmArgs so it wins.
        self.assertIn("-Dixdar.headless=true", command)
        self.assertLess(command.index("-Xmx4g"), command.index("-Dixdar.headless=true"))
        self.assertEqual("mesh-viewer", command[-1])
        self.assertEqual("ixdar.platform.gl.lwjgl.IxdarWindow", command[-2])

    def test_launch_expands_user_home_and_environment_variables_as_vs_code_does(self):
        # An entry names files outside the checkout through ${userHome}; left unexpanded the JVM
        # reads it as a relative path under the entry's cwd.
        with patch.dict(os.environ, {"IXDAR_TEST_VARIABLE": "value"}):
            self.assertEqual(os.path.expanduser("~") + "/.cache/key.dsl in /root and value and ",
                             launch_entry.expand_variables(
                                 "${userHome}/.cache/key.dsl in ${workspaceFolder} and ${env:IXDAR_TEST_VARIABLE}"
                                 " and ${env:IXDAR_TEST_UNSET_VARIABLE}", "/root"))

    def test_launch_command_swaps_the_entry_s_profiler_for_this_run_s_capture(self):
        with tempfile.TemporaryDirectory() as directory:
            root = self._checkout(directory)
            with open(os.path.join(root, ".vscode", "settings.json"), "w", encoding="utf-8") as handle:
                handle.write('{"java.profiler.args": "-agentpath:${workspaceFolder}/.profiler/'
                             'libasyncProfiler=start,event=cpu,file=${workspaceFolder}/tmp/profiles/f5-%t-%p.html"}')
            classpath_file = os.path.join(directory, "CP")
            with open(classpath_file, "w", encoding="utf-8") as handle:
                handle.write("/lib/gson.jar\n")
            configuration = launch_entry.find_configuration(
                launch_entry.read_configurations(root), "Mesh Node Viewer")
            ours = "-agentpath:/lib/libasyncProfiler.so=start,event=cpu,file=/p/mesh-viewer-%p.html"
            with patch.object(launch_entry, "CLASSPATH_FILE", classpath_file):
                command = launch_entry.launch_command(configuration, root, 47912, ours)
        agents = [argument for argument in command if argument.startswith("-agentpath:")]
        self.assertEqual([ours], agents)
        self.assertIn("-Xmx4g", command)

    def test_launch_command_for_a_window_omits_the_headless_switch_and_keeps_the_port(self):
        with tempfile.TemporaryDirectory() as directory:
            root = self._checkout(directory)
            classpath_file = os.path.join(directory, "CP")
            with open(classpath_file, "w", encoding="utf-8") as handle:
                handle.write("/lib/gson.jar\n")
            configuration = launch_entry.find_configuration(
                launch_entry.read_configurations(root), "Mesh Node Viewer")
            with patch.object(launch_entry, "CLASSPATH_FILE", classpath_file):
                command = launch_entry.launch_command(configuration, root, 47913, "", headless=False)
        self.assertNotIn("-Dixdar.headless=true", command)
        self.assertIn("-Dixdar.automation.port=47913", command)
        self.assertIn("-Xmx4g", command)
        self.assertEqual("mesh-viewer", command[-1])

    def test_launch_window_detaches_the_jvm_and_records_it_as_not_headless(self):
        with tempfile.TemporaryDirectory() as directory:
            root = make_checkout(directory)
            self._checkout(root)
            previous = os.getcwd()
            os.chdir(root)
            self.addCleanup(os.chdir, previous)
            with patch.object(launch_entry, "ensure_build", return_value=[]), \
                    patch.object(launch_entry, "launch_command", return_value=["java", "-version"]), \
                    patch.object(launch_entry, "free_port", return_value=47916), \
                    patch.object(launch_entry, "scene_host") as remote_host, \
                    patch.object(launch_entry, "_terminate") as terminate, \
                    patch.object(subprocess, "Popen", return_value=FakeProcess()) as popen, \
                    patch("sys.stderr", new_callable=io.StringIO):
                payload = launch_entry.launch(entry="Mesh Node Viewer", window=True).payload
            remote_host.assert_not_called()
            os.chdir(previous)
            self.assertTrue(payload["ok"])
            self.assertEqual(47916, payload["port"])
            terminate.assert_not_called()
            detaching = popen.call_args.kwargs
            if sys.platform == "win32":
                self.assertEqual(run_scene.WINDOWS_DETACHED, detaching["creationflags"])
            else:
                self.assertTrue(detaching["start_new_session"])
            record = os.path.join(root, "tmp", "automation", f"{payload['pid']}.json")
            with open(record, encoding="utf-8") as handle:
                self.assertFalse(json.load(handle)["headless"])

    def test_launch_from_a_film_worktree_reads_its_launch_json_and_runs_in_the_ixdar_checkout(self):
        with tempfile.TemporaryDirectory() as directory:
            home = os.path.realpath(directory)
            ixdar = make_checkout(os.path.join(home, "Ixdar"))
            film = os.path.join(home, "cromwell_movie", ".claude", "worktrees", "dsl-1")
            self._checkout(film)
            with open(os.path.join(film, ".git"), "w", encoding="utf-8") as handle:
                handle.write("gitdir: elsewhere\n")
            previous = os.getcwd()
            os.chdir(film)
            self.addCleanup(os.chdir, previous)
            with patch.object(checkout, "PACKAGE_ROOT", ixdar), \
                    patch.object(launch_entry, "scene_host", return_value=None), \
                    patch.object(launch_entry, "ensure_build", return_value=[]), \
                    patch.object(launch_entry, "launch_command", return_value=["java", "-version"]) as command, \
                    patch.object(launch_entry, "free_port", return_value=47917), \
                    patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                    patch("sys.stderr", new_callable=io.StringIO):
                payload = launch_entry.launch(entry="Mesh Node Viewer", window=True).payload
                with self.assertRaisesRegex(ValueError, "not an Ixdar scene"):
                    launch_entry.launch(entry="Site", window=True)
            os.chdir(previous)
            self.assertTrue(payload["ok"])
            # ${workspaceFolder} is the film worktree; its ixdar-app does not exist, Ixdar's does.
            self.assertEqual(film, command.call_args.args[1])
            self.assertEqual(os.path.join(ixdar, "ixdar-app"), payload["cwd"])
            self.assertTrue(os.path.isfile(os.path.join(ixdar, "tmp", "automation", f"{payload['pid']}.json")))

    def test_launch_takes_its_entry_as_a_positional_argument(self):
        parsed = ixdar_cli._build_parser().parse_args(["launch", "Mesh Node Viewer"])
        self.assertEqual("Mesh Node Viewer", parsed.entry)


def make_checkout(directory: str) -> str:
    """Lay out the two markers checkout_root looks for, so a temp directory counts as a checkout.

    :param directory: Directory to turn into a checkout.
    :return: The directory's real path.
    """
    root = os.path.realpath(directory)
    os.makedirs(os.path.join(root, "ixdar-app"), exist_ok=True)
    with open(os.path.join(root, "pom.xml"), "w", encoding="utf-8") as handle:
        handle.write("<project/>")
    return root


class RunLogsTest(unittest.TestCase):
    def setUp(self):
        self.previous_directory = os.getcwd()

    def tearDown(self):
        os.chdir(self.previous_directory)

    def test_numbering_takes_the_next_free_number_per_scene_and_mesh(self):
        with tempfile.TemporaryDirectory() as directory:
            root = make_checkout(directory)
            logs = os.path.join(root, "tmp", "logs")
            first = run_logs.next_log_path("quad-layout", "fertility", root)
            second = run_logs.next_log_path("quad-layout", "fertility", root)
            self.assertEqual(os.path.join(logs, "quad-layout-fertility-1.log"), first)
            self.assertEqual(os.path.join(logs, "quad-layout-fertility-2.log"), second)
            # A gap is not refilled: the next number follows the highest one on disk.
            open(os.path.join(logs, "quad-layout-fertility-7.log"), "w").close()
            self.assertEqual(os.path.join(logs, "quad-layout-fertility-8.log"),
                             run_logs.next_log_path("quad-layout", "fertility", root))
            # Another mesh, or no mesh at all, counts on its own.
            self.assertEqual(os.path.join(logs, "quad-layout-rockerarm-1.log"),
                             run_logs.next_log_path("quad-layout", "rockerarm", root))
            self.assertEqual(os.path.join(logs, "quad-layout-1.log"),
                             run_logs.next_log_path("quad-layout", "", root))
            self.assertEqual(os.path.join(logs, "quad-layout-2.log"),
                             run_logs.next_log_path("quad-layout", "Quad Layout", root))

    def test_latest_link_follows_the_newest_run(self):
        with tempfile.TemporaryDirectory() as directory:
            root = make_checkout(directory)
            first = run_logs.next_log_path("mesh-viewer", "", root)
            link = run_logs.point_latest("mesh-viewer", first, root)
            self.assertEqual(os.path.join(root, "tmp", "logs", "latest-mesh-viewer.log"), link)
            self.assertEqual(first, os.path.realpath(link))
            second = run_logs.next_log_path("mesh-viewer", "", root)
            run_logs.point_latest("mesh-viewer", second, root)
            self.assertEqual(second, os.path.realpath(link))
            # Relative, so the link survives the checkout moving.
            self.assertEqual("mesh-viewer-2.log", os.readlink(link))
            self.assertEqual(["latest-mesh-viewer.log", "mesh-viewer-1.log", "mesh-viewer-2.log"],
                             sorted(os.listdir(os.path.dirname(link))))

    def test_two_checkouts_write_different_files(self):
        with tempfile.TemporaryDirectory() as first_directory, \
                tempfile.TemporaryDirectory() as second_directory:
            first_root = make_checkout(first_directory)
            second_root = make_checkout(second_directory)
            os.chdir(first_root)
            first = run_logs.next_log_path("quad-layout")
            os.chdir(os.path.join(second_root, "ixdar-app"))
            second = run_logs.next_log_path("quad-layout")
            self.assertNotEqual(first, second)
            self.assertTrue(first.startswith(os.path.join(first_root, "tmp", "logs") + os.sep))
            self.assertTrue(second.startswith(os.path.join(second_root, "tmp", "logs") + os.sep))

    def test_mesh_label_prefers_the_mesh_option_then_the_model_property(self):
        self.assertEqual("fertility", run_logs.mesh_label(
            "fertility", ["ixdar.model=rockerarm"], mesh_catalog.MODEL_PROPERTY))
        self.assertEqual("fertility-in-tri", run_logs.mesh_label(
            "", ["quadLayout.debug=true", "ixdar.model=meshes/fertility_in_tri.off"],
            mesh_catalog.MODEL_PROPERTY))
        self.assertEqual("graph-skull", run_logs.mesh_label(
            "", ["ixdar.model=graph:Skull"], mesh_catalog.MODEL_PROPERTY))
        self.assertEqual("", run_logs.mesh_label("", ["quadLayout.debug=true"],
                                                 mesh_catalog.MODEL_PROPERTY))

    def test_run_scene_defaults_its_log_under_the_checkout_and_reports_it(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "_java_command", return_value=["java", "-version"]), \
                patch.object(run_scene, "free_port", return_value=47914), \
                patch.object(run_scene, "_terminate"), \
                patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                patch.object(run_scene, "_await_scene", return_value={
                    "ready": False, "exited": True, "matched": [], "crash": [], "waited": 1.0}), \
                patch("sys.stderr", new_callable=io.StringIO) as stderr:
            root = make_checkout(directory)
            os.chdir(root)
            result = run_scene.run(scene="cross-field-exam", mesh="fertility")
            expected = os.path.join(root, "tmp", "logs", "cross-field-exam-fertility-1.log")
            self.assertEqual(expected, result["log"])
            self.assertIn(f"log={expected}", result["summary"])
            self.assertEqual(f"log: {expected}", stderr.getvalue().splitlines()[0])
            self.assertEqual(expected, os.path.realpath(
                os.path.join(root, "tmp", "logs", "latest-cross-field-exam.log")))
            explicit = os.path.join(root, "chosen.log")
            self.assertEqual(explicit, run_scene.run(scene="cross-field-exam", log=explicit)["log"])

    def test_launch_defaults_its_log_under_the_checkout(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(launch_entry, "ensure_build", return_value=[]), \
                patch.object(launch_entry, "launch_command", return_value=["java", "-version"]), \
                patch.object(launch_entry, "free_port", return_value=47915), \
                patch.object(launch_entry, "_terminate"), \
                patch.object(subprocess, "Popen", return_value=FakeProcess()), \
                patch.object(launch_entry, "_await_scene", return_value={
                    "ready": False, "exited": True, "matched": [], "crash": [], "waited": 1.0}), \
                patch("sys.stderr", new_callable=io.StringIO):
            root = make_checkout(directory)
            LaunchEntryTest()._checkout(root)
            os.chdir(root)
            payload = launch_entry.launch(entry="Mesh Node Viewer").payload
            expected = os.path.join(root, "tmp", "logs", "mesh-viewer-mesh-node-viewer-1.log")
            self.assertEqual(expected, payload["log"])
            self.assertEqual(expected, os.path.realpath(
                os.path.join(root, "tmp", "logs", "latest-mesh-viewer.log")))


class SculptSnapshotTest(unittest.TestCase):
    SYNCED_SVG = '<svg data-center="0 0 0"><polyline data-id="jaw.1" data-cell="0" data-pts="0 1" points="1,1 2,2"/></svg>'

    def _sculpt(self, root: str) -> str:
        layer = os.path.join(root, "ixdar-app", "src", "main", "resources", "dsl", "skull")
        os.makedirs(layer)
        with open(os.path.join(layer, "base.ply"), "w", encoding="utf-8") as handle:
            handle.write("ply\n")
        with open(os.path.join(layer, "skull.svg"), "w", encoding="utf-8") as handle:
            handle.write(self.SYNCED_SVG)
        dsl = os.path.join(layer, "skull.dsl")
        with open(dsl, "w", encoding="utf-8") as handle:
            handle.write('base = load_mesh(path="dsl/skull/base.ply")\n'
                         'sculpt = stroke_sculpt(geometry=base.mesh, svg="dsl/skull/skull.svg", symmetry="x")\n')
        return dsl

    def test_the_sidecar_beside_a_stroke_svg_is_copied_with_it(self):
        from ixdar_automation_cli.cli_commands import sculpt_snapshot
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(sculpt_snapshot, "checkout_root", return_value=Path(make_checkout(directory))):
            root = os.path.realpath(directory)
            dsl = self._sculpt(root)
            with open(os.path.join(os.path.dirname(dsl), "skull.strokes"), "w", encoding="utf-8") as handle:
                handle.write("base 1 1\nwritten\n" + self.SYNCED_SVG)
            payload = sculpt_snapshot.sculpt_snapshot(dsl=dsl, rounds="tmp/rounds").payload
            self.assertTrue(payload["ok"], payload)
            self.assertEqual(["base.ply", "skull.strokes", "skull.svg"], payload["files"])
            snapshot = payload["snapshot"]
            self.assertEqual(sorted(payload["files"] + ["skull.dsl"]), sorted(os.listdir(snapshot)))
            copied = Path(payload["dsl"]).read_text(encoding="utf-8")
            self.assertIn('svg="skull.svg"', copied)
            self.assertIn('path="base.ply"', copied)

    def test_the_copied_dsl_names_files_with_forward_slashes_on_windows_style_paths(self):
        # tmp\rounds\round01\ read as DSL escapes is \r and a tab-less mangling: the copy must hold no backslash.
        from ixdar_automation_cli.checkout import dsl_path
        from ixdar_automation_cli.cli_commands import sculpt_snapshot
        windows_target = "C:\\Code\\Ixdar\\tmp\\rounds\\round01\\skull.svg"
        self.assertEqual("C:/Code/Ixdar/tmp/rounds/round01/skull.svg", dsl_path(windows_target))
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(sculpt_snapshot, "checkout_root", return_value=Path(make_checkout(directory))):
            dsl = self._sculpt(os.path.realpath(directory))
            with open(os.path.join(os.path.dirname(dsl), "skull.strokes"), "w", encoding="utf-8") as handle:
                handle.write("base 1 1\nwritten\n" + self.SYNCED_SVG)
            with patch.object(os.path, "abspath", side_effect=lambda path: path.replace("/", "\\")):
                payload = sculpt_snapshot.sculpt_snapshot(dsl=dsl, rounds="tmp\\trounds\\rounds").payload
            self.assertTrue(payload["ok"], payload)
            copied = Path(payload["dsl"]).read_text(encoding="utf-8")
            self.assertNotIn("\\", copied)
            snapshot = Path(directory).resolve() / "tmp" / "trounds" / "rounds" / "round01"
            self.assertEqual(snapshot, Path(payload["snapshot"]))
            for argument, name in (("svg", "skull.svg"), ("path", "base.ply")):
                self.assertIn(f'{argument}="{name}"', copied)
                self.assertTrue((snapshot / name).is_file())

    def test_snapshot_resolves_the_layer_next_to_its_dsl(self):
        from ixdar_automation_cli.cli_commands import sculpt_snapshot
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(sculpt_snapshot, "checkout_root", return_value=Path(make_checkout(directory))):
            root = Path(directory).resolve()
            layer = root / "model" / "layers"
            layer.mkdir(parents=True)
            (layer / "detail.svg").write_text("<svg/>", encoding="utf-8")
            (root / "model" / "detail.dsl").write_text(
                'sculpt = stroke_sculpt(svg = "layers/detail.svg")\n', encoding="utf-8"
            )
            payload = sculpt_snapshot.sculpt_snapshot(dsl=r"model\detail.dsl").payload
            copied = Path(payload["dsl"])
            self.assertIn('svg = "detail.svg"', copied.read_text(encoding="utf-8"))
            self.assertEqual("<svg/>", copied.with_name("detail.svg").read_text(encoding="utf-8"))

    def test_a_synced_svg_without_its_sidecar_is_refused(self):
        from ixdar_automation_cli.cli_commands import sculpt_snapshot
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(sculpt_snapshot, "checkout_root", return_value=Path(make_checkout(directory))):
            dsl = self._sculpt(os.path.realpath(directory))
            result = sculpt_snapshot.sculpt_snapshot(dsl=dsl, rounds="tmp/rounds")
            self.assertEqual(2, result.exit_code)
            self.assertIn("skull.svg", result.payload["error"])


class CliTest(unittest.TestCase):
    def setUp(self):
        # Every command here talks to one fake headless scene, never to a live one of this checkout.
        patcher = patch.object(automation_client, "live_scenes", return_value=[dict(HEADLESS_SCENE)])
        patcher.start()
        self.addCleanup(patcher.stop)

    def test_async_profiler_library_prefers_environment_override(self):
        with tempfile.NamedTemporaryFile(suffix=".so") as fake_library:
            with patch.dict(os.environ, {"ASYNC_PROFILER_LIB": fake_library.name}):
                self.assertEqual(fake_library.name, link_profiler.async_profiler_library())

    def test_async_profiler_library_falls_back_to_platform_install(self):
        with tempfile.NamedTemporaryFile(suffix=".so") as fake_library:
            with patch.dict(os.environ, {"ASYNC_PROFILER_LIB": ""}), \
                    patch.object(link_profiler, "ASYNC_PROFILER_LIB", "/nonexistent/.profiler/lib"), \
                    patch.object(link_profiler, "ASYNC_PROFILER_CANDIDATES", (fake_library.name,)):
                self.assertEqual(fake_library.name, link_profiler.async_profiler_library())

    def test_async_profiler_library_is_found_beside_the_asprof_launcher(self):
        with tempfile.TemporaryDirectory() as prefix:
            os.makedirs(os.path.join(prefix, "bin"))
            os.makedirs(os.path.join(prefix, "lib"))
            launcher = os.path.join(prefix, "bin", "asprof")
            library = os.path.join(prefix, "lib", "libasyncProfiler.dylib")
            for path in (launcher, library):
                open(path, "w").close()
            with patch.dict(os.environ, {"ASYNC_PROFILER_LIB": ""}), \
                    patch.object(link_profiler, "ASYNC_PROFILER_LIB", "/nonexistent/.profiler/lib"), \
                    patch.object(link_profiler, "ASYNC_PROFILER_CANDIDATES", ()), \
                    patch.object(link_profiler.shutil, "which", return_value=launcher):
                self.assertEqual(os.path.realpath(library), link_profiler.async_profiler_library())

    def test_async_profiler_library_missing_names_the_install_step(self):
        with patch.dict(os.environ, {"ASYNC_PROFILER_LIB": ""}), \
                patch.object(link_profiler, "ASYNC_PROFILER_LIB", "/nonexistent/.profiler/lib"), \
                patch.object(link_profiler, "ASYNC_PROFILER_CANDIDATES", ("/nonexistent/lib.so",)), \
                patch.object(link_profiler.shutil, "which", return_value=None):
            with self.assertRaises(FileNotFoundError) as failure:
                link_profiler.async_profiler_library()
            self.assertIn("ASYNC_PROFILER_LIB", str(failure.exception))

    def test_link_profiler_replaces_the_link_and_prints_one_line(self):
        with tempfile.TemporaryDirectory() as directory:
            library = os.path.join(directory, "libasyncProfiler.so")
            stale = os.path.join(directory, "old.so")
            for path in (library, stale):
                open(path, "w").close()
            link = os.path.join(directory, ".profiler", "libasyncProfiler")
            os.makedirs(os.path.dirname(link))
            os.symlink(stale, link)
            output = io.StringIO()
            with patch.dict(os.environ, {"ASYNC_PROFILER_LIB": ""}), \
                    patch.object(link_profiler, "ASYNC_PROFILER_LIB", link), \
                    patch.object(link_profiler, "ASYNC_PROFILER_CANDIDATES", (library,)), \
                    patch("sys.stdout", output):
                self.assertEqual(0, ixdar_cli.main(["link-profiler"]))
            self.assertEqual(f"linked .profiler/libasyncProfiler -> {library}\n", output.getvalue())
            self.assertEqual(library, os.readlink(link))

    def test_link_profiler_without_a_library_exits_1_with_the_hint_on_stderr(self):
        with tempfile.TemporaryDirectory() as directory:
            link = os.path.join(directory, ".profiler", "libasyncProfiler")
            output, errors = io.StringIO(), io.StringIO()
            with patch.dict(os.environ, {"ASYNC_PROFILER_LIB": ""}), \
                    patch.object(link_profiler, "ASYNC_PROFILER_LIB", link), \
                    patch.object(link_profiler, "ASYNC_PROFILER_CANDIDATES", ()), \
                    patch.object(link_profiler.shutil, "which", return_value=None), \
                    patch("sys.stdout", output), patch("sys.stderr", errors):
                self.assertEqual(1, ixdar_cli.main(["link-profiler"]))
            self.assertEqual("", output.getvalue())
            self.assertIn("async-profiler library not found", errors.getvalue())
            self.assertFalse(os.path.lexists(link))

    def test_profiler_agent_argument_writes_one_capture_per_run_under_tmp_profiles(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.object(link_profiler, "async_profiler_library", return_value="/lib/libasyncProfiler.so"):
            argument, pattern = link_profiler.profiler_agent_argument("Ring Tool (IMG_4110)", root=directory)
            self.assertTrue(os.path.isdir(os.path.join(directory, "tmp", "profiles")))
        self.assertTrue(argument.startswith("-agentpath:/lib/libasyncProfiler.so=start,event=cpu,file="))
        self.assertTrue(argument.endswith(pattern))
        self.assertEqual(os.path.join(directory, "tmp", "profiles"), os.path.dirname(pattern))
        # The label is made file-safe and the pid is left to async-profiler, so two runs never share a file.
        self.assertRegex(os.path.basename(pattern), r"^Ring_Tool__IMG_4110_-\d{8}-\d{6}-%p\.html$")
        self.assertTrue(link_profiler.capture_path(pattern, 77).endswith("-77.html"))

    def test_profiler_agent_argument_without_async_profiler_returns_the_reason(self):
        with patch.object(link_profiler, "async_profiler_library",
                          side_effect=FileNotFoundError("async-profiler library not found")):
            self.assertEqual(("", "async-profiler library not found"),
                             link_profiler.profiler_agent_argument("quad-layout"))

    def test_mesh_viewer_uses_the_host_aware_scene_launcher(self):
        with patch.object(run_scene, "run", return_value={"ok": False}) as launch:
            mesh_viewer.run(automation_client.AutomationClient(), dsl="skull.dsl")
        self.assertEqual("mesh-viewer", launch.call_args.kwargs["scene"])
        self.assertEqual(["ixdar.model=skull.dsl"], launch.call_args.kwargs["property"])

    def test_every_cli_scene_launch_is_headless(self):
        with patch.object(run_scene, "launch_classpath", return_value="/cp"):
            command = run_scene._java_command("mesh-viewer", [], "", "")
        self.assertIn("-Dixdar.headless=true", command)
        self.assertLess(command.index("-Dixdar.headless=true"), command.index("ixdar.platform.gl.lwjgl.IxdarWindow"))
        package = os.path.dirname(mesh_viewer.__file__)
        for name in sorted(os.listdir(package)):
            if not name.endswith(".py"):
                continue
            with open(os.path.join(package, name), encoding="utf-8") as handle:
                source = handle.read()
            self.assertNotIn("headless=False", source, f"{name} registers a windowed scene")
            if '"ixdar.platform.gl.lwjgl.IxdarWindow",' in source and '"mainClass"' not in source:
                self.assertIn("-Dixdar.headless=true", source, f"{name} launches IxdarWindow without the headless flag")

    def test_profile_capture_finds_a_scene_s_capture_by_pid_or_the_newest(self):
        with tempfile.TemporaryDirectory() as directory:
            profiles = os.path.join(directory, "tmp", "profiles")
            os.makedirs(profiles)
            older = os.path.join(profiles, "mesh-viewer-20261102-080000-11.html")
            newer = os.path.join(profiles, "f5-20261102-090000-22.html")
            for path, stamp in ((older, 1000), (newer, 2000)):
                open(path, "w").close()
                os.utime(path, (stamp, stamp))
            self.assertEqual(older, link_profiler.profile_capture(11, root=directory))
            self.assertEqual(newer, link_profiler.profile_capture(root=directory))
            self.assertEqual("", link_profiler.profile_capture(33, root=directory))

    def test_install_alias_writes_a_posix_wrapper_or_a_windows_cmd(self):
        with tempfile.TemporaryDirectory() as directory:
            local_bin = Path(directory)
            posix = install_alias.install_alias(local_bin, Path("/repo"), windows=False)
            windows = install_alias.install_alias(local_bin, Path("/repo"), windows=True)
            posix_text = Path(posix["wrapper"]).read_text()
            windows_text = Path(windows["wrapper"]).read_text()
        self.assertTrue(posix["wrapper"].endswith(os.sep + "ixdar-cli"))
        self.assertTrue(posix_text.startswith("#!/bin/sh\n"))
        self.assertIn('exec uv run --project "/repo" ixdar-cli "$@"', posix_text)
        self.assertTrue(windows["wrapper"].endswith("ixdar-cli.cmd"))
        self.assertIn('uv run --project "/repo" ixdar-cli %*', windows_text)

    def test_run_maven_streams_and_fails_with_the_exit_code_and_tail(self):
        errors = io.StringIO()
        script = ["-c", "print('compiling'); print('[ERROR] broken'); raise SystemExit(3)"]
        with patch.object(checkout, "maven_executable", return_value=sys.executable), \
                patch("sys.stderr", errors):
            completed = checkout.run_maven(script, "Fake build", echo=True, check=False)
            with self.assertRaisesRegex(RuntimeError, r"Fake build failed \(maven exit 3\):\ncompiling\n\[ERROR\] broken"):
                checkout.run_maven(script, "Fake build")
        self.assertEqual(3, completed.returncode)
        self.assertEqual("compiling\n[ERROR] broken\n", completed.stdout)
        self.assertIn("compiling\n[ERROR] broken\n", errors.getvalue())

    def test_teavm_build_fails_on_an_error_line_even_when_maven_and_the_bundle_look_fine(self):
        with tempfile.TemporaryDirectory() as directory:
            classes_js = os.path.join(directory, "teavm", "classes.js")
            os.makedirs(os.path.dirname(classes_js))

            def package(args, description, **options):
                if "package" in args:
                    with open(classes_js, "w", encoding="utf-8") as handle:
                        handle.write("x" * teavm_build.MIN_CLASSES_JS_BYTES)
                    output = "[ERROR] Method java.lang.Class.getPackageName() was not found\n"
                else:
                    output = ""
                return subprocess.CompletedProcess(args, 0, output, "")

            with patch.object(teavm_build, "CLASSES_JS", classes_js), \
                    patch.object(teavm_build, "BUILD_LOG", os.path.join(directory, "teavm-build.log")), \
                    patch.object(teavm_build, "teavm_environment", return_value={}), \
                    patch.object(teavm_build, "run_maven", side_effect=package), \
                    patch("sys.stderr", io.StringIO()):
                result = teavm_build.teavm_build()
                # A build that writes no bundle must not pass on the previous run's classes.js.
                with patch.object(teavm_build, "run_maven", side_effect=lambda args, *a, **k:
                                  subprocess.CompletedProcess(args, 0, "", "")):
                    leftover = teavm_build.run()
        self.assertEqual(1, result.exit_code)
        self.assertEqual(1, result.payload["errorCount"])
        self.assertIn("TeaVM reported 1 [ERROR]", result.payload["verdict"])
        self.assertFalse(leftover["ok"])
        self.assertIn("classes.js is missing or a 0-byte stub", leftover["verdict"])

    def test_build_parser_registers_decorated_commands(self):
        ixdar_cli._build_parser()
        registry = get_registry()
        self.assertIn("mesh-state", registry)
        self.assertIn("assert-tooltip", registry)
        self.assertIn("trade-hover-scan", registry)
        self.assertIn("quilt-mesh-compare", registry)

    def test_registry_walks_every_command_module(self):
        # Guards the walker: these commands live in modules nothing else imports, so a broken
        # discovery walk drops them silently rather than failing loudly.
        registry = get_registry()
        for command_name in ("install-alias", "gen-docs", "dsl-optimize", "mesh-viewer",
                             "teavm-build", "link-profiler", "validate-route-ops", "new-scene"):
            self.assertIn(command_name, registry)

    def test_build_parser_registers_server_routes(self):
        ixdar_cli._build_parser()
        server_commands = ixdar_cli._server_commands()
        # Server commands are generated from the manifest; their names come from Java describe().
        self.assertIn("health", server_commands)
        self.assertIn("click", server_commands)
        self.assertIn("mesh-patches-decompose", server_commands)
        self.assertIn("record-start", server_commands)
        self.assertIn("mesh-overlay", server_commands)

    @patch("urllib.request.urlopen")
    def test_health_command(self, urlopen):
        urlopen.return_value = FakeResponse({"status": "ok"})
        exit_code = ixdar_cli.main(["health"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_click_command_posts_payload(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True})
        exit_code = ixdar_cli.main(["click", "--x", "10", "--y", "20"])
        self.assertEqual(0, exit_code)
        request = urlopen.call_args.args[0]
        self.assertEqual("POST", request.method)

    def test_a_command_name_with_a_space_parses_as_a_group_subcommand(self):
        # No route declares a grouped name now, so the grouping is checked on a synthetic route.
        import argparse
        from ixdar_automation_cli import server_routes
        parser = argparse.ArgumentParser()
        route = {"commandName": "shapes add", "params": [
            {"name": "points", "cliName": "points", "type": "string", "required": True,
             "default": "", "help": "", "example": "", "positional": False}]}
        server_routes.add_server_parsers(parser.add_subparsers(dest="command"),
                                         {"shapes add": route})
        parsed = parser.parse_args(["shapes", "add", "--points", "1,0,0"])
        self.assertEqual(("shapes add", "1,0,0"), (parsed.resolved_command, parsed.points))

    def test_a_vector_option_takes_a_negative_first_value_after_a_space(self):
        parser = ixdar_cli._build_parser()
        framed = parser.parse_args(["frame", "--point", "-1,2,3", "--bounds", "-1,-1,-1,1,1,1"])
        self.assertEqual(("-1,2,3", "-1,-1,-1,1,1,1"), (framed.point, framed.bounds))
        multiview = parser.parse_args(["multiview", "--point", "-0.5,-2e1,.5", "--padding", "-1"])
        self.assertEqual("-0.5,-2e1,.5", multiview.point)

    def test_a_post_the_scene_is_still_working_on_is_sent_once(self):
        # A real server slower than the client's timeout: the CRAW-55 15-minute graph, shrunk.
        received = []
        release = threading.Event()

        class SlowGraphHandler(http.server.BaseHTTPRequestHandler):
            def do_POST(self):
                received.append(self.rfile.read(int(self.headers["Content-Length"])))
                release.wait(5)
                self.send_response(200)
                self.end_headers()
                self.wfile.write(b'{"ok": true}')

            def log_message(self, *args):
                pass

        server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), SlowGraphHandler)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        self.addCleanup(release.set)
        client = automation_client.AutomationClient(
            f"http://127.0.0.1:{server.server_address[1]}", retry_delay=0.0)
        with self.assertRaises(urllib.error.URLError) as failure:
            client.request_json("/mesh/dsl", {"name": "slow"}, timeout=0.3)
        self.assertIn("not resent", str(failure.exception.reason))
        self.assertEqual(1, len(received))

    @patch("time.sleep")
    @patch("urllib.request.urlopen")
    def test_mesh_dsl_reports_a_timeout_instead_of_resubmitting(self, urlopen, _sleep):
        urlopen.side_effect = TimeoutError("timed out")
        with patch("sys.stdout", new_callable=io.StringIO) as stdout:
            exit_code = ixdar_cli.main(["mesh-dsl", "--name", "crawfish_segmentation"])
        self.assertEqual(3, exit_code)
        self.assertEqual(1, urlopen.call_count)
        self.assertIn("not resent", json.loads(stdout.getvalue())["error"])
        # The route declares how long a graph may run, so the client waits that long, not 10 s.
        self.assertGreaterEqual(urlopen.call_args.kwargs["timeout"], 1800)

    @patch("time.sleep")
    @patch("urllib.request.urlopen")
    def test_a_refused_post_is_retried_because_it_never_arrived(self, urlopen, _sleep):
        urlopen.side_effect = [urllib.error.URLError(ConnectionRefusedError()),
                               FakeResponse({"ok": True})]
        self.assertEqual(0, ixdar_cli.main(["click", "--x", "1", "--y", "2"]))
        self.assertEqual(2, urlopen.call_count)

    @patch("time.sleep")
    @patch("urllib.request.urlopen")
    def test_a_timed_out_get_is_still_retried(self, urlopen, _sleep):
        urlopen.side_effect = [TimeoutError("timed out"), FakeResponse({"status": "ok"})]
        self.assertEqual(0, ixdar_cli.main(["health"]))
        self.assertEqual(2, urlopen.call_count)

    def test_no_route_drives_one_tool(self):
        commands = ixdar_cli._server_commands()
        for retired in ("rings add", "rings bisect", "regions", "connection"):
            self.assertNotIn(retired, commands)
        self.assertIn("control", commands)

    @patch("urllib.request.urlopen")
    def test_hover_command_posts_payload(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True})
        exit_code = ixdar_cli.main(["hover", "--x", "15", "--y", "30", "--persistent"])
        self.assertEqual(0, exit_code)
        request = urlopen.call_args.args[0]
        self.assertEqual("POST", request.method)

    @patch("urllib.request.urlopen")
    def test_audio_state_command_extracts_audio_payload(self, urlopen):
        urlopen.return_value = FakeResponse({"audio": {"menuMusicPlaying": True, "menuMusicSourceCount": 1}})
        exit_code = ixdar_cli.main(["audio-state"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_mesh_state_command_extracts_mesh_payload(self, urlopen):
        urlopen.return_value = FakeResponse({"mesh": {"vertexCount": 8, "edgeCount": 18, "faceCount": 12}})
        exit_code = ixdar_cli.main(["mesh-state"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_mesh_validate_command_returns_ok_for_closed_mesh(self, urlopen):
        urlopen.return_value = FakeResponse(
            {
                "mesh": {
                    "vertexCount": 8,
                    "edgeCount": 18,
                    "faceCount": 12,
                    "boundaryEdgeCount": 0,
                    "degenerateFaceCount": 0,
                }
            }
        )
        exit_code = ixdar_cli.main(["mesh-validate"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_mesh_validate_command_returns_failure_for_open_mesh(self, urlopen):
        urlopen.return_value = FakeResponse(
            {
                "mesh": {
                    "vertexCount": 4,
                    "edgeCount": 5,
                    "faceCount": 2,
                    "boundaryEdgeCount": 4,
                    "degenerateFaceCount": 0,
                }
            }
        )
        exit_code = ixdar_cli.main(["mesh-validate"])
        self.assertEqual(6, exit_code)

    @patch("urllib.request.urlopen")
    def test_audio_log_command_returns_tail_events(self, urlopen):
        urlopen.return_value = FakeResponse({"audio": {"eventLog": ["1|a|INIT_OK", "2|b|MUSIC_PLAY", "3|c|SFX_PLAY"]}})
        exit_code = ixdar_cli.main(["audio-log", "--tail", "2"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_click_scan_finds_transition(self, urlopen):
        responses = [
            {"mode": "menu", "menuVisible": True},
            {"ok": True},
            {"mode": "trade", "menuVisible": False},
        ]
        urlopen.side_effect = [FakeResponse(payload) for payload in responses]
        exit_code = ixdar_cli.main(["click-scan", "--x-values", "250", "--y-start", "120", "--y-end", "140", "--y-step", "20"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_start_new_game_uses_menu_bounds(self, urlopen):
        responses = [
            {
                "mode": "menu",
                "menuVisible": True,
                "menuItems": [
                    {"label": "Start New Game", "bounds": {"centerXPx": 250, "centerYPx": 420}},
                ],
            },
            {"ok": True},
            {"mode": "trade", "menuVisible": False},
        ]
        urlopen.side_effect = [FakeResponse(payload) for payload in responses]
        exit_code = ixdar_cli.main(["start-new-game"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_trade_hover_scan_finds_pipe_tooltip(self, urlopen):
        responses = [
            {
                "windowWidth": 750,
                "windowHeight": 750,
                "trade": {"places": [{"xPx": 120, "yPx": 200, "market": True}]},
            },
            {"ok": True},
            {"ok": True},
            {"textElements": [{"type": "trade_tooltip", "lines": ["Pipe (P)"]}]},
        ]
        urlopen.side_effect = [FakeResponse(payload) for payload in responses]
        exit_code = ixdar_cli.main(["trade-hover-scan", "--contains", "Pipe (P)"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_stop_scene_rejects_invalid_or_conflicting_targets(self, urlopen):
        for args in (["stop-scene", "0"], ["stop-scene", "-1"],
                     ["stop-scene", "7001", "--all"], ["--pid", "7001", "stop-scene", "--all"],
                     ["--base-url", "http://127.0.0.1:47950", "stop-scene", "--all"]):
            with self.subTest(args=args), patch("sys.stdout", io.StringIO()):
                self.assertNotEqual(0, ixdar_cli.main(args))
                urlopen.assert_not_called()

    @patch("urllib.request.urlopen")
    def test_probe_returns_health_state_screenshot(self, urlopen):
        responses = [
            {"status": "ok", "port": 47832},
            {
                "sceneId": "ixdar",
                "sceneClass": "MenuScene",
                "mode": "main",
                "menuVisible": False,
                "windowWidth": 800,
                "windowHeight": 600,
            },
            {"path": "out.png", "sha256": "abc123", "width": 800, "height": 600},
        ]
        urlopen.side_effect = [FakeResponse(payload) for payload in responses]
        exit_code = ixdar_cli.main(["probe", "--out", "out.png"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_mesh_probe_returns_health_mesh_and_screenshot(self, urlopen):
        responses = [
            {"status": "ok", "port": 47832},
            {
                "sceneId": "mesh-viewer",
                "sceneClass": "MeshNodeViewerScene",
                "mode": "main",
                "menuVisible": False,
                "windowWidth": 800,
                "windowHeight": 600,
                "mesh": {
                    "vertexCount": 8,
                    "edgeCount": 18,
                    "faceCount": 12,
                    "boundaryEdgeCount": 0,
                },
            },
            {"path": "mesh.png", "sha256": "mesh123", "width": 800, "height": 600},
        ]
        urlopen.side_effect = [FakeResponse(payload) for payload in responses]
        exit_code = ixdar_cli.main(["mesh-probe", "--out", "mesh.png"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_quilt_mesh_compare_matches_when_hashes_equal(self, urlopen):
        obj = "v 0 0 0\nv 1 0 0\nv 1 1 0\nf 1 2 3\n"
        with tempfile.NamedTemporaryFile(mode="w", suffix=".obj", delete=False, encoding="utf-8") as f:
            f.write(obj)
            path = f.name
        try:
            ref = quilt_mesh_fingerprint.sha256_hex_from_obj_path(path)
            urlopen.return_value = FakeResponse(
                {
                    "ok": True,
                    "algorithm": quilt_mesh_fingerprint.ALGORITHM_ID,
                    "sha256": ref,
                    "vertexCount": 3,
                    "triangleCount": 1,
                }
            )
            exit_code = ixdar_cli.main(["quilt-mesh-compare", "--reference", path])
            self.assertEqual(0, exit_code)
            request = urlopen.call_args.args[0]
            self.assertEqual("GET", request.method)
        finally:
            os.unlink(path)

    @patch("urllib.request.urlopen")
    def test_quilt_mesh_compare_fails_on_hash_mismatch(self, urlopen):
        obj = "v 0 0 0\nv 1 0 0\nv 1 1 0\nf 1 2 3\n"
        with tempfile.NamedTemporaryFile(mode="w", suffix=".obj", delete=False, encoding="utf-8") as f:
            f.write(obj)
            path = f.name
        try:
            urlopen.return_value = FakeResponse(
                {
                    "ok": True,
                    "algorithm": quilt_mesh_fingerprint.ALGORITHM_ID,
                    "sha256": "0" * 64,
                    "vertexCount": 3,
                    "triangleCount": 1,
                }
            )
            exit_code = ixdar_cli.main(["quilt-mesh-compare", "--reference", path])
            self.assertEqual(7, exit_code)
        finally:
            os.unlink(path)

    @patch("urllib.request.urlopen")
    def test_assert_tooltip_includes_trade_tooltip_when_enabled(self, urlopen):
        urlopen.return_value = FakeResponse(
            {
                "textElements": [
                    {"type": "trade_tooltip", "lines": ["Pipe (P)", "Connect two cities/knots into one loop"]},
                ]
            }
        )
        exit_code = ixdar_cli.main(["assert-tooltip", "--contains", "Pipe (P)", "--include-trade"])
        self.assertEqual(0, exit_code)

    @patch("urllib.request.urlopen")
    def test_assert_tooltip_returns_failure_when_missing(self, urlopen):
        urlopen.return_value = FakeResponse(
            {
                "textElements": [
                    {"type": "tooltip", "lines": ["Some other tip"]},
                ]
            }
        )
        exit_code = ixdar_cli.main(["assert-tooltip", "--contains", "Collapse (C)"])
        self.assertEqual(4, exit_code)

    @patch("urllib.request.urlopen")
    def test_assert_tooltip_accepts_repeated_contains_flags(self, urlopen):
        urlopen.return_value = FakeResponse(
            {
                "textElements": [
                    {"type": "tooltip", "lines": ["Pipe (P)", "Collapse (C)"]},
                ]
            }
        )
        exit_code = ixdar_cli.main(["assert-tooltip", "--contains", "Pipe (P)", "--contains", "Collapse (C)"])
        self.assertEqual(0, exit_code)

    @patch("ixdar_automation_cli.cli_commands.trade_route_ops_validation.run_validation")
    def test_validate_route_ops_command_invokes_validation(self, run_validation):
        run_validation.return_value = (0, {"ok": True, "report": {"steps": []}})
        exit_code = ixdar_cli.main(["validate-route-ops"])
        self.assertEqual(0, exit_code)

    @patch("ixdar_automation_cli.cli_commands.new_scene.scaffold_new_scene")
    def test_new_scene_command_invokes_scaffolder(self, scaffold_new_scene):
        scaffold_new_scene.return_value = {"ok": True, "dryRun": True}
        exit_code = ixdar_cli.main(
            [
                "new-scene",
                "--name",
                "TestScene",
                "--id",
                "test-scene-canvas",
                "--subfolder",
                "ui",
                "--display-name",
                "Test Scene",
                "--camera",
                "3d",
                "--dry-run",
            ]
        )
        self.assertEqual(0, exit_code)
        scaffold_new_scene.assert_called_once()

    def test_scaffolded_scene_binds_automation_reflectively(self):
        # A direct AutomationInputBinder call drags the desktop automation stack, and gson behind
        # it, into the TeaVM web build, where they fail to link and the whole output is dropped.
        # Scene binds automation itself when it becomes current, so the scaffold must not.
        for camera in ("2d", "3d"):
            spec = new_scene.SceneSpec(
                name="ProbeScene",
                scene_id="probe-scene",
                subfolder="ui",
                display_name="Probe",
                camera=camera,
                dry_run=True,
            )
            source = new_scene._scene_template(spec)
            with self.subTest(camera=camera):
                self.assertNotIn("bindAutomationIfAvailable(", source)
                self.assertNotIn("AutomationInputBinder.bind(", source)
                self.assertNotIn("import ixdar.platform.automation.AutomationInputBinder;", source)
                self.assertIn("extends Scene {", source)
                self.assertNotIn("SceneInputFrameUpdater", source)

    def test_subcommand_help_is_generated_from_docstrings(self):
        captured = io.StringIO()
        with patch("sys.stdout", captured):
            with self.assertRaises(SystemExit) as raised:
                ixdar_cli.main(["assert-tooltip", "--help"])
        self.assertEqual(0, raised.exception.code)
        help_text = captured.getvalue()
        self.assertIn("Assert that the visible tooltip text contains the requested strings.", help_text)
        self.assertIn("--contains", help_text)
        normalized_help = " ".join(help_text.split())
        self.assertIn("pass the flag multiple times", normalized_help)

    def test_cli_command_requires_param_docs(self):
        with self.assertRaisesRegex(ValueError, "missing ':param count:' documentation"):
            @cli_command(name="test-missing-param-docs")
            def invalid_command(count: int) -> dict:
                """Invalid command."""
                return {"ok": True}

    def test_collection_manifest_round_trips_members_and_keep_flags(self):
        with tempfile.TemporaryDirectory() as directory:
            for stem in ("charlie", "alpha", "bravo"):
                with open(os.path.join(directory, stem + ".gltf"), "w", encoding="utf-8") as handle:
                    handle.write("{}")
            collection = collection_manifest.scan_directory(directory)
            self.assertEqual(["alpha", "bravo", "charlie"],
                             [member["name"] for member in collection["members"]])
            self.assertTrue(all(member["keep"] for member in collection["members"]))

            collection_manifest.set_keep(directory, "bravo", False)
            reloaded = collection_manifest.read_manifest(collection["manifest"])
            self.assertEqual(["alpha", "bravo", "charlie"],
                             [member["name"] for member in reloaded["members"]])
            self.assertEqual([True, False, True],
                             [member["keep"] for member in reloaded["members"]])

            rescanned = collection_manifest.scan_directory(directory)
            self.assertFalse(rescanned["members"][1]["keep"])

    def test_collection_manifest_lists_a_dsl_graph_as_a_member(self):
        with tempfile.TemporaryDirectory() as directory:
            with open(os.path.join(directory, "alpha.gltf"), "w", encoding="utf-8") as handle:
                handle.write("{}")
            with open(os.path.join(directory, "bravo.dsl"), "w", encoding="utf-8") as handle:
                handle.write("carrier = torus()\n")
            collection_manifest.set_keep(directory, "bravo", False)
            rescanned = collection_manifest.scan_directory(directory)
            self.assertEqual(["alpha", "bravo"],
                             [member["name"] for member in rescanned["members"]],
                             "the graph is a member and the collection.dsl beside it is not")
            self.assertEqual([True, False], [member["keep"] for member in rescanned["members"]])
            reloaded = collection_manifest.read_manifest(rescanned["manifest"])
            self.assertEqual(os.path.join(directory, "bravo.dsl").replace("\\", "/"), reloaded["members"][1]["path"])

    def test_collection_manifest_rewrite_is_byte_stable(self):
        with tempfile.TemporaryDirectory() as directory:
            for stem in ("alpha", "bravo"):
                with open(os.path.join(directory, stem + ".gltf"), "w", encoding="utf-8") as handle:
                    handle.write("{}")
            first = collection_manifest.render(collection_manifest.scan_directory(directory))
            collection_manifest.write_manifest(collection_manifest.scan_directory(directory))
            second = collection_manifest.render(collection_manifest.scan_directory(directory))
            self.assertEqual(first, second)
            self.assertIn('keep_alpha = input_boolean(name="keep:alpha", default=true)', first)
            self.assertTrue(first.rstrip().endswith('bravo.gltf")'),
                            "the last statement loads a mesh so the graph output is geometry")

    def test_collection_commands_are_registered_and_set_keep_flags(self):
        registry = get_registry()
        for command_name in ("collection-list", "collection-keep", "collection-reject"):
            self.assertIn(command_name, registry)
        with tempfile.TemporaryDirectory() as directory:
            for stem in ("alpha", "bravo"):
                with open(os.path.join(directory, stem + ".gltf"), "w", encoding="utf-8") as handle:
                    handle.write("{}")
            self.assertEqual(0, ixdar_cli.main(
                ["collection-reject", "--directory", directory, "--member", "alpha"]))
            flags = collection_manifest.read_keep_flags(
                os.path.join(directory, collection_manifest.MANIFEST_NAME))
            self.assertEqual({"alpha": False, "bravo": True}, flags)
            self.assertEqual(0, ixdar_cli.main(
                ["collection-keep", "--directory", directory, "--member", "alpha"]))
            flags = collection_manifest.read_keep_flags(
                os.path.join(directory, collection_manifest.MANIFEST_NAME))
            self.assertEqual({"alpha": True, "bravo": True}, flags)
            self.assertEqual(0, ixdar_cli.main(["collection-list", "--directory", directory]))

    @patch("urllib.request.urlopen")
    def test_key_command_sends_a_name_and_reports_consumed(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "consumed": True})
        self.assertEqual(0, ixdar_cli.main(["key", "--key", "SHIFT+P"]))
        body = json.loads(urlopen.call_args[0][0].data.decode("utf-8"))
        self.assertEqual({"key": "SHIFT+P", "action": "tap", "settle": 2}, body)

    @patch("urllib.request.urlopen")
    def test_key_reply_prints_the_tool_and_control_it_reached(self, urlopen):
        reply = {"ok": True, "consumed": False, "handled": False, "control": None,
                 "reason": "nothing took P", "activeTool": "ring tool",
                 "tool": {"name": "ring tool", "lastRow": "", "error": "", "nextUndo": ""}}
        urlopen.return_value = FakeResponse(reply)
        with patch("sys.stdout", new_callable=io.StringIO) as stdout:
            self.assertEqual(0, ixdar_cli.main(["key", "--key", "P"]))
        printed = json.loads(stdout.getvalue())
        self.assertFalse(printed["handled"])
        self.assertEqual("ring tool", printed["tool"]["name"])
        self.assertIn("handled", ixdar_cli._server_commands()["key"]["responseHint"])

    @patch("urllib.request.urlopen")
    def test_tools_command_gets_the_scene_s_tool_listing(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "activeTool": "orbit", "tools": []})
        self.assertEqual(0, ixdar_cli.main(["tools"]))
        request = urlopen.call_args[0][0]
        self.assertTrue(request.full_url.endswith("/ui/tools"))
        self.assertEqual("GET", request.method)
        self.assertFalse(any("tool" in route for route in ixdar_cli._server_commands().values()),
                         "no route is mapped to a tool")

    @patch("urllib.request.urlopen")
    def test_control_command_fires_a_tool_row_by_its_key_label(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "key": "shift+H", "activeTool": "region tool"})
        self.assertEqual(0, ixdar_cli.main(["control", "--tool", "region tool", "--key", "shift+H"]))
        request = urlopen.call_args[0][0]
        self.assertTrue(request.full_url.endswith("/ui/tools/control"))
        self.assertEqual({"tool": "region tool", "action": "", "key": "shift+H", "settle": 2},
                         json.loads(request.data.decode("utf-8")))

    @patch("urllib.request.urlopen")
    def test_control_command_fires_a_row_by_its_action_id(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "action": "save-rings", "activeTool": "ring tool"})
        self.assertEqual(0, ixdar_cli.main(["control", "--action", "save-rings"]))
        request = urlopen.call_args[0][0]
        self.assertEqual({"tool": "", "action": "save-rings", "key": "", "settle": 2},
                         json.loads(request.data.decode("utf-8")))
        params = ixdar_cli._server_commands()["control"]["params"]
        self.assertNotIn("argument", [param["name"] for param in params], "rows take no argument")
        self.assertNotIn("key", [param["name"] for param in params if param.get("required")],
                         "a row should not need its key label")

    @patch("urllib.request.urlopen")
    def test_terminal_sel_line_posts_to_the_terminal_route(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "response": ["selected and framed 3,torso"]})
        self.assertEqual(0, ixdar_cli.main(["terminal", "--line", "sel 3,torso"]))
        self.assertEqual("sel 3,torso", json.loads(urlopen.call_args[0][0].data.decode("utf-8"))["line"])

    @patch("urllib.request.urlopen")
    def test_click_mods_are_held_for_the_click_in_one_call(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "settled": True})
        self.assertEqual(0, ixdar_cli.main(["click", "--x", "10", "--y", "20", "--mods", "shift"]))
        body = json.loads(urlopen.call_args[0][0].data.decode("utf-8"))
        self.assertEqual("shift", body["mods"])

    @patch("urllib.request.urlopen")
    def test_model_path_opens_a_file_without_a_name(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "outcome": "loaded", "model": "IMG_4111.dsl"})
        self.assertEqual(0, ixdar_cli.main(["model", "--path", "tmp/IMG_4111.dsl"]))
        body = json.loads(urlopen.call_args[0][0].data.decode("utf-8"))
        self.assertEqual(("", "tmp/IMG_4111.dsl"), (body["name"], body["path"]))

    @patch("urllib.request.urlopen")
    def test_terminal_command_posts_the_line_to_its_route(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "response": ["ring 0: 12 edges"]})
        self.assertEqual(0, ixdar_cli.main(["terminal", "--line", "rings list"]))
        request = urlopen.call_args[0][0]
        self.assertTrue(request.full_url.endswith("/input/terminal"))
        self.assertEqual({"line": "rings list", "settle": 2},
                         json.loads(request.data.decode("utf-8")))

    @patch("urllib.request.urlopen")
    def test_model_command_takes_the_name_positionally_and_waits_as_long_as_the_route(self, urlopen):
        urlopen.return_value = FakeResponse(
            {"ok": True, "outcome": "loaded", "model": "bolt", "seconds": 4.2})
        self.assertEqual(0, ixdar_cli.main(["model", "bolt"]))
        request = urlopen.call_args[0][0]
        self.assertTrue(request.full_url.endswith("/scene/model"))
        self.assertEqual({"name": "bolt", "path": "", "set": []}, json.loads(request.data.decode("utf-8")))
        # The route holds the request open for the whole recompute, so the client must outwait it.
        route = ixdar_cli._server_commands()["model"]
        self.assertGreater(urlopen.call_args.kwargs["timeout"], route["waitSeconds"])

    @patch("urllib.request.urlopen")
    def test_model_set_is_repeatable(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "outcome": "loaded", "model": "bolt"})
        self.assertEqual(0, ixdar_cli.main(["model", "bolt", "--set", "layout/field.curvature_bias=-0.5",
                                            "--set", "layout.alpha_degrees=20"]))
        body = json.loads(urlopen.call_args[0][0].data.decode("utf-8"))
        self.assertEqual(["layout/field.curvature_bias=-0.5", "layout.alpha_degrees=20"], body["set"])

    @patch("urllib.request.urlopen")
    def test_node_inspect_path_and_field_are_optional_positionals(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True, "tree": []})
        self.assertEqual(0, ixdar_cli.main(["node-inspect"]))
        self.assertEqual("", json.loads(urlopen.call_args[0][0].data.decode("utf-8"))["path"])
        self.assertEqual(0, ixdar_cli.main(["node-inspect", "layout/motorcycle", "traces[3].state"]))
        body = json.loads(urlopen.call_args[0][0].data.decode("utf-8"))
        self.assertEqual(("layout/motorcycle", "traces[3].state"), (body["path"], body["field"]))

    @patch("urllib.request.urlopen")
    def test_a_failed_server_command_exits_non_zero(self, urlopen):
        urlopen.return_value = FakeResponse(
            {"ok": False, "outcome": "failed", "error": "java.io.IOException: unreadable"})
        self.assertEqual(1, ixdar_cli.main(["model", "does-not-exist"]))

    def test_gen_docs_shows_a_positional_parameter_as_an_argument(self):
        route = ixdar_cli._server_commands()["model"]
        self.assertEqual(" [<name>] [--path] [--set ...]", gen_docs._flag_summary(route))
        inspect = ixdar_cli._server_commands()["node-inspect"]
        self.assertEqual(" [<path>] [<field>] [--depth] [--limit]", gen_docs._flag_summary(inspect))

    def test_dsl_skill_matches_the_catalog_and_examples(self):
        # The committed skill files must be what gen-docs writes from the current catalog; a node or
        # grammar change without a gen-docs run fails here.
        self.assertEqual([], dsl_skill.run(check=True))

    def test_skill_tracks_ports_and_validation_route(self):
        catalog = dsl_skill.load_catalog()
        join = next(node for node in catalog["nodes"] if node["id"] == "join_geometry")
        self.assertIn("join_geometry.items", dsl_skill.lookup_region(catalog))
        entry = next(port for port in join["inputs"] if port.get("list"))
        entry.update(name="parts", portType="CHANGED", alternatives=["old"])
        self.assertIn("`join_geometry.parts` takes `CHANGED[]` instead of `old`", dsl_skill.lookup_region(catalog))
        node = next(node for node in catalog["nodes"] if node["id"] == "profile_loft")
        node["outputs"][0]["name"] = "renamed"
        node["inputs"][0]["portType"] = "CHANGED"
        lookup = dsl_skill.lookup_region(catalog)
        self.assertIn("renamed: GEOMETRY_BUNDLE", lookup)
        self.assertIn("network: CHANGED", lookup)
        self.assertIn("--like <words>", lookup)
        manifest = dsl_skill.load_manifest()
        route = next(route for route in manifest["routes"] if route["commandName"] == "mesh-dsl-validate")
        route = dict(route, description="Changed behavior", params=[dict(cliName="source", required=True)])
        with patch.object(dsl_skill, "load_manifest", return_value={"routes": [
            route, next(item for item in manifest["routes"] if item["commandName"] == "multiview")
        ]}):
            self.assertIn("mesh-dsl-validate --source <file>` — Changed behavior", dsl_skill.running_region())
            self.assertIn("SKILL.md", dsl_skill.run(check=True))

    def test_dsl_skill_check_reports_a_changed_doc(self):
        catalog = dsl_skill.load_catalog()
        skill_text = dsl_skill.SKILL_MD.read_text(encoding="utf-8")
        before = dsl_skill.render(catalog, skill_text)
        torus = next(node for node in catalog["nodes"] if node["id"] == "torus")
        catalog["statementForms"][0]["meaning"] = "A changed meaning."
        catalog["nodes"].append(dict(torus, id="torus_two"))
        after = dsl_skill.render(catalog, skill_text)
        self.assertNotEqual(before[dsl_skill.SKILL_MD], after[dsl_skill.SKILL_MD])
        self.assertIn("A changed meaning.", after[dsl_skill.SKILL_MD])
        self.assertIn("torus, torus_two", after[dsl_skill.SKILL_MD])

    def test_a_text_payload_outside_cp1252_prints_on_a_cp1252_console(self):
        # attach_to_surface's doc carries a pi, which a cp1252 stream cannot encode.
        stdout = io.TextIOWrapper(io.BytesIO(), encoding="cp1252")
        stderr = io.TextIOWrapper(io.BytesIO(), encoding="cp1252")
        with patch.object(sys, "stdout", stdout), patch.object(sys, "stderr", stderr):
            code = ixdar_cli.main(["nodes", "attach_to_surface"])
            stdout.flush()
        self.assertEqual(0, code)
        self.assertIn("π", stdout.buffer.getvalue().decode("utf-8"))

    def test_nodes_command_reads_ports_and_docs_straight_from_the_catalog(self):
        catalog = dsl_skill.load_catalog()
        torus = next(node for node in catalog["nodes"] if node["id"] == "torus")
        torus["description"] = "A changed description. Second sentence."
        torus["inputs"][0]["defaultValue"] = 7.5
        listing, found = dsl_skill.discover(catalog, query="PRIMITIVES")
        self.assertTrue(found)
        self.assertIn("torus(major_radius=7.5,", listing)
        self.assertIn("A changed description.", listing)
        self.assertNotIn("Second sentence.", listing)
        detail, found = dsl_skill.discover(catalog, query="torus")
        self.assertTrue(found)
        self.assertIn("major_radius: FLOAT = 7.5", detail)
        self.assertIn("A changed description. Second sentence.", detail)
        self.assertIn("used in:", detail)
        overview, _ = dsl_skill.discover(catalog)
        self.assertIn("Primitives (", overview)
        hits, found = dsl_skill.discover(catalog, search="tube encircling")
        self.assertTrue(found)
        self.assertTrue(hits.startswith("torus("))
        missing, found = dsl_skill.discover(catalog, query="torsu")
        self.assertFalse(found)
        self.assertIn("Did you mean torus?", missing)

    def test_nodes_like_ranks_the_node_whose_docs_say_what_the_sentence_asks(self):
        catalog = dsl_skill.load_catalog()
        expected = {
            "all-quad capped cylinder": ("quad_cylinder", 1),
            "sweep a circle along a path and vary its radius": ("curve_to_mesh", 3),
            "a closed tube bent round into a ring": ("torus", 3),
        }
        for sentence, (node_id, within) in expected.items():
            ranked, found = dsl_skill.like(catalog, sentence)
            self.assertTrue(found, sentence)
            top = [line.split("(")[0].split()[-1] for line in ranked.splitlines() if not line.startswith("    ")]
            self.assertIn(node_id, top[:within], f"{sentence!r} ranked {top}")
            self.assertEqual(ranked, dsl_skill.like(catalog, sentence)[0])
        self.assertEqual(dsl_skill.stem("revolve"), dsl_skill.stem("revolution"))
        self.assertEqual(dsl_skill.stem("revolved"), dsl_skill.stem("revolves"))
        nothing, found = dsl_skill.like(catalog, "zzz qqq")
        self.assertFalse(found)
        self.assertIn("Primitives (", nothing)

    def test_dsl_skill_keeps_hand_written_text_and_spells_vectors_as_dsl(self):
        begin, end = dsl_skill.markers("dsl-nodes")
        text = f"intro\n{begin}\nstale\n{end}\noutro\n"
        spliced = dsl_skill.splice(text, "dsl-nodes", "fresh")
        self.assertEqual(f"intro\n{begin}\nfresh\n{end}\noutro\n", spliced)
        with self.assertRaises(ValueError):
            dsl_skill.splice("no markers", "dsl-nodes", "fresh")
        self.assertEqual("<0.0, 1.0, 0.0>", dsl_skill.literal({"x": 0.0, "y": 1.0, "z": 0.0}))
        self.assertEqual('"CUBIC"', dsl_skill.literal("CUBIC"))

    def test_dsl_skill_finds_calls_outside_comments_and_strings(self):
        source = 'a = torus(major_radius=1.0)\n# b = cube()\nc = set_position(name="uv_sphere(")\nd = x.y(z=float_math(a=1).result)\n'
        self.assertEqual({"torus", "set_position", "x.y", "float_math"}, dsl_skill.calls_in(source))

    @patch("urllib.request.urlopen")
    def test_click_and_hover_settle_by_default(self, urlopen):
        for command, path in (("click", "/input/click"), ("hover", "/input/hover")):
            with self.subTest(command=command):
                urlopen.return_value = FakeResponse({"ok": True, "settled": True})
                self.assertEqual(0, ixdar_cli.main([command, "--x", "10", "--y", "20"]))
                request = urlopen.call_args[0][0]
                self.assertTrue(request.full_url.endswith(path))
                self.assertEqual(2, json.loads(request.data.decode("utf-8"))["settle"])

    def test_png_decoder_reads_unfiltered_and_filtered_rows(self):
        def gradient(x, y):
            return (x * 3 % 256, y * 7 % 256, 40)

        with tempfile.TemporaryDirectory() as directory:
            plain = os.path.join(directory, "plain.png")
            filtered = os.path.join(directory, "filtered.png")
            write_test_png(plain, 40, 24, gradient, filter_type=0)
            write_test_png(filtered, 40, 24, gradient, filter_type=2)
            # The same pixels through two different row filters must decode to the same bytes,
            # which is what proves the unfilter step and not just the inflate step is right.
            self.assertEqual(png_image.read_png(plain).rgb, png_image.read_png(filtered).rgb)
            self.assertEqual((40, 24), (png_image.read_png(plain).width, png_image.read_png(plain).height))

    def test_image_diff_reports_zero_for_identical_and_the_changed_pixels_otherwise(self):
        with tempfile.TemporaryDirectory() as directory:
            first = os.path.join(directory, "first.png")
            second = os.path.join(directory, "second.png")
            write_test_png(first, 30, 20, lambda x, y: (10, 20, 30))
            # A ring of 12 pixels: everything else is identical.
            ring = {(x, 5) for x in range(9, 15)} | {(x, 9) for x in range(9, 15)}
            write_test_png(second, 30, 20, lambda x, y: (200, 20, 30) if (x, y) in ring else (10, 20, 30))

            self.assertEqual(0, ixdar_cli.main(["image-diff", first, first]))
            identical = png_image.compare_images(png_image.read_png(first), png_image.read_png(first), 8)
            self.assertEqual(0, identical["differingPixels"])
            self.assertEqual(0.0, identical["rmse"])
            self.assertTrue(identical["identical"])

            changed = png_image.compare_images(png_image.read_png(first), png_image.read_png(second), 8)
            self.assertEqual(12, changed["differingPixels"])
            self.assertEqual(190, changed["maxChannelDelta"])
            self.assertGreater(changed["rmse"], 0.0)
            self.assertFalse(changed["identical"])

    def test_image_diff_fails_when_more_pixels_differ_than_allowed(self):
        with tempfile.TemporaryDirectory() as directory:
            first = os.path.join(directory, "first.png")
            second = os.path.join(directory, "second.png")
            write_test_png(first, 16, 16, lambda x, y: (0, 0, 0))
            write_test_png(second, 16, 16, lambda x, y: (255, 255, 255))
            self.assertEqual(6, ixdar_cli.main(["image-diff", first, second, "--max-differing", "0"]))
            self.assertEqual(0, ixdar_cli.main(["image-diff", first, second, "--max-differing", "256"]))

    def test_image_diff_rejects_images_of_different_sizes(self):
        with tempfile.TemporaryDirectory() as directory:
            small = os.path.join(directory, "small.png")
            large = os.path.join(directory, "large.png")
            write_test_png(small, 8, 8, lambda x, y: (0, 0, 0))
            write_test_png(large, 9, 8, lambda x, y: (0, 0, 0))
            self.assertEqual(6, ixdar_cli.main(["image-diff", small, large]))

    def test_image_stats_fails_on_a_black_frame(self):
        # MESH-53: an all-black multiview composite must fail loudly rather than read as a render.
        with tempfile.TemporaryDirectory() as directory:
            black = os.path.join(directory, "multiview-black.png")
            drawn = os.path.join(directory, "multiview-drawn.png")
            write_test_png(black, 32, 16, lambda x, y: (0, 0, 0))
            write_test_png(drawn, 32, 16, lambda x, y: (0, 0, 0) if y < 8 else (90, 110, 130))

            self.assertEqual(6, ixdar_cli.main(["image-stats", black]))
            self.assertEqual(0, ixdar_cli.main(["image-stats", drawn]))
            self.assertTrue(png_image.image_statistics(png_image.read_png(black))["blank"])
            self.assertFalse(png_image.image_statistics(png_image.read_png(drawn))["blank"])
            # A dim-but-not-uniform frame still fails an explicit brightness floor.
            self.assertEqual(6, ixdar_cli.main(["image-stats", drawn, "--min-mean", "200"]))

    def test_positional_command_arguments_are_parsed(self):
        parser = ixdar_cli._build_parser()
        parsed = parser.parse_args(["image-diff", "a.png", "b.png"])
        self.assertEqual("a.png", parsed.first)
        self.assertEqual("b.png", parsed.second)
        self.assertEqual(image_commands.DEFAULT_FUZZ, parsed.fuzz)

    def test_screenshot_and_frame_routes_expose_their_new_flags(self):
        server_commands = ixdar_cli._server_commands()
        screenshot_flags = {param["cliName"] for param in server_commands["screenshot"]["params"]}
        self.assertIn("crop", screenshot_flags)
        self.assertIn("scale", screenshot_flags)
        self.assertIn("target", {param["cliName"] for param in server_commands["orbit-set"]["params"]})
        self.assertIn("frame", server_commands)
        frame_flags = {param["cliName"] for param in server_commands["frame"]["params"]}
        self.assertEqual({"selection", "bounds", "point", "radius", "region", "ring", "padding",
                          "azimuth", "elevation"}, frame_flags)


class ClientRoutesTest(unittest.TestCase):
    def test_every_route_the_package_requests_is_in_the_manifest(self):
        """Each ``client.call`` in the package names a manifest route with parameters it declares.

        The other tests mock ``urlopen``, so a request that drifted from the Java route reaches
        the scene as a 404 and nothing here would notice. No module copies a route path either:
        the path is only ever read from the manifest.
        """
        routes = {route["commandName"]: route for route in automation_client.load_manifest()["routes"]}
        package = os.path.dirname(automation_client.__file__)
        calls = []
        literal_paths = []
        for directory, _, names in os.walk(package):
            for name in names:
                if not name.endswith(".py") or name == os.path.basename(__file__):
                    continue
                path = os.path.join(directory, name)
                with open(path, encoding="utf-8") as source:
                    tree = ast.parse(source.read())
                for call in ast.walk(tree):
                    if not (isinstance(call, ast.Call) and isinstance(call.func, ast.Attribute)
                            and call.args and isinstance(call.args[0], ast.Constant)):
                        continue
                    if call.func.attr == "call":
                        keywords = {keyword.arg for keyword in call.keywords}
                        calls.append((name, call.args[0].value, keywords))
                    elif call.func.attr == "request_json":
                        literal_paths.append((name, call.args[0].value))
        self.assertEqual([], literal_paths)
        self.assertIn("mesh-fingerprint", {command for _, command, _ in calls})
        for module, command, keywords in calls:
            with self.subTest(module=module, command=command):
                self.assertIn(command, routes)
                declared = {param["name"] for param in routes[command].get("params", [])}
                self.assertEqual(set(), keywords - declared)

    def test_call_refuses_a_command_or_parameter_the_manifest_does_not_declare(self):
        client = automation_client.AutomationClient("http://127.0.0.1:47999")
        with self.assertRaisesRegex(ValueError, "no automation route is named 'ui/state'"):
            client.call("ui/state")
        with self.assertRaisesRegex(ValueError, "declares no parameter out_path"):
            client.call("screenshot", out_path="shot.png")

    @patch("urllib.request.urlopen")
    def test_call_sends_only_the_given_parameters_to_the_route_path(self, urlopen):
        urlopen.return_value = FakeResponse({"ok": True})
        client = automation_client.AutomationClient("http://127.0.0.1:47999")
        client.call("screenshot", path="shot.png")
        request = urlopen.call_args.args[0]
        self.assertEqual("http://127.0.0.1:47999/ui/screenshot", request.full_url)
        self.assertEqual({"path": "shot.png"}, json.loads(request.data.decode("utf-8")))
        client.call("ui-state")
        self.assertEqual("GET", urlopen.call_args.args[0].method)

    def test_fingerprint_rounds_a_half_way_coordinate_as_java_does(self):
        """``0.499745`` is a single just above the half step, so Java's float rounding goes up.

        Rounding the double ``0.499745`` lands on ``0.49974`` instead, and the hash of a mesh with
        that vertex no longer matched the scene's.
        """
        self.assertEqual(quilt_mesh_fingerprint.float32(0.49975),
                         quilt_mesh_fingerprint.round_coord(0.499745))


REAL_POPEN = subprocess.Popen


class SceneLimitTest(unittest.TestCase):
    """Scenes cannot pile up: the checkout's ``tmp/automation`` records list every scene pid
    ixdar-cli started, with one window and one headless scene allowed at the same time.

    The scene JVMs are ``sleep`` processes standing in for them, launched for real so the kill
    path acts on live pids; a reaper thread waits on each so a stopped one does not linger as a
    zombie the shutdown would still see as alive.
    """

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = make_checkout(directory.name)
        for module in (automation_client, launch_entry, scene_host, run_scene):
            patcher = patch.object(module, "checkout_root", return_value=self.root)
            patcher.start()
            self.addCleanup(patcher.stop)
        self.scenes: dict[int, subprocess.Popen] = {}
        self.hung: set[int] = set()

    def spawn_scene(self, command=None, **kwargs) -> subprocess.Popen:
        """Start a fake scene JVM.

        :param command: The JVM command the CLI built; ignored.
        :param kwargs: The CLI's ``Popen`` keywords; ignored.
        :return: The running fake.
        """
        process = REAL_POPEN(["sleep", "60"], start_new_session=True)
        threading.Thread(target=process.wait, daemon=True).start()
        self.addCleanup(lambda: process.poll() is None and process.kill())
        return process

    def publish(self, process: subprocess.Popen, scene: str, root: str = "",
                launcher: str = automation_client.CLI_LAUNCHER, headless: bool = True) -> int:
        """Write the record a scene publishes once its port is bound, as AutomationPortFile does.

        :param process: The fake scene.
        :param scene: Scene id for the record.
        :param root: Checkout the scene runs in; empty is the test's.
        :param launcher: The launcher mark the scene copies from its system property; empty for
            a window the user opened with F5.
        :param headless: Whether the scene runs off-screen.
        :return: The record's port.
        """
        port = 48100 + len(self.scenes)
        self.scenes[port] = process
        write_scene_record(root or self.root, {"port": port, "pid": process.pid, "scene": scene,
                                               "headless": headless, "launcher": launcher})
        return port

    def record(self, pid: int) -> dict:
        """Read one pid's record in the test checkout.

        :param pid: Scene pid.
        :return: The record, or ``{}`` when there is none.
        """
        return automation_client.read_port_file(
            os.path.join(automation_client.records_directory(self.root), f"{pid}.json"))

    def answer(self, request, timeout=0):
        """Answer a route like a scene: request-exit ends the fake unless it is one that hangs.

        :param request: The urllib request the CLI sent.
        :param timeout: Ignored.
        :return: The route's acknowledgement.
        """
        port = int(request.full_url.split(":")[2].split("/")[0])
        process = self.scenes[port]
        if request.full_url.endswith("/shutdown") and process.pid not in self.hung:
            process.terminate()
        return FakeResponse({"ok": True, "accepted": True})

    def keep_alive_run(self, scene: str) -> dict:
        """``run-scene --keep-alive`` with the build and readiness faked and the JVM a fake.

        :param scene: Scene id.
        :return: The run's result.
        """
        def ready(client, process, log_path, await_log, timeout):
            # The pid is in the registry from the moment the JVM starts, before any port.
            self.assertEqual({"pid": process.pid, "scene": scene, "headless": True,
                              "launcher": "ixdar-cli"}, self.record(process.pid))
            self.publish(process, scene)
            return {"ready": True, "exited": False, "matched": [], "crash": [], "waited": 0.1}

        with patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "_java_command", return_value=["java"]), \
                patch.object(run_scene, "_mesh_summary", return_value={}), \
                patch.object(run_scene, "_await_scene", side_effect=ready), \
                patch.object(subprocess, "Popen", side_effect=self.spawn_scene) as popen:
            result = run_scene.run(scene=scene, keep_alive=True,
                                   log=os.path.join(self.root, "tmp", f"{scene}.log"))
        self.assertEqual(1, popen.call_count)
        return result

    def stop_all(self, *arguments) -> tuple[int, dict]:
        """Run ``ixdar-cli stop-scene --all`` against the fakes.

        :param arguments: Extra arguments after ``stop-scene --all``.
        :return: ``(exitCode, report)``.
        """
        output = io.StringIO()
        with patch("urllib.request.urlopen", side_effect=self.answer), patch("sys.stdout", output):
            exit_code = ixdar_cli.main(["stop-scene", "--all", *arguments])
        return exit_code, json.loads(output.getvalue())

    def test_headless_review_preserves_the_window_and_limits_each_mode(self):
        window = self.spawn_scene()
        self.publish(window, "mesh-viewer", headless=False)
        run = self.keep_alive_run("mesh-viewer")
        self.assertTrue(run["ok"])
        self.assertEqual(run["pid"], automation_client.resolve_target()["pid"])
        for headless, pid in ((True, run["pid"]), (False, window.pid)):
            with self.assertRaisesRegex(automation_client.SceneResolutionError, f"stop-scene {pid}"):
                automation_client.refuse_second_scene("launch", headless=headless)
        with patch("urllib.request.urlopen", side_effect=self.answer), patch("sys.stdout", io.StringIO()):
            self.assertEqual(0, ixdar_cli.main(["stop-scene", str(run["pid"])]))
        self.assertTrue(automation_client.process_alive(window.pid))
        automation_client.refuse_second_scene("run-scene")

    def test_a_second_keep_alive_scene_is_refused_naming_the_first(self):
        first = self.keep_alive_run("quad-layout")
        self.assertTrue(first["ok"])
        output = io.StringIO()
        with patch.object(subprocess, "Popen") as popen, patch("sys.stdout", output):
            exit_code = ixdar_cli.main(["run-scene", "--scene", "quad-layout", "--keep-alive"])
        popen.assert_not_called()
        self.assertEqual(4, exit_code)
        refusal = json.loads(output.getvalue())
        self.assertIn(f"pid={first['pid']}", refusal["error"])
        self.assertIn("ixdar-cli stop-scene", refusal["error"])

        exit_code, report = self.stop_all()
        self.assertEqual(0, exit_code)
        self.assertEqual([first["pid"]], [entry["pid"] for entry in report["stopped"]])
        self.assertEqual({}, self.record(first["pid"]))

    def test_launch_refuses_while_the_checkout_has_a_live_scene(self):
        os.makedirs(os.path.join(self.root, ".vscode"))
        with open(os.path.join(self.root, ".vscode", "launch.json"), "w", encoding="utf-8") as handle:
            json.dump({"configurations": [{"name": "Quad Layout", "mainClass": "ixdar.platform.gl.lwjgl.IxdarWindow",
                                           "args": "quad-layout"}]}, handle)
        live = self.spawn_scene()
        self.publish(live, "quad-layout")
        output = io.StringIO()
        with patch.object(launch_entry, "workspace_root", return_value=self.root), \
                patch.object(subprocess, "Popen") as popen, patch("sys.stdout", output):
            exit_code = ixdar_cli.main(["launch", "Quad Layout", "--keep-alive"])
        popen.assert_not_called()
        self.assertEqual(4, exit_code)
        self.assertIn(f"pid={live.pid}", json.loads(output.getvalue())["error"])

    def test_the_eng30_sweep_leaves_no_scene_alive(self):
        # ENG-30's sweep: keep-alive launches with `stop-scene <PID>` in between. Seed the state that
        # leaked: two live scenes, one of which ignores request-exit, so the old shutdown
        # refused to pick one and exited 4 while both stayed up.
        launched = [self.keep_alive_run("quad-layout")["pid"]]
        stray = self.spawn_scene()
        automation_client.register_launch(stray.pid, "quad-layout", headless=True)
        self.publish(stray, "quad-layout")
        self.hung.add(stray.pid)
        launched.append(stray.pid)
        exit_code, report = self.stop_all("--timeout", "0.5")
        self.assertEqual(0, exit_code, report)
        by_pid = {entry["pid"]: entry for entry in report["stopped"]}
        self.assertEqual(sorted(launched), sorted(by_pid))
        # The hung scene is forced down by SIGTERM, which still lets a profiler write its capture.
        self.assertTrue(by_pid[stray.pid]["terminated"])
        self.assertNotIn("terminated", by_pid[launched[0]])
        self.assertNotIn("killed", by_pid[launched[0]])

        for scene in ("bolt", "fertility", "crawfish"):
            launched.append(self.keep_alive_run(scene)["pid"])
            self.assertEqual(0, self.stop_all("--timeout", "5")[0])

        for process in self.scenes.values():
            process.wait(timeout=5)
        self.assertEqual([], [pid for pid in launched if automation_client.process_alive(pid)])
        self.assertEqual([], automation_client.live_scenes(self.root))
        self.assertEqual([], os.listdir(automation_client.records_directory(self.root)))

    def test_a_scene_still_starting_is_refused_and_stopped(self):
        # Registered at launch, no port bound yet: a parallel second launch must still see it.
        starting = self.spawn_scene()
        automation_client.register_launch(starting.pid, "crawfish", headless=True)
        with self.assertRaisesRegex(automation_client.SceneResolutionError, f"pid={starting.pid}"):
            automation_client.refuse_second_scene("run-scene")
        exit_code, report = self.stop_all("--timeout", "5")
        self.assertEqual(0, exit_code, report)
        self.assertEqual("still starting, so sent SIGTERM", report["stopped"][0]["note"])
        self.assertFalse(automation_client.process_alive(starting.pid))
        self.assertEqual({}, self.record(starting.pid))

    def test_shutdown_spares_f5_windows_and_other_checkouts(self):
        cli_window = self.spawn_scene()
        automation_client.register_launch(cli_window.pid, "mesh-viewer", headless=False)
        self.publish(cli_window, "mesh-viewer", headless=False)
        f5_window = self.spawn_scene()
        self.publish(f5_window, "quad-layout", launcher="", headless=False)
        other_root = make_checkout(os.path.join(self.root, "tmp", "other-worktree"))
        elsewhere = self.spawn_scene()
        self.publish(elsewhere, "crawfish", root=other_root)
        exit_code, report = self.stop_all("--timeout", "5")
        self.assertEqual(0, exit_code, report)
        self.assertEqual([cli_window.pid], [entry["pid"] for entry in report["stopped"]])
        self.assertIn(f"pid={f5_window.pid}", report["leftRunning"][0])
        cli_window.wait(timeout=5)
        self.assertTrue(automation_client.process_alive(f5_window.pid))
        self.assertTrue(automation_client.process_alive(elsewhere.pid))
        # The user's F5 window, left running, is no reason to refuse a launch.
        automation_client.refuse_second_scene("run-scene")


class SceneHostTest(unittest.TestCase):
    """A checkout whose ``tmp/scene-host.json`` names a host runs its scenes there unnoticed.

    ssh and rsync are mocked at ``subprocess.run``, which answers the prepare script with the
    host's home and data root; the ssh session that carries a scene is a real ``sleep``, so the
    scene limit and shutdown act on a live local pid as they do for a remote scene.
    """

    HOST = "me@mac"
    REMOTE_HOME = "/Users/me"
    DIRECTORY = "ixd-scenes/tool-x"
    REMOTE_ROOT = REMOTE_HOME + "/" + DIRECTORY
    JAR = os.path.join("org", "lwjgl", "lwjgl", "3.3.6", "lwjgl-3.3.6-natives-macos-arm64.jar")
    ANNOTATIONS_JAR = os.path.join("IXDAR", "annotations", "0.0.1", "annotations-0.0.1.jar")

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = make_checkout(os.path.join(directory.name, "tool-x"))
        self.data_root = os.path.realpath(os.path.join(directory.name, "data"))
        self.jars = os.path.realpath(os.path.join(directory.name, "m2"))
        for module in (automation_client, launch_entry, scene_host, run_logs):
            patcher = patch.object(module, "checkout_root", return_value=self.root)
            patcher.start()
            self.addCleanup(patcher.stop)
        for patcher in (patch.object(scene_host, "LOCAL_JARS_DIRECTORY", self.jars),
                        patch.object(scene_host, "use_rsync", return_value=True),
                        patch.dict(os.environ, {scene_host.DATA_ROOT_VARIABLE: self.data_root})):
            patcher.start()
            self.addCleanup(patcher.stop)
        os.makedirs(os.path.join(self.root, "tmp"))
        with open(os.path.join(self.root, scene_host.SCENE_HOST_FILE), "w", encoding="utf-8") as handle:
            json.dump({"host": self.HOST, "directory": self.DIRECTORY}, handle)
        target = os.path.join(self.root, "ixdar-app", "target")
        os.makedirs(target)
        for name, entries in (("CP", ["linux.jar"]),
                              ("CP-macos-arm64", [os.path.join(self.jars, self.JAR),
                                                  os.path.join(self.jars, self.ANNOTATIONS_JAR)])):
            with open(os.path.join(target, name), "w", encoding="utf-8") as handle:
                handle.write(os.pathsep.join(entries))
        self.runs: list[dict] = []
        self.reachable = True
        self.sessions: dict[int, subprocess.Popen] = {}
        self.hung: set[int] = set()
        self.scene_answer: dict = {}

    def run_command(self, command, **kwargs):
        """Answer ssh and rsync as a reachable host would, or ssh as an unreachable one.

        :param command: The argv the CLI ran.
        :param kwargs: Its ``subprocess.run`` keywords; ``input`` is kept for assertions.
        :return: A completed process.
        """
        self.runs.append({"command": command, "input": kwargs.get("input")})
        if command[0] == "ssh" and not self.reachable:
            return subprocess.CompletedProcess(command, 255, "", "ssh: connect to host mac port 22: "
                                               "No route to host\n")
        prepare = command[0] == "ssh" and "mkdir -p" in command[-1]
        output = f"{self.REMOTE_HOME}\n{self.REMOTE_HOME}/data\n" if prepare else ""
        return subprocess.CompletedProcess(command, 0, output, "")

    def spawn_session(self, command, hung: bool = False, **kwargs) -> subprocess.Popen:
        """Start a fake ssh session standing in for the remote JVM, keeping its argv.

        :param command: The ssh argv the CLI built.
        :param hung: Whether the session ignores SIGTERM, as a stuck JVM does, so only SIGKILL ends it.
        :param kwargs: The CLI's ``Popen`` keywords; ignored.
        :return: The running fake.
        """
        self.session_command = command
        sleeper = ["sh", "-c", "trap '' TERM; exec sleep 60"] if hung else ["sleep", "60"]
        process = REAL_POPEN(sleeper, start_new_session=True)
        threading.Thread(target=process.wait, daemon=True).start()
        self.addCleanup(lambda: process.poll() is None and process.kill())
        return process

    def answer(self, request, timeout=0):
        """Answer a route through the tunnel: request-exit ends the session unless it hangs.

        :param request: The urllib request the CLI sent.
        :param timeout: Ignored.
        :return: An answer naming the host's copy of whatever path the request carried.
        """
        self.requests.append(request)
        port = int(request.full_url.split(":")[2].split("/")[0])
        process = self.sessions[port]
        if request.full_url.endswith("/shutdown") and process.pid not in self.hung:
            process.terminate()
        body = json.loads(request.data) if request.data else {}
        return FakeResponse({"ok": True, "accepted": True, **body, **self.scene_answer})

    def remote_session(self, hung: bool = False) -> dict:
        """Record a live remote scene the way run-scene registers one.

        :param hung: Whether the scene ignores request-exit.
        :return: The record.
        """
        process = self.spawn_session(["ssh"], hung=hung)
        port = 48200 + len(self.sessions)
        self.sessions[port] = process
        if hung:
            self.hung.add(process.pid)
        record = {"pid": process.pid, "scene": "ring-tool", "headless": True, "launcher": "ixdar-cli",
                  "port": port, "host": self.HOST, "remoteDirectory": self.DIRECTORY,
                  "remoteHome": self.REMOTE_HOME, "remoteDataRoot": self.REMOTE_HOME + "/data",
                  "remotePidFile": f"{self.REMOTE_ROOT}/tmp/automation/{port}.pid",
                  "outputs": [os.path.join(self.root, "profile.html")]}
        write_scene_record(self.root, record)
        return record

    def cli(self, *arguments) -> tuple[int, dict]:
        """Run ixdar-cli with ssh, rsync and the tunnel faked.

        :param arguments: Command line.
        :return: ``(exitCode, report)``.
        """
        self.requests = []
        output = io.StringIO()
        with patch.object(subprocess, "run", side_effect=self.run_command), \
                patch("urllib.request.urlopen", side_effect=self.answer), patch("sys.stdout", output):
            exit_code = ixdar_cli.main(list(arguments))
        return exit_code, json.loads(output.getvalue())

    def pulls(self) -> list[list[str]]:
        """The rsync runs that copied the host's copy back into the checkout.

        :return: Their argvs.
        """
        return [run["command"] for run in self.runs if run["command"][0] == "rsync"
                and run["command"][-2] == f"{self.HOST}:{self.REMOTE_ROOT}/"]

    def test_remote_probe_ships_a_private_request_and_reads_only_its_report(self):
        host = scene_host.SceneHost(self.HOST, self.DIRECTORY, self.root, self.REMOTE_HOME, "/data")
        target = Path(self.root, "ixdar-app", "target")
        jar = target / "changed-method-probe.jar"
        request = Path(self.root, "tmp", "request.txt")
        report = request.with_suffix(".tsv")
        change = "change\tixdar/Test.java\t10 12\n"
        original = f"report\t{report}\nclasses\t{target / 'classes'}\n" + change
        request.write_text(original, encoding="utf-8")
        sent = {}

        def capture(base, paths, remote):
            self.assertEqual(remote, self.REMOTE_ROOT)
            for path in paths:
                sent[host.remote_path(os.path.join(base, path))] = Path(base, path).read_bytes()

        with patch.object(launch_entry, "PROBE_AGENT_JAR", str(jar)), patch.object(host, "send", capture):
            agent, local, remote = launch_entry.remote_probe(host, str(request))
            other = launch_entry.remote_probe(host, str(request))[2]
        self.assertNotEqual(remote, other)
        self.assertEqual(request.read_text(encoding="utf-8"), original)
        self.assertEqual(local, str(report))
        mapped = host.remote_java_command(["java", agent], [])[-1]
        archive, staged = mapped.removeprefix("-javaagent:").split("=", 1)
        self.assertEqual(sent[archive], jar.read_bytes())
        self.assertEqual(sent[staged].decode(), f"report\t{remote}\nclasses\t{self.REMOTE_ROOT}/ixdar-app/target/classes\n" + change)
        report.write_text("old", encoding="utf-8")
        with patch.object(host, "ssh", return_value=""):
            with self.assertRaises(scene_host.SceneHostError):
                launch_entry.collect_probe(host, remote, local)
        with patch.object(host, "ssh", return_value="fresh\n") as read:
            launch_entry.collect_probe(host, remote, local)
            self.assertEqual(read.call_args.args[1], remote)
        self.assertEqual(report.read_text(encoding="utf-8"), "fresh\n")

    def test_run_scene_ships_the_build_tunnels_the_port_and_records_the_host(self):
        scan = os.path.join(self.data_root, "crawfish", "IMG_4112.glb")

        def java_command(scene, properties, profiler_argument, coverage_path, heap=""):
            return ["java", "-Dixdar.headless=true", *(f"-D{entry}" for entry in properties),
                    f"-XX:ErrorFile={self.root}/ixdar-app/target/hs_err_pid%p.log", "-cp", "linux.jar",
                    "ixdar.platform.gl.lwjgl.IxdarWindow", scene]

        def ready(client, process, log_path, await_log, timeout):
            self.sessions[int(client.base_url.rsplit(":", 1)[1])] = process
            return {"ready": True, "exited": False, "matched": [], "crash": [], "waited": 0.1}

        with patch.object(subprocess, "run", side_effect=self.run_command), \
                patch.object(run_scene, "IXDAR_APP_DIR", os.path.join(self.root, "ixdar-app")), \
                patch.object(run_scene, "ensure_build", return_value=[]), \
                patch.object(run_scene, "_java_command", side_effect=java_command), \
                patch.object(run_scene, "_mesh_summary", return_value={}), \
                patch.object(run_scene, "_await_scene", side_effect=ready), \
                patch.object(subprocess, "Popen", side_effect=self.spawn_session):
            result = run_scene.run(scene="ring-tool", property=[f"ixdar.model={scan}"],
                                   keep_alive=True, log=os.path.join(self.root, "tmp", "ring.log"))
        self.assertTrue(result["ok"])
        port = result["port"]
        ssh, remote = self.session_command[:-1], self.session_command[-1]
        self.assertEqual("ssh", ssh[0])
        self.assertIn(f"127.0.0.1:{port}:127.0.0.1:{port}", ssh)
        self.assertEqual(self.HOST, ssh[-1])
        self.assertNotIn(self.root, remote)
        for expected in (f"-Dixdar.model={self.REMOTE_HOME}/data/crawfish/IMG_4112.glb",
                         "-XstartOnFirstThread", f"{self.REMOTE_ROOT}/ixdar-app/target/classes:"
                         f"{self.REMOTE_ROOT}/annotations/target/classes:"
                         f"{self.REMOTE_HOME}/ixd-scenes/m2/{self.JAR.replace(os.sep, '/')}",
                         f"-XX:ErrorFile={self.REMOTE_ROOT}/ixdar-app/target/hs_err_pid%p.log",
                         f"{self.REMOTE_ROOT}/ixdar-app"):
            self.assertIn(expected, remote)
        self.assertNotIn("annotations-0.0.1.jar", remote)

        copies = [run for run in self.runs if run["command"][0] == "rsync"]
        self.assertIn("--include=/ixdar-app/target/classes/***", copies[0]["command"])
        self.assertIn("--delete", copies[0]["command"])
        self.assertIn("--size-only", copies[1]["command"])
        self.assertIn("--include=/" + self.JAR.replace(os.sep, "/"), copies[1]["command"])
        self.assertEqual(f"{self.HOST}:{self.REMOTE_HOME}/ixd-scenes/m2/", copies[1]["command"][-1])
        record = automation_client.read_port_file(
            os.path.join(automation_client.records_directory(self.root), f"{result['pid']}.json"))
        self.assertEqual((self.HOST, port, f"{self.REMOTE_ROOT}/tmp/automation/{port}.pid"),
                         (record["host"], record["port"], record["remotePidFile"]))

        exit_code, report = self.cli("stop-scene", "--all", "--timeout", "5")
        self.assertEqual(0, exit_code, report)
        self.assertTrue(report["stopped"][0]["exited"])
        self.assertEqual([], os.listdir(automation_client.records_directory(self.root)))
        self.assertTrue(self.pulls(), "what the scene wrote is copied back once it is gone")

    def test_linked_checkout_fails_closed_on_missing_or_mismatched_settings(self):
        home = Path(self.root)
        config = home / ".config/ixd/machine.json"
        config.parent.mkdir(parents=True)
        config.write_text(json.dumps({"sceneHost": self.HOST}))
        checkout = home / ".ixd/worktrees/example"
        setting = checkout / scene_host.SCENE_HOST_FILE
        setting.parent.mkdir(parents=True)
        with patch.object(Path, "home", return_value=home):
            for wrong in (None, {"host": "other", "directory": "ixd-scenes/example"},
                          {"host": self.HOST, "directory": "ixd-scenes/other"}):
                if wrong:
                    setting.write_text(json.dumps(wrong))
                with self.assertRaises(scene_host.SceneHostError):
                    scene_host.scene_host(str(checkout))

    def test_supervisor_pid_resolves_the_remote_profile_without_changing_the_stop_target(self):
        scene = self.remote_session()
        scene["outputs"] = [str(Path(self.root, "tmp", "report-%p.html"))]
        write_scene_record(self.root, scene)
        client = FakeHealthClient(ready_after=0)
        process = self.sessions[scene["port"]]
        with patch.object(scene_host.SceneHost, "ssh", return_value="12345"):
            run_scene._await_scene(client, process, str(Path(self.root, "log")), "", 5)
        record = automation_client.resolve_target(pid=scene["pid"])
        self.assertEqual(12345, record["jvmPid"])
        self.assertTrue(record["outputs"][0].endswith("report-12345.html"))

    def test_bare_stop_scene_ignores_f5_and_is_harmless_when_repeated(self):
        viewer = self.remote_session()
        window = dict(self.remote_session(), launcher="", headless=False)
        write_scene_record(self.root, window)
        for expected in ([viewer["pid"]], []):
            code, report = self.cli("stop-scene")
            self.assertEqual(0, code, report)
            self.assertEqual(expected, [row["pid"] for row in report["stopped"]])
            self.assertTrue(automation_client.process_alive(window["pid"]))

    def test_stop_scene_requires_one_session_and_repeating_a_pid_stop_spares_the_other(self):
        first, second = self.remote_session(), self.remote_session()
        code, report = self.cli("stop-scene")
        self.assertNotEqual(0, code)
        self.assertIn("stop-scene <PID>", report["error"])
        for scene in (first, second):
            self.assertIn(f"pid={scene['pid']}", " ".join(report["scenes"]))
        self.assertFalse(self.requests)
        for count in (1, 0):
            code, report = self.cli("stop-scene", str(first["pid"]))
            self.assertEqual(0, code, report)
            self.assertEqual(count, len(report["stopped"]))
        self.assertTrue(automation_client.process_alive(second["pid"]))

    def test_verification_can_only_resolve_and_stop_its_own_session(self):
        viewer = self.remote_session()
        verify = dict(self.remote_session(), launcher="ixdar-cli:check")
        write_scene_record(self.root, verify)
        self.assertEqual(viewer["pid"], automation_client.resolve_target()["pid"])
        with patch.object(automation_client, "VERIFICATION", "check"), \
                patch.object(stop_scene, "CLI_LAUNCHER", verify["launcher"]), \
                patch.object(automation_client, "CLI_LAUNCHER", verify["launcher"]):
            self.assertEqual(verify["pid"], automation_client.resolve_target()["pid"])
            self.assertEqual(0, self.cli("stop-scene", "--all")[0])
        self.assertTrue(automation_client.process_alive(viewer["pid"]))

    def test_capture_refreshes_only_after_a_transitive_source_changes(self):
        self.remote_session()
        folder = Path(self.root, "tmp")
        (folder / "part").mkdir()
        model = folder / "candidate.dsl"
        model.write_text("from part.shape import *")
        nested = folder / "part" / "shape.dsl"
        nested.write_text('paint = material(glsl="ink.glsl")')
        shader = folder / "ink.glsl"
        shader.write_text('#include "common.glsl"')
        include = folder / "common.glsl"
        include.write_text("red")
        self.assertEqual(0, self.cli("model", "--path", str(model))[0])
        for file in (None, nested, shader, include):
            if file:
                file.write_text(file.read_text() + " ")
            self.assertEqual(0, self.cli("screenshot")[0])
            self.assertEqual(2 if file else 1, len(self.requests))
            if file:
                self.assertTrue(self.requests[0].full_url.endswith("/scene/model"))
        self.assertIn("--exclude=*.dsl", self.pulls()[-1])
        self.assertIn("--exclude=*.glsl", self.pulls()[-1])

    def test_an_unreachable_host_refuses_and_runs_nothing_locally(self):
        self.reachable = False
        with patch.object(subprocess, "Popen") as popen:
            exit_code, report = self.cli("run-scene", "--scene", "ring-tool")
        popen.assert_not_called()
        self.assertEqual(ixdar_cli.SCENE_HOST_EXIT_CODE, exit_code)
        self.assertIn(f"scene host {self.HOST}", report["error"])
        self.assertIn("No route to host", report["error"])
        self.assertIn("nothing was run locally", report["error"])

    def test_route_paths_map_onto_the_host_and_answers_map_back(self):
        self.remote_session()
        local = os.path.join(self.root, "tmp", "shot.png")
        exit_code, report = self.cli("screenshot", "--out", local)
        self.assertEqual(0, exit_code, report)
        self.assertEqual(f"{self.REMOTE_ROOT}/tmp/shot.png", json.loads(self.requests[0].data)["path"])
        self.assertEqual(local, report["path"])
        self.assertIn("--include=/tmp/shot.png", self.pulls()[0])

        exit_code, report = self.cli("screenshot", "--out", "/etc/shot.png")
        self.assertEqual(ixdar_cli.SCENE_HOST_EXIT_CODE, exit_code)
        self.assertIn("/etc/shot.png is outside this checkout", report["error"])
        self.assertEqual([], self.requests)

    def test_a_file_the_scene_names_outside_tmp_is_copied_back(self):
        self.remote_session()
        self.scene_answer = {"path": f"{self.REMOTE_ROOT}/exports/screenshot-1.png"}
        exit_code, report = self.cli("screenshot")
        self.assertEqual(0, exit_code, report)
        self.assertEqual(os.path.join(self.root, "exports", "screenshot-1.png"), report["path"])
        self.assertIn("--include=/exports/screenshot-1.png", self.pulls()[0])
        self.assertNotIn("--include=/***", self.pulls()[0])

    @unittest.skipIf(os.name == "nt", "a Windows SIGTERM is TerminateProcess, so no session outlives it")
    def test_a_remote_scene_that_outlives_shutdown_is_killed_on_its_host(self):
        record = self.remote_session(hung=True)
        with patch.object(stop_scene, "TERM_WAIT_SECONDS", 0.5):
            exit_code, report = self.cli("stop-scene", "--all", "--timeout", "0.5")
        self.assertEqual(0, exit_code, report)
        self.assertTrue(report["stopped"][0]["killed"])
        kills = [run["command"] for run in self.runs
                 if run["command"][0] == "ssh" and "kill -KILL" in run["command"][-1]]
        self.assertEqual(1, len(kills))
        self.assertIn(record["remotePidFile"], kills[0][-1])
        self.assertFalse(automation_client.process_alive(record["pid"]))
        self.assertIn("--include=/profile.html", self.pulls()[-1])

    def test_rsync_filters_select_exactly_the_named_paths(self):
        self.assertEqual(["--include=/tmp/", "--include=/tmp/a.png", "--include=/tmp/a.png/***",
                          "--include=/pom.xml", "--include=/pom.xml/***", "--exclude=*"],
                         scene_host.rsync_filters([os.path.join("tmp", "a.png"), "pom.xml"]))

    def tar_copy(self, remote: dict, call) -> tuple[list[list[str]], list[str]]:
        """Run one copy over the tar transport, the host's listing faked.

        :param remote: The host's ``{posix path: (size, mtime)}``.
        :param call: Runs the copy on a :class:`SceneHost`.
        :return: ``(ssh and tar argvs, the names the tar list file held)``.
        """
        commands: list[list[str]] = []
        names: list[str] = []

        def ssh(script, *arguments, stdin=""):
            commands.append(["ssh", script, *arguments, stdin])
            if script == scene_host.REMOTE_RECONCILE:
                # Every rebuilt file differs in content on the host.
                return "".join(line.split("\t")[2] + "\n" for line in stdin.splitlines())
            return ""

        def popen(command, **kwargs):
            commands.append(command)
            if "-T" in command:
                with open(command[command.index("-T") + 1], encoding="utf-8") as listing:
                    names.extend(listing.read().split())
            elif kwargs.get("stdin") not in (None, subprocess.DEVNULL, subprocess.PIPE):
                names.extend(kwargs["stdin"].read().decode().split())
            return REAL_POPEN([sys.executable, "-c", ""], stdout=subprocess.PIPE)

        def run(command, **kwargs):
            commands.append(command)
            return subprocess.CompletedProcess(command, 0, b"", b"")

        host = scene_host.SceneHost(self.HOST, self.DIRECTORY, self.root, self.REMOTE_HOME,
                                    self.REMOTE_HOME + "/data")
        with patch.object(scene_host, "use_rsync", return_value=False), \
                patch.object(scene_host.SceneHost, "remote_listing", return_value=remote), \
                patch.object(scene_host.SceneHost, "ssh", side_effect=ssh), \
                patch.object(subprocess, "Popen", side_effect=popen), \
                patch.object(subprocess, "run", side_effect=run), patch("sys.stderr", io.StringIO()):
            call(host)
        return commands, names

    def test_without_rsync_only_changed_files_travel_and_vanished_ones_are_removed(self):
        classes = os.path.join(self.root, "ixdar-app", "target", "classes")
        os.makedirs(classes)
        for name, text in (("Same.class", "same"), ("Changed.class", "new"), ("New.class", "n")):
            with open(os.path.join(classes, name), "w", encoding="utf-8") as handle:
                handle.write(text)
            os.utime(os.path.join(classes, name), (1000, 1000))
        prefix = "ixdar-app/target/classes/"
        remote = {prefix + "Same.class": (4, 1000), prefix + "Changed.class": (3, 900),
                  prefix + "Gone.class": (1, 1000)}
        commands, names = self.tar_copy(remote, lambda host: host.send(
            self.root, [os.path.join("ixdar-app", "target", "classes")], host.remote_root,
            delete=True))
        self.assertEqual(sorted([prefix + "Changed.class", prefix + "New.class"]), sorted(names))
        reconciles = [command for command in commands if command[1] == scene_host.REMOTE_RECONCILE]
        changed = os.path.join(classes, "Changed.class")
        self.assertEqual(f"{scene_host._md5(changed)}\t1000\t{prefix}Changed.class\n",
                         reconciles[0][-1], "only the same-size, other-mtime file is compared")
        deletes =[command for command in commands if command[1] == scene_host.REMOTE_DELETE]
        self.assertEqual(prefix + "Gone.class\n", deletes[0][-1])
        self.assertEqual(["tar", "-cf", "-", "-T"], commands[-2][:4])
        self.assertIn(scene_host.REMOTE_UNPACK.split(" ")[0], commands[-1][-1])

    def test_without_rsync_only_what_the_host_wrote_newer_comes_back(self):
        os.makedirs(os.path.join(self.root, "tmp", "automation"))
        with open(os.path.join(self.root, "tmp", "kept.png"), "w", encoding="utf-8") as handle:
            handle.write("local")
        os.utime(os.path.join(self.root, "tmp", "kept.png"), (2000, 2000))
        remote = {"tmp/deleted.dsl": (10, 1500), "tmp/older.glsl": (8, 1500),
                  "tmp/shot.png": (10, 1500), "tmp/kept.png": (9, 1500),
                  "tmp/automation/1.pid": (2, 1500)}
        commands, names = self.tar_copy(remote, lambda host: host.pull())
        self.assertEqual(["tmp/shot.png"], names)
        self.assertEqual(["tar", "-xf", "-"], commands[-1])

    def test_snapshot_launch_and_model_switch_ship_only_the_rounds_referenced_assets(self):
        host = scene_host.SceneHost(self.HOST, self.DIRECTORY, self.root, self.REMOTE_HOME,
                                    self.REMOTE_HOME + "/data")
        folder = Path(self.root, "tmp", "round01")
        folder.mkdir(parents=True)
        model = folder / "head.dsl"
        model.write_text('base = load_mesh(path="base.ply")\nhead = stroke_sculpt(svg="head.svg")\n',
                         encoding="utf-8")
        for name in ("base.ply", "head.svg", "head.strokes", "unrelated.svg"):
            (folder / name).touch()
        expected = [os.path.relpath(folder / name, self.root)
                    for name in ("head.dsl", "base.ply", "head.svg", "head.strokes")]
        self.assertEqual((expected, []), host.input_paths([f"-Dixdar.model={model}"]))
        with patch.object(host, "send") as send:
            host.push([str(model)])
            send.assert_called_once_with(self.root, expected, host.remote_root)

    def test_a_file_outside_every_root_maps_under_external(self):
        host = scene_host.SceneHost(self.HOST, self.DIRECTORY, self.root, self.REMOTE_HOME,
                                    self.REMOTE_HOME + "/data")
        elsewhere = os.path.join(os.path.dirname(self.root), "other", "model.dsl")
        os.makedirs(os.path.dirname(elsewhere))
        Path(elsewhere).touch()
        mapped = host.remote_path(elsewhere)
        self.assertTrue(mapped.startswith(self.REMOTE_ROOT + "/external/"), mapped)
        self.assertTrue(mapped.endswith("/other/model.dsl"), mapped)
        self.assertEqual(os.path.normcase(elsewhere), os.path.normcase(host.localize(mapped)))
        self.assertEqual(([], [elsewhere]), host.input_paths(["java", f"-Dixdar.model={elsewhere}"]))


class TerminateWithoutPosixTest(unittest.TestCase):
    """A timed-out scene is killed on a platform with neither ``SIGKILL`` nor process groups."""

    def test_a_scene_that_ignores_request_exit_is_killed_where_sigkill_is_absent(self):
        class Stubborn:
            """A real child whose first, long wait reports a timeout at once instead of after 30 s."""

            def __init__(self, process):
                self.process = process
                self.pid = process.pid

            def poll(self):
                return self.process.poll()

            def kill(self):
                self.process.kill()

            def wait(self, timeout=None):
                if timeout == 30:
                    raise subprocess.TimeoutExpired("scene", timeout)
                return self.process.wait(timeout)

        child = subprocess.Popen([sys.executable, "-c", "import time; time.sleep(60)"])
        self.addCleanup(lambda: child.poll() is None and child.kill())
        windows_signals = type("WindowsSignals", (), {"SIGTERM": run_scene.signal.SIGTERM})
        no_groups = {name: patch.object(os, name, create=True, side_effect=AttributeError(name))
                     for name in ("killpg", "getpgid")}
        client = patch.object(run_scene.AutomationClient, "call", side_effect=OSError("no scene"))
        with patch.object(run_scene, "signal", windows_signals), no_groups["killpg"], \
                no_groups["getpgid"], client:
            run_scene._terminate(Stubborn(child), run_scene.AutomationClient("http://127.0.0.1:1"))
        self.assertIsNotNone(child.wait(timeout=10), "the JVM stand-in is gone once _terminate returns")


class ModelSweepTests(unittest.TestCase):
    def test_a_second_writer_is_refused_while_the_first_lives(self):
        with tempfile.TemporaryDirectory() as out:
            lock, owner = model_sweep.acquire_lock(out)
            self.assertTrue(lock)
            self.assertEqual(0, owner)
            with open(lock, "w", encoding="utf-8") as handle:
                handle.write(str(os.getppid()))
            refused, holder = model_sweep.acquire_lock(out)
            self.assertEqual("", refused)
            self.assertEqual(os.getppid(), holder)

    def test_a_lock_left_by_an_exited_sweep_is_reclaimed(self):
        with tempfile.TemporaryDirectory() as out:
            with open(os.path.join(out, model_sweep.LOCK_NAME), "w", encoding="utf-8") as handle:
                handle.write("999999")
            with patch.object(model_sweep, "process_alive", return_value=False):
                lock, owner = model_sweep.acquire_lock(out)
            self.assertTrue(lock)
            with open(lock, encoding="utf-8") as handle:
                self.assertEqual(str(os.getpid()), handle.read())

    def test_a_bound_that_stops_moving_is_a_stall_and_a_moving_one_is_not(self):
        line = "[branch-bound] nodes={n} open={n} incumbent=Infinity bound={b} {t}s\n"
        stuck = model_sweep.StallWatch(120)
        moving = model_sweep.StallWatch(120)
        for second in range(0, 200, 5):
            stuck.feed(line.format(n=second, b="41852.006", t=second), float(second))
            moving.feed(line.format(n=second, b=41852.0 + second, t=second), float(second))
        self.assertIn("bound 41852.006 -> 41852.006", stuck.stalled(195.0))
        self.assertEqual("", moving.stalled(195.0))
        self.assertEqual("", model_sweep.StallWatch(0).stalled(195.0))

    def test_a_new_root_relaxation_restarts_the_stall_window(self):
        watch = model_sweep.StallWatch(120)
        line = "[branch-bound] nodes=1 open=1 incumbent=10.0 bound=5.0 {t}s\n"
        for second in range(0, 200, 5):
            watch.feed(line.format(t=second), float(second))
        watch.feed("[branch-bound] root rows=3 columns=4: solving the LP relaxation\n", 200.0)
        self.assertEqual("", watch.stalled(200.0))

    def test_the_failure_line_is_the_root_cause_with_short_class_names(self):
        error = ("java.lang.IllegalStateException: graph tmp/a.dsl failed; caused by "
                 "java.lang.IllegalStateException: cross field breaks Poincare-Hopf")
        self.assertEqual("IllegalStateException: cross field breaks Poincare-Hopf",
                         model_sweep.failure_line(error))

    def test_the_sets_name_the_suite_and_the_crawfish_scans_below_the_data_root(self):
        with tempfile.TemporaryDirectory() as root:
            os.makedirs(os.path.join(root, "crawfish"))
            for name in model_sweep.CRAWFISH_SCANS:
                Path(root, "crawfish", name + ".glb").touch()
            with patch.dict(os.environ, {scene_host.DATA_ROOT_VARIABLE: root}):
                models = model_sweep.expand_models(["suite,crawfish", "bolt"])
        self.assertEqual(list(model_sweep.SUITE_MODELS) + list(model_sweep.CRAWFISH_SCANS),
                         [model["name"] for model in models])
        self.assertEqual("${IXDAR_DATA_ROOT}/crawfish/IMG_4109.glb", models[11]["path"])
        self.assertEqual(model_sweep.LAYOUT_GRAPH, model_sweep.graph_template("", models[:11])[0])
        self.assertEqual(model_sweep.REPAIR_LAYOUT_GRAPH, model_sweep.graph_template("", models)[0])

    def test_a_missing_crawfish_scan_is_refused_naming_the_data_root(self):
        with tempfile.TemporaryDirectory() as root:
            with patch.dict(os.environ, {scene_host.DATA_ROOT_VARIABLE: root}):
                with self.assertRaisesRegex(ValueError, "IXDAR_DATA_ROOT"):
                    model_sweep.expand_models(["crawfish"])


if __name__ == "__main__":
    unittest.main()
