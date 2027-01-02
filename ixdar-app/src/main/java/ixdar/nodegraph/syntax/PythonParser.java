package ixdar.nodegraph.syntax;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.syntax.ArithmeticLowering.Kind;
import ixdar.nodegraph.syntax.ArithmeticLowering.Operand;
import ixdar.nodegraph.syntax.PythonLexer.Token;
import ixdar.nodegraph.syntax.PythonLexer.TokenType;

public class PythonParser {
    public static final String LINE = "Line ";
    public static final String TRUE = "true";
    public static final String FALSE = "false";
    public static final String EXPECTED_PORT_NAME_AFTER = "Expected port name after '.'";

    public static final String RETURN = "return";
    public static final String BREAKPOINT = "breakpoint";
    public static final String BREAKPOINT_LABEL = "label";
    public static final String IMPORT = "import";
    public static final String FROM = "from";
    public static final String AS = "as";
    public static final String QUALIFIER = ".";
    public static final String RESULT_PORT = "result";
    static final int MAX_REPETITIONS = 4096;
    static final String FOR = "for";
    static final String IN = "in";
    static final String RANGE = "range";
    private static final String A_BOOLEAN = "a boolean";

    /** The top-level {@code import} and {@code from ... import} statements, in source order. */
    public final List<ImportStatement> imports = new ArrayList<>();
    private final PythonLexer lexer;
    private Token current;
    private int inlineCounter = 0;
    private int remainingIterations = MAX_REPETITIONS;
    private final List<ParsedNode> pendingInlineNodes = new ArrayList<>();
    private final Map<String, FunctionDef> functionDefs = new HashMap<>();
    private final ArithmeticLowering arithmetic = new ArithmeticLowering(() -> "__inline_" + (inlineCounter++),
            pendingInlineNodes);
    private Map<String, String> scopeNodeTypes = new HashMap<>();
    private Map<String, String> scopeParameterTypes = null;
    private Map<String, Operand> scopeAssignments = new HashMap<>();

    /**
     * Wrap a lexer and prime the lookahead with the first token.
     *
     * @param lexer source-backed lexer to drive
     */
    public PythonParser(PythonLexer lexer) {
        this.lexer = lexer;
        this.current = lexer.nextToken();
    }

    /**
     * The program a DSL source holds, read without a runtime: its top-level statements, the way
     * a tool inspects or rewrites a file it is editing.
     *
     * @param source DSL program text
     * @return the top-level statements in source order, function definitions left out
     */
    public static List<ParsedNode> parse(String source) {
        return new PythonParser(new PythonLexer(source)).parseGraph();
    }

    private String qualifiedName(String first) {
        StringBuilder name = new StringBuilder(first);
        while (current.type == TokenType.DOT) {
            advance();
            name.append(QUALIFIER).append(consume(TokenType.IDENTIFIER, EXPECTED_PORT_NAME_AFTER).value);
        }
        return name.toString();
    }

    private void advance() {
        current = lexer.nextToken();
    }

    private Token consume(TokenType expected, String errorMessage) {
        if (current.type == expected) {
            Token t = current;
            advance();
            return t;
        }
        throw new RuntimeException(LINE + current.line + ": " + errorMessage + ". Found '" + current.value + "'");
    }

    /**
     * Parse the full source: top-level {@code def} statements register function
     * definitions, every other statement is parsed into a {@link ParsedNode}
     * (with any synthetic inline/vector nodes prepended).
     *
     * @return ordered list of top-level parsed nodes
     */
    public List<ParsedNode> parseGraph() {
        List<ParsedNode> nodes = new ArrayList<>();
        while (current.type != TokenType.EOF) {
            if (current.type == TokenType.IDENTIFIER && "def".equals(current.value)) {
                parseFunctionDef();
            } else {
                pendingInlineNodes.clear();
                ParsedNode node = parseStatement();
                nodes.addAll(pendingInlineNodes);
                if (node != null) {
                    nodes.add(node);
                }
            }
        }
        return nodes;
    }

    /**
     * Returns function definitions parsed from the graph.
     *
     * @return live map of name to {@link FunctionDef} populated by {@link #parseGraph}
     */
    public Map<String, FunctionDef> functionDefs() {
        return functionDefs;
    }

    /**
     * One statement: {@code id = type(args)}, an unassigned {@code breakpoint} (synthetic id, a
     * lone string argument its label), or an {@code import} or {@code from ... import}, which
     * yields no statement and lands in {@link #imports}. The type may be qualified
     * ({@code stone.ashlar_course}).
     *
     * @return the statement, or {@code null} for an import
     */
    private ParsedNode parseStatement() {
        ParsedNode node = new ParsedNode();
        node.line = current.line;
        node.id = consume(TokenType.IDENTIFIER, "Expected variable assignment ID").value;
        if (IMPORT.equals(node.id) || FROM.equals(node.id)) {
            ImportStatement statement = new ImportStatement();
            statement.line = node.line;
            statement.fromForm = FROM.equals(node.id);
            while (statement.fromForm && current.type == TokenType.DOT) {
                statement.leadingDots++;
                advance();
            }
            statement.module = qualifiedName(consume(TokenType.IDENTIFIER, "Expected a module name").value);
            if (!statement.fromForm) {
                if (current.type == TokenType.IDENTIFIER && AS.equals(current.value)) {
                    advance();
                    statement.alias = consume(TokenType.IDENTIFIER, "Expected a name after 'as'").value;
                }
            } else {
                if (current.type != TokenType.IDENTIFIER || !IMPORT.equals(current.value)) {
                    throw new RuntimeException(LINE + current.line + ": Expected 'import' after the module. Found '"
                            + current.value + "'");
                }
                advance();
                if (current.type == TokenType.STAR) {
                    advance();
                    statement.star = true;
                } else {
                    statement.names.add(consume(TokenType.IDENTIFIER, "Expected a group name or '*'").value);
                    while (current.type == TokenType.COMMA) {
                        advance();
                        statement.names.add(consume(TokenType.IDENTIFIER, "Expected a group name").value);
                    }
                }
            }
            imports.add(statement);
            return null;
        }
        if (BREAKPOINT.equals(node.id) && current.type != TokenType.EQUALS) {
            node.id = "__breakpoint_" + (inlineCounter++);
            node.type = BREAKPOINT;
            if (current.type != TokenType.LPAREN) {
                return node;
            }
            advance();
            if (current.type == TokenType.STRING) {
                node.arguments.put(BREAKPOINT_LABEL, current.value);
                advance();
            }
        } else {
            consume(TokenType.EQUALS, "Expected '=' after variable ID");
            boolean call = false;
            if (current.type == TokenType.IDENTIFIER) {
                int[] mark = lexer.mark();
                Token start = current;
                String path = qualifiedName(consume(TokenType.IDENTIFIER, "Expected node type").value);
                call = current.type == TokenType.LPAREN;
                if (call) {
                    node.type = path;
                } else {
                    lexer.reset(mark);
                    current = start;
                }
            }
            if (!call) {
                int assignedLine = current.line;
                Operand value = parseExpression(0);
                if (scopeNodeTypes.containsKey(node.id) || scopeParameterTypes != null
                        && scopeParameterTypes.containsKey(node.id)) {
                    throw new RuntimeException(LINE + assignedLine + ": '" + node.id
                            + "' already names a node or parameter; assign to a new name");
                }
                scopeAssignments.put(node.id, value);
                return null;
            }
            consume(TokenType.LPAREN, "Expected '(' after node type");
        }

        if (current.type != TokenType.RPAREN) {
            parseArguments(node.arguments, node);
        }

        consume(TokenType.RPAREN, "Expected ')' to close node arguments");
        scopeNodeTypes.put(node.id, node.type);
        scopeAssignments.remove(node.id);
        return node;
    }

    private void parseFunctionDef() {
        consume(TokenType.IDENTIFIER, "Expected 'def'"); // consume "def"
        String name = consume(TokenType.IDENTIFIER, "Expected function name after 'def'").value;
        consume(TokenType.LPAREN, "Expected '(' after function name");
        List<FunctionParam> params = new ArrayList<>();
        if (current.type != TokenType.RPAREN) {
            parseFunctionParams(params);
        }
        consume(TokenType.RPAREN, "Expected ')' after parameter list");
        consume(TokenType.ARROW, "Expected '->' after parameter list");
        String returnType = consume(TokenType.IDENTIFIER, "Expected return type after '->'").value;
        consume(TokenType.COLON, "Expected ':' after return type");
        Map<String, String> outerNodeTypes = scopeNodeTypes;
        Map<String, String> outerParameterTypes = scopeParameterTypes;
        Map<String, Operand> outerAssignments = scopeAssignments;
        scopeAssignments = new HashMap<>();
        scopeNodeTypes = new HashMap<>();
        scopeParameterTypes = new HashMap<>();
        for (FunctionParam param : params) scopeParameterTypes.put(param.name, param.type);
        List<ParsedNode> body = new ArrayList<>();
        Map<String, Object> outputs = new LinkedHashMap<>();
        while (current.type != TokenType.EOF
                && !(current.type == TokenType.IDENTIFIER && "end".equals(current.value))) {
            pendingInlineNodes.clear();
            if (current.type == TokenType.IDENTIFIER && RETURN.equals(current.value)) {
                if (!outputs.isEmpty()) {
                    throw new RuntimeException(LINE + current.line + ": function '" + name
                            + "' has a second return");
                }
                advance();
                consume(TokenType.LPAREN, "Expected '(' after 'return'");
                parseArguments(outputs, null);
                consume(TokenType.RPAREN, "Expected ')' to close the return outputs");
                body.addAll(pendingInlineNodes);
                continue;
            }
            int statementLine = current.line;
            int importsBefore = imports.size();
            ParsedNode node = parseStatement();
            if (imports.size() > importsBefore) {
                throw new RuntimeException(LINE + statementLine + ": import is allowed only at the top level, not inside def '"
                        + name + "'");
            }
            body.addAll(pendingInlineNodes);
            if (node != null) {
                body.add(node);
            }
        }
        consume(TokenType.IDENTIFIER, "Expected 'end' to close function definition");
        scopeAssignments = outerAssignments;
        scopeNodeTypes = outerNodeTypes;
        scopeParameterTypes = outerParameterTypes;
        FunctionDef def = new FunctionDef(name, params, returnType, body);
        def.outputs.putAll(outputs);
        functionDefs.put(name, def);
    }

    private void parseFunctionParams(List<FunctionParam> params) {
        params.add(parseFunctionParam());
        while (current.type == TokenType.COMMA) {
            advance();
            if (current.type == TokenType.RPAREN) break; // trailing comma
            params.add(parseFunctionParam());
        }
    }

    private FunctionParam parseFunctionParam() {
        String paramName = consume(TokenType.IDENTIFIER, "Expected parameter name").value;
        consume(TokenType.COLON, "Expected ':' after parameter name");
        String paramType = consume(TokenType.IDENTIFIER, "Expected type after ':'").value;
        FunctionParam param = new FunctionParam(paramName, paramType);
        if (current.type == TokenType.EQUALS) {
            int defaultLine = current.line;
            advance();
            param.defaultValue = parseValue();
            if (param.defaultValue instanceof NodeReference) {
                throw new RuntimeException(LINE + defaultLine + ": default of parameter '"
                        + paramName + "' must be a literal");
            }
        }
        return param;
    }

    private void parseArguments(Map<String, Object> args, ParsedNode node) {
        Map<String, InputPort> lists = node == null ? Map.of() : NodeGraphRuntime.LIST_INPUTS.getOrDefault(node.type, Map.of());
        do {
            Token port = consume(TokenType.IDENTIFIER, "Expected input port name");
            consume(TokenType.EQUALS, "Expected '=' after port name");
            InputPort listPort = lists.get(port.value);
            if (listPort != null) {
                if (args.containsKey(port.value)) throw new RuntimeException(LINE + port.line + ": duplicate list argument");
                consume(TokenType.LBRACKET, "Expected '[' after " + port.value + "=");
                String index = null;
                int iterations = 1;
                Token loop = null;
                Token end = null;
                int[] after = null;
                Token first = current;
                int[] begin = lexer.mark();
                int depth = 0;
                while (current.type != TokenType.EOF) {
                    if (depth == 0 && (current.type == TokenType.COMMA || current.type == TokenType.RBRACKET
                            || current.type == TokenType.IDENTIFIER && FOR.equals(current.value))) break;
                    if (current.type == TokenType.LPAREN || current.type == TokenType.LBRACKET) depth++;
                    if (current.type == TokenType.RPAREN || current.type == TokenType.RBRACKET) depth--;
                    advance();
                }
                if (current.type == TokenType.IDENTIFIER && FOR.equals(current.value)) {
                    loop = current;
                    advance();
                    index = consume(TokenType.IDENTIFIER, "Expected a loop variable").value;
                    if (scopeNodeTypes.containsKey(index) || scopeAssignments.containsKey(index)
                            || scopeParameterTypes != null && scopeParameterTypes.containsKey(index)
                            || TRUE.equalsIgnoreCase(index) || FALSE.equalsIgnoreCase(index)) {
                        throw new RuntimeException(LINE + loop.line + ": loop variable already in use: " + index);
                    }
                    if (!IN.equals(consume(TokenType.IDENTIFIER, "Expected in").value)
                            || !RANGE.equals(consume(TokenType.IDENTIFIER, "Expected range").value)) {
                        throw new RuntimeException(LINE + loop.line + ": expected in range(count)");
                    }
                    consume(TokenType.LPAREN, "Expected '(' after range");
                    Object count = parseValue();
                    if (!(count instanceof Float n) || n < 0 || n > remainingIterations || n != Math.floor(n)) {
                        throw new RuntimeException(LINE + loop.line + ": range needs a nonnegative constant integer within"
                                + " the program budget of " + MAX_REPETITIONS + " iterations");
                    }
                    consume(TokenType.RPAREN, "Expected ')' after range count");
                    end = current;
                    after = lexer.mark();
                    remainingIterations -= n.intValue();
                    iterations = n.intValue();
                }
                List<Object> items = new ArrayList<>();
                int checkpoint = pendingInlineNodes.size();
                for (int i = 0; i < Math.max(1, iterations); i++) {
                    lexer.reset(begin);
                    current = first;
                    if (index != null) scopeAssignments.put(index, ArithmeticLowering.constant(i));
                    while (current.type != TokenType.RBRACKET) {
                        Token start = current;
                        Object value = parseValue();
                        if (value instanceof Float number && listPort.type == PortType.INT
                                && number == Math.rint(number) && Math.abs(number.doubleValue()) <= Integer.MAX_VALUE) {
                            value = number.intValue();
                        }
                        if (value instanceof NodeReference ref ? ref.parameter
                                && !listPort.type.name().equals(scopeParameterTypes.get(ref.nodeId))
                                : !listPort.type.accepts(value)) {
                            throw new RuntimeException(LINE + start.line + ": " + listPort.name + "[" + items.size()
                                    + "] requires " + listPort.type);
                        }
                        if (iterations > 0) items.add(value);
                        if (loop != null || current.type != TokenType.COMMA) break;
                        advance();
                    }
                    if (loop != null && (current.line != loop.line || current.column != loop.column)) {
                        throw new RuntimeException(LINE + first.line + ": expected one expression before for");
                    }
                }
                if (iterations == 0) pendingInlineNodes.subList(checkpoint, pendingInlineNodes.size()).clear();
                if (index != null) {
                    scopeAssignments.remove(index);
                    lexer.reset(after);
                    current = end;
                }
                consume(TokenType.RBRACKET, "Expected ']' after list");
                args.put(port.value, List.copyOf(items));
            } else {
                args.put(port.value, parseValue());
            }
            if (current.type != TokenType.COMMA) break;
            advance();
        } while (current.type != TokenType.RPAREN);

        for (InputPort list : lists.values()) {
            if (!args.containsKey(list.name)) continue;
            for (InputPort other : list.alternatives) {
                if (args.containsKey(other.name)) {
                    throw new RuntimeException(LINE + node.line + ": cannot combine " + list.name + " and " + other.name);
                }
            }
        }
    }

    private Object parseValue() {
        return parseExpression(0).value();
    }

    /**
     * One precedence level of {@code + -} (level 0) or {@code * /} (level 1), left to right over the
     * level above; level 2 is a unary minus, a parenthesis or one operand.
     *
     * @param level the precedence level
     * @return the operand the level's expression comes to
     */
    private Operand parseExpression(int level) {
        if (level < 2) {
            Operand left = parseExpression(level + 1);
            while (level == 0 ? current.type == TokenType.PLUS || current.type == TokenType.MINUS
                    : current.type == TokenType.STAR || current.type == TokenType.SLASH) {
                Token operator = current;
                advance();
                left = arithmetic.binary(operator, left, parseExpression(level + 1));
            }
            return left;
        }
        if (current.type == TokenType.MINUS) {
            Token operator = current;
            advance();
            return arithmetic.negate(operator, parseExpression(level));
        }
        if (current.type == TokenType.NUMBER) {
            float val = Float.parseFloat(current.value);
            advance();
            return ArithmeticLowering.constant(val);
        } else if (current.type == TokenType.LPAREN) {
            advance();
            Operand inner = parseExpression(0);
            consume(TokenType.RPAREN, "Expected ')' to close the parenthesis");
            return inner;
        } else if (current.type == TokenType.LANGLE) {
            return parseVectorLiteral();
        } else if (current.type == TokenType.STRING) {
            String val = current.value;
            advance();
            if (TRUE.equalsIgnoreCase(val)) return new Operand(Boolean.TRUE, Kind.OTHER, A_BOOLEAN);
            if (FALSE.equalsIgnoreCase(val)) return new Operand(Boolean.FALSE, Kind.OTHER, A_BOOLEAN);
            return new Operand(val, Kind.OTHER, "the string \"" + val + "\"");
        } else if (current.type == TokenType.IDENTIFIER) {
            String id = consume(TokenType.IDENTIFIER, "Expected identifier").value;
            if (current.type == TokenType.LPAREN) {
                return parseInlineCall(id);
            }
            if (current.type == TokenType.DOT) {
                int referenceLine = current.line;
                String path = qualifiedName(id);
                if (current.type == TokenType.LPAREN) {
                    return parseInlineCall(path);
                }
                int dot = path.indexOf(QUALIFIER);
                if (path.indexOf(QUALIFIER, dot + 1) >= 0) {
                    throw new RuntimeException(LINE + referenceLine + ": '" + path
                            + "' is neither a node.port reference nor a qualified call");
                }
                String nodeId = path.substring(0, dot);
                return arithmetic.reference(new NodeReference(nodeId, path.substring(dot + 1)),
                        scopeNodeTypes.get(nodeId));
            }
            if (TRUE.equalsIgnoreCase(id)) {
                return new Operand(Boolean.TRUE, Kind.OTHER, A_BOOLEAN);
            }
            if (FALSE.equalsIgnoreCase(id)) {
                return new Operand(Boolean.FALSE, Kind.OTHER, A_BOOLEAN);
            }
            if (scopeAssignments.containsKey(id)) {
                return scopeAssignments.get(id);
            }
            if (scopeParameterTypes == null) {
                return new Operand(id, Kind.OTHER, "the name '" + id + "'"
                        + (scopeNodeTypes.containsKey(id) ? " (write " + id + ".result for the node's output)" : ""));
            }
            if (scopeParameterTypes.containsKey(id)) {
                return arithmetic.parameter(id, scopeParameterTypes.get(id));
            }
            if (scopeNodeTypes.containsKey(id)) {
                return arithmetic.reference(new NodeReference(id, RESULT_PORT), scopeNodeTypes.get(id));
            }
            return new Operand(id, Kind.OTHER, "the name '" + id + "'");
        }
        throw new RuntimeException(LINE + current.line + ": Expected Number, Vector, or Node Reference, found '" + current.value + "'");
    }

    private Operand parseInlineCall(String type) {
        String syntheticId = "__inline_" + (inlineCounter++);
        int callLine = current.line;
        consume(TokenType.LPAREN, "Expected '(' for inline call");
        ParsedNode node = new ParsedNode();
        node.line = callLine;
        node.id = syntheticId;
        node.type = type;
        if (current.type != TokenType.RPAREN) {
            parseArguments(node.arguments, node);
        }
        consume(TokenType.RPAREN, "Expected ')' to close inline call");
        pendingInlineNodes.add(node);
        String port = RESULT_PORT;
        if (current.type == TokenType.DOT) {
            advance();
            port = consume(TokenType.IDENTIFIER, EXPECTED_PORT_NAME_AFTER).value;
        }
        return arithmetic.reference(new NodeReference(syntheticId, port), type);
    }

    private Operand parseVectorLiteral() {
        int litLine = current.line;
        consume(TokenType.LANGLE, "Expected '<'");
        Object xVal = parseVectorComponent();
        consume(TokenType.COMMA, "Expected ',' after X component");
        Object yVal = parseVectorComponent();
        consume(TokenType.COMMA, "Expected ',' after Y component");
        Object zVal = parseVectorComponent();
        consume(TokenType.RANGLE, "Expected '>' to close vector literal");

        if (xVal instanceof Float && yVal instanceof Float && zVal instanceof Float) {
            return ArithmeticLowering.constant(new Vector3Value((float) xVal, (float) yVal, (float) zVal));
        }

        String syntheticId = "__vec_" + (inlineCounter++);
        ParsedNode node = new ParsedNode();
        node.line = litLine;
        node.id = syntheticId;
        node.type = "combine_xyz";
        node.arguments.put("x", xVal);
        node.arguments.put("y", yVal);
        node.arguments.put("z", zVal);
        pendingInlineNodes.add(node);
        return new Operand(new NodeReference(syntheticId, "vector"), Kind.VECTOR, "a vector");
    }

    private Object parseVectorComponent() {
        Token start = current;
        Operand component = parseExpression(0);
        if (component.kind() == Kind.VECTOR) {
            throw new RuntimeException(LINE + start.line + ", column " + start.column
                    + ": a vector component must be a number, not a vector");
        }
        return component.value();
    }

    public static class ParsedNode {
        public String id;
        public String type;
        public int line;
        public Map<String, Object> arguments = new HashMap<>();

        /**
         * A call-specific constructor for Java-built statements.
         * When absent the runtime resolves the type by name.
         */
        public Supplier<? extends MeshNode> supplier;

        /**
         * Wires one input of a Java-built statement, as {@code port=value} does in source.
         *
         * @param port  input port name
         * @param value a {@link NodeReference} from {@link #port}, or a literal
         * @return this statement, for chaining
         */
        public ParsedNode input(String port, Object value) {
            arguments.put(port, value);
            return this;
        }

        /**
         * A reference to one output of this statement, as {@code id.port} is in source.
         *
         * @param name output port name
         * @return the reference, for another statement's {@link #input}
         */
        public NodeReference port(String name) {
            return new NodeReference(id, name);
        }
    }

    /** One {@code import m [as a]} or {@code from m import names|*}, as written. */
    public static class ImportStatement {
        public int line;

        /** {@code true} for {@code from m import ...}, {@code false} for {@code import m}. */
        public boolean fromForm;

        /** Dots before the module in {@code from .m import ...}; the module is relative to the importing folder either way, each dot past the first going up a folder. */
        public int leadingDots;

        /** The module path, dotted: {@code lib.stone}. */
        public String module;

        /** The {@code as} name of an {@code import}, or {@code null}. */
        public String alias;

        /** Whether a {@code from} form imports every group. */
        public boolean star;

        /** The groups a {@code from} form names; empty for {@code *} and for {@code import}. */
        public final List<String> names = new ArrayList<>();
    }

    public static class NodeReference {
        public String nodeId;
        public String portName;
        /** Bare parameters cannot bind to a same-named node's output. */
        public final boolean parameter;

        /**
         * Build a reference to {@code <nodeId>.<portName>}.
         *
         * @param n id of the producer node
         * @param p name of the output port on that node
         */
        public NodeReference(String n, String p) {
            nodeId = n;
            portName = p;
            parameter = false;
        }

        NodeReference(String name) {
            nodeId = name;
            portName = name;
            parameter = true;
        }
    }

    public static class FunctionParam {
        public String name;
        public String type;

        /** Literal a call that omits this parameter binds to it; {@code null} makes it required. */
        public Object defaultValue;

        /**
         * Build a typed parameter descriptor.
         *
         * @param name parameter name as written in source
         * @param type type identifier following the {@code :}
         */
        public FunctionParam(String name, String type) { this.name = name; this.type = type; }
    }

    public static class FunctionDef {
        public String name;
        public List<FunctionParam> params;
        public String returnType;
        public List<ParsedNode> body;

        /**
         * Named outputs of the {@code return(...)} statement, in source order: each value is a
         * reference into the body, a parameter name or a literal. Empty when the body has no
         * return, and a call then exposes its last body node's outputs.
         */
        public final Map<String, Object> outputs = new LinkedHashMap<>();

        /** The imported module this group was defined in, relative to the importing file; {@code null} for the loaded file's own. */
        public String sourceFile;

        /**
         * Build a parsed function definition.
         *
         * @param name function identifier following {@code def}
         * @param params declared parameters in source order
         * @param returnType type identifier after {@code ->}
         * @param body ordered nodes between {@code :} and {@code end}
         */
        public FunctionDef(String name, List<FunctionParam> params, String returnType, List<ParsedNode> body) {
            this.name = name;
            this.params = params;
            this.returnType = returnType;
            this.body = body;
        }
    }
}
