package ixdar.nodegraph.syntax;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The statement forms {@link PythonParser} accepts, as data a generator reads: each form's name,
 * syntax, meaning and an example. A new statement form is added here in the same change that
 * teaches the parser to read it.
 */
public final class DslStatementForms {

    public static final String FORM = "form";
    public static final String SYNTAX = "syntax";
    public static final String MEANING = "meaning";
    public static final String EXAMPLE = "example";

    private DslStatementForms() {
    }

    /**
     * The statement forms in the order a reader meets them, each a map of {@code form},
     * {@code syntax}, {@code meaning} and {@code example}.
     *
     * @return the forms, each an ordered map of strings
     */
    public static List<Map<String, String>> describe() {
        List<Map<String, String>> forms = new ArrayList<>();
        forms.add(form("assignment", "id = node_type(port=value, ...)",
                "Runs a registered node or a group; a value is a number, string, <x, y, z> vector, bare name"
                        + " or other_id.port reference, or an inline call.",
                "wall = ashlar_wall(width=22.0, cycles=10)"));
        forms.add(form("breakpoint", "breakpoint | breakpoint(\"label\")",
                "Stops a stepped run here; changes no normal run.", "breakpoint(\"before cut\")"));
        forms.add(form("group definition", "def name(param: TYPE = default, ...) -> TYPE: ... end",
                "Defines a group callable like a node; return(out=id.port, ...) names its outputs.",
                "def twice(x: FLOAT) -> FLOAT:\n    r = float_math(operation=\"MULTIPLY\", a=x, b=2.0)\nend"));
        forms.add(form("import module", "import lib.stone",
                "Binds the groups of lib/stone.dsl under the qualified name lib.stone.<group>.",
                "import lib.stone\nr = lib.stone.ashlar_course(width=2.0)"));
        forms.add(form("import module as", "import lib.stone as stone",
                "Binds the groups of lib/stone.dsl under stone.<group>.",
                "import lib.stone as stone\nr = stone.ashlar_course(width=2.0)"));
        forms.add(form("from import names", "from lib.stone import group_a, group_b",
                "Binds just those groups of lib/stone.dsl, unqualified.",
                "from lib.stone import ashlar_course\nr = ashlar_course(width=2.0)"));
        forms.add(form("from import all", "from lib.stone import *",
                "Binds every group of lib/stone.dsl, unqualified.", "from lib.stone import *\nwall = ashlar_wall()"));
        forms.add(form("from package import all", "from lib import *",
                "When lib is a folder with no lib.dsl, binds every group of every .dsl module in it, unqualified.",
                "from lib import *\nwall = ashlar_wall()"));
        forms.add(form("import rules", "module = dotted path from the importing file's folder, optionally led by dots",
                "Imports bring in def groups only, never a module's statements, and read each module once. A"
                        + " cycle, a missing module, an unknown name, one name bound to two groups, or an import"
                        + " inside a def is refused naming the files.",
                "from .lib.stone import *"));
        forms.add(form("qualified call", "alias.group(port=value, ...)",
                "Calls a group imported with import, as a statement or inline wherever a call may stand.",
                "x = float_math(a=stone.measure(size=1.0).result, b=1.0)"));
        return forms;
    }

    private static Map<String, String> form(String name, String syntax, String meaning, String example) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put(FORM, name);
        form.put(SYNTAX, syntax);
        form.put(MEANING, meaning);
        form.put(EXAMPLE, example);
        return form;
    }
}
