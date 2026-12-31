package ixdar.nodegraph.nodes.curve;

import java.util.List;

import ixdar.nodegraph.api.InputPort;

import java.util.Map;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FloatCurveKernel;

/**
 * Builds a float curve closure from comma-separated control points: {@code "x0,y0,x1,y1,..."}.
 * <p>
 * Same “user-editable input” family as {@code input_float} / {@code input_int} / {@code input_boolean}:
 * {@link ixdar.nodegraph.optimize.InputParameterDescriptor} lists {@code float_curve} nodes as
 * {@link ixdar.nodegraph.optimize.InputParameterDescriptor.InputParameterKind#CURVE} parameters for UI panels.
 */
@MeshNodeAnnotation(id = "float_curve", category = NodeCategory.CURVE_OPERATIONS)
public class FloatCurveNode implements MeshNode {
    public static final String STR_0_0_1_1 = "0,0,1,1";
    public static final InputPort POINTS = new InputPort("points", PortType.STRING, STR_0_0_1_1);
    public static final InputPort VALUES = new InputPort("values", PortType.STRING, "");
    public static final OutputPort CLOSURE = new OutputPort("closure", PortType.CLOSURE);

    @Override
    public String description() {
        return "Builds a float curve closure from comma-separated x,y control point pairs for use as an editable input parameter.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                POINTS.name, "Comma-separated x,y pairs: 'x0,y0,x1,y1,...'. Linear interpolation between points; clamped outside.",
                VALUES.name, "Optional space-separated scalar samples at equal intervals from zero to one. Replaces the default points.",
                CLOSURE.name, "Float closure that can be sampled by evaluate_closure at any input x."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(POINTS, VALUES);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(CLOSURE);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        String raw = ctx.getInput(POINTS.name, String.class);
        String values = ctx.getInput(VALUES.name, String.class);
        if (values != null && !values.isBlank()) {
            if (raw != null && !raw.isBlank() && !raw.equals(STR_0_0_1_1)) {
                throw new IllegalArgumentException("Choose either sampled values or explicit float curve points");
            }
            String[] tokens = values.strip().split("\\s+");
            float[] factors = new float[tokens.length];
            float[] samples = new float[tokens.length];
            for (int i = 0; i < tokens.length; i++) {
                factors[i] = i / (float) (tokens.length - 1);
                samples[i] = Float.parseFloat(tokens[i]);
            }
            ctx.setOutput(CLOSURE.name, new FloatCurveKernel(factors, samples));
            return;
        }
        if (raw == null || raw.isBlank()) {
            raw = STR_0_0_1_1;
        }
        FloatCurveKernel kernel = FloatCurveKernel.fromCommaSeparatedPairs(raw);
        ctx.setOutput(CLOSURE.name, kernel);
    }
}
