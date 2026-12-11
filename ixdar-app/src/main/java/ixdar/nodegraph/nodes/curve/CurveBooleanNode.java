package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.polygon2d.CurvePlane;
import ixdar.geometry.polygon2d.PolygonBoolean;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.geometry.polygon2d.SmallFaces;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Clips closed planar curves against other closed planar curves: the overlap, the union or the difference, as closed curves with
 * clockwise loops for holes.
 */
@MeshNodeAnnotation(id = "curve_boolean", category = NodeCategory.CURVE_OPERATIONS)
public class CurveBooleanNode implements MeshNode {
    public static final String INTERSECTION = "INTERSECTION";

    public static final String UNION = "UNION";

    public static final String DIFFERENCE = "DIFFERENCE";

    public static final InputPort A = new InputPort("a", PortType.GEOMETRY_BUNDLE, null);

    public static final InputPort B = new InputPort("b", PortType.GEOMETRY_BUNDLE, null);

    public static final InputPort OPERATION = new InputPort("operation", PortType.STRING, INTERSECTION,
            new ModeConstraint(INTERSECTION, List.of(INTERSECTION, UNION, DIFFERENCE), Map.of()));

    public static final InputPort MIN_WIDTH = new InputPort("min_width", PortType.FLOAT, 0f, 0f, 100f);

    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(A, B, OPERATION, MIN_WIDTH);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public String description() {
        return "2D boolean of closed planar curves, polygon clipping: clips every closed curve of a to the area of the curves of b"
                + " (INTERSECTION), cuts that area out of it (DIFFERENCE, a cut-out or subtraction that leaves clockwise hole loops),"
                + " or merges everything into one outline (UNION). Use it to trim shapes to an outline, cut openings out of a wall"
                + " region, or join overlapping outlines. With min_width, result pieces thinner than it are merged into a neighbour, cleaning"
                + " the slivers a cut leaves in a tiling.";
    }

    @Override
    public Map<String, String> socketDocs() {
        Map<String, String> docs = new TreeMap<>();
        docs.put(A.name, "Closed planar curves, each a shape of its own and clipped on its own (a clockwise loop inside a counter-clockwise one is its hole, a lone clockwise one is read counter-clockwise). Its first curve fixes the plane, and the side the curves wind counter-clockwise round is the side the result winds round.");
        docs.put(B.name, "Closed planar curves in the same plane; overlapping ones count as one area, and a clockwise loop inside a counter-clockwise one is a hole in it. The tool the shapes of a are clipped by.");
        docs.put(OPERATION.name, "INTERSECTION keeps the part of each a-shape inside b; DIFFERENCE keeps the part outside b, with a hole loop"
                + " where b lies inside a shape; UNION merges all curves of a and b into outlines and ignores which input they came from.");
        docs.put(MIN_WIDTH.name, "A result piece (an outline without holes) thinner than this, across its narrowest direction, is merged into the"
                + " piece it shares the longest boundary with; one touching no other piece stays, and one with holes is never merged away."
                + " 0 turns the cleanup off.");
        docs.put(GEOMETRY.name, "The resulting closed curves: outlines winding counter-clockwise round the same side as the a curves did (right-hand rule, in any plane), and clockwise holes; a shape that nothing is left of gives no curve.");
        return docs;
    }

    @Override
    public void evaluate(NodeContext ctx) {
        CurveGeometry shapes = CurveGeometry.of(ctx.getInput(A.name, GeometryBundle.class));
        CurveGeometry cutters = CurveGeometry.of(ctx.getInput(B.name, GeometryBundle.class));
        CurvePlane plane = CurvePlane.of(shapes);
        if (plane == null) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }
        List<List<double[]>> subjects = Polygons.regions(plane.loops(shapes));
        List<List<double[]>> tools = cutters == null ? new ArrayList<>() : Polygons.regions(plane.loops(cutters));
        Object modeInput = FieldBroadcast.getInputOrDefault(ctx, OPERATION.name, OPERATION.defaultValue);
        String operation = modeInput instanceof String text ? text.toUpperCase() : INTERSECTION;
        boolean union = UNION.equals(operation);
        if (union) {
            tools.addAll(subjects);
        }
        List<double[]> result = new ArrayList<>(union ? PolygonBoolean.unionAll(tools) : List.of());
        int[][] reaching = Polygons.overlapping(Polygons.regionBounds(tools), Polygons.regionBounds(union ? List.of() : subjects));
        for (int subject = 0; subject < reaching.length; subject++) {
            List<List<double[]>> nearby = new ArrayList<>();
            for (int tool : reaching[subject]) {
                nearby.add(tools.get(tool));
            }
            List<double[]> area = nearby.size() > 1 ? PolygonBoolean.unionAll(nearby) : nearby.isEmpty() ? List.of() : nearby.get(0);
            result.addAll(INTERSECTION.equals(operation) ? PolygonBoolean.intersection(subjects.get(subject), area)
                    : PolygonBoolean.difference(subjects.get(subject), area));
        }
        double minWidth = FieldBroadcast.floatScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, MIN_WIDTH.name, MIN_WIDTH.defaultValue), 0f);
        ctx.setOutput(GEOMETRY.name, plane.bundle(minWidth > 0 ? SmallFaces.merge(result, minWidth) : result));
    }
}
