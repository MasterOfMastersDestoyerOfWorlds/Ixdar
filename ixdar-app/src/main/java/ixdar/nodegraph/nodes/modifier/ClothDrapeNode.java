package ixdar.nodegraph.nodes.modifier;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.ops.ClothDrape;
import ixdar.geometry.mesh.data.ops.MeshVertexOffset;
import ixdar.geometry.mesh.data.ops.SeamPairs;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

@MeshNodeAnnotation(id = "cloth_drape", category = NodeCategory.MODIFIERS)
public class ClothDrapeNode implements MeshNode {
    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort BODY = new InputPort("body", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort PINNED = new InputPort("pinned", PortType.BOOLEAN, false);
    public static final InputPort GRAVITY = new InputPort("gravity", PortType.FLOAT, 9.8f, 0f, 100f);
    public static final InputPort FRAMES = new InputPort("frames", PortType.INT, 60, 1f, 2000f);
    public static final InputPort ITERATIONS = new InputPort("iterations", PortType.INT, 8, 1f, 100f);
    public static final InputPort STRETCH = new InputPort("stretch", PortType.FLOAT, 1f, 0f, 1f);
    public static final InputPort BEND = new InputPort("bend", PortType.FLOAT, 0.2f, 0f, 1f);
    public static final InputPort OFFSET = new InputPort("offset", PortType.FLOAT, 0.01f, 0f, 1f);
    public static final InputPort FRICTION = new InputPort("friction", PortType.FLOAT, 0.3f, 0f, 1f);
    public static final InputPort DAMPING = new InputPort("damping", PortType.FLOAT, 0.05f, 0f, 1f);
    public static final InputPort SELF_DISTANCE = new InputPort("self_distance", PortType.FLOAT, 0f, 0f, 0.5f);
    public static final InputPort TRIANGLE_COLLISION = new InputPort("triangle_collision", PortType.BOOLEAN, true);
    public static final InputPort SEAM = new InputPort("seam", PortType.BOOLEAN, false);
    public static final InputPort SEAM_GROUP = new InputPort("seam_group", PortType.FLOAT, 0f);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, BODY, PINNED, GRAVITY, FRAMES, ITERATIONS, STRETCH, BEND, OFFSET, FRICTION, DAMPING,
                SELF_DISTANCE, TRIANGLE_COLLISION, SEAM, SEAM_GROUP);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Lets a sheet fall under gravity from its pinned vertices and settle against a body: edge and"
                + " diagonal lengths are kept, the body is not entered, and with `self_distance` above 0 its vertices"
                + " keep that far from each other's. One settle, no time output.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.ofEntries(
                Map.entry(GEOMETRY.name, "Input/output. The sheet at rest; topology is kept and every edge length is"
                        + " the length the stretch constraint holds."),
                Map.entry(BODY.name, "The surface the sheet may not enter, wound outward; empty means no collider."),
                Map.entry(PINNED.name, "BOOLEAN field: vertices where it is true never move, such as a collar."),
                Map.entry(GRAVITY.name, "Downward acceleration along -Y, in units per second squared; a frame is 1/30 s."),
                Map.entry(FRAMES.name, "Frames simulated; more frames let the sheet settle further."),
                Map.entry(ITERATIONS.name, "Constraint passes per frame; more makes the sheet stiffer and slower."),
                Map.entry(STRETCH.name, "0..1 share of each edge or diagonal error removed per pass."),
                Map.entry(BEND.name, "0..1 share of the error removed per pass from the distance between the far corners of two"
                        + " neighbouring triangles: higher keeps the sheet's shape and stops mesh-scale creases."),
                Map.entry(OFFSET.name, "Clearance kept from the body surface; points inside the body are pushed out."),
                Map.entry(FRICTION.name, "0..1 share of sliding along the body removed on contact."),
                Map.entry(DAMPING.name, "0..1 share of velocity lost each frame."),
                Map.entry(SELF_DISTANCE.name, "Least distance between vertices of different parts of the sheet, so folds"
                        + " do not pass through each other; 0 is off. Keep it under the vertex spacing."),
                Map.entry(TRIANGLE_COLLISION.name, "Also push out the cloth between its vertices: a body point inside a"
                        + " cloth triangle and a cloth edge cutting a body triangle. Off checks the vertices alone."),
                Map.entry(SEAM.name, "BOOLEAN field: boundary vertices to sew. A run of them (a loop or an open edge)"
                        + " is stitched to the nearest run on another piece of the sheet, vertex to the vertex at the same"
                        + " share of its length (zero rest length stitch), so seams of different lengths gather. Paired"
                        + " vertices end at one position, for merge_by_distance to weld."),
                Map.entry(SEAM_GROUP.name, "FLOAT field rounded to a seam number: boundary vertices to sew, 0 for none. The runs"
                        + " numbered alike are sewn to each other and to no other number's, so each seam names its two"
                        + " edges, as a crotch seam does, however many pieces lie near.")
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class),
                GeometryBundle.empty());
        MeshTopology sheet = base.mesh();
        if (sheet == null || sheet.vertexCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }
        GeometryBundle body = ctx.getInput(BODY.name, GeometryBundle.class);
        MeshTopology collider = body == null || body.mesh() == null || body.mesh().faceCount() == 0
                ? null : body.mesh();
        boolean[] pinned = perVertex(ctx, PINNED, sheet.vertexCount(), false);
        ClothDrape.Settings settings = new ClothDrape.Settings(
                scalar(ctx, GRAVITY), FieldBroadcast.intScalarOrDefault(
                        FieldBroadcast.getInputOrDefault(ctx, FRAMES.name, FRAMES.defaultValue), 60),
                FieldBroadcast.intScalarOrDefault(
                        FieldBroadcast.getInputOrDefault(ctx, ITERATIONS.name, ITERATIONS.defaultValue), 8),
                scalar(ctx, STRETCH), scalar(ctx, BEND), scalar(ctx, OFFSET), scalar(ctx, FRICTION),
                scalar(ctx, DAMPING), scalar(ctx, SELF_DISTANCE), perVertex(ctx, TRIANGLE_COLLISION, 1, true)[0]);
        boolean[] seam = perVertex(ctx, SEAM, pinned.length, false);
        int[] group = new int[pinned.length];
        Object groupField = FieldBroadcast.getInputOrDefault(ctx, SEAM_GROUP.name, SEAM_GROUP.defaultValue);
        Arrays.setAll(group, vertex -> Math.round(FieldBroadcast.floatAt(groupField, vertex, 0f)));
        PackedPoints rest = sheet.packedPositions(null);
        int[][] seams = Stream.concat(Arrays.stream(SeamPairs.pair(sheet, rest, seam)),
                Arrays.stream(SeamPairs.pairGroups(sheet, rest, group))).toArray(int[][]::new);
        PackedPoints settled = ClothDrape.settle(sheet, pinned, collider, settings, seams);
        ctx.setOutput(GEOMETRY.name, SlotCarry.carry(List.of(base),
                GeometryBundle.ofMesh(MeshVertexOffset.atPositions(sheet, settled))));
    }

    private static boolean[] perVertex(NodeContext ctx, InputPort port, int count, boolean fallback) {
        Object field = FieldBroadcast.getInputOrDefault(ctx, port.name, port.defaultValue);
        boolean[] values = new boolean[count];
        for (int vertex = 0; vertex < count; vertex++) {
            values[vertex] = FieldBroadcast.boolAt(field, vertex, fallback);
        }
        return values;
    }

    private static float scalar(NodeContext ctx, InputPort port) {
        return FieldBroadcast.floatScalarOrDefault(
                FieldBroadcast.getInputOrDefault(ctx, port.name, port.defaultValue), ((Number) port.defaultValue).floatValue());
    }
}
