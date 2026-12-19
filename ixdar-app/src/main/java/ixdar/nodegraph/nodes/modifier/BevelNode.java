package ixdar.nodegraph.nodes.modifier;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.ops.MeshBevel;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;

/**
 * Chamfers or rounds the sharp edges of a mesh: faces pull back from each edge whose two faces turn by at least the threshold angle,
 * and a strip of quads (several when rounded) fills the gap.
 */
@MeshNodeAnnotation(id = "bevel", category = NodeCategory.MODIFIERS)
public class BevelNode implements MeshNode {
    public static final float DEFAULT_WIDTH = 0.01f;

    public static final float MAX_WIDTH = 100f;

    public static final int DEFAULT_SEGMENTS = 1;

    public static final float MAX_SEGMENTS = 16f;

    public static final float DEFAULT_ANGLE = 30f;

    public static final float MAX_ANGLE = 180f;

    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);

    public static final InputPort WIDTH = new InputPort("width", PortType.FLOAT, DEFAULT_WIDTH, 0f, MAX_WIDTH);

    public static final InputPort SEGMENTS = new InputPort("segments", PortType.INT, DEFAULT_SEGMENTS, 1f, MAX_SEGMENTS);

    public static final InputPort ANGLE = new InputPort("angle", PortType.FLOAT, DEFAULT_ANGLE, 0f, MAX_ANGLE);

    public static final InputPort SELECTION = new InputPort("selection", PortType.BOOLEAN, true);

    public static final InputPort BOOLEAN_SEAM = new InputPort("boolean_seam", PortType.BOOLEAN, false);

    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, WIDTH, SEGMENTS, ANGLE, SELECTION, BOOLEAN_SEAM);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Bevels the sharp edges of a mesh: each qualifying edge becomes a strip of quads (a flat chamfer, or a round of several"
                + " segments) with a cap polygon where strips meet. For a smooth union of overlapping closed meshes, use"
                + " boolean_seam after mesh_boolean to round only their intersection with adjustable width.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input/output. Closed or open polygon meshes of any face size; per-vertex and per-face slots follow their source vertex and face.",
                WIDTH.name, "How far the faces on each side pull back from a bevelled edge, in mesh units. Clamped near a vertex to just under half the shortest edge there and half the width of each face it pulls across, so no face folds over.",
                SEGMENTS.name, "Quads across each bevel, 1 to 16. 1 is a flat chamfer; more round it along a quadratic curve through the original edge.",
                ANGLE.name, "Degrees. An edge is bevelled when its two faces turn away from each other by at least this much; 0 bevels every edge, 90 only right angles and sharper.",
                SELECTION.name, "Per-face BOOLEAN. An edge qualifies only when at least one of its two faces is true.",
                BOOLEAN_SEAM.name, "Restrict to edges between different source operands directly after mesh_boolean."
                        + " Use angle=0 for the whole join. Width is a local setback, zero keeps the exact boolean."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class), GeometryBundle.empty());
        MeshTopology in = base.mesh();
        if (in == null || in.faceCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }
        float width = FieldBroadcast.floatScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, WIDTH.name, WIDTH.defaultValue), DEFAULT_WIDTH);
        if (width <= 0f) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }
        int segments = Math.max(1, FieldBroadcast.intScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, SEGMENTS.name, SEGMENTS.defaultValue), DEFAULT_SEGMENTS));
        float angle = FieldBroadcast.floatScalarOrDefault(FieldBroadcast.getInputOrDefault(ctx, ANGLE.name, ANGLE.defaultValue), DEFAULT_ANGLE);
        Object selection = FieldBroadcast.getInputOrDefault(ctx, SELECTION.name, SELECTION.defaultValue);
        int faceCount = in.faceCount();
        int[] activeVertexById = in.activeIndexById();
        PackedPoints positions = in.packedPositions(null);
        int[][] buffers = in.faceCornerBuffers(activeVertexById);
        boolean[] selected = new boolean[faceCount];
        for (int face = 0; face < faceCount; face++) {
            selected[face] = FieldBroadcast.boolAt(selection, face, true);
        }
        MeshBevel bevel = new MeshBevel();
        if (FieldBroadcast.boolAt(FieldBroadcast.getInputOrDefault(ctx, BOOLEAN_SEAM.name, BOOLEAN_SEAM.defaultValue), 0, false)) {
            if (!(in instanceof HalfEdgeMesh mesh) || mesh.faceLayer(HalfEdgeMesh.SOURCE_OPERAND) < 0) {
                throw new IllegalArgumentException("boolean_seam needs face provenance from mesh_boolean");
            }
            int[] operands = mesh.faceLayers[mesh.faceLayer(HalfEdgeMesh.SOURCE_OPERAND)];
            bevel.faceOperand = new int[faceCount];
            for (int face = 0; face < faceCount; face++) {
                bevel.faceOperand[face] = operands[in.faceIdAt(face)];
            }
        }
        bevel.bevel(positions, buffers[0], buffers[1], selected, width, segments, angle);
        if (bevel.bevelledEdges == 0) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }
        HalfEdgeMesh out = HalfEdgeMeshOps.bulkAllocateMixed(bevel.positions, bevel.faceSizes, bevel.faceCorners);
        out.computeNormals();
        int[] vertexIds = new int[bevel.sourceVertex.length];
        for (int vertex = 0; vertex < vertexIds.length; vertex++) {
            vertexIds[vertex] = in.vertexIdAt(bevel.sourceVertex[vertex]);
        }
        int[] faceIds = new int[bevel.sourceFace.length];
        for (int face = 0; face < faceIds.length; face++) {
            faceIds[face] = in.faceIdAt(bevel.sourceFace[face]);
        }
        out.recordSources(vertexIds, null, faceIds);
        ctx.setOutput(GEOMETRY.name, SlotCarry.carry(List.of(base), GeometryBundle.ofMesh(out)));
    }
}
