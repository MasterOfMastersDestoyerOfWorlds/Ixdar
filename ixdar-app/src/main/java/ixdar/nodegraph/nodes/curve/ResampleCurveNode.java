package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import org.joml.Vector3f;

import ixdar.geometry.mesh.sweep.CurveRibbon;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Value;

/**
 * Resamples every curve: SUBDIVIDE splits segments keeping every point, COUNT places an exact
 * number of evenly spaced points, SPACING an exact arc length apart. A curve with an exact shape is
 * sampled on the shape, not its polyline, and the samples carry no shape.
 */
@MeshNodeAnnotation(id = "resample_curve", category = NodeCategory.CURVE_OPERATIONS)
public class ResampleCurveNode implements MeshNode {
    public static final float DEFAULT_SEGMENT_LENGTH = 0.1f;
    public static final float MIN_LENGTH = 1e-20f;
    public static final String SUBDIVIDE = "SUBDIVIDE";
    public static final String COUNT_MODE = "COUNT";
    public static final String SPACING = "SPACING";
    public static final String AT_FACTOR = "AT_FACTOR";
    public static final String AT_DISTANCE = "AT_DISTANCE";
    public static final InputPort SPLINE = new InputPort("spline", PortType.INT, 0);
    public static final InputPort AT = new InputPort("at", PortType.FLOAT, 0f);
    public static final OutputPort POSITION = new OutputPort("position", PortType.VECTOR3);
    public static final OutputPort TANGENT = new OutputPort("tangent", PortType.VECTOR3);
    public static final OutputPort NORMAL = new OutputPort("normal", PortType.VECTOR3);
    public static final ModeConstraint MODE_CONSTRAINT = new ModeConstraint(
            SUBDIVIDE, List.of(SUBDIVIDE, COUNT_MODE, SPACING, AT_FACTOR, AT_DISTANCE), Map.of());

    public static final InputPort CURVE = new InputPort("curve", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort LENGTH = new InputPort("length", PortType.FLOAT, 0.1f, 0.001f, 100f);
    public static final InputPort MODE = new InputPort("mode", PortType.STRING, SUBDIVIDE, MODE_CONSTRAINT);
    public static final InputPort COUNT = new InputPort("count", PortType.INT, 8, 1f, 100000f);
    public static final OutputPort GEOMETRY_OUT = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Resample curves by subdivision, count or spacing, or sample position, tangent and normal at an arc distance or normalized length along one spline.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                CURVE.name, "Input curve polyline.",
                SPLINE.name, "Zero-based spline index for AT_FACTOR or AT_DISTANCE.",
                AT.name, "AT_FACTOR measures a fraction of a lap, AT_DISTANCE measures world units. Open curves clamp, closed curves wrap.",
                POSITION.name, "Point on the chosen spline in AT_FACTOR and AT_DISTANCE modes.",
                TANGENT.name, "Unit tangent of the moving frame at the sample.",
                NORMAL.name, "Unit normal parallel transported along the spline, matching the side of deform_along_curve.",
                LENGTH.name, "Segment length in SUBDIVIDE mode (smaller = more points; never removes points) and the exact arc-length spacing in SPACING mode, where an open curve ends on its last point after a shorter final gap and a closed curve rounds to the nearest whole number of equal gaps. Unused by COUNT.",
                MODE.name, "SUBDIVIDE (default): split segments, keep every input point. COUNT: `count` evenly spaced points per curve, removing points as needed. SPACING: points `length` apart along the curve, removing points as needed.",
                COUNT.name, "Points per curve in COUNT mode. An open curve keeps its first and last point; a closed curve places `count` points around the loop without repeating the first.",
                GEOMETRY_OUT.name, "Resampled curve polyline (same curves, resampled as MODE says)."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVE, LENGTH, MODE, COUNT, SPLINE, AT);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT, POSITION, TANGENT, NORMAL);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle gb = ctx.getInput(CURVE.name, GeometryBundle.class);
        if (gb == null) {
            ctx.setOutput(GEOMETRY_OUT.name,GeometryBundle.empty());
            return;
        }
        float segLen = FieldBroadcast.floatScalarOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, LENGTH.name, LENGTH.defaultValue),
                DEFAULT_SEGMENT_LENGTH);
        String mode = MODE_CONSTRAINT.normalize(ctx.getInput(MODE.name, String.class));
        if (AT_FACTOR.equals(mode) || AT_DISTANCE.equals(mode)) {
            CurveGeometry curves = CurveGeometry.of(gb);
            int spline = FieldBroadcast.intAt(ctx.getInputValue(SPLINE.name), 0, 0);
            float at = FieldBroadcast.floatAt(ctx.getInputValue(AT.name), 0, 0f);
            if (curves == null || spline < 0 || spline >= curves.curveCount() || !Float.isFinite(at)) {
                throw new IllegalArgumentException("Sampling needs an existing spline and a finite arc coordinate.");
            }
            CurveRibbon ribbon = new CurveRibbon(curves, spline, null);
            double distance = AT_FACTOR.equals(mode) ? at * ribbon.length : at;
            PackedPoints positions = new PackedPoints(1);
            PackedPoints tangents = new PackedPoints(1);
            PackedPoints normals = new PackedPoints(1);
            double[] arcs = {ribbon.closed ? distance : Math.clamp(distance, 0, ribbon.length)};
            ribbon.place(arcs, new float[1], new float[1], positions, tangents, normals);
            Vector3f point = positions.at(0);
            Vector3f tangent = tangents.at(0);
            Vector3f normal = normals.at(0);
            ctx.setOutput(POSITION.name, new Vector3Value(point.x, point.y, point.z));
            ctx.setOutput(TANGENT.name, new Vector3Value(tangent.x, tangent.y, tangent.z));
            ctx.setOutput(NORMAL.name, new Vector3Value(normal.x, normal.y, normal.z));
            ctx.setOutput(GEOMETRY_OUT.name, gb);
            return;
        }
        if (segLen <= MIN_LENGTH && !COUNT_MODE.equals(mode)) {
            ctx.setOutput(GEOMETRY_OUT.name,gb);
            return;
        }

        Object raw = gb.slots().get(CurveGeometry.SLOT);
        if (!(raw instanceof CurveGeometry cg)) {
            ctx.setOutput(GEOMETRY_OUT.name,gb);
            return;
        }

        int count = FieldBroadcast.intScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, COUNT.name, COUNT.defaultValue), 1);
        CurveGeometry resampled;
        if (cg.samplesOnShape()) {
            resampled = cg.sampledOnShape(switch (mode) {
                case COUNT_MODE -> cg.evenArcLengths(Math.max(count, 1));
                case SPACING -> cg.spacedArcLengths(segLen);
                default -> cg.subdividedArcLengths(segLen);
            });
        } else {
            resampled = switch (mode) {
                case COUNT_MODE -> cg.resampled(Math.max(count, 1));
                case SPACING -> cg.resampledBySpacing(segLen);
                default -> cg.subdivided(segLen);
            };
        }
        if (resampled.pointCount() == 0) {
            resampled = CurveGeometry.singlePolyline(new PackedPoints(), false);
        }
        ctx.setOutput(GEOMETRY_OUT.name, gb.withSlot(CurveGeometry.SLOT, resampled));
    }
}
