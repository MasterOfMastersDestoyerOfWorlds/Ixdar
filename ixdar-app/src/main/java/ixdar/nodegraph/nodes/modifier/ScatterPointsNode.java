package ixdar.nodegraph.nodes.modifier;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.scatter.SurfaceScatter;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.IntField;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;

/**
 * Scatters Poisson-disk points over a surface by area and density, for fur, feathers, shrubs and
 * pebbles: the points are what instance_on_points places things on.
 */
@MeshNodeAnnotation(id = "scatter_points", category = NodeCategory.MODIFIERS)
public class ScatterPointsNode implements MeshNode {
    public static final String FACE_INDEX_NAME = "face_index";
    public static final String INDEX_NAME = "index";
    public static final Vector3Value NO_DIRECTION = new Vector3Value(0f, 0f, 0f);

    public static final InputPort SURFACE = new InputPort("surface", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort COUNT = new InputPort("count", PortType.INT, 500, 1f, 1000000f);
    public static final InputPort DENSITY = new InputPort("density", PortType.FLOAT, 1f, 0f, 1000f);
    public static final InputPort DIRECTION = new InputPort("direction", PortType.VECTOR3, NO_DIRECTION);
    public static final InputPort MIN_DISTANCE = new InputPort("min_distance", PortType.FLOAT, 0f, 0f, 1000f);
    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0, 0f, 1000000f);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);
    public static final OutputPort NORMAL = new OutputPort("normal", PortType.VECTOR3);
    public static final OutputPort DIRECTION_OUT = new OutputPort("heading", PortType.VECTOR3);
    public static final OutputPort FACE_INDEX = new OutputPort(FACE_INDEX_NAME, PortType.INT);
    public static final OutputPort INDEX = new OutputPort(INDEX_NAME, PortType.INT);

    @Override
    public List<InputPort> inputs() {
        return List.of(SURFACE, COUNT, DENSITY, DIRECTION, MIN_DISTANCE, SEED);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY, NORMAL, DIRECTION_OUT, FACE_INDEX, INDEX);
    }

    @Override
    public String description() {
        return "Scatters points over a mesh surface at random, evenly spaced (Poisson-disk), in proportion to surface area times a density field; each point carries its surface normal, a growth direction along the surface, its face and its index. Scatter fur, hair, feathers, scales, shrubs, grass or rocks: place copies on the points with instance_on_points.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.ofEntries(
                Map.entry(SURFACE.name, "Mesh the points are scattered over."),
                Map.entry(COUNT.name, "Points wanted. Fewer are made when `min_distance` leaves no room for more."),
                Map.entry(DENSITY.name, "Relative density: a number, or a float field with one element per vertex of `surface` (name `surface` as the geometry port of the field nodes). Points are drawn in proportion to area times density."),
                Map.entry(DIRECTION.name, "Growth direction: a vector or a Vector3 field with one element per vertex of `surface`, interpolated across faces, then projected onto the surface plane at each point. <0,0,0> (default) gives a fixed direction along the surface."),
                Map.entry(MIN_DISTANCE.name, "Closest two points may lie (Poisson-disk). 0 derives it from the surface area and `count`."),
                Map.entry(SEED.name, "Same seed, same points."),
                Map.entry(GEOMETRY.name, "The points as single-point curves, with point attributes `face_index` and `index`; name this as the points of instance_on_points and as the `geometry` port of the fields built over them."),
                Map.entry(NORMAL.name, "Vector3 field, one unit surface normal per point."),
                Map.entry(DIRECTION_OUT.name, "Vector3 field, one unit vector per point: the input `direction` projected onto the surface plane there (for align_rotation_to_vector, with `normal` as its reference)."),
                Map.entry(FACE_INDEX.name, "Int field, the index in the surface's face order of the face each point lies on."),
                Map.entry(INDEX.name, "Int field, 0 to n-1 in the order the points were drawn; the same seed and count give the same index to the same point.")
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle input = ctx.getInput(SURFACE.name, GeometryBundle.class);
        MeshTopology surface = input == null ? null : input.mesh();
        if (surface == null || surface.vertexCount() == 0 || surface.faceCount() == 0) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }
        SurfaceScatter scatter = new SurfaceScatter();
        scatter.surface = surface;
        Object densityInput = FieldBroadcast.getInputOrDefault(ctx, DENSITY.name, DENSITY.defaultValue);
        Object directionInput = FieldBroadcast.getInputOrDefault(ctx, DIRECTION.name, DIRECTION.defaultValue);
        int vertices = surface.vertexCount();
        if (densityInput instanceof FloatField densityField && densityField.length() != vertices
                || directionInput instanceof Vector3Field directionField && directionField.length() != vertices) {
            ctx.reportFailure("scatter_points: a density or direction field does not have one element per vertex of"
                    + " the surface (" + vertices + "). A field is over whatever mesh was declared before it: give the"
                    + " field node a geometry port naming the surface.");
            return;
        }
        if (densityInput instanceof FloatField field) {
            scatter.density = field.data();
        } else {
            scatter.density = new float[vertices];
            Arrays.fill(scatter.density, FieldBroadcast.floatAt(densityInput, 0, 1f));
        }
        if (directionInput instanceof Vector3Field field) {
            scatter.direction = field.points();
        } else if (directionInput instanceof Vector3Value constant
                && (constant.x() != 0f || constant.y() != 0f || constant.z() != 0f)) {
            scatter.direction = new PackedPoints(vertices);
            for (int vertex = 0; vertex < vertices; vertex++) {
                scatter.direction.set(vertex, constant.x(), constant.y(), constant.z());
            }
        }
        scatter.count = FieldBroadcast.numberInput(ctx, COUNT).intValue();
        scatter.minDistance = FieldBroadcast.numberInput(ctx, MIN_DISTANCE).floatValue();
        scatter.seed = FieldBroadcast.numberInput(ctx, SEED).intValue();
        scatter.scatter();
        int points = scatter.positions.size();
        int[] offsets = new int[points + 1];
        int[] index = new int[points];
        float[] faceAttribute = new float[points];
        float[] indexAttribute = new float[points];
        for (int point = 0; point < points; point++) {
            offsets[point + 1] = point + 1;
            index[point] = point;
            faceAttribute[point] = scatter.faceIndices[point];
            indexAttribute[point] = point;
        }
        ctx.setOutput(GEOMETRY.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT,
                new CurveGeometry(scatter.positions, offsets, new boolean[points],
                        Map.of(FACE_INDEX_NAME, faceAttribute, INDEX_NAME, indexAttribute), Map.of())));
        ctx.setOutput(NORMAL.name, new Vector3Field(scatter.normals));
        ctx.setOutput(DIRECTION_OUT.name, new Vector3Field(scatter.directions));
        ctx.setOutput(FACE_INDEX.name, new IntField(scatter.faceIndices));
        ctx.setOutput(INDEX.name, new IntField(index));
    }
}
