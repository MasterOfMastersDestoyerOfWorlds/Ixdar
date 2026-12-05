"""Look up DSL nodes in the node catalog, a level at a time.

Usage:
    uv run ixdar-cli nodes                      # categories and their node ids
    uv run ixdar-cli nodes primitives           # that category's signatures, defaults and one-line docs
    uv run ixdar-cli nodes torus                # one node: every port, its type, default and doc, and examples
    uv run ixdar-cli nodes --search "bevel edge"   # nodes whose catalog entry mentions every word
    uv run ixdar-cli nodes --like "sweep a circle along a path"   # nodes ranked by how much their docs say it
"""

from typing import Annotated

from .. import dsl_skill
from ..cli_registry import CliCommandResult, CliOption, cli_command


@cli_command(name="nodes")
def nodes(
    query: Annotated[str, CliOption(positional=True)] = "",
    search: str = "",
    like: str = "",
) -> CliCommandResult:
    """Look up DSL nodes in the catalog the build writes: categories, a category's signatures, one node, or the nodes that do what a sentence says.

    :param query: Empty for the categories; a category (any case or spacing) for its signatures; a node id for its ports and examples.
    :param search: Words that must all appear in a node's catalog entry; lists the matching signatures.
    :param like: What is needed, in a plain sentence; lists the nodes whose docs say most of it, best first, with a score. Search this way before writing a node.
    """
    if not dsl_skill.CATALOG.exists():
        return CliCommandResult(payload=f"{dsl_skill.CATALOG} is missing; run a Maven build first.", exit_code=1)
    if like:
        text, found = dsl_skill.like(dsl_skill.load_catalog(), like)
        return CliCommandResult(payload=text, exit_code=0 if found else 1)
    text, found = dsl_skill.discover(dsl_skill.load_catalog(), query=query, search=search)
    return CliCommandResult(payload=text, exit_code=0 if found else 1)
