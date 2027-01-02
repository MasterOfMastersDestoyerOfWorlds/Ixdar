"""The dsl-modelling skill's generated regions, and the node lookup behind ``ixdar-cli nodes``.

Every fact comes from the code: the statement forms and the nodes from ``docs/mesh-node-catalog.json``, which each
Maven build writes from ``DslStatementForms`` and the ``@MeshNodeAnnotation`` registry, and a node's examples from
the bundled DSL files that call it. ``SKILL.md`` keeps its hand-written method and carries only the grammar and the
node names; an agent reads a category's signatures or one node's ports through ``ixdar-cli nodes``, so the skill
stays short and the details are read straight from the catalog.
"""

import difflib
import json
import math
import re
from pathlib import Path

from .automation_client import load_manifest
from .checkout import checkout_root
from .cli_registry import get_registry

REPO_ROOT = Path(checkout_root()).resolve()
CATALOG = REPO_ROOT / "docs" / "mesh-node-catalog.json"
SKILL_DIR = REPO_ROOT / ".claude" / "skills" / "dsl-modelling"
SKILL_MD = SKILL_DIR / "SKILL.md"
EXAMPLES_DIR = REPO_ROOT / "ixdar-app" / "src" / "main" / "resources" / "dsl"

REGIONS = ("dsl-grammar", "dsl-nodes")
SHOWN_EXAMPLES = 5
CALL = re.compile(r"\b([A-Za-z_][\w.]*)\s*\(")
STRING = re.compile(r'"(?:\\.|[^"\\])*"')
WORD = re.compile(r"[a-z][a-z0-9]*")
STEM_LENGTH = 5
ID_WEIGHT = 3
LIKE_LIMIT = 8
BM25_K1 = 1.2
BM25_B = 0.75
STOP_WORDS = frozenset(
    "a an and are as at be by each for from has if in into is it its of on or that the then this to "
    "when which with without".split()
)


def markers(region):
    """The begin and end markers of a generated region.

    :param region: the region's name, one of :data:`REGIONS`
    :return: (begin, end) marker lines
    """
    return f"<!-- BEGIN-GENERATED: {region} -->", f"<!-- END-GENERATED: {region} -->"


def load_catalog(path=CATALOG):
    """The node catalog the build writes.

    :param path: the catalog file
    :return: the parsed catalog, with ``statementForms`` and ``nodes``
    """
    return json.loads(Path(path).read_text(encoding="utf-8"))


def first_sentence(text):
    """The first sentence of a description, for a one-line summary.

    :param text: a description, possibly empty
    :return: up to and including the first full stop that ends a sentence
    """
    text = " ".join((text or "").split())
    match = re.search(r"\.(\s|$)", text)
    return text[: match.start() + 1] if match else text


def literal(value):
    """A default value spelled the way a DSL file writes it.

    :param value: a catalog default: number, string, boolean or {x, y, z}
    :return: the DSL literal, e.g. ``<0.0, 1.0, 0.0>`` for a vector
    """
    if isinstance(value, dict) and set(value) == {"x", "y", "z"}:
        return f"<{value['x']}, {value['y']}, {value['z']}>"
    return json.dumps(value)


def signature(node):
    """A node written the way a DSL call spells it, with each input's default.

    :param node: one catalog entry
    :return: ``id(port=default, ...)``
    """
    forms = [set()]
    for port in node["inputs"]:
        if port.get("alternatives"):
            forms += [form | {port["name"]} for form in forms]
    signatures = []
    for form in forms:
        excluded = {name for p in node["inputs"] if p["name"] in form for name in p["alternatives"]}
        ports = []
        for port in node["inputs"]:
            name = port["name"]
            if name in excluded or (port.get("alternatives") and name not in form):
                continue
            default = port.get("defaultValue")
            if port.get("list"):
                ports.append(f"{name}=[...]")
            else:
                value = f"<{port['portType']}>" if default is None else literal(default)
                ports.append(f"{name}={value}")
        signatures.append(f"{node['id']}({', '.join(ports)})")
    return " or ".join(signatures)


def by_category(nodes):
    """Nodes grouped by their annotated category, categories and nodes sorted.

    :param nodes: catalog entries
    :return: list of (category, nodes)
    """
    groups = {}
    for node in nodes:
        groups.setdefault(node["category"], []).append(node)
    return [(name, sorted(groups[name], key=lambda n: n["id"])) for name in sorted(groups)]


def lookup_region(catalog):
    """Show current node lookup flags and the profile example's registered ports."""
    command = get_registry()["nodes"]
    out = [command.summary, ""]
    for param in command.params:
        flag = f"<{param.name}>" if param.positional else f"{param.cli_flag} <words>"
        out.append(f"- `ixdar-cli {command.name} {flag}` — {param.help_text}")
    lists = []
    for node in catalog["nodes"]:
        for port in node["inputs"]:
            if port.get("list"):
                other = ", ".join(port.get("alternatives", []))
                rule = f" instead of `{other}`" if other else ""
                lists.append(f"- `{node['id']}.{port['name']}` takes `{port['portType']}[]`{rule}.")
    if lists:
        out += ["", "List inputs (square brackets, including inline comprehensions):", *lists]
    out += ["", "Profile example ports. A missing default does not imply a required input.",
            "", "| Node | Inputs and defaults | Outputs |", "| --- | --- | --- |"]
    nodes = {node["id"]: node for node in catalog["nodes"]}
    for name in ("float_curve", "merge_curves", "profile_span", "profile_network", "profile_loft"):
        node = nodes[name]
        outputs = ", ".join(f"{port['name']}: {port['portType']}" for port in node["outputs"])
        inputs = []
        for port in node["inputs"]:
            default = port.get("defaultValue")
            suffix = "" if default is None else "=" + literal(default)
            inputs.append(f"{port['name']}: {port['portType']}{suffix}")
        out.append(f"| `{name}` | `{', '.join(inputs)}` | `{outputs}` |")
    return "\n".join(out)


def running_region():
    """Render scene and validation instructions from the CLI and route descriptions."""
    command = get_registry()["run-scene"]
    routes = {route["commandName"]: route for route in load_manifest()["routes"]}
    out = [f"- `ixdar-cli {command.name} --help` — {command.summary}"]
    for name in ("mesh-dsl-validate", "multiview"):
        route = routes[name]
        flags = " ".join("--" + p["cliName"] + " <file>" for p in route["params"] if p["required"])
        out.append(f"- `ixdar-cli {name}{(' ' + flags) if flags else ''}` — {route['description']}")
    return "\n".join(out)


def grammar_region(catalog):
    """The statement forms as a table plus their examples.

    :param catalog: the parsed catalog
    :return: markdown for the dsl-grammar region
    """
    out = ["| Form | Syntax | Meaning | Unlike Python |", "| --- | --- | --- | --- |"]
    for form in catalog["statementForms"]:
        cells = [form["form"], f"`{form['syntax']}`", form["meaning"], form.get("python", "")]
        out.append("| " + " | ".join(cell.replace("|", "\\|").replace("\n", " ") for cell in cells) + " |")
    out += ["", "Independent examples. Imports assume the bundled DSL directory.", "", "```dsl"]
    for form in catalog["statementForms"]:
        if "diagnostic" in form:
            out.append(f"# Rejected: {form['diagnostic']}")
            out.extend("# " + line for line in form["example"].splitlines())
        elif form["context"] == "argument":
            out.append(f"# {form['form']} argument inside a call: {form['example']}")
        else:
            out.append(f"# {form['form']}")
            out.append(form["example"])
    out.append("```")
    return "\n".join(out)


def nodes_region(catalog):
    """Every node's name, grouped by category; the details come from ``ixdar-cli nodes``.

    :param catalog: the parsed catalog
    :return: markdown for the dsl-nodes region
    """
    out = []
    for category, nodes in by_category(catalog["nodes"]):
        out.append(f"- **{category}** ({len(nodes)}): " + ", ".join(node["id"] for node in nodes))
    return "\n".join(out)


def slug(text):
    """A category or query reduced to lower-case letters and digits, so spacing and punctuation never matter.

    :param text: a category name or what the user typed
    :return: the comparable form
    """
    return re.sub(r"[^a-z0-9]", "", text.lower())


def node_summary(node):
    """One line: the call signature with defaults, then the first sentence of the description.

    :param node: one catalog entry
    :return: the line
    """
    return f"{signature(node)}\n    {first_sentence(node.get('description', ''))}".rstrip()


def node_detail(node, used_in):
    """Everything the catalog says about one node, plus the bundled files that call it.

    :param node: one catalog entry
    :param used_in: repo-relative paths of bundled DSL files that call it
    :return: the text
    """
    out = [f"{node['id']}  ({node['category']})", "", " ".join((node.get("description") or "").split()), ""]
    for direction in ("inputs", "outputs"):
        out.append(direction + ":")
        for port in node[direction]:
            default = port.get("defaultValue")
            default_text = "" if direction == "outputs" or default in (None, "") else f" = {literal(default)}"
            modes = f" (modes: {', '.join(port['canonicalModes'])})" if port.get("canonicalModes") else ""
            doc = " ".join((port.get("description") or "").split())
            shape = "[]" if port.get("list") else ""
            out.append(f"  {port['name']}: {port['portType']}{shape}{default_text}{modes}")
            if doc:
                out.append(f"      {doc}")
    out += ["", "used in:" if used_in else "used in: no bundled example"]
    out += [f"  {path}" for path in used_in]
    return "\n".join(out)


def discover(catalog, query="", search="", root=EXAMPLES_DIR):
    """Progressive lookup over the catalog: categories, then a category's nodes, then one node.

    :param catalog: the parsed catalog
    :param query: empty for the categories, a category name, or a node id
    :param search: words that must all appear in a node's id, description or port docs
    :param root: the folder of bundled DSL files, for a node's examples
    :return: (text, found); found is false when the query matched nothing
    """
    nodes = catalog["nodes"]
    if search:
        words = search.lower().split()
        hits = [
            node
            for node in sorted(nodes, key=lambda n: n["id"])
            if all(word in json.dumps(node).lower() for word in words)
        ]
        lines = [node_summary(node) for node in hits]
        return ("\n".join(lines) if hits else f"no node mentions {search!r}"), bool(hits)
    groups = by_category(nodes)
    if not query:
        lines = [f"{category} ({len(members)}): " + ", ".join(n["id"] for n in members) for category, members in groups]
        lines += ["", "ixdar-cli nodes <category> for signatures, ixdar-cli nodes <node> for ports and examples."]
        return "\n".join(lines), True
    by_id = {node["id"]: node for node in nodes}
    if query in by_id:
        used_in = sorted(
            (path for path, used in examples(catalog, root) if query in used),
            key=lambda path: (REPO_ROOT / path).stat().st_size,
        )
        shown = used_in[:SHOWN_EXAMPLES]
        if len(used_in) > len(shown):
            shown.append(f"... and {len(used_in) - len(shown)} more: grep -rlw {query} {EXAMPLES_DIR.relative_to(REPO_ROOT).as_posix()}")
        return node_detail(by_id[query], shown), True
    for category, members in groups:
        if slug(category) == slug(query):
            return f"{category}\n\n" + "\n".join(node_summary(node) for node in members), True
    near = sorted(node_id for node_id in by_id if slug(query) in slug(node_id))
    near = near or difflib.get_close_matches(query, list(by_id), n=5)
    hint = f" Did you mean {', '.join(near)}?" if near else ""
    return f"No node or category {query!r}.{hint} ixdar-cli nodes lists them.", False


def stem(word):
    """A word cut to a crude stem, so the forms of one word meet: revolve, revolved and revolution
    all read ``revol``.

    :param word: one lower-case word
    :return: the word without a plural s, cut to :data:`STEM_LENGTH` letters
    """
    if len(word) > 3 and word.endswith("s") and not word.endswith("ss"):
        word = word[:-1]
    return word[:STEM_LENGTH]


def terms(text):
    """The stems of the words in a text, stop words left out.

    :param text: any text; ``snake_case`` ids split into their words
    :return: the stems, in order
    """
    words = WORD.findall(text.lower().replace("_", " "))
    return [stem(word) for word in words if word not in STOP_WORDS]


def node_terms(node):
    """A node's words for ranking: its id's words :data:`ID_WEIGHT` times, its description, and
    each input's name and doc.

    :param node: one catalog entry
    :return: the stems
    """
    ports = " ".join(f"{port['name']} {port.get('description') or ''}" for port in node["inputs"])
    return terms(node["id"]) * ID_WEIGHT + terms(node.get("description") or "") + terms(ports)


def like(catalog, sentence, limit=LIKE_LIMIT):
    """The nodes whose docs say most of what a sentence asks for, best first (Okapi BM25 over
    every node's id, description and input docs, so a word few nodes use counts most).

    :param catalog: the parsed catalog
    :param sentence: what is needed, in plain words
    :param limit: how many to list
    :return: (text, found); found is false when no node shares a word with the sentence
    """
    nodes = sorted(catalog["nodes"], key=lambda n: n["id"])
    documents = [node_terms(node) for node in nodes]
    average = sum(len(document) for document in documents) / len(documents)
    holding = {}
    for document in documents:
        for term in set(document):
            holding[term] = holding.get(term, 0) + 1
    wanted = set(terms(sentence))
    scored = []
    for node, document in zip(nodes, documents):
        score = 0.0
        for term in wanted & set(document):
            count = document.count(term)
            rarity = math.log(1 + (len(documents) - holding[term] + 0.5) / (holding[term] + 0.5))
            norm = BM25_K1 * (1 - BM25_B + BM25_B * len(document) / average)
            score += rarity * count * (BM25_K1 + 1) / (count + norm)
        if score > 0:
            scored.append((score, node))
    if not scored:
        categories, _ = discover(catalog)
        return f"No node's docs share a word with {sentence!r}.\n\n{categories}", False
    scored.sort(key=lambda pair: (-pair[0], pair[1]["id"]))
    return "\n".join(f"{score:5.1f}  {node_summary(node)}" for score, node in scored[:limit]), True


def calls_in(text):
    """The node and group names a DSL file calls, comments and strings left out.

    :param text: the file's source
    :return: the set of called names
    """
    lines = [STRING.sub('""', line.split("#", 1)[0]) for line in text.splitlines()]
    return {name for name in CALL.findall("\n".join(lines))}


def examples(catalog, root=EXAMPLES_DIR):
    """Each bundled DSL file with the catalog nodes it calls.

    :param catalog: the parsed catalog
    :param root: the folder of bundled DSL files
    :return: list of (path relative to the repo root, sorted node ids)
    """
    ids = {node["id"] for node in catalog["nodes"]}
    found = []
    for path in sorted(Path(root).rglob("*.dsl")):
        used = sorted(calls_in(path.read_text(encoding="utf-8", errors="replace")) & ids)
        found.append((path.resolve().relative_to(REPO_ROOT).as_posix(), used))
    return found


def splice(text, region, body):
    """Replace one generated region of SKILL.md.

    :param text: the current SKILL.md
    :param region: the region's name
    :param body: the region's new markdown
    :return: the text with the region replaced
    :raises ValueError: when the markers are missing
    """
    begin, end = markers(region)
    if begin not in text or end not in text:
        raise ValueError(f"{SKILL_MD.name} has no {region} region; add the lines {begin} and {end}")
    head, _, rest = text.partition(begin)
    _, _, tail = rest.partition(end)
    return f"{head}{begin}\n{body}\n{end}{tail}"


def render(catalog, skill_text):
    """SKILL.md as it should read.

    :param catalog: the parsed catalog
    :param skill_text: the current SKILL.md, whose hand-written parts are kept
    :return: {path: text}
    """
    text = splice(skill_text, "dsl-lookup", lookup_region(catalog))
    text = splice(text, "dsl-running", running_region())
    for region, build in zip(REGIONS, (grammar_region, nodes_region)):
        text = splice(text, region, build(catalog))
    return {SKILL_MD: text}


def run(check):
    """Write the skill files, or list the ones that differ from what the code says.

    :param check: when true, write nothing
    :return: the names of the files that were (or would be) changed
    """
    wanted = render(load_catalog(), SKILL_MD.read_text(encoding="utf-8"))
    changed = [path for path, text in wanted.items() if not path.exists() or path.read_text(encoding="utf-8") != text]
    if not check:
        for path in changed:
            path.write_text(wanted[path], encoding="utf-8")
    return [path.name for path in changed]
