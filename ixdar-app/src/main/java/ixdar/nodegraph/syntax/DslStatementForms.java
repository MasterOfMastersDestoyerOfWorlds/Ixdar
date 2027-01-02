package ixdar.nodegraph.syntax;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The statement and value forms {@link PythonLexer} and {@link PythonParser} accept, as data a generator reads: each form's
 * name, syntax, meaning, an example and how it differs from Python. A new form is added here in the same change that teaches
 * the parser to read it.
 */
public final class DslStatementForms {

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
        forms.add(form("geometry comprehension", "join_geometry(items=[expr for i in range(count)])",
                "Evaluate a geometry reference or inline call for each index starting at zero. Counts must be"
                        + " constant nonnegative integers. A source file can expand up to 4096 iterations in total.",
                "row = join_geometry(items=[cube(size=i + 1).mesh for i in range(4)])",
                "Prefer comprehensions for regular rows and inline single-use calls in items lists."
                        + " Keep distinct placements named when other nodes reference them."
                        + " Only range(count) is supported. The index is local and must be a fresh name."));
        forms.add(form("assignment", "id = node_type(port=value, ...)",
                "Runs a registered node or a group and names the result; later statements read its outputs as id.port.",
                "wall = ashlar_wall(width=22.0, cycles=10)",
                "Every argument is a keyword (port=value); there are no positional arguments, no expressions on the right and"
                        + " no reassignment semantics beyond the last statement winning."));
        forms.add(form("number", "12 | 0.5 | -3.25 | 1e-3 | 2.5E+4",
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
                "s = float_math(a=2.0, b=3.0)\nr = float_math(a=s.result * 2 - 1, b=0.0)\nv = <1, 0, 0> * 2 + <0, 1, 0>",
                "Python's precedence and grouping. No **, //, % or comparison, no operator on strings, and a vector times a"
                        + " vector is refused instead of choosing dot or component-wise."));
        forms.add(form("string", "\"text\" with \\n \\t \\\" escapes", "A string; \"true\" and \"false\" read as booleans.",
                "operation=\"MULTIPLY\"", "Double quotes only; 'single' quotes and f-strings do not exist."));
        forms.add(form("boolean", "true | false (any case)", "A boolean.", "flat_back=true",
                "Case-insensitive: True, true and TRUE all work."));
        forms.add(form("vector", "<x, y, z>",
                "A 3-vector; components that are references or calls become a combine_xyz node.",
                "translation=<0.0, 2.4, 0.0>", "Use angle brackets with exactly three components for vectors."));
        forms.add(form("bare name", "NAME",
                "A word that is not a reference or call, passed as a string: mode and enum values.",
                "mode=SUBDIVIDE", "Not a variable lookup: an unbound name is a string, not an error."));
        forms.add(form("port reference", "id.port", "The named output of an earlier statement.",
                "curve=outline.geometry", SAME_AS_PYTHON));
        forms.add(form("inline call", "node_type(port=value, ...)[.port]",
                "A call used as a value runs as its own hidden node; without .port it yields the output named result.",
                "b=float_math(operation=\"ADD\", a=1.0, b=2.0).result", "Nested calls work; the default output is result."));
        forms.add(form("breakpoint", "breakpoint | breakpoint(\"label\")",
                "Stops a stepped run here; changes no normal run.", "breakpoint(\"before cut\")",
                "Not Python's debugger: it only stops the graph stepper."));
        forms.add(form("group definition", "def name(param: TYPE = default, ...) -> TYPE: ... end",
                "Defines a group callable like a node; return(out=id.port, ...) names its outputs, once, anywhere in the body.",
                "def twice(x: FLOAT) -> FLOAT:\n    r = float_math(operation=\"MULTIPLY\", a=x, b=2.0)\n    return(out=r.result)\nend",
                "Closed by end, not by indentation; parameters must be typed; defaults must be literals; no nested def,"
                        + " no import inside a def, no loops or if anywhere in the language."));
        forms.add(form("import module", "import lib.stone",
                "Binds the groups of lib/stone.dsl under the qualified name lib.stone.<group>.",
                "import lib.stone\nr = lib.stone.ashlar_course(width=2.0)", SAME_AS_PYTHON));
        forms.add(form("import module as", "import lib.stone as stone",
                "Binds the groups of lib/stone.dsl under stone.<group>.",
                "import lib.stone as stone\nr = stone.ashlar_course(width=2.0)", SAME_AS_PYTHON));
        forms.add(form("from import names", "from lib.stone import group_a, group_b",
                "Binds just those groups of lib/stone.dsl, unqualified.",
                "from lib.stone import ashlar_course\nr = ashlar_course(width=2.0)", SAME_AS_PYTHON));
        forms.add(form("from import all", "from lib.stone import *",
                "Binds every group of lib/stone.dsl, unqualified.", "from lib.stone import *\nwall = ashlar_wall()",
                SAME_AS_PYTHON));
        forms.add(form("from package import all", "from lib import *",
                "When lib is a folder with no lib.dsl, binds every group of every .dsl module in it, unqualified.",
                "from lib import *\nwall = ashlar_wall()",
                "Python would need an __init__ listing the modules; here the folder itself is the package."));
        forms.add(form("import rules", "module = dotted path from the importing file's folder, optionally led by dots",
                "Imports bring in def groups only, never a module's statements, and read each module once. A"
                        + " cycle, a missing module, an unknown name, one name bound to two groups, or an import"
                        + " inside a def is refused naming the files.",
                "from .lib.stone import *",
                "Extra leading dots do not climb folders. Groups the root file star-imports are also callable by bare name"
                        + " inside the modules it imports. import lib on a folder, from . import x and"
                        + " from lib import submodule are not supported."));
        forms.add(form("qualified call", "alias.group(port=value, ...)",
                "Calls a group imported with import, as a statement or inline wherever a call may stand.",
                "x = float_math(a=stone.measure(size=1.0).result, b=1.0)", SAME_AS_PYTHON));
        forms.add(form("unknown characters", "% { } ' ; and any other symbol outside a string or comment",
                "Refused by the lexer with the line, the column, the character and a hint, so a % b fails"
                        + " at the symbol.",
                "# x = a % b  fails: Line 1, column 7: unknown character '%', hint: there is no remainder operator;"
                        + " use float_math with operation=\"MODULO\"",
                "Python raises a SyntaxError at the symbol; so does the DSL."));
        return forms;
    }

    private static Map<String, String> form(String name, String syntax, String meaning, String example, String python) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put(FORM, name);
        form.put(SYNTAX, syntax);
        form.put(MEANING, meaning);
        form.put(EXAMPLE, example);
        form.put(PYTHON, python);
        return form;
    }
}
