package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.FloatCurveKernel;

/** Resolve dimensionless station spacing and scalar laws before assembling a profile network. */
@MeshNodeAnnotation(id = "profile_span", category = NodeCategory.CURVE_OPERATIONS)
public final class ProfileSpanNode implements MeshNode {
    public static final String SECTION = "section";
    public static final String SILHOUETTE = "silhouette";
    public static final String RADIAL = "radial";
    public static final InputPort MODE = new InputPort("mode", PortType.STRING, SECTION);
    public static final InputPort GAPS = new InputPort("gaps", PortType.STRING, "");
    public static final InputPort TURN = new InputPort("turn", PortType.INT, 0);
    public static final InputPort SHAPE = new InputPort("shape", PortType.CLOSURE, null);
    public static final InputPort RISE = new InputPort("rise", PortType.CLOSURE, null);
    public static final InputPort ASPECT = new InputPort("aspect", PortType.CLOSURE, null);
    public static final InputPort GAIN = new InputPort("gain", PortType.FLOAT, 1f);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Resolve profile landmarks from interval ratios and normalized float curves. Section and silhouette curves use station order, radial curves use cumulative spacing.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                MODE.name, "section, silhouette or radial.",
                GAPS.name, "Positive relative weights between successive stations.",
                TURN.name, "Section station at maximum width, counted from zero.",
                SHAPE.name, "Normalized depth magnitude, silhouette half width or radial radius.",
                RISE.name, "Normalized section lift, silhouette depth or radial reach.",
                ASPECT.name, "Optional vertical radius for a radial profile. Defaults to shape.",
                GAIN.name, "Lift or reach ratio. For silhouettes, height of the complete span.",
                GEOMETRY.name, "A span for profile_network or merge_curves.");
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(MODE, GAPS, TURN, SHAPE, RISE, ASPECT, GAIN);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        String mode = (String) FieldBroadcast.getInputOrDefault(ctx, MODE.name, SECTION);
        String[] weights = ctx.getInput(GAPS.name, String.class).strip().split("\\s+");
        int turn = FieldBroadcast.intAt(ctx.getInput(TURN.name, Object.class), 0, 0);
        float gain = FieldBroadcast.floatAt(ctx.getInput(GAIN.name, Object.class), 0, 1f);
        FloatCurveKernel shape = ctx.getInput(SHAPE.name, FloatCurveKernel.class);
        FloatCurveKernel rise = ctx.getInput(RISE.name, FloatCurveKernel.class);
        FloatCurveKernel aspect = ctx.getInput(ASPECT.name, FloatCurveKernel.class);
        if (shape == null || !Float.isFinite(gain) || (SECTION.equals(mode) && (turn <= 0 || turn >= weights.length))) {
            throw new IllegalArgumentException("Provide a shape curve, finite gain and an interior turn for sections");
        }
        double[] station = new double[weights.length + 1];
        for (int i = 0; i < weights.length; i++) {
            double step = Double.parseDouble(weights[i]);
            station[i + 1] = station[i] + step;
            if (!Double.isFinite(station[i + 1]) || station[i + 1] <= station[i]) {
                throw new IllegalArgumentException("Span gaps must have finite positive weights");
            }
        }
        double total = station[weights.length];
        PackedPoints points = new PackedPoints();
        for (int i = 0; i < station.length; i++) {
            float fraction = (float) (station[i] / total);
            float t = RADIAL.equals(mode) ? fraction : (float) i / weights.length;
            float width = shape.evaluate(t);
            float height = rise == null ? 0 : rise.evaluate(t);
            float vertical = aspect == null ? width : aspect.evaluate(t);
            if (!(width >= 0 && width <= 1 && height >= 0 && height <= 1 && vertical >= 0 && vertical <= 1)) {
                throw new IllegalArgumentException("Profile functions must be normalized");
            }
            switch (mode) {
                case SECTION -> {
                    double ratio = i <= turn ? station[i] / station[turn] : (total - station[i]) / (total - station[turn]);
                    points.append((float) ratio, gain * height, i > turn ? -width : width);
                }
                case SILHOUETTE -> points.append(gain * width, gain * fraction, gain * height);
                case RADIAL -> points.append(width, vertical, gain * height);
                default -> throw new IllegalArgumentException("Unknown profile span mode " + mode);
            }
        }
        ctx.setOutput(GEOMETRY.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.singlePolyline(points, false)));
    }
}
