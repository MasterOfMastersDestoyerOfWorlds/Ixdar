package ixdar.nodegraph.nodes.geometry;

import java.util.LinkedHashMap;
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
import ixdar.geometry.mesh.csg.BooleanOperation;
import ixdar.geometry.mesh.csg.MeshBooleanResult;
import ixdar.geometry.mesh.csg.QuadTriangulation;
import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.nodes.data.TagGeometryNode;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.platform.Platforms;

/**
 * Exact boolean (CSG) union, difference or intersect of two meshes.
 *
 * <p>The output mesh carries per-face provenance layers, and a textured operand's UVs ride through the
 * kernel as interpolated vertex properties so each face keeps its source face's material.
 *
 * <p>See also: NHE*19 Section 3.1
 */
@MeshNodeAnnotation(id = "mesh_boolean", desktopOnly = true, category = NodeCategory.GEOMETRY_OPERATIONS)
public class MeshBooleanNode implements MeshNode {
    public static final String DIFFERENCE = "DIFFERENCE";
    public static final String UNION = "UNION";
    public static final String BATCH_UNION = "BATCH_UNION";
    public static final String INTERSECT = "INTERSECT";

    public static final InputPort MESH_A = new InputPort("mesh_a", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort MESH_B = new InputPort("mesh_b", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort OPERATION = new InputPort("operation", PortType.STRING, DIFFERENCE,
            new ModeConstraint(DIFFERENCE, List.of(UNION, DIFFERENCE, INTERSECT, BATCH_UNION), Map.of()));
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(MESH_A, MESH_B, OPERATION);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public String description() {
        return "Combine many closed solids into a single batch union preserving labels, or compute"
                + " an exact CSG boolean (union, difference, or intersect) of two meshes, splitting faces"
                + " at the intersection curve and recording where each output face came from.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                MESH_A.name, "First operand. For BATCH_UNION supply joined independent closed solids here.",
                MESH_B.name, "Second operand (typically the tool mesh).",
                OPERATION.name, "UNION (A ∪ B), DIFFERENCE (A − B), INTERSECT (A ∩ B), or BATCH_UNION"
                        + " (all shells of A, omit B). Each output vertex inherits labels from incident"
                        + " source faces whose vertices all carry the label.",
                GEOMETRY.name, "Result as a geometry bundle whose mesh carries per-face provenance"
                        + " layers (source_operand, source_face, _boolean_face_origin), plus"
                        + " interpolated UVs and a material per face when the operands carried"
                        + " textures."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle bundleA = ctx.getInput(MESH_A.name, GeometryBundle.class);
        GeometryBundle bundleB = ctx.getInput(MESH_B.name, GeometryBundle.class);
        Object modeInput = FieldBroadcast.getInputOrDefault(ctx, OPERATION.name, OPERATION.defaultValue);
        String mode = modeInput instanceof String text ? text.toUpperCase() : DIFFERENCE;
        boolean batch = BATCH_UNION.equals(mode);
        if (batch && bundleB != null) {
            throw new IllegalArgumentException("BATCH_UNION accepts the joined collection in mesh_a only");
        }

        if (bundleA == null || bundleA.mesh() == null || bundleA.mesh().vertexCount() == 0) {
            ctx.setOutput(GEOMETRY.name, bundleB != null ? bundleB : GeometryBundle.empty());
            return;
        }
        if (!batch && (bundleB == null || bundleB.mesh() == null || bundleB.mesh().vertexCount() == 0)) {
            ctx.setOutput(GEOMETRY.name, bundleA);
            return;
        }

        BooleanOperation operation = switch (mode) {
            case UNION, BATCH_UNION -> BooleanOperation.UNION;
            case INTERSECT -> BooleanOperation.INTERSECTION;
            default -> BooleanOperation.DIFFERENCE;
        };

        MeshBooleanResult result = Platforms.get().meshBooleanBackend().compute(
                new QuadTriangulation(bundleA.mesh()).build(CornerUvField.of(bundleA)),
                batch ? null : new QuadTriangulation(bundleB.mesh()).build(CornerUvField.of(bundleB)),
                operation);

        GeometryBundle output = GeometryBundle.ofMesh(result.mesh);
        if (result.cornerU != null) {
            output = output.withSlot(CornerUvField.SLOT,
                    new CornerUvField(result.cornerU, result.cornerV));
        }
        output = SlotCarry.carry(batch ? List.of(bundleA) : List.of(bundleA, bundleB), output);
        if (batch) {
            HalfEdgeMesh mesh = result.mesh;
            mesh.recordOperands(null, mesh.faceLayers[mesh.faceLayer(MeshBooleanResult.SOURCE_SHELL)]);
            Map<String, boolean[]> labels = TagGeometryNode.getTags(bundleA);
            if (labels != null) {
                int[] sources = mesh.faceLayers[mesh.faceLayer(HalfEdgeMesh.SOURCE_FACE)];
                Map<String, boolean[]> carried = new LinkedHashMap<>();
                for (Map.Entry<String, boolean[]> label : labels.entrySet()) {
                    boolean[] tagged = new boolean[mesh.vertexIdBound()];
                    for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
                        int face = mesh.faceIdAt(activeFace);
                        int source = sources[face];
                        boolean matches = source >= 0;
                        for (int corner = 0; matches && corner < bundleA.mesh().faceVertexCount(source); corner++) {
                            matches = label.getValue()[bundleA.mesh().faceVertexAt(source, corner)];
                        }
                        if (matches) {
                            for (int corner = 0; corner < mesh.faceVertexCount(face); corner++) {
                                tagged[mesh.faceVertexAt(face, corner)] = true;
                            }
                        }
                    }
                    carried.put(label.getKey(), tagged);
                }
                output = output.withSlot(TagGeometryNode.TAGS_SLOT, carried);
            }
        }
        ctx.setOutput(GEOMETRY.name, output);
    }
}
