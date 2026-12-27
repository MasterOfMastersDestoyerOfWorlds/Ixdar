package ixdar.nodegraph.syntax;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.syntax.PythonLexer.Token;
import ixdar.nodegraph.syntax.PythonParser.NodeReference;
import ixdar.nodegraph.syntax.PythonParser.ParsedNode;

/**
 * Turns {@code + - * /} and unary minus on parsed operands into constants or hidden
 * {@code float_math} and {@code vector_math} statements, the same nodes a hand-written call makes.
 * Two constants fold here; every other operation becomes a node the graph runs like any other.
 */
public final class ArithmeticLowering {

    /** What an operand is, as far as the parser can see without running the graph. */
    public enum Kind {
        FLOAT, VECTOR, UNKNOWN, OTHER
    }

    /**
     * One operand or result.
     *
     * @param value the argument value that stands for it: a Float, a Vector3Value, a NodeReference or a name
     * @param kind  what it is
     * @param what  how an error message names it, or {@code null} for a literal, named from its value
     * @param nodeType for a reference not yet typed ({@code kind} {@code null}), the type of the node it names
     */
    public record Operand(Object value, Kind kind, String what, String nodeType) {

        /**
         * An operand that needs no lookup to type.
         *
         * @param value the argument value that stands for it
         * @param kind  what it is
         * @param what  how an error message names it, or {@code null} for a literal
         */
        public Operand(Object value, Kind kind, String what) {
            this(value, kind, what, null);
        }
    }

    private static final String FLOAT_MATH = "float_math";
    private static final String VECTOR_MATH = "vector_math";
    private static final String OPERATION = "operation";
    private static final String A = "a";
    private static final String B = "b";
    private static final String ADD = "ADD";
    private static final String SUBTRACT = "SUBTRACT";
    private static final String MULTIPLY = "MULTIPLY";
    private static final String DIVIDE = "DIVIDE";
    private static final String SCALE = "SCALE";
    private static final String NEGATE = "NEGATE";
    private static final String RESULT = "result";
    private static final String VECTOR = "vector";
    private static final String COMPUTED_NUMBER = "a computed number";
    private static final String COMPUTED_VECTOR = "a computed vector";

    private static final Map<PortType, Kind> KIND_OF_PORT_TYPE = Map.of(PortType.FLOAT, Kind.FLOAT, PortType.INT,
            Kind.FLOAT, PortType.VECTOR3, Kind.VECTOR);

    private final Supplier<String> ids;
    private final List<ParsedNode> sink;

    /**
     * A lowering that names hidden statements with {@code ids} and appends them to {@code sink}.
     *
     * @param ids  yields a fresh hidden statement id on each call
     * @param sink the statements to run before the one being parsed
     */
    public ArithmeticLowering(Supplier<String> ids, List<ParsedNode> sink) {
        this.ids = ids;
        this.sink = sink;
    }

    /**
     * A reference to a node output. It is typed from the node's registered output port only when an
     * operator uses it, so a parse that does no arithmetic never reads the registry.
     *
     * @param reference the {@code id.port} reference
     * @param nodeType  the type of the node it names, or {@code null} when not known
     * @return the operand; a group's output, whose type the parser cannot see, is UNKNOWN
     */
    public Operand reference(NodeReference reference, String nodeType) {
        return new Operand(reference, null, null, nodeType);
    }

    private static String nameOf(Operand operand) {
        if (operand.what != null) return operand.what;
        if (operand.value instanceof Vector3Value v) return "the vector <" + v.x() + ", " + v.y() + ", " + v.z() + ">";
        return "the number " + operand.value;
    }

    /**
     * A group parameter read by its bare name.
     *
     * @param name     the parameter name
     * @param typeName the declared type, such as FLOAT or VECTOR3
     * @return the operand
     */
    public Operand parameter(String name, String typeName) {
        Kind kind = Kind.OTHER;
        for (Map.Entry<PortType, Kind> entry : KIND_OF_PORT_TYPE.entrySet()) {
            if (entry.getKey().name().equals(typeName)) kind = entry.getValue();
        }
        String what = "the parameter '" + name + "'";
        return new Operand(new NodeReference(name, name), kind,
                kind == Kind.OTHER ? what + " (a " + typeName + ")" : what);
    }

    /**
     * Apply a binary operator.
     *
     * @param operator the {@code + - * /} token, for the error position
     * @param left     left operand
     * @param right    right operand
     * @return the folded constant or a reference to the hidden node that computes it
     * @throws RuntimeException with the operator's line and column when the operands cannot combine
     */
    public Operand binary(Token operator, Operand left, Operand right) {
        char symbol = operator.value.charAt(0);
        left = numeric(operator, left);
        right = numeric(operator, right);
        boolean leftVector = left.kind == Kind.VECTOR;
        boolean rightVector = right.kind == Kind.VECTOR;
        if (symbol == '+' || symbol == '-') {
            String operation = symbol == '+' ? ADD : SUBTRACT;
            if (!leftVector && !rightVector) return floatMath(operator, operation, left, right);
            boolean leftFits = leftVector || left.kind == Kind.UNKNOWN;
            boolean rightFits = rightVector || right.kind == Kind.UNKNOWN;
            if (!leftFits || !rightFits) {
                throw refuse(operator, "cannot " + (symbol == '+' ? "add " : "subtract ") + nameOf(left) + " and "
                        + nameOf(right) + ": a vector combines only with a vector; scale a vector with * or /");
            }
            if (left.value instanceof Vector3Value a && right.value instanceof Vector3Value b) {
                float sign = symbol == '+' ? 1f : -1f;
                return constant(new Vector3Value(a.x() + sign * b.x(), a.y() + sign * b.y(), a.z() + sign * b.z()));
            }
            return emit(operator, VECTOR_MATH, operation, VECTOR, Kind.VECTOR, COMPUTED_VECTOR, A, left.value, B,
                    right.value);
        }
        if (symbol == '*') {
            if (leftVector && rightVector) {
                throw refuse(operator, "cannot multiply " + nameOf(left) + " by " + nameOf(right)
                        + ": use vector_math with operation DOT, CROSS or MULTIPLY");
            }
            if (leftVector) return scale(operator, left, right);
            if (rightVector) return scale(operator, right, left);
            return floatMath(operator, MULTIPLY, left, right);
        }
        if (rightVector) {
            throw refuse(operator, "cannot divide " + nameOf(left) + " by " + nameOf(right)
                    + ": only a number divides");
        }
        if (right.value instanceof Float divisor && divisor == 0f) {
            throw refuse(operator, "division by zero: " + nameOf(left) + " / " + nameOf(right));
        }
        if (!leftVector) return floatMath(operator, DIVIDE, left, right);
        if (left.value instanceof Vector3Value v && right.value instanceof Float c) {
            return constant(new Vector3Value(v.x() / c, v.y() / c, v.z() / c));
        }
        Operand reciprocal = right.value instanceof Float c ? constant(1f / c)
                : floatMath(operator, DIVIDE, constant(1f), right);
        return scale(operator, left, reciprocal);
    }

    /**
     * Apply unary minus.
     *
     * @param operator the {@code -} token, for the error position
     * @param operand  the operand
     * @return the folded constant or a reference to the hidden node that negates it
     * @throws RuntimeException with the operator's line and column when the operand is not numeric
     */
    public Operand negate(Token operator, Operand operand) {
        operand = numeric(operator, operand);
        if (operand.value instanceof Float number) return constant(-number);
        if (operand.value instanceof Vector3Value v) return constant(new Vector3Value(-v.x(), -v.y(), -v.z()));
        if (operand.kind == Kind.VECTOR) return scale(operator, operand, constant(-1f));
        return emit(operator, FLOAT_MATH, NEGATE, RESULT, Kind.FLOAT, COMPUTED_NUMBER, A, operand.value);
    }

    /**
     * A literal number as an operand.
     *
     * @param number the value
     * @return the operand
     */
    public static Operand constant(float number) {
        return new Operand(number, Kind.FLOAT, null);
    }

    /**
     * A literal vector as an operand.
     *
     * @param vector the value
     * @return the operand
     */
    public static Operand constant(Vector3Value vector) {
        return new Operand(vector, Kind.VECTOR, null);
    }

    private Operand floatMath(Token operator, String operation, Operand left, Operand right) {
        if (left.value instanceof Float a && right.value instanceof Float b) {
            return constant(switch (operation) {
                case ADD -> a + b;
                case SUBTRACT -> a - b;
                case MULTIPLY -> a * b;
                default -> a / b;
            });
        }
        return emit(operator, FLOAT_MATH, operation, RESULT, Kind.FLOAT, COMPUTED_NUMBER, A, left.value, B,
                right.value);
    }

    private Operand scale(Token operator, Operand vector, Operand factor) {
        if (vector.value instanceof Vector3Value v && factor.value instanceof Float s) {
            return constant(new Vector3Value(v.x() * s, v.y() * s, v.z() * s));
        }
        return emit(operator, VECTOR_MATH, SCALE, VECTOR, Kind.VECTOR, COMPUTED_VECTOR, A, vector.value, "scale",
                factor.value);
    }

    private Operand emit(Token operator, String type, String operation, String port, Kind kind, String what,
            Object... inputs) {
        ParsedNode node = new ParsedNode();
        node.id = ids.get();
        node.type = type;
        node.line = operator.line;
        node.arguments.put(OPERATION, operation);
        for (int i = 0; i < inputs.length; i += 2) node.arguments.put((String) inputs[i], inputs[i + 1]);
        sink.add(node);
        return new Operand(new NodeReference(node.id, port), kind, what);
    }

    private static Operand numeric(Token operator, Operand operand) {
        Operand typed = operand;
        if (typed.kind == null) {
            NodeReference reference = typed.value instanceof NodeReference node ? node
                    : new NodeReference((String) typed.value, RESULT);
            String name = "'" + reference.nodeId + "." + reference.portName + "'";
            Supplier<? extends MeshNode> supplier = typed.nodeType == null ? null
                    : NodeGraphRuntime.REGISTERED_NODES.get(typed.nodeType);
            typed = new Operand(operand.value, Kind.UNKNOWN, name);
            if (supplier != null) {
                for (OutputPort port : supplier.get().outputs()) {
                    if (port.name.equals(reference.portName)) {
                        Kind kind = KIND_OF_PORT_TYPE.getOrDefault(port.type, Kind.OTHER);
                        typed = new Operand(operand.value, kind,
                                kind == Kind.OTHER ? name + " (a " + port.type + ")" : name);
                    }
                }
            }
        }
        if (typed.kind == Kind.OTHER) {
            throw refuse(operator, "cannot use " + nameOf(typed) + " with '" + operator.value
                    + "': arithmetic works on numbers, vectors and float or vector ports");
        }
        return typed;
    }

    private static RuntimeException refuse(Token operator, String message) {
        return new RuntimeException(PythonParser.LINE + operator.line + ", column " + operator.column + ": " + message);
    }
}
