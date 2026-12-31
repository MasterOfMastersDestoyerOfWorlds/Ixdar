package ixdar.glsl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.function.TriFunction;
import org.joml.Vector4f;

import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.text.SpecialGlyphs;
import ixdar.scenes.Scene;

/** Parses shader statements for GPU previews and evaluates numerical expressions at the cursor. */
public class GlslExpressionParser {
    public static final String COMMENT_MARKER = "//";
    public static final String STATEMENT_TERMINATOR = ";";
    public static final String IF = "if";
    public static final String EQ_OP = "==";
    public static final String IN = "in ";
    public static final String OUT = "out ";
    public static final String UNIFORM = "uniform ";
    public static final String PRECISION = "precision ";
    public static final String VOID = "void ";
    public static final String TRUE = "true";
    public static final String FALSE = "false";
    public static final String ASSIGN_DISPLAY_SEPARATOR = " = ";
    public static final String OPEN_BRACE = "{";
    public static final String ELSE = "else";
    public static final String SKIP = "SKIP";
    public static final String CLOSE_BRACE = "}";
    public static final String NEQ_OP = "!=";
    public static final String GTE_OP = ">=";
    public static final String LTE_OP = "<=";
    public static final String QUARTERPI = "quarterPI";
    public static final String PI = "pi";
    public static final String HALFPI = "halfpi";
    public static final String TAU = "TAU";
    public static final String E = "e";
    public static final int VEC4_COMPONENTS = 4;
    public static final double CONDITION_EPSILON = 1e-6;
    public static final float QUARTER_PI_DIVISOR = 4f;
    public static final float HALF_PI_DIVISOR = 2f;
    public static final float TAU_MULTIPLIER = 2.0f;
    public static final double ROUNDING_THRESHOLD = 0.5;
    public static final double SMOOTHSTEP_C3 = 3.0;
    public static final double SMOOTHSTEP_C2 = 2.0;
    public static final int VEC3_COMPONENTS = 3;
    public static final int MIN_UNIFORM_DECL_TOKENS = 3;

    private static final String WHITESPACE = "\\s";

    private static final String VEC3 = "vec3";

    private static final String VECTOR_PREFIX = "vec";

    private static final String NORMAL = "normal";

    private static final String FLOAT = "float";

    private static final String SWIZZLE_LETTERS = "xyzwrgbastpq";

    private static final Map<String, String> SURFACE_FIELDS = Map.of("baseColor", VEC3, NORMAL, VEC3,
            "metallic", FLOAT, "roughness", FLOAT);

    private static final Map<String, String> SCALAR_OF_PREFIX = Map.of("", FLOAT, "i", "int", "u", "uint",
            "b", "bool");

    private static final Pattern VECTOR = Pattern.compile("([biu]?)vec[234]");

    private static final Pattern FUNCTION_HEAD = Pattern.compile("(\\w+)\\s+(\\w+)\\s*\\(.*\\)\\s*", Pattern.DOTALL);

    private static final Pattern IF_HEAD = Pattern.compile("if\\s*\\(");
    private static final Pattern END_CONDITION = Pattern.compile("\\)");
    private static final Pattern ALTERNATIVE = Pattern.compile("\\belse\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern COMPARISON = Pattern.compile("==|!=|>=|<=|>|<");

    private static final Pattern CONTROL =
            Pattern.compile("\\s*(?:(?:else|do)\\b|(?:if|for|while|switch)\\s*(\\()|(?=\\S))");

    private static final Pattern RETURN = Pattern.compile("return\\b\\s*([^\\s;].*);", Pattern.DOTALL);

    private static final Pattern ASSIGNMENT = Pattern.compile("(?:(?:const|highp|mediump|lowp)\\s+)*"
            + "(?:(\\w+)\\s*(\\[\\w*\\]\\s*|\\s))?\\s*(\\w+)((?:\\s*\\.\\s*\\w+|\\s*\\[[^\\]]*\\])*)"
            + "\\s*([-+*/%&|^]|<<|>>)?=(?!=)(.*);", Pattern.DOTALL);

    private static final Pattern STEP = Pattern.compile("\\.\\s*(\\w+)|\\[");

    private final String s;
    private int pos;
    private final Map<String, GlslParseText> env;

    private GlslExpressionParser(String s, Map<String, GlslParseText> env) {
        this.s = s;
        this.env = env;
        this.pos = 0;
    }

    /**
     * Every statement of a file that sets or returns a value, in order. A loop's own header, and
     * what is in a bracket, is part of the statement around it.
     *
     * @param file the file to read, which need not compile
     * @return the statements, those that cannot be drawn included
     */
    public static List<GlslAssignment> of(SurfaceFile file) {
        return parse(file.body, file);
    }

    /**
     * Read the assignments inside main without applying material restrictions to shader inputs.
     * @param source complete fragment shader
     * @return statements that can be previewed as colours
     */
    public static List<GlslAssignment> fragment(String source) {
        return parse(SurfaceFile.withoutComments(source), null);
    }

    /**
     * Give wrapped and multiline statements a single click target, keeping the first on each line.
     * @param statements source statements in file order
     * @return statements keyed by one-based source line
     */
    public static Map<Integer, GlslAssignment> byLine(List<GlslAssignment> statements) {
        Map<Integer, GlslAssignment> rows = new HashMap<>();
        for (GlslAssignment statement : statements) {
            for (int number = statement.line; number <= statement.lastLine; number++) {
                rows.putIfAbsent(number, statement);
            }
        }
        return rows;
    }

    /**
     * Track function scope and statement boundaries across physical lines.
     * @param body source with comments blanked
     * @param file material file, or null for a fragment shader
     * @return statements available to the corresponding pane
     */
    public static List<GlslAssignment> parse(String body, SurfaceFile file) {
        List<GlslAssignment> found = new ArrayList<>();
        String function = "";
        String functionType = "";
        int start = -1;
        int braces = 0;
        int brackets = 0;
        boolean directive = false;
        for (int at = 0; at < body.length(); at++) {
            char letter = body.charAt(at);
            directive = directive ? letter != '\n' : start < 0 && letter == '#';
            if (directive || start < 0 && Character.isWhitespace(letter)) {
                continue;
            }
            start = start < 0 ? at : start;
            if (letter == '(' || letter == '[') {
                brackets++;
            } else if (letter == ')' || letter == ']') {
                brackets = Math.max(0, brackets - 1);
            } else if (letter == '{' || letter == '}') {
                if (letter == '{' && braces == 0) {
                    Matcher head = FUNCTION_HEAD.matcher(body.substring(start, at));
                    boolean named = head.matches();
                    functionType = named ? head.group(1) : "";
                    function = named ? head.group(2) : "";
                }
                braces = letter == '{' ? braces + 1 : Math.max(0, braces - 1);
                function = braces == 0 ? "" : function;
                brackets = 0;
                start = -1;
            } else if (letter == ';' && brackets == 0) {
                int core = start;
                Matcher control = CONTROL.matcher(body).region(start, at + 1);
                while (control.lookingAt() && control.end() > core) {
                    core = control.end();
                    for (int open = control.group(1) == null ? 0 : 1; open > 0 && core < at; core++) {
                        open += body.charAt(core) == '(' ? 1 : body.charAt(core) == ')' ? -1 : 0;
                    }
                    control.region(core, at + 1);
                }
                String statement = body.substring(core, at + 1);
                Matcher returned = RETURN.matcher(statement);
                Matcher assigned = ASSIGNMENT.matcher(statement);
                boolean returns = returned.matches();
                if (returns || assigned.matches()) {
                    Matcher matched = returns ? returned : assigned;
                    boolean declares = !returns && matched.group(1) != null;
                    String root = returns ? "" : matched.group(3);
                    String path = returns ? "" : matched.group(4);
                    String target = returns ? GlslAssignment.RETURNED : declares ? root : root + path.replaceAll(WHITESPACE, "");

                    String type = returns ? functionType : declares ? matched.group(1) : "";
                    boolean array = declares && (!matched.group(2).isBlank() || !path.isEmpty());
                    if (!returns && !declares) {
                        Matcher declared = Pattern.compile("\\b(float|int|uint|bool|[biu]?vec[234]|Surface)\\s*(\\[\\w*\\])?\\s*\\b"
                                + root + "\\b\\s*(\\[)?").matcher(body.substring(0, core));
                        while (declared.find()) {
                            type = declared.group(1);
                            array = declared.group(2) != null || declared.group(3) != null;
                        }
                        for (Matcher step = STEP.matcher(path); step.find();) {
                            Matcher vector = VECTOR.matcher(type);
                            String field = step.group(1);
                            if (field == null && array) {
                                array = false;
                            } else if (!vector.matches()) {
                                type = type.equals("Surface") && field != null ? SURFACE_FIELDS.getOrDefault(field, "") : "";
                            } else if (field == null || field.length() == 1 && SWIZZLE_LETTERS.contains(field)) {
                                type = SCALAR_OF_PREFIX.get(vector.group(1));
                            } else {
                                type = vector.group(1) + VECTOR_PREFIX + field.length();
                            }
                        }
                    }
                    GlslAssignment value = new GlslAssignment(body, file, function, core, at + 1,
                            target, type, declares, array, returns ? matched.group(1) : null);
                    if (file != null || function.equals("main") && !value.type.isEmpty() && value.refusal.isEmpty()) {
                        found.add(value);
                    }
                }
                start = -1;
            }
        }
        return found;
    }

    /**
     * Evaluate a single GLSL line, optionally assigning into {@code env}. Handles
     * inline {@code if/else} expressions, swizzle assignments, {@code vecN(...)}
     * constructors, and bare arithmetic. Declarations and lines containing
     * {@code ==}, {@code ?}, layout/uniform/etc. prefixes are skipped.
     *
     * @param line raw source line (comment and trailing semicolon are stripped)
     * @param env  mutable variable environment; written for assignments
     * @return computed value, or {@code null} if the line was skipped or failed
     */
    public static GlslParseText evaluateAndAssign(String line, Map<String, GlslParseText> env) {

        String s = line;
        int cidx = s.indexOf(COMMENT_MARKER);
        if (cidx >= 0) {
            s = s.substring(0, cidx);
        }
        s = s.trim();
        if (s.endsWith(STATEMENT_TERMINATOR)) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty()) {
            return null;
        }

        String lower = s.toLowerCase();
        String var = null;
        if (!lower.startsWith(IF)) {
            if (s.contains("?") || s.contains(":") || s.startsWith("#")
                    || lower.startsWith(IN) || lower.startsWith(OUT) || lower.startsWith(UNIFORM)
                    || lower.startsWith("layout") || lower.startsWith(PRECISION) || lower.startsWith(VOID)
                    || lower.startsWith("struct ") || lower.startsWith("attribute ") || lower.startsWith("varying ")) {
                return null;
            }
            Matcher write = ASSIGNMENT.matcher(s + STATEMENT_TERMINATOR);
            if (write.matches()) {
                var = write.group(3) + write.group(4).replaceAll(WHITESPACE, "");
                s = write.group(6).trim();
                String operator = write.group(5);
                if (operator != null) {
                    if (!env.containsKey(var) || !"+-*/".contains(operator)) {
                        return null;
                    }
                    s = var + operator + '(' + s + ')';
                }
            }
        }

        try {
            GlslParseText value;
            Matcher head = IF_HEAD.matcher(s);
            if (head.lookingAt()) {
                Matcher close = topLevel(s, head.end(), END_CONDITION);
                if (close == null) {
                    return null;
                }
                Matcher alternative = topLevel(s, close.end(), ALTERNATIVE);
                boolean execute = evaluateCondition(s.substring(head.end(), close.start()), env);
                if (!execute && alternative == null) {
                    return null;
                }
                String chosen = execute ? s.substring(close.end(), alternative == null ? s.length() : alternative.start())
                        : s.substring(alternative.end());
                chosen = chosen.trim();
                if (chosen.startsWith(OPEN_BRACE) && chosen.endsWith(CLOSE_BRACE)) {
                    chosen = chosen.substring(1, chosen.length() - 1).trim();
                }
                value = evaluateAndAssign(chosen, env);
            } else {
                if (s.contains(EQ_OP)) {
                    return null;
                }
                value = new GlslExpressionParser(s, env).parseExpr(1);
            }
            if (var != null && value != null && value.data != null) {
                env.put(var, value);
            }
            return value;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * Walk a block of GLSL lines, tracking brace-scoped {@code if}/{@code else if}/
     * {@code else} execution, evaluating only assignments inside taken branches,
     * and writing each line's display suffix (computed value or {@code SKIP}) into
     * {@code cachedSuffixes} at the matching index.
     *
     * @param lines          source lines in original order; {@code null} entries
     *                       are tolerated
     * @param env            mutable variable environment; only updated for executed
     *                       assignments
     * @param cachedSuffixes per-line output slots, must already match
     *                       {@code lines.size()}
     */
    public static void evaluateAndAssign(List<String> lines, Map<String, GlslParseText> env,
            List<GlslParseText> cachedSuffixes) {
        if (lines == null || cachedSuffixes == null) {
            return;
        }

        Palette palette = Scene.activePalette();
        ArrayList<Boolean> execStack = new ArrayList<>();
        execStack.add(Boolean.TRUE);

        ArrayList<Boolean> isIfStack = new ArrayList<>();
        isIfStack.add(Boolean.FALSE);
        ArrayList<Boolean> elseShouldExecStack = new ArrayList<>();
        elseShouldExecStack.add(Boolean.FALSE);
        int braceDepth = 0;
        boolean awaitingElseExec = false;
        int awaitingElseDepth = 0;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String original = line != null ? line : "";
            GlslParseText out = GlslParseText.BLANK;

            String s = original;
            int cidx = s.indexOf(COMMENT_MARKER);
            if (cidx >= 0)
                s = s.substring(0, cidx);
            String decl = s.trim();

            if (!decl.isEmpty() && decl.charAt(0) == '}') {

                while (!decl.isEmpty() && decl.charAt(0) == '}') {
                    if (execStack.size() > 1) {
                        boolean poppedIsIf = isIfStack.remove(isIfStack.size() - 1);
                        boolean poppedElseShouldExec = elseShouldExecStack
                                .remove(elseShouldExecStack.size() - 1);
                        execStack.remove(execStack.size() - 1);
                        braceDepth = Math.max(0, braceDepth - 1);
                        if (poppedIsIf) {
                            awaitingElseExec = poppedElseShouldExec;
                            awaitingElseDepth = braceDepth;
                        }
                    }
                    decl = decl.substring(1).trim();
                }

            }

            String lower = decl.toLowerCase();
            boolean alternative = lower.startsWith(ELSE);
            String branch = alternative ? decl.substring(ELSE.length()).trim() : decl;
            Matcher head = IF_HEAD.matcher(branch);
            Matcher close = head.lookingAt() ? topLevel(branch, head.end(), END_CONDITION) : null;
            String condition = close == null ? null : branch.substring(head.end(), close.start());
            String body = close == null ? branch : branch.substring(close.end()).trim();
            if (condition != null && body.startsWith(OPEN_BRACE) || alternative && branch.equals(OPEN_BRACE)) {
                boolean eligible = execStack.getLast() && (!alternative
                        || awaitingElseExec && braceDepth == awaitingElseDepth);
                boolean execute = eligible && (condition == null || evaluateCondition(condition, env));
                execStack.add(execute);
                isIfStack.add(condition != null);
                elseShouldExecStack.add(eligible && !execute);
                braceDepth++;
                awaitingElseExec = false;
                GlslParseText flag = new GlslParseText(execute ? TRUE : FALSE, palette.success);
                cachedSuffixes.set(i, annotation(flag));
                continue;
            }

            if (alternative && !decl.endsWith(OPEN_BRACE)) {
                boolean parentExec = execStack.get(execStack.size() - 1);
                boolean doExec = awaitingElseExec && parentExec && (braceDepth == awaitingElseDepth);
                if (branch.startsWith(IF)) {
                    boolean runThen = doExec && condition != null && evaluateCondition(condition, env);
                    if (runThen) {
                        if (!body.isEmpty()) {
                            evaluateAndAssign(body, env);
                        }
                        awaitingElseExec = false;
                    }
                    out = annotation(runThen ? new GlslParseText(TRUE, palette.success)
                            : new GlslParseText(SKIP, palette.disabled));
                    cachedSuffixes.set(i, out);
                    continue;
                }
                awaitingElseExec = false;
                decl = branch;
                if (!doExec) {
                    cachedSuffixes.set(i, decl.isEmpty() ? GlslParseText.BLANK
                            : annotation(new GlslParseText(SKIP, palette.disabled)));
                    continue;
                }
            }

            if (!decl.isEmpty() && !decl.equals(OPEN_BRACE) && !decl.equals(CLOSE_BRACE)) {
                if (!execStack.getLast()) {
                    out = annotation(new GlslParseText(SKIP, palette.disabled));
                } else if (decl.startsWith(UNIFORM) || decl.startsWith(IN)) {
                    int semi = decl.indexOf(';');
                    String[] parts = (semi < 0 ? decl : decl.substring(0, semi)).split("\\s+");
                    if (parts.length >= MIN_UNIFORM_DECL_TOKENS) {
                        GlslParseText value = env.get(parts[2].replace(",", ""));
                        if (value != null) {
                            out = annotation(value);
                        }
                    }
                } else {
                    GlslParseText value = evaluateAndAssign(decl, env);
                    if (value != null) {
                        out = annotation(value);
                    }
                }
            }
            cachedSuffixes.set(i, out);
        }
    }

    /**
     * Format a cursor value for the code pane.
     * @param value result for the active pixel
     * @return source suffix with a swatch for RGBA values
     */
    private static GlslParseText annotation(GlslParseText value) {
        GlslParseText prefix = value.vectorLength == VEC4_COMPONENTS
                ? new GlslParseText(SpecialGlyphs.COLOR_TRACKER.getChar() + "", Color.fromVector4f(value.data))
                : new GlslParseText(COMMENT_MARKER);
        return prefix.join(new GlslParseText(ASSIGN_DISPLAY_SEPARATOR)).join(value);
    }

    /**
     * Find a delimiter outside nested calls and blocks, starting just inside the current scope.
     * @param source expression or statement
     * @param start first character to inspect
     * @param token delimiter to find
     * @return the matched delimiter with source offsets, or null when absent
     */
    private static Matcher topLevel(String source, int start, Pattern token) {
        Matcher match = token.matcher(source);
        int depth = 0;
        int cursor = start;
        if (!match.find(start)) {
            return null;
        }
        do {
            while (cursor < match.start()) {
                char c = source.charAt(cursor++);
                if (c == '(' || c == '{') {
                    depth++;
                } else if (c == ')' || c == '}') {
                    depth--;
                }
            }
            if (depth == 0) {
                return match;
            }
        } while (match.find());
        return null;
    }

    /**
     * Compare scalar expressions, treating a bare expression as a nonzero test.
     * @param cond condition without the enclosing parentheses
     * @param env values at the current shader line
     * @return whether the branch executes
     */
    private static boolean evaluateCondition(String cond, Map<String, GlslParseText> env) {
        Matcher op = topLevel(cond, 0, COMPARISON);
        try {
            String left = op == null ? cond : cond.substring(0, op.start());
            double l = new GlslExpressionParser(left, env).parseExpr(1).data.x;
            if (op == null) {
                return Math.abs(l) > CONDITION_EPSILON;
            }
            double r = new GlslExpressionParser(cond.substring(op.end()), env).parseExpr(1).data.x;
            return switch (op.group()) {
                case EQ_OP -> l == r;
                case NEQ_OP -> l != r;
                case GTE_OP -> l >= r;
                case LTE_OP -> l <= r;
                case ">" -> l > r;
                default -> l < r;
            };
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /**
     * Evaluate left-associative arithmetic, binding multiplication and division before addition.
     * @param minimum lowest precedence to consume in this call
     * @return scalar or vector value
     */
    private GlslParseText parseExpr(int minimum) {
        GlslParseText value = parseFactor();
        while (true) {
            skipWs();
            char operator = pos < s.length() ? s.charAt(pos) : 0;
            int precedence = switch (operator) {
                case '+', '-' -> 1;
                case '*', '/' -> 2;
                default -> 0;
            };
            if (precedence < minimum) {
                return value;
            }
            pos++;
            List<GlslParseText> operands = List.of(value, parseExpr(precedence + 1));
            value = switch (operator) {
                case '+' -> applyTwoArgFunc(Double::sum, operands);
                case '-' -> applyTwoArgFunc((x, y) -> x - y, operands);
                case '*' -> applyTwoArgFunc((x, y) -> x * y, operands);
                default -> applyTwoArgFunc((x, y) -> x / y, operands);
            };
        }
    }

    /**
     * Consume one signed operand, variable with optional swizzle, or built-in call.
     * @return the evaluated scalar or vector
     */
    private GlslParseText parseFactor() {
        skipWs();
        if (match('+')) {
            return parseFactor();
        }
        if (match('-')) {
            GlslParseText f = parseFactor();
            Vector4f out = new Vector4f(f.data).negate();
            return new GlslParseText("", Scene.activePalette().headingText, out, f.vectorLength, "");
        }
        if (match('(')) {
            GlslParseText inner = parseExpr(1);
            if (!match(')')) {
                throw new IllegalArgumentException("Unclosed expression at " + pos);
            }
            return inner;
        }
        int start = pos;
        if (pos >= s.length() || !(Character.isLetter(s.charAt(pos)) || s.charAt(pos) == '_')) {
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) {
                pos++;
            }
            return new GlslParseText(Float.parseFloat(s.substring(start, pos)));
        }
        while (pos < s.length() && (Character.isLetterOrDigit(s.charAt(pos)) || s.charAt(pos) == '_')) {
            pos++;
        }
        String name = s.substring(start, pos);
        skipWs();
        if (!match('(')) {
            if (match('.')) {
                int swizzle = pos;
                Vector4f result = new Vector4f();
                while (pos < s.length()) {
                    int component = SWIZZLE_LETTERS.indexOf(Character.toLowerCase(s.charAt(pos)));
                    if (component < 0) {
                        break;
                    }
                    result.setComponent(pos - swizzle, env.get(name).getData().get(component % VEC4_COMPONENTS));
                    pos++;
                }
                if (pos > swizzle) {
                    return new GlslParseText(name + "." + s.substring(swizzle, pos), result, pos - swizzle);
                }
            }
            if (QUARTERPI.equalsIgnoreCase(name))
                return new GlslParseText(QUARTERPI, (float) Math.PI / QUARTER_PI_DIVISOR);
            if (PI.equalsIgnoreCase(name))
                return new GlslParseText(PI, (float) Math.PI);
            if (HALFPI.equalsIgnoreCase(name))
                return new GlslParseText(HALFPI, (float) Math.PI / HALF_PI_DIVISOR);
            if (TAU.equalsIgnoreCase(name))
                return new GlslParseText(TAU, (float) (Math.PI * TAU_MULTIPLIER));
            if (E.equalsIgnoreCase(name))
                return new GlslParseText(E, (float) Math.E);

            GlslParseText value = env.get(name);
            if (value == null) {
                throw new IllegalArgumentException("Unknown variable: " + name);
            }
            return value;
        }
        List<GlslParseText> arguments = new ArrayList<>();
        skipWs();
        if (!match(')')) {
            do {
                arguments.add(parseExpr(1));
            } while (match(','));
            if (!match(')')) {
                throw new IllegalArgumentException("Unclosed call to " + name);
            }
        }
        return switch (name) {
            case "sin" -> applyOneArgFunc(Math::sin, arguments);
            case "cos" -> applyOneArgFunc(Math::cos, arguments);
            case "tan" -> applyOneArgFunc(Math::tan, arguments);
            case "sqrt" -> applyOneArgFunc(Math::sqrt, arguments);
            case "abs" -> applyOneArgFunc(Math::abs, arguments);
            case "floor" -> applyOneArgFunc(Math::floor, arguments);
            case "ceil" -> applyOneArgFunc(Math::ceil, arguments);
            case "pow" -> applyTwoArgFunc(Math::pow, arguments);
            case "sign" -> applyOneArgFunc(Math::signum, arguments);
            case "round" -> applyOneArgFunc((x) -> x - x.intValue() < ROUNDING_THRESHOLD
                    ? Math.floor(x) : Math.ceil(x), arguments);
            case "min" -> applyTwoArgFunc(Math::min, arguments);
            case "mod" -> applyTwoArgFunc((x, y) -> x % y, arguments);
            case "max" -> applyTwoArgFunc(Math::max, arguments);
            case "dot" -> {
                GlslParseText products = applyTwoArgFunc((x, y) -> x * y, arguments);
                float sum = 0f;
                for (int component = 0; component < products.vectorLength; component++) {
                    sum += products.data.get(component);
                }
                yield new GlslParseText(sum);
            }
            case "distance" -> {
                GlslParseText first = arguments.get(0);
                float squared = 0;
                for (int component = 0; component < first.vectorLength; component++) {
                    float delta = first.data.get(component) - arguments.get(1).data.get(component);
                    squared += delta * delta;
                }
                yield new GlslParseText(s, new Vector4f((float) Math.sqrt(squared), 0f, 0f, 0f), 1, "");
            }
            case "mix" -> applyThreeArgFunc((x, y, t) -> x * (1 - t) + y * t, arguments);
            case FLOAT -> {
                GlslParseText arg = arguments.get(0);
                Vector4f v = arg.data;
                Vector4f res = new Vector4f(v.x, 0f, 0f, 0f);
                yield new GlslParseText(s, res, 1, "");
            }
            case "smoothstep" -> applyThreeArgFunc((edge0, edge1, x) -> {
                    if (edge0 == edge1)
                        return x < edge0 ? 0.0 : 1.0;
                    double t = Math.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
                    return t * t * (SMOOTHSTEP_C3 - SMOOTHSTEP_C2 * t);
                }, arguments);
            case "clamp" -> applyThreeArgFunc((x, lo, hi) -> Math.max(lo, Math.min(hi, x)), arguments);
            case "vec2" -> constructVecN(2, arguments);
            case VEC3 -> constructVecN(VEC3_COMPONENTS, arguments);
            case "vec4" -> constructVecN(VEC4_COMPONENTS, arguments);
            default -> GlslParseText.BLANK;
        };
    }

    private GlslParseText constructVecN(int n, List<GlslParseText> args) {
        float[] out = new float[VEC4_COMPONENTS];
        int filled = 0;
        for (int i = 0; i < args.size() && filled < n; i++) {
            GlslParseText a = args.get(i);
            int len = Math.max(1, a.vectorLength);
            for (int k = 0; k < len && filled < n; k++) {
                out[filled++] = a.data.get(Math.min(k, len - 1));
            }
        }
        if (args.size() == 1 && filled == 1) {
            while (filled < n) {
                out[filled++] = out[0];
            }
        }
        Vector4f result = new Vector4f(out);
        return new GlslParseText(s, result, n, "");
    }

    private GlslParseText applyOneArgFunc(Function<Double, Double> function, List<GlslParseText> arguments) {
        return applyThreeArgFunc((x, y, z) -> function.apply(x), arguments);
    }

    private GlslParseText applyTwoArgFunc(BiFunction<Double, Double, Double> function, List<GlslParseText> arguments) {
        return applyThreeArgFunc((x, y, z) -> function.apply(x, y), arguments);
    }

    /**
     * Broadcast scalar arguments across the widest vector, including scalar bounds and mix weights.
     * @param function operation on one component, ignoring unused arguments
     * @param arguments one to three scalar or vector values
     * @return the result with the same width
     */
    private GlslParseText applyThreeArgFunc(TriFunction<Double, Double, Double, Double> function,
            List<GlslParseText> arguments) {
        int width = 1;
        for (GlslParseText argument : arguments) {
            width = Math.max(width, argument.vectorLength);
        }
        Vector4f result = new Vector4f();
        double[] inputs = new double[3];
        for (int component = 0; component < width; component++) {
            for (int index = 0; index < arguments.size(); index++) {
                GlslParseText argument = arguments.get(index);
                inputs[index] = argument.data.get(argument.vectorLength == 1 ? 0 : component);
            }
            result.setComponent(component, function.apply(inputs[0], inputs[1], inputs[2]).floatValue());
        }
        return new GlslParseText(s, result, width, "");
    }

    private void skipWs() {
        while (pos < s.length() && Character.isWhitespace(s.charAt(pos)))
            pos++;
    }

    private boolean match(char c) {
        if (pos < s.length() && s.charAt(pos) == c) {
            pos++;
            return true;
        }
        return false;
    }
}
