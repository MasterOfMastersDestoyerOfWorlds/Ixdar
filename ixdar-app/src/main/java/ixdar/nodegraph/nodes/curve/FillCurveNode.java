package ixdar.nodegraph.nodes.curve;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.polygon2d.CurvePlane;
import ixdar.geometry.polygon2d.PolygonRegions;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.geometry.mesh.data.representation.PlanarFaces;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FloatField;

/**
 * Fills closed planar curves with flat faces, holes left open: one face per outline that a corner sees whole, convex faces for
 * outlines with holes or deep notches.
 */
@MeshNodeAnnotation(id = "fill_curve", category = NodeCategory.CURVE_OPERATIONS)
public class FillCurveNode implements MeshNode {
    public static final InputPort CURVES = new InputPort("curves", PortType.GEOMETRY_BUNDLE, null);

    public static final InputPort INSET = new InputPort("inset", PortType.FLOAT, 0f, 0f, 1f);

    public static final OutputPort MESH = new OutputPort("mesh", PortType.GEOMETRY_BUNDLE);

    public static final OutputPort SHAPE_INDEX = new OutputPort("shape_index", PortType.FLOAT);

    @Override
    public List<InputPort> inputs() {
        return List.of(CURVES, INSET);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(MESH, SHAPE_INDEX);
    }

    @Override
    public String description() {
        return "Fills closed planar curves with flat faces, a cap or surface made from an outline: a counter-clockwise curve is a"
                + " shape, a clockwise curve inside it a hole. A shape that one of its corners sees whole becomes one polygon face;"
                + " a shape with holes or deep notches is triangulated and merged into convex faces. Every shape is an island of its own.";
    }

    @Override
    public Map<String, String> socketDocs() {
        Map<String, String> docs = new TreeMap<>();
        docs.put(CURVES.name, "Closed planar curves in one plane: outlines winding counter-clockwise round one side of it, and loops winding the other way inside them as holes, as curve_boolean writes them. The first curve fixes the plane; the side the curves wind counter-clockwise round, summed over all of them, is the side of the faces' right-hand normal.");
        docs.put(INSET.name, "Fraction in 0..1 each shape is pulled toward its centre before filling, one gap round the whole shape however many faces fill it; 0 leaves the outlines as they are.");
        docs.put(MESH.name, "One mesh island per shape, its faces wound the way the outline is, in any plane: the right-hand normal of each face points to the side the outline winds counter-clockwise round, so an outline counter-clockwise seen from +Y gives faces whose right-hand normal is +Y and a clockwise one -Y. A lone clockwise outline still fills, wound as it is. mesh_to_curve BOUNDARY and curve_boolean keep the winding, so faces filled from a mesh's boundary are wound like that mesh and extrude_mesh, solidify_mesh and the viewer treat them the same.");
        docs.put(SHAPE_INDEX.name, "Per-face index of the shape the face fills, counted in the order the outlines come in the input.");
        return docs;
    }

    @Override
    public void evaluate(NodeContext ctx) {
        CurveGeometry curves = CurveGeometry.of(ctx.getInput(CURVES.name, GeometryBundle.class));
        CurvePlane plane = CurvePlane.of(curves);
        if (plane == null) {
            ctx.setOutput(MESH.name, GeometryBundle.empty());
            ctx.setOutput(SHAPE_INDEX.name, new FloatField(new float[0]));
            return;
        }
        float inset = FieldBroadcast.floatScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, INSET.name, INSET.defaultValue), 0f);
        List<List<double[]>> regions = PolygonRegions.group(plane.loops(curves));
        if (inset > 0f) {
            regions = regions.stream().map(loops -> Polygons.shrunk(loops, Math.min(inset, 1f))).toList();
        }
        PlanarFaces faces = new PlanarFaces(plane, regions);
        float[] shape = new float[faces.region.length];
        for (int face = 0; face < shape.length; face++) {
            shape[face] = faces.region[face];
        }
        ctx.setOutput(MESH.name, GeometryBundle.ofMesh(faces.mesh));
        ctx.setOutput(SHAPE_INDEX.name, new FloatField(shape));
    }
}
