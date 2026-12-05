"""Look up DSL nodes in the node catalog, a level at a time.

Usage:
    uv run ixdar-cli nodes                      # categories and their node ids
    uv run ixdar-cli nodes primitives           # that category's signatures, defaults and one-line docs
    uv run ixdar-cli nodes torus                # one node: every port, its type, default and doc, and examples
    uv run ixdar-cli nodes --search "bevel edge"   # nodes whose catalog entry mentions every word
"""

from typing import Annotated

from .. import dsl_skill
from ..cli_registry import CliCommandResult, CliOption, cli_command


@cli_command(name="nodes")
def nodes(
    query: Annotated[str, CliOption(positional=True)] = "",
    search: str = "",
) -> CliCommandResult:
    """Look up DSL nodes in the catalog the build writes: categories, a category's signatures, or one node.

    :param query: Empty for the categories; a category (any case or spacing) for its signatures; a node id for its ports and examples.
    :param search: Words that must all appear in a node's catalog entry; lists the matching signatures.
    """
    if not dsl_skill.CATALOG.exists():
        return CliCommandResult(payload=f"{dsl_skill.CATALOG} is missing; run a Maven build first.", exit_code=1)
    text, found = dsl_skill.discover(dsl_skill.load_catalog(), query=query, search=search)
    return CliCommandResult(payload=text, exit_code=0 if found else 1)
