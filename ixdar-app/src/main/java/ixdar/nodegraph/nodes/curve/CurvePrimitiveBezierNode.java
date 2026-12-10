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
import ixdar.nodegraph.field.Vector3Value;
import org.joml.Vector3d;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.CurveSegmentsBuilder;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Creates a Bézier curve segment as a polyline.
 * <p>
 * CUBIC mode: standard cubic Bézier from start, handle_start, handle_end, end (4 control points).
 * QUADRATIC mode: quadratic Bézier from start, handle_start (as single control point), end (3 control points).
 * <p>
 * The resolution parameter controls how many line segments approximate the curve.
 */
@MeshNodeAnnotation(id = "curve_bezier", category = NodeCategory.CURVE_OPERATIONS)
public class CurvePrimitiveBezierNode implements MeshNode {
    public static final String CUBIC = "CUBIC";
    public static final String QUADRATIC = "QUADRATIC";
    public static final int DEFAULT_RESOLUTION = 16;
    public static final int MAX_RESOLUTION = 1000;

    public static final Vector3Value ZERO = new Vector3Value(0f, 0f, 0f);
    public static final Vector3Value DEFAULT_END = new Vector3Value(1f, 0f, 0f);
    public static final Vector3Value DEFAULT_HANDLE_START = new Vector3Value(0.33f, 0.33f, 0f);
    public static final Vector3Value DEFAULT_HANDLE_END = new Vector3Value(0.66f, 0.33f, 0f);

    public static final InputPort RESOLUTION = new InputPort("resolution", PortType.INT, 16, 2f, 256f);
    public static final InputPort START = new InputPort("start", PortType.VECTOR3, ZERO);
    public static final InputPort HANDLE_START = new InputPort("handle_start", PortType.VECTOR3, DEFAULT_HANDLE_START);
    public static final InputPort HANDLE_END = new InputPort("handle_end", PortType.VECTOR3, DEFAULT_HANDLE_END);
    public static final InputPort END = new InputPort("end", PortType.VECTOR3, DEFAULT_END);
    public static final InputPort MODE = new InputPort("mode", PortType.STRING, CUBIC,
            new ModeConstraint(CUBIC, List.of(CUBIC, QUADRATIC), Map.of()));
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Creates a cubic or quadratic Bezier curve segment as a polyline from control points, with configurable resolution.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                RESOLUTION.name, "Number of polyline segments. Higher = smoother curve.",
                START.name, "Curve start point (world-space).",
                HANDLE_START.name, "First control handle. For CUBIC, this is the start's outgoing tangent endpoint. For QUADRATIC, the single control point.",
                HANDLE_END.name, "Second control handle. For CUBIC, this is the end's incoming tangent endpoint. Ignored for QUADRATIC.",
                END.name, "Curve end point.",
                MODE.name, "CUBIC (4 control points: start, handle_start, handle_end, end) or QUADRATIC (3 control points: start, handle_start, end).",
                GEOMETRY.name, "Bezier polyline as a geometry bundle."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(RESOLUTION, START, HANDLE_START, HANDLE_END, END, MODE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        int resolution = FieldBroadcast.intAt(
                FieldBroadcast.getInputOrDefault(ctx, RESOLUTION.name, RESOLUTION.defaultValue), 0, DEFAULT_RESOLUTION);
        resolution = Math.max(1, Math.min(MAX_RESOLUTION, resolution));

        Vector3Value p0 = FieldBroadcast.vector3ValueOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, START.name, START.defaultValue), ZERO);
        Vector3Value p1 = FieldBroadcast.vector3ValueOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, HANDLE_START.name, HANDLE_START.defaultValue), DEFAULT_HANDLE_START);
        Vector3Value p2 = FieldBroadcast.vector3ValueOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, HANDLE_END.name, HANDLE_END.defaultValue), DEFAULT_HANDLE_END);
        Vector3Value p3 = FieldBroadcast.vector3ValueOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, END.name, END.defaultValue), DEFAULT_END);

        Object modeObj = FieldBroadcast.getInputOrDefault(ctx, MODE.name, MODE.defaultValue);
        String mode = modeObj instanceof String s ? s : CUBIC;
        boolean quadratic = QUADRATIC.equalsIgnoreCase(mode);

        int numPoints = resolution + 1;
        PackedPoints positions = new PackedPoints(numPoints);

        for (int i = 0; i <= resolution; i++) {
            float t = (float) i / resolution;
            float x, y, z;

            if (quadratic) {
                float u = 1f - t;
                float uu = u * u;
                float tt = t * t;
                float ut2 = 2f * u * t;
                x = uu * p0.x() + ut2 * p1.x() + tt * p3.x();
                y = uu * p0.y() + ut2 * p1.y() + tt * p3.y();
                z = uu * p0.z() + ut2 * p1.z() + tt * p3.z();
            } else {
                float u = 1f - t;
                float uu = u * u;
                float uuu = uu * u;
                float tt = t * t;
                float ttt = tt * t;
                x = uuu * p0.x() + 3f * uu * t * p1.x() + 3f * u * tt * p2.x() + ttt * p3.x();
                y = uuu * p0.y() + 3f * uu * t * p1.y() + 3f * u * tt * p2.y() + ttt * p3.y();
                z = uuu * p0.z() + 3f * uu * t * p1.z() + 3f * u * tt * p2.z() + ttt * p3.z();
            }

            positions.set(i, x, y, z);
        }

        Vector3d start = new Vector3d(p0.x(), p0.y(), p0.z());
        Vector3d firstHandle = new Vector3d(p1.x(), p1.y(), p1.z());
        Vector3d end = new Vector3d(p3.x(), p3.y(), p3.z());
        CurveSegmentsBuilder shape = new CurveSegmentsBuilder();
        if (resolution == 1) {
            shape.line(start, end);
        } else if (quadratic) {
            shape.quadratic(start, firstHandle, end, 1.0);
        } else {
            shape.cubic(start, firstHandle, new Vector3d(p2.x(), p2.y(), p2.z()), end);
        }
        shape.endCurve(false);
        CurveGeometry curve = CurveGeometry.singlePolyline(positions, false, shape.build());
        ctx.setOutput(GEOMETRY.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curve));
    }
}
