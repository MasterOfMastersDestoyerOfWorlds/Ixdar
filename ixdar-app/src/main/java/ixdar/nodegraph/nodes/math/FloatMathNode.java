package ixdar.nodegraph.nodes.math;

import java.util.List;

import ixdar.nodegraph.field.FloatField;

import java.util.Map;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;

import ixdar.nodegraph.field.FieldBroadcast;
/**
 * Element-wise float math operations (subset used by geometry graphs).
 */
@MeshNodeAnnotation(id = "float_math", category = NodeCategory.MATH_LOGIC)
public class FloatMathNode implements MeshNode {
    public static final String ADD = "ADD";
    public static final String SUBTRACT = "SUBTRACT";
    public static final String MULTIPLY = "MULTIPLY";
    public static final String DIVIDE = "DIVIDE";
    public static final String POWER = "POWER";
    public static final String MINIMUM = "MINIMUM";
    public static final String MAXIMUM = "MAXIMUM";
    public static final String ABSOLUTE = "ABSOLUTE";
    public static final String FRACT = "FRACT";
    public static final String SINE = "SINE";
    public static final String COSINE = "COSINE";
    public static final String TANGENT = "TANGENT";
    public static final String SQRT = "SQRT";
    public static final String NEGATE = "NEGATE";
    public static final String MODULO = "MODULO";
    public static final String ATAN2 = "ATAN2";
    public static final ModeConstraint OPERATION_CONSTRAINT = new ModeConstraint(
            ADD,
            List.of(ADD, SUBTRACT, MULTIPLY, DIVIDE, POWER, MINIMUM, MAXIMUM, ABSOLUTE, FRACT, SINE, COSINE, TANGENT,
                    SQRT, NEGATE, MODULO, ATAN2),
            Map.ofEntries(
                    Map.entry("POW", POWER),
                    Map.entry("MIN", MINIMUM),
                    Map.entry("MAX", MAXIMUM),
                    Map.entry("ABS", ABSOLUTE),
                    Map.entry("SIN", SINE),
                    Map.entry("COS", COSINE),
                    Map.entry("TAN", TANGENT)));
    public static final InputPort OPERATION = new InputPort("operation", PortType.STRING, ADD, OPERATION_CONSTRAINT);
    public static final InputPort A = new InputPort("a", PortType.FLOAT, 0.0f, -1000f, 1000f);
    public static final InputPort B = new InputPort("b", PortType.FLOAT, 0.0f, -1000f, 1000f);
    public static final OutputPort RESULT = new OutputPort("result", PortType.FLOAT);

    @Override
    public String description() {
        return "Per-element float math: ADD, SUBTRACT, MULTIPLY, DIVIDE, POWER, MINIMUM, MAXIMUM, ABSOLUTE, FRACT, SINE, COSINE,"
                + " TANGENT, SQRT, NEGATE, MODULO and ATAN2 (angle of the point (b, a)). An unknown operation is a load error.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                OPERATION.name, "Op name: ADD, SUBTRACT, MULTIPLY, DIVIDE (0 when b is 0), POWER, MINIMUM, MAXIMUM, ABSOLUTE, FRACT, SINE,"
                        + " COSINE, TANGENT, SQRT, NEGATE, MODULO (a % b, 0 when b is 0), ATAN2 (radians of the angle of the point (b, a))."
                        + " Aliases POW, MIN, MAX, ABS, SIN, COS, TAN.",
                A.name, "Left operand (scalar or per-vertex FloatField), the only operand of the single-operand ops.",
                B.name, "Right operand. Ignored for single-operand ops (ABSOLUTE, FRACT, SINE, COSINE, TANGENT, SQRT, NEGATE).",
                RESULT.name, "Per-element float."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(OPERATION, A, B);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(RESULT);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        String op = ctx.getInput(OPERATION.name, String.class);
        op = OPERATION_CONSTRAINT.normalize(op);
        Object ao = FieldBroadcast.getInputOrDefault(ctx, A.name, A.defaultValue);
        Object bo = FieldBroadcast.getInputOrDefault(ctx, B.name, B.defaultValue);

        if (ao instanceof FloatField || bo instanceof FloatField) {
            int n = FieldBroadcast.floatFieldLength(ao, bo);
            float[] out = new float[n];
            for (int i = 0; i < n; i++) {
                float a = FieldBroadcast.floatAt(ao, i, 0f);
                float b = FieldBroadcast.floatAt(bo, i, 0f);
                out[i] = evalOp(op, a, b);
            }
            ctx.setOutput(RESULT.name, new FloatField(out));
            return;
        }

        float a = FieldBroadcast.floatScalarOrDefault(ao, 0f);
        float b = FieldBroadcast.floatScalarOrDefault(bo, 0f);
        ctx.setOutput(RESULT.name, evalOp(op, a, b));
    }

    private static float evalOp(String op, float a, float b) {
        return switch (op) {
            case ADD -> a + b;
            case SUBTRACT -> a - b;
            case MULTIPLY -> a * b;
            case DIVIDE -> b == 0f ? 0f : a / b;
            case POWER -> (float) Math.pow(a, b);
            case MINIMUM -> Math.min(a, b);
            case MAXIMUM -> Math.max(a, b);
            case ABSOLUTE -> Math.abs(a);
            case FRACT -> a - (float) Math.floor(a);
            case SINE -> (float) Math.sin(a);
            case COSINE -> (float) Math.cos(a);
            case TANGENT -> (float) Math.tan(a);
            case SQRT -> (float) Math.sqrt(Math.max(0.0, a));
            case NEGATE -> -a;
            case MODULO -> b == 0f ? 0f : a % b;
            case ATAN2 -> (float) Math.atan2(a, b);
            default -> throw new IllegalArgumentException("Unknown float_math operation '" + op + "'");
        };
    }
}
