package ixdar.nodegraph.syntax;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The statement and value forms {@link PythonLexer} and {@link PythonParser} accept, as data a generator reads: each form's
 * name, syntax, meaning, an example and how it differs from Python. A new form is added here in the same change that teaches
 * the parser to read it.
 */
public final class DslStatementForms {

    public static final String DIAGNOSTIC = "diagnostic";
    public static final String CONTEXT = "context";
    public static final String FORM = "form";
    public static final String SYNTAX = "syntax";
    public static final String MEANING = "meaning";
    public static final String EXAMPLE = "example";
    public static final String PYTHON = "python";

    public static final String SAME_AS_PYTHON = "As in Python.";

    private DslStatementForms() {
    }

    /**
     * The forms in the order a reader meets them, each a map of {@code form}, {@code syntax}, {@code meaning}, {@code example}
     * and {@code python}.
     *
     * @return the forms, each an ordered map of strings
     */
    public static List<Map<String, String>> describe() {
        List<Map<String, String>> forms = new ArrayList<>();
        forms.add(form("comment", "# text to the end of the line", "Ignored.", "# the north front", SAME_AS_PYTHON));
        forms.add(form("geometry list", "join_geometry(items=[left.mesh, right.mesh])",
                "Join geometry in list order. An empty list produces empty geometry and a single bundle passes through."
                        + " A positive merge_distance welds the combined mesh once.",
                "left = cube()\nright = cube()\nboth = join_geometry(items=[left.mesh, right.mesh])",
                "A list input takes ordered values of its declared element type. For join_geometry use items instead of a and b."));
        String loop = " " + PythonParser.FOR + " i " + PythonParser.IN + " " + PythonParser.RANGE;
        forms.add(form("geometry comprehension", "join_geometry(items=[expr" + loop + "(count)])",
                "Evaluate a geometry reference or inline call for each index starting at zero. Counts must be"
                        + " constant nonnegative integers. A source file can expand up to "
                        + PythonParser.MAX_REPETITIONS + " iterations in total.",
                "row = join_geometry(items=[cube(size=i + 1).mesh" + loop + "(4)])",
                "Prefer comprehensions for regular rows and inline single-use calls in items lists."
                        + " Keep distinct placements named when other nodes reference them."
                        + " Only " + PythonParser.RANGE + "(count) is supported. The index is local and must be a fresh name."));
        forms.add(form("assignment", "id = node_type(port=value, ...)",
                "Runs a registered node or a group and names the result; later statements read its outputs as id.port.",
                "base = cube(\n    size=<1, 1, 1>\n)",
                "Every argument is a keyword (port=value). A top-level node call requires an assignment."
                        + " Calls may span lines. Values and arithmetic can also be bound to names."));
        forms.add(argument("number", "12 | 0.5 | -3.25 | 1e-3 | 2.5E+4",
                "A number: an optional -, digits, at most one . and an optional exponent; every number is read as a float.",
                "radius=0.25",
                "No underscores, hex, complex or integer type; 1.2.3 is refused. Arithmetic on numbers is the arithmetic"
                        + " form."));
        forms.add(form("arithmetic", "a + b | a - b | a * b | a / b | -a | ( a + b ) * c",
                "Infix arithmetic wherever a value may stand: a port argument, a vector component, a return output, a def"
                        + " default if constant. Precedence and grouping are Python's: * and / bind tighter than + and -,"
                        + " operators of one level run left to right, unary minus binds tightest, parentheses group."
                        + " Operands are numbers, vectors, port references, inline calls, group parameters and the nodes of"
                        + " the enclosing def. Two constants fold when the file is parsed; anything else becomes a hidden"
                        + " float_math (float and float field operands) or vector_math (vector + vector, vector - vector,"
                        + " vector * number and number * vector as SCALE, vector / number as SCALE by the reciprocal), named"
                        + " __inline_N like an inline call, so the graph view shows it. Nothing new runs at evaluation."
                        + " The minus rule: a - after a value (a number, a name, a closing ) or >) is subtraction, so a - 1,"
                        + " a-1 and a -1 all subtract; a - with no value before it, such as x=-1, <-1, 0, 0>, f(a, -1) or"
                        + " (-1, followed by a digit is part of the number, and followed by anything else (-a, -(1), - 1) is"
                        + " unary minus. -3.5 and 1e-3 are single numbers. Refused with line and column: vector + number,"
                        + " vector * vector (use vector_math with DOT, CROSS or MULTIPLY), number / vector, division by a"
                        + " constant zero, a string, boolean or bare enum name or a non-numeric port (a mesh) as an operand,"
                        + " and a vector as a vector component. A group output has a type the parser cannot see: it counts as"
                        + " a float, or as a vector beside a vector in + and -. A bare node name works only inside a def"
                        + " (it means name.result); at the top level write name.result.",
                "s = float_math(a=2.0, b=3.0)\nr = float_math(a=s.result * 2 - 1, b=s.result / 2)\nv = <1, 0, 0> * 2 + <0, 1, 0>",
                "Python's precedence and grouping. No **, //, % or comparison, no operator on strings, and a vector times a"
                        + " vector is refused instead of choosing dot or component-wise."));
        forms.add(argument("string", "\"text\" with \\n \\t \\\" escapes", "A string; \"true\" and \"false\" read as booleans.",
                "operation=\"MULTIPLY\"", "Double quotes only; 'single' quotes and f-strings do not exist."));
        forms.add(argument("boolean", "true | false (any case)", "A boolean.", "flat_back=true",
                "Case-insensitive: True, true and TRUE all work."));
        forms.add(argument("vector", "<x, y, z>",
                "A 3-vector; components that are references or calls become a combine_xyz node.",
                "translation=<0.0, 2.4, 0.0>", "Use angle brackets with exactly three components for vectors."));
        forms.add(argument("bare name", "NAME",
                "A word that is not a reference or call, passed as a string: mode and enum values.",
                "mode=SUBDIVIDE", "Not a variable lookup: an unbound name is a string, not an error."));
        forms.add(form("port reference", "id.port", "The named output of an earlier statement.",
                "outline = cube()\nitem = transform_geometry(geometry=outline.mesh)", SAME_AS_PYTHON));
        forms.add(form("inline call", "node_type(port=value, ...)[.port]",
                "An inline call creates a hidden node. Without .port it selects " + PythonParser.RESULT_PORT
                        + ". Use the actual output when different, such as float_curve(...).closure or merge_curves(...).curve.",
                "r = float_math(a=float_math(a=1, b=2), b=3)\n"
                        + "span = profile_span(shape=float_curve(values=\"1 0 1\").closure, gaps=\"1 1\", turn=1)\n"
                        + "rows = merge_curves(a=merge_curves(a=span.geometry, b=span.geometry).curve, b=span.geometry)",
                "Nested calls work inside arguments."));
        forms.add(form("breakpoint", "breakpoint | breakpoint(\"label\")",
                "Stops a stepped run here; changes no normal run.", "breakpoint(\"before cut\")",
                "Not Python's debugger: it only stops the graph stepper."));
        forms.add(form("group definition", "def name(param: TYPE = default, ...) -> TYPE: ... end",
                "Defines a group callable like a node; return(out=id.port, ...) names its outputs, once, anywhere in the body.",
                "def twice(x: FLOAT) -> FLOAT:\n    r = float_math(operation=\"MULTIPLY\", a=x, b=2.0)\n    return(out=r.result)\nend",
                "Closed by end, not by indentation; parameters must be typed; defaults must be literals; no nested def,"
                        + " no import inside a def. Use list comprehensions for repetition instead of statement loops."));
        forms.add(form("import module", "import lib.masonry",
                "Binds the groups of lib/masonry.dsl under the qualified name lib.masonry.<group>.",
                "import lib.masonry\nr = lib.masonry.floor_of(value=2.5)", SAME_AS_PYTHON));
        forms.add(form("import module as", "import lib.masonry as stone",
                "Binds the groups of lib/masonry.dsl under stone.<group>.",
                "import lib.masonry as stone\nr = stone.floor_of(value=2.5)", SAME_AS_PYTHON));
        forms.add(form("from import names", "from lib.masonry import group_a, group_b",
                "Binds just those groups of lib/masonry.dsl, unqualified.",
                "from lib.masonry import floor_of\nr = floor_of(value=2.5)", SAME_AS_PYTHON));
        forms.add(form("from import all", "from lib.masonry import *",
                "Binds every group of lib/masonry.dsl, unqualified.", "from lib.masonry import *\nr = floor_of(value=2.5)",
                SAME_AS_PYTHON));
        forms.add(form("from package import all", "from lib import *",
                "When lib is a folder with no lib.dsl, binds every group of every .dsl module in it, unqualified.",
                "from lib import *\nr = floor_of(value=2.5)",
                "Python would need an __init__ listing the modules; here the folder itself is the package."));
        forms.add(form("import rules", "module = dotted path from the importing file's folder, optionally led by dots",
                "Imports bring in def groups only, never a module's statements, and read each module once. A"
                        + " cycle, a missing module, an unknown name, one name bound to two groups, or an import"
                        + " inside a def is refused naming the files.",
                "from .lib.masonry import *",
                "Extra leading dots do not climb folders. Groups the root file star-imports are also callable by bare name"
                        + " inside the modules it imports. import lib on a folder, from . import x and"
                        + " from lib import submodule are not supported."));
        forms.add(form("qualified call", "alias.group(port=value, ...)",
                "Calls a group imported with import, as a statement or inline wherever a call may stand.",
                "import lib.masonry as stone\nx = float_math(a=stone.floor_of(value=2.5).out, b=1.0)", SAME_AS_PYTHON));
        forms.add(form("unknown characters", PythonLexer.HINTS.keySet().stream().sorted()
                .map(String::valueOf).collect(Collectors.joining(" ")),
                "Examples of symbols rejected outside strings and comments. The lexer reports the line, column and hint.",
                "x = a % b", "Use the DSL operator set."));
        forms.getLast().put(DIAGNOSTIC, "Line 1, column 7: unknown character '%'");
        forms.add(form("bare node call", "node_type(...)",
                "A top-level node call must name its result. Assign it even for side effects.",
                "export_mesh(\n    geometry=part.geometry\n)", "A bare call is rejected."));
        forms.getLast().put(DIAGNOSTIC, "Line 1: Expected '=' after variable ID. Found '('");
        return forms;
    }

    private static Map<String, String> argument(String name, String syntax, String meaning, String example, String python) {
        Map<String, String> argument = form(name, syntax, meaning, example, python);
        argument.put(CONTEXT, "argument");
        return argument;
    }

    private static Map<String, String> form(String name, String syntax, String meaning, String example, String python) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put(FORM, name);
        form.put(CONTEXT, "statement");
        form.put(SYNTAX, syntax);
        form.put(MEANING, meaning);
        form.put(EXAMPLE, example);
        form.put(PYTHON, python);
        return form;
    }
}
