package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.polygon2d.CurvePlane;
import ixdar.geometry.polygon2d.PolygonOffset;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Offsets closed planar curves, holes included, by a distance outward or inward, as closed curves: a border, margin, gem seat,
 * rim or strap width round an outline.
 */
@MeshNodeAnnotation(id = "offset_curve", category = NodeCategory.CURVE_OPERATIONS)
public class OffsetCurveNode implements MeshNode {
    public static final String ROUND = "ROUND";

    public static final String MITRE = "MITRE";

    public static final InputPort CURVES = new InputPort("curves", PortType.GEOMETRY_BUNDLE, null);

    public static final InputPort DISTANCE = new InputPort("distance", PortType.FLOAT, 0.1f, -100f, 100f);

    public static final InputPort JOIN = new InputPort("join", PortType.STRING, ROUND,
            new ModeConstraint(ROUND, List.of(ROUND, MITRE), Map.of()));

    public static final InputPort MITRE_LIMIT = new InputPort("mitre_limit", PortType.FLOAT, 2f, 1f, 100f);

    public static final InputPort ARC_RESOLUTION = new InputPort("arc_resolution", PortType.INT, 8, 1f, 64f);

    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVES, DISTANCE, JOIN, MITRE_LIMIT, ARC_RESOLUTION);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public String description() {
        return "Offsets closed planar curves by a distance, a parallel curve, outline offset, buffer, inset, outset, grow or shrink:"
                + " every edge moves sideways, corners are joined round or mitred and the self-intersections that leaves are removed."
                + " Use it for a border, margin, gem seat, rim, or strap width round an outline. Holes move the other way, so growing"
                + " a shape shrinks the holes in it, and a hole that closes or a shape that vanishes leaves no curve.";
    }

    @Override
    public Map<String, String> socketDocs() {
        Map<String, String> docs = new TreeMap<>();
        docs.put(CURVES.name, "Closed planar curves in one plane, as fill_curve and curve_boolean read them. A curve inside an odd number of others"
                + " is a hole, whichever way it winds.");
        docs.put(DISTANCE.name, "Distance each edge moves, in the curves' units: positive grows shapes (outward), negative shrinks them (inward);"
                + " 0 gives the curves back, tidied.");
        docs.put(JOIN.name, "ROUND joins the offset edges of a corner that opens up with an arc about the corner; MITRE extends them to"
                + " meet at a point, bevelled when that point is further than mitre_limit.");
        docs.put(MITRE_LIMIT.name, "Longest mitre point kept, as a multiple of the distance (the SVG and Clipper convention, 2 by default);"
                + " a sharper corner is bevelled. Only used by MITRE.");
        docs.put(ARC_RESOLUTION.name, "Straight segments in an arc of a quarter turn. Only used by ROUND.");
        docs.put(GEOMETRY.name, "The offset closed curves: outlines winding counter-clockwise round the same side as the input curves did (right-hand rule, in any plane) and clockwise holes, never crossing themselves.");
        return docs;
    }

    @Override
    public void evaluate(NodeContext ctx) {
        CurveGeometry curves = CurveGeometry.of(ctx.getInput(CURVES.name, GeometryBundle.class));
        CurvePlane plane = CurvePlane.of(curves);
        if (plane == null) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }
        double distance = FieldBroadcast.floatScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, DISTANCE.name, DISTANCE.defaultValue), 0f);
        double mitreLimit = FieldBroadcast.floatScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, MITRE_LIMIT.name, MITRE_LIMIT.defaultValue),
                2f);
        Number arcInput = ctx.getInput(ARC_RESOLUTION.name, Number.class);
        int quarterSegments = Math.max(1, arcInput == null ? (Integer) ARC_RESOLUTION.defaultValue : arcInput.intValue());
        Object joinInput = FieldBroadcast.getInputOrDefault(ctx, JOIN.name, JOIN.defaultValue);
        boolean round = !(joinInput instanceof String text && MITRE.equalsIgnoreCase(text));
        ctx.setOutput(GEOMETRY.name, plane.bundle(PolygonOffset.offset(plane.loops(curves), distance, round, mitreLimit, quarterSegments)));
    }
}
