package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import org.joml.Vector3d;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.bundle.CurveArc;
import ixdar.geometry.mesh.data.bundle.CurveSegmentsBuilder;

/**
 * Circle curve primitive: a closed circle in the XZ plane, an arc of it between two angles, or an
 * arc through three points in any plane, every point exactly on its circle.
 */
@MeshNodeAnnotation(id = "circle_curve", category = NodeCategory.CURVE_OPERATIONS)
public class CircleCurveNode implements MeshNode {
    public static final String ANGLES = "ANGLES";
    public static final String THREE_POINTS = "THREE_POINTS";
    public static final float DEFAULT_RADIUS = 0.1f;
    public static final int DEFAULT_RESOLUTION = 32;
    public static final int MIN_RESOLUTION = 3;
    public static final float FULL_TURN_DEGREES = 360f;

    public static final Vector3Value DEFAULT_START = new Vector3Value(1f, 0f, 0f);
    public static final Vector3Value DEFAULT_MIDDLE = new Vector3Value(0f, 1f, 0f);
    public static final Vector3Value DEFAULT_END = new Vector3Value(-1f, 0f, 0f);
    public static final Vector3Value ORIGIN = new Vector3Value(0.0f, 0.0f, 0.0f);

    public static final InputPort RADIUS = new InputPort("radius", PortType.FLOAT, 0.1f, 0.001f, 100f);
    public static final InputPort RESOLUTION = new InputPort("resolution", PortType.INT, 32, 2f, 256f);
    public static final InputPort CENTER = new InputPort("center", PortType.VECTOR3, ORIGIN);
    public static final InputPort MODE = new InputPort("mode", PortType.STRING, ANGLES,
            new ModeConstraint(ANGLES, List.of(ANGLES, THREE_POINTS), Map.of()));
    public static final InputPort START_ANGLE = new InputPort("start_angle", PortType.FLOAT, 0.0f, -720f, 720f);
    public static final InputPort END_ANGLE = new InputPort("end_angle", PortType.FLOAT, FULL_TURN_DEGREES, -720f,
            720f);
    public static final InputPort START = new InputPort("start", PortType.VECTOR3, DEFAULT_START);
    public static final InputPort MIDDLE = new InputPort("middle", PortType.VECTOR3, DEFAULT_MIDDLE);
    public static final InputPort END = new InputPort("end", PortType.VECTOR3, DEFAULT_END);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    private static final Vector3d XZ_PLANE_NORMAL = new Vector3d(0.0, -1.0, 0.0);

    @Override
    public String description() {
        return "Generates a circular polyline: by default a closed circle in the XZ plane with configurable radius,"
                + " resolution and center; with start and end angles an open arc of it (a circle segment, a round"
                + " curve); in THREE_POINTS mode an exact arc through three points in any plane.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.ofEntries(
                Map.entry(RADIUS.name, "Distance from center to each polyline vertex in ANGLES mode. The circle has diameter 2r in the XZ plane (extent 2r on those axes)."),
                Map.entry(RESOLUTION.name, "Number of segments. 3 = triangle; 32 = near-circle; 128 = very smooth."),
                Map.entry(CENTER.name, "World-space position of the circle's center in ANGLES mode."),
                Map.entry(MODE.name, "ANGLES (default: center, radius, start_angle, end_angle) or THREE_POINTS (start,"
                        + " middle, end; radius and center are then fixed by the points)."),
                Map.entry(START_ANGLE.name, "Where the arc starts, in degrees from +X toward +Z, ANGLES mode."),
                Map.entry(END_ANGLE.name, "Where the arc ends, in degrees; below start_angle it turns the other way."
                        + " A sweep of 360 or more (the default) is the full closed circle."),
                Map.entry(START.name, "First point of the arc in THREE_POINTS mode."),
                Map.entry(MIDDLE.name, "A point the arc passes through between its ends, THREE_POINTS mode; it fixes"
                        + " the plane and which way round the arc goes."),
                Map.entry(END.name, "Last point of the arc in THREE_POINTS mode."),
                Map.entry(GEOMETRY.name, "Curve geometry bundle: closed for a full circle, open for an arc."));
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(RADIUS, RESOLUTION, CENTER, MODE, START_ANGLE, END_ANGLE, START, MIDDLE, END);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        Number resolutionInput = ctx.getInput(RESOLUTION.name, Number.class);
        int resolution = resolutionInput == null ? DEFAULT_RESOLUTION : Math.max(MIN_RESOLUTION, resolutionInput.intValue());
        Object modeInput = FieldBroadcast.getInputOrDefault(ctx, MODE.name, MODE.defaultValue);

        CurveArc arc;
        boolean closed = false;
        if (modeInput instanceof String mode && THREE_POINTS.equals(mode.toUpperCase())) {
            arc = CurveArc.throughThreePoints(vector(ctx, START, DEFAULT_START), vector(ctx, MIDDLE, DEFAULT_MIDDLE),
                    vector(ctx, END, DEFAULT_END));
        } else {
            Number radiusInput = ctx.getInput(RADIUS.name, Number.class);
            double radius = radiusInput == null ? DEFAULT_RADIUS : radiusInput.doubleValue();
            double startAngle = FieldBroadcast.numberInput(ctx, START_ANGLE).doubleValue();
            double sweepDegrees = FieldBroadcast.numberInput(ctx, END_ANGLE).doubleValue() - startAngle;
            closed = Math.abs(sweepDegrees) >= FULL_TURN_DEGREES;
            arc = CurveArc.fromAngles(vector(ctx, CENTER, ORIGIN), radius, Math.toRadians(startAngle),
                    closed ? Math.copySign(2.0 * Math.PI, sweepDegrees) : Math.toRadians(sweepDegrees),
                    XZ_PLANE_NORMAL);
        }
        PackedPoints positions = arc.sample(resolution);
        if (closed) {
            positions = positions.slice(0, resolution);
        }
        CurveSegmentsBuilder shape = new CurveSegmentsBuilder();
        arc.appendTo(shape);
        shape.endCurve(closed);

        CurveGeometry curve = CurveGeometry.singlePolyline(positions, closed, shape.build());
        GeometryBundle curveBundle = GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curve);

        ctx.setOutput(GEOMETRY.name, curveBundle);
    }

    private static Vector3d vector(NodeContext ctx, InputPort port, Vector3Value fallback) {
        Vector3Value value = FieldBroadcast.vector3ValueOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, port.name, port.defaultValue), fallback);
        return new Vector3d(value.x(), value.y(), value.z());
    }
}
