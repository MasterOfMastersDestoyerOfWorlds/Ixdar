#!/usr/bin/env python3
import argparse
import json
import re
import sys
import urllib.error

from .automation_client import AutomationClient, SceneResolutionError, describe_scene, load_manifest
from .cli_registry import CliCommand, CliCommandResult, CliParameter, get_registry
from .scene_host import SceneHostError
from .server_routes import add_server_parsers, dispatch_server_command, server_command_map

SCENE_HOST_EXIT_CODE = 8


def _server_commands() -> dict:
    """Resolve the dynamic server-backed commands from the routes manifest."""
    return server_command_map(load_manifest())


_NUMBER = r"(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?"


class _VectorFriendlyParser(argparse.ArgumentParser):
    """An ArgumentParser whose sub-parsers read ``-1,2,3`` as a value, not as an option.

    argparse already reads ``-1`` as a number when no option looks like one, but not a comma
    separated list of numbers, so ``--point -1,2,3`` and ``--bounds -1,-1,-1,1,1,1`` failed for
    every vector option. Widening the matcher here covers each present and future option.
    """

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self._negative_number_matcher = re.compile(rf"^-{_NUMBER}(?:,-?{_NUMBER})*$")


def _build_parser() -> argparse.ArgumentParser:

    parser = _VectorFriendlyParser(
        prog="ixdar",
        formatter_class=argparse.RawDescriptionHelpFormatter,
    )
    parser.add_argument(
        "--base-url",
        default="",
        help="Automation server URL of any scene, windowed included; the default is the one "
        "headless scene of this checkout (tmp/automation/<pid>.json).",
    )
    parser.add_argument(
        "--pid",
        type=int,
        default=0,
        help="Process id of the scene to drive, windowed included, as a refusal lists them.",
    )
    subparsers = parser.add_subparsers(dest="command_name", required=True)

    for command_name, command in sorted(get_registry().items()):
        _add_command_parser(subparsers, command_name, command)

    add_server_parsers(subparsers, _server_commands())
    return parser


def _add_command_parser(subparsers: argparse._SubParsersAction, command_name: str, command: CliCommand) -> None:
    command_parser = subparsers.add_parser(
        command_name,
        help=command.summary.replace("%", "%%"),
        description=_command_description(command),
        formatter_class=argparse.RawDescriptionHelpFormatter,
    )
    for parameter in command.params:
        _add_command_argument(command_parser, parameter)


def _command_description(command: CliCommand) -> str:
    detail_lines = []
    for line in command.docstring.splitlines()[1:]:
        stripped = line.strip()
        if not stripped or stripped.startswith(":param "):
            continue
        detail_lines.append(stripped)
    if not detail_lines:
        return command.summary
    return "\n\n".join([command.summary, "\n".join(detail_lines)])


def _add_command_argument(command_parser: argparse.ArgumentParser, parameter: CliParameter) -> None:
    # argparse %-formats help text, so a literal % in a docstring (``%p``, "50%") is doubled.
    kwargs: dict = {"help": parameter.help_text.replace("%", "%%")}
    if parameter.choices is not None:
        kwargs["choices"] = parameter.choices

    if parameter.positional:
        kwargs["type"] = parameter.annotation
        if parameter.has_default:
            kwargs["nargs"] = "?"
            kwargs["default"] = parameter.default
        command_parser.add_argument(parameter.name, **kwargs)
        return

    if parameter.annotation is bool:
        default = parameter.default if parameter.has_default else False
        kwargs["default"] = default
        kwargs["action"] = "store_false" if default else "store_true"
    elif parameter.multiple:
        kwargs["action"] = "append"
        kwargs["type"] = parameter.annotation
        if parameter.has_default:
            kwargs["default"] = parameter.default
        else:
            kwargs["required"] = True
    else:
        kwargs["type"] = parameter.annotation
        if parameter.has_default:
            kwargs["default"] = parameter.default
        else:
            kwargs["required"] = True

    command_parser.add_argument(parameter.cli_flag, **kwargs)


def _execute_registry_command(command: CliCommand, args: argparse.Namespace, client: AutomationClient) -> CliCommandResult:
    kwargs = {parameter.name: getattr(args, parameter.name) for parameter in command.params}
    if command.needs_client:
        result = command.function(client, **kwargs)
    else:
        result = command.function(**kwargs)
    if isinstance(result, CliCommandResult):
        return result
    return CliCommandResult(payload=result)


def main(argv: list[str]) -> int:
    # A Windows pipe or console defaults to the locale's code page (cp1252), which cannot encode
    # characters such as the pi in a node doc; every command's output is UTF-8 instead.
    for stream in (sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(encoding="utf-8", errors="replace")
    parser = _build_parser()
    args = parser.parse_args(argv)
    client = AutomationClient(args.base_url, pid=args.pid)

    try:
        registry = get_registry()
        server_commands = _server_commands()
        # Grouped routes ("shapes add") parse as a group subcommand and carry their full name.
        resolved_name = getattr(args, "resolved_command", args.command_name)
        if args.command_name in registry:
            command_result = _execute_registry_command(registry[args.command_name], args, client)
        elif resolved_name in server_commands:
            command_result = dispatch_server_command(server_commands[resolved_name], args, client)
        else:
            parser.print_help()
            return 1
    except SceneResolutionError as exc:
        print(json.dumps({"ok": False, "error": str(exc),
                          "scenes": [describe_scene(record) for record in exc.scenes]}, indent=2))
        return 4
    except SceneHostError as exc:
        print(json.dumps(_with_target({"ok": False, "error": str(exc)}, client), indent=2))
        return SCENE_HOST_EXIT_CODE
    except ValueError as exc:
        print(json.dumps(_with_target({"ok": False, "error": str(exc)}, client)))
        return 6
    except urllib.error.HTTPError as exc:
        # The scene answers a failed route with {"error": message}; show it, not just the status.
        try:
            message = json.loads(exc.read().decode("utf-8")).get("error", "")
        except (ValueError, AttributeError):
            message = ""
        error = f"HTTP {exc.code}: {message}" if message else f"HTTP {exc.code}"
        print(json.dumps(_with_target({"ok": False, "error": error}, client)))
        return 2
    except urllib.error.URLError as exc:
        print(json.dumps(_with_target({"ok": False, "error": str(exc.reason)}, client)))
        return 3

    payload = _with_target(command_result.payload, client)
    if isinstance(payload, str):
        print(payload, file=sys.stdout if command_result.exit_code == 0 else sys.stderr)
    else:
        print(json.dumps(payload, indent=2))
    return command_result.exit_code


def _with_target(payload, client: AutomationClient):
    """Name the scene a command talked to at the head of its output, so no reply is anonymous.

    :param payload: The command's result.
    :param client: The client the command used; unresolved when it never reached a scene.
    :return: ``payload`` led by a ``target`` line when it is a dict and a scene was reached; a
        non-dict payload is returned as is with the line printed to stderr.
    """
    if not client.target:
        return payload
    line = describe_scene(client.target)
    if isinstance(payload, dict):
        return {"target": line, **payload}
    print(f"target: {line}", file=sys.stderr)
    return payload


def cli() -> int:
    """Console-script entrypoint for installed package execution."""
    return main(sys.argv[1:])


if __name__ == "__main__":
    raise SystemExit(cli())
