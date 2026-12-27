"""Local source dependencies for the current scene, kept beside its live port record."""

import hashlib
import json
import re
from pathlib import Path

from .build_state import RESOURCES_INPUT
from .scene_host import SceneHostError

MODULE = re.compile(r"^\s*(?:from|import)\s+([\w.]+)", re.MULTILINE)
SHADER = re.compile(r"""["']([^"'\n]+\.glsl)["']""")


def source_file(root, value, cwd=""):
    """Resolve a route or launch argument, including a bundled model name."""
    if not isinstance(value, str) or not value or "\n" in value or len(value) > 1024:
        return None
    bundled = Path(root, RESOURCES_INPUT, "dsl")
    for folder in (Path(cwd or root), Path(root), bundled):
        path = folder / value
        if not value.endswith(".dsl"):
            path = Path(str(path) + ".dsl")
        if path.is_file():
            return path.resolve()
    return None


def dependencies(root, model):
    """Follow DslImports and GlslImports, preferring nearby files over bundled ones."""
    bundled = Path(root, RESOURCES_INPUT, "dsl")
    pending = [model]
    found = {}
    while pending:
        path = pending.pop()
        if str(path) in found:
            continue
        data = path.read_bytes()
        found[str(path)] = hashlib.sha256(data).hexdigest()
        text = data.decode("utf-8")
        folders = []
        for parent in path.parents:
            folders.append(parent)
            if (parent / ".git").exists():
                break
        folders.append(bundled)
        if path.suffix == ".dsl":
            text = re.sub(r"(?m)#.*$", "", text)
            for module in MODULE.findall(text):
                name = module.lstrip(".").replace(".", "/")
                if not name:
                    continue
                for folder in folders:
                    target = folder / name
                    file = target.with_suffix(".dsl")
                    if file.is_file():
                        pending.append(file.resolve())
                        break
                    if target.is_dir():
                        pending.extend(member.resolve() for member in target.glob("*.dsl"))
                        break
        for name in SHADER.findall(text):
            for folder in folders:
                shader = folder / name
                if shader.is_file():
                    pending.append(shader.resolve())
                    break
    return found


def snapshot(root, command, params, cwd=""):
    """Keep the exact route arguments so a refresh retains node, port and overrides."""
    key = "path" if command == "model" and params.get("path") else "name"
    model = source_file(root, params.get(key), cwd)
    if not model:
        return {}
    if command == "model":
        params = {k: v for k, v in params.items() if k != "name"}
        key = "path"
    return {"command": command, "params": {**params, key: str(model)},
            "files": dependencies(root, model)}


def state_path(root, pid):
    return Path(root, "tmp", "automation", f"{pid}.inputs")


def remember(root, pid, state):
    path = state_path(root, pid)
    if state:
        path.write_text(json.dumps(state), encoding="utf-8")
    else:
        path.unlink(missing_ok=True)


def remembered(root, pid):
    path = state_path(root, pid)
    if not path.exists():
        return None
    return json.loads(path.read_text(encoding="utf-8"))


def changed(root, pid):
    state = remembered(root, pid)
    if not state:
        return None
    model = Path(next(iter(state["files"])))
    if not model.is_file():
        raise SceneHostError(f"Active model {model} was deleted. Load another model before capture.")
    if dependencies(root, model) != state["files"]:
        return state
    return None
