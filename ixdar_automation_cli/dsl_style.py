"""Token-preserving DSL layout and scoped modelling diagnostics."""

import re
from collections import Counter
from dataclasses import dataclass
from decimal import Decimal, DecimalException

TOKEN = re.compile(
    r'"(?:\\.|[^"\\])*"|#[^\r\n]*|\r?\n|->|[a-zA-Z_]\w*|' r"\d+(?:\.\d*)?(?:[eE][+-]?\d+)?|[^\s]", re.S
)
CLOSE = {")": "(", "]": "[", ">": "<"}
OPEN = set(CLOSE.values())
OPS = {"+", "-", "*", "/", "=", "->"}
RULES = {
    "DSL101": "Name the part for its role instead of numbering it.",
    "DSL102": "Check whether this precision is necessary. Keep calibrated values explicitly.",
    "DSL103": "Replace the binary join tree with one ordered items list.",
    "DSL104": "Reuse a painted prototype or paint the joined group once.",
    "DSL105": "Derive repeated placements from anchors or a range.",
    "DSL106": "Extract a named step.",
    "DSL107": "Check this unused definition. Remove it if it is not an exported entry point.",
    "DSL108": "Call the underlying group directly if the wrapper adds no meaning.",
    "DSL109": "Use an items comprehension (for i in range(count)) for regularly spaced geometry.",
}


@dataclass(frozen=True)
class Token:
    text: str
    line: int
    column: int


def scan(source):
    line = column = 1
    last = 0
    for match in TOKEN.finditer(source):
        text = match[0]
        column += match.start() - last
        yield Token(text, line, column)
        if "\n" in text:
            line += text.count("\n")
            column = len(text.rsplit("\n", 1)[1]) + 1
        else:
            column += len(text)
        last = match.end()


def significant(source):
    return [t.text for t in scan(source) if not t.text.isspace()]


def layout(source):
    """Keep author-selected line breaks and the exact spelling of every token."""
    newline = "\r\n" if "\r\n" in source else "\n"
    lines = []
    body = ""
    indent = 0
    stack = []
    previous = ""
    unary = False
    signature = False
    for token in scan(source):
        word = token.text
        if word.isspace():
            lines.append(body)
            body = ""
            continue
        if word == '"':
            raise ValueError(f"{token.line}:{token.column}: unterminated string")
        closing = stack[-1][1] if stack and word in CLOSE else None
        if word in CLOSE:
            if not stack or stack.pop()[0] != CLOSE[word]:
                raise ValueError(f"{token.line}:{token.column}: unmatched {word}")
        if not body:
            if word == "end" and not stack:
                indent = max(0, indent - 1)
            body = "    " * (indent + len({line for _, line in stack if line != closing}))
            if word == "def" and not stack:
                signature = True
        elif word.startswith("#"):
            body += "  "
        elif word not in CLOSE.keys() | {".", ",", ":"} and previous not in OPEN | {"."} and not unary:
            keyword_arg = stack and not signature and (word == "=" or previous == "=")
            call = word == "(" and previous.isidentifier() and previous not in {"in", "for"}
            if not keyword_arg and not call:
                body += " "
        body += word
        unary = word == "-" and previous in OPEN | OPS | {",", ""}
        if word in OPEN:
            stack.append((word, token.line))
        if signature and word == ":" and not stack:
            signature = False
            indent += 1
        if not word.startswith("#"):
            previous = word
    if stack:
        raise ValueError(f"{line_count(source)}:1: unclosed {stack[-1][0]}")
    if body:
        lines.append(body)
    while lines and not lines[-1]:
        lines.pop()
    result = newline.join(lines) + (newline if lines else "")
    if significant(source) != significant(result):
        raise ValueError("1:1: formatting would change the token stream")
    return result


def line_count(source):
    return source.count("\n") + 1


def geometry_pattern(words):
    """Separate signed literal arguments from the structure of a geometry expression."""
    shape, values = [], []
    for word in words:
        if word[0].isdigit():
            negative = len(shape) >= 2 and shape[-1] == "-" and shape[-2] in ("=", "<", ",", "(")
            if negative:
                shape.pop()
            values.append(Decimal(("-" if negative else "") + word))
            shape.append(None)
        else:
            shape.append(word)
    return shape, values


def repeated_items(items, definitions):
    """Find the first three adjacent calls whose literal arguments progress uniformly."""
    depth = start = 0
    recent = []
    for end, word in enumerate(items + [","]):
        depth += (word in OPEN) - (word in CLOSE)
        if depth or word != ",":
            continue
        expr = items[start:end]
        offset, start = start, end + 1
        if len(expr) == 3 and expr[1] == "." and expr[0] in definitions:
            expr = definitions[expr[0]] + expr[1:]
        try:
            shape, values = geometry_pattern(expr)
        except DecimalException:
            recent.clear()
            continue
        if not values or "(" not in shape:
            recent.clear()
            continue
        if recent and recent[-1][0] != shape:
            recent.clear()
        recent.append((shape, values, offset))
        if len(recent) == 3:
            (_, a, first), (_, b, _), (_, c, _) = recent
            try:
                if a != b and all(y - x == z - y for x, y, z in zip(a, b, c)):
                    return first
            except DecimalException:
                recent.clear()
                continue
            recent.pop(0)
    return None


def diagnostics(source, path, check=False):
    issues = []
    suppressed = {}
    tokens = []
    for t in scan(source):
        if t.text.startswith("#"):
            match = re.fullmatch(r"#\s*dsl-ignore\s+((?:DSL\d{3}[, ]*)+)(?:\s*--.*)?", t.text)
            if match:
                target = t.line + int(not tokens or tokens[-1].line != t.line)
                suppressed[target] = set(re.findall(r"DSL\d{3}", match[1]))
        elif not t.text.isspace():
            tokens.append(t)

    def emit(rule, line, column, message=None):
        if rule in suppressed.get(line, ()) and rule in RULES:
            return
        issues.append(
            dict(
                file=str(path),
                line=line,
                column=column,
                rule=rule,
                severity="warning" if rule in RULES else "error",
                message=message or RULES[rule],
            )
        )

    try:
        formatted = layout(source)
    except ValueError as error:
        line, column, message = str(error).split(":", 2)
        emit("DSL001", int(line), int(column), message.strip())
        return issues
    if check and formatted != source:
        a, b = source.splitlines(True), formatted.splitlines(True)
        first = next((i for i, pair in enumerate(zip(a, b)) if pair[0] != pair[1]), min(len(a), len(b)))
        emit("DSL002", first + 1, 1, "Run dsl-format --write to normalize layout.")

    words = [t.text for t in tokens]
    uses = Counter(words)
    depth = 0
    module = True
    nesting = 0
    for i, word in enumerate(words):
        if word in OPEN:
            nesting += 1
        elif word in CLOSE:
            nesting -= 1
        if nesting:
            continue
        if word == "def":
            depth += 1
        elif word == "end":
            depth -= 1
        elif depth == 0 and word == "=" and words[i + 2 : i + 3] == ["("]:
            module = False
    counts = Counter()
    joins = {}
    definitions = {}
    stack = []
    scope = None
    begin = 0
    for i, t in enumerate(tokens):
        w = t.text
        after = words[i + 1 : i + 4]
        if not stack and w in ("def", "end"):
            definitions.clear()
        if not stack and after[:1] == ["="]:
            definitions.pop(w, None)
        if not stack and w == "def" and after:
            scope = tokens[i + 1]
            counts.clear()
            joins.clear()
            if uses[scope.text] == 1 and (scope.text.startswith("_") or not module):
                emit("DSL107", scope.line, scope.column)
        if not stack and w == "end" and scope:
            body = " ".join(words[begin:i])
            if re.fullmatch(
                r"(\w+) = [\w.]+ \( (?:\w+ = \w+ (?:, \w+ = \w+ )*)?\) return \( \w+ = \1 \. \w+ \)", body
            ):
                emit("DSL108", scope.line, scope.column)
            scope = None
            counts.clear()
            joins.clear()
        if not stack and w == ":":
            begin = i + 1
        if not stack and after[:1] == ["="] and re.fullmatch(r"(part|pair)\d+", w):
            if not counts["DSL101"] and "DSL101" not in suppressed.get(t.line, ()):
                emit("DSL101", t.line, t.column)
                counts["DSL101"] += 1
        if re.match(r"\d+\.\d{8,}", w):
            emit("DSL102", t.line, t.column)
        if w in OPEN:
            call = words[i - 1] if w == "(" and i and words[i - 1].isidentifier() else ""
            stack.append((call, i))
            # A list container does not add expression depth to each independent item.
            nested = [
                c
                for c, pos in stack
                if c
                and c != "return"
                and not (c == "join_geometry" and words[pos + 1 : pos + 4] == ["items", "=", "["])
            ]
            if call and len(nested) == 4 and nested[-1] == call:
                emit("DSL106", tokens[i - 1].line, tokens[i - 1].column)
        elif w in CLOSE:
            call, start = stack.pop()
            if (
                w == "]"
                and words[start - 2 : start] == ["items", "="]
                and stack
                and stack[-1][0] == "join_geometry"
            ):
                offset = repeated_items(words[start + 1 : i], definitions)
                if offset is not None:
                    first = tokens[start + 1 + offset]
                    emit("DSL109", first.line, first.column)
            if not call:
                continue
            if not stack and start >= 3 and words[start - 2] == "=":
                definitions[words[start - 3]] = words[start - 1 : i + 1]
            args = words[start + 1 : i]
            if call == "join_geometry" and "items" not in args:
                refs = [args[j - 1] for j, x in enumerate(args) if x == "." and j]
                size = 1 + sum(joins.get(r, 0) for r in refs)
                if start >= 3 and words[start - 2] == "=":
                    joins[words[start - 3]] = size
                if size >= 3 and all(joins.get(r, 0) < 3 for r in refs):
                    emit("DSL103", tokens[start - 1].line, tokens[start - 1].column)
            key = None
            if call.startswith("paint_"):
                key = ("DSL104", call)
            elif (
                call == "set_material"
                and "material" in args
                and "label" not in args
                and "selection" not in args
            ):
                index = args.index("material")
                if args[index + 1 : index + 2] == ["="]:
                    key = ("DSL104", tuple(args[index + 2 : index + 4]))
            if call == "transform_geometry" and "translation" in args:
                j = args.index("translation")
                if args[j + 1 : j + 3] == ["=", "<"] and ">" in args[j + 3 :]:
                    vector = args[j + 3 : args.index(">", j + 3)]
                    if all(re.fullmatch(r"[-,]|[0-9.]+(?:[eE][+-]?\d+)?", x) for x in vector):
                        key = ("DSL105", call)
            if key:
                counts[key] += 1
                if counts[key] == 3:
                    emit(key[0], tokens[start - 1].line, tokens[start - 1].column)
    return sorted(issues, key=lambda d: (d["line"], d["column"]))
