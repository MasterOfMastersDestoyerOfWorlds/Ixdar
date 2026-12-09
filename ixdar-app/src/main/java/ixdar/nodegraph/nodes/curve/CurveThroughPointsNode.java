package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.curve.CatmullRomSpline;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.GeometryBundles;
import ixdar.geometry.mesh.data.paths.spline.SurfaceWaypoints;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Makes a smooth curve that passes through an ordered list of 3D points, from literal points or
 * from the points of an existing geometry.
 */
@MeshNodeAnnotation(id = "curve_through_points", category = NodeCategory.CURVE_OPERATIONS)
public class CurveThroughPointsNode implements MeshNode {
    public static final int DEFAULT_RESOLUTION = 16;
    public static final int MAX_RESOLUTION = 1000;

    public static final InputPort POINTS = new InputPort("points", PortType.STRING, "");
    public static final InputPort SOURCE = new InputPort("source", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort CLOSED = new InputPort("closed", PortType.BOOLEAN, false);
    public static final InputPort RESOLUTION = new InputPort("resolution", PortType.INT, DEFAULT_RESOLUTION, 1f,
            (float) MAX_RESOLUTION);
    public static final OutputPort CURVE = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public String description() {
        return "Makes a smooth open or closed curve (spline, interpolating curve) that passes through every one of an ordered "
                + "list of 3D points, written as literal points or taken in order from a geometry; a centripetal "
                + "Catmull-Rom spline, so it is a sweep path for curve_to_mesh.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                POINTS.name, "The points to pass through as \"x,y,z; x,y,z; ...\", in order. Used when no geometry is connected.",
                SOURCE.name, "A geometry whose points are passed through in order: its first curve's points, or its mesh vertices in index order when it has no curve. Replaces points.",
                CLOSED.name, "Join the last point back to the first with a smooth span, making a loop with no corner at the join.",
                RESOLUTION.name, "Polyline segments per span between two consecutive points; higher is smoother.",
                CURVE.name, "The curve as a polyline: every input point exactly, smooth tangent at each; repeated points are dropped, one point gives a single-point curve, none gives an empty geometry."
        );
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(POINTS, SOURCE, CLOSED, RESOLUTION);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(CURVE);
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle source = ctx.getInput(SOURCE.name, GeometryBundle.class);
        PackedPoints through;
        CurveGeometry sourceCurves = CurveGeometry.of(source);
        MeshTopology sourceMesh = GeometryBundles.meshPart(source);
        if (sourceCurves != null && sourceCurves.curveCount() > 0) {
            through = sourceCurves.curvePositions(0);
        } else if (sourceMesh != null) {
            through = new PackedPoints();
            for (int vertex = 0; vertex < sourceMesh.vertexCount(); vertex++) {
                through.append(sourceMesh.vertexPosition(sourceMesh.vertexIdAt(vertex)));
            }
        } else {
            through = SurfaceWaypoints.parse(ctx.getInput(POINTS.name, String.class));
        }
        boolean closed = Boolean.TRUE.equals(ctx.getInput(CLOSED.name, Boolean.class));
        int resolution = FieldBroadcast.intAt(
                FieldBroadcast.getInputOrDefault(ctx, RESOLUTION.name, RESOLUTION.defaultValue), 0, DEFAULT_RESOLUTION);
        resolution = Math.max(1, Math.min(MAX_RESOLUTION, resolution));

        CatmullRomSpline spline = new CatmullRomSpline(through, closed);
        if (spline.pointCount() == 0) {
            ctx.setOutput(CURVE.name, GeometryBundle.empty());
            return;
        }
        boolean loop = closed && spline.pointCount() > 1;
        CurveGeometry curve = CurveGeometry.singlePolyline(spline.sample(resolution), loop);
        ctx.setOutput(CURVE.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curve));
    }
}
