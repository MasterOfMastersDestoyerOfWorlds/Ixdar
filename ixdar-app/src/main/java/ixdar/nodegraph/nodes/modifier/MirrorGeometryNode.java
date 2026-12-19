package ixdar.nodegraph.nodes.modifier;

import java.util.Objects;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import ixdar.nodegraph.api.InputPort;

import org.joml.Vector4f;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.ops.MeshMergeByDistance;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.nodes.patch.AssignBezierHandlesNode;

/**
 * Mirrors geometry across a symmetry plane, reverses face winding on the
 * mirrored copy, and welds seam vertices. Halves work for bilaterally
 * symmetric shapes.
 */
@MeshNodeAnnotation(id = "mirror_geometry", category = NodeCategory.MODIFIERS)
public class MirrorGeometryNode implements MeshNode {
    public static final String X = "X";
    public static final String Y = "Y";
    public static final String Z = "Z";

    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort AXIS = new InputPort("axis", PortType.STRING, X);
    public static final InputPort MERGE_DISTANCE = new InputPort("merge_distance", PortType.FLOAT, 0.0001f, 0f, 1f);
    public static final OutputPort GEOMETRY_OUT = new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, AXIS, MERGE_DISTANCE);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT);
    }

    @Override
    public String description() {
        return "Mirrors geometry across a symmetry plane (X, Y, or Z axis), reverses face winding on the copy, and welds seam vertices for bilateral symmetry.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                GEOMETRY.name, "Input/output. Output contains original + mirrored copy. Bezier handles are reflected across the mirror plane.",
                AXIS.name, "Symmetry plane: X (mirror across YZ plane), Y (across XZ), Z (across XY). Default X.",
                MERGE_DISTANCE.name, "Weld threshold for seam vertices on the symmetry plane. 0 = no weld (two disjoint halves); typical 0.0001."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        GeometryBundle base = Objects.requireNonNullElse(ctx.getInput(GEOMETRY.name, GeometryBundle.class), GeometryBundle.empty());
        String axis = ctx.getInput(AXIS.name, String.class);
        if (axis == null) axis = X;
        Number mdNum = ctx.getInput(MERGE_DISTANCE.name, Number.class);
        float md = mdNum == null ? 0.0001f : mdNum.floatValue();

        MeshTopology mesh = base.mesh();
        if (mesh == null || mesh.vertexCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base);
            return;
        }

        Matrix4f mirror = new Matrix4f();
        switch (axis.toUpperCase()) {
            case Y -> mirror.scaling(1, -1, 1);
            case Z -> mirror.scaling(1, 1, -1);
            default -> mirror.scaling(-1, 1, 1);
        }

        int n = mesh.vertexCount();
        GeometryBundle output;
        if (mesh instanceof ArrayMesh packed && packed.vertsPerFace >= HalfEdgeMesh.TRIANGLE_CORNERS) {
            PackedPoints vertices = new PackedPoints(2 * n);
            vertices.slice(0, n).copyFrom(packed.positions);
            PackedPoints opposite = vertices.slice(n, n);
            opposite.copyFrom(packed.positions);
            opposite.transformPositions(mirror);
            int length = packed.faceIndices.length;
            int[] indices = Arrays.copyOf(packed.faceIndices, 2 * length);
            for (int i = 0; i < length; i++) {
                indices[length + i] = packed.faceIndices[i] + n;
            }
            HalfEdgeMeshOps.reverseWinding(indices, length, packed.vertsPerFace, packed.faceCount());
            output = GeometryBundle.ofMesh(ArrayMesh.assembled(vertices, indices, packed.vertsPerFace));
        } else {
            int[] dense = new int[mesh.vertexIdBound()];
            int[] sourceVertex = new int[n * 2];
            int[] vertexOperand = new int[n * 2];
            PackedPoints positions = new PackedPoints(n * 2);
            Vector3f position = new Vector3f();
            Vector4f reflected = new Vector4f();
            for (int i = 0; i < n; i++) {
                int vertex = mesh.vertexIdAt(i);
                dense[vertex] = i;
                sourceVertex[i] = vertex;
                sourceVertex[n + i] = vertex;
                vertexOperand[n + i] = 1;
                mesh.vertexPosition(vertex, position);
                positions.set(i, position);
                mirror.transform(reflected.set(position, 1f));
                positions.set(n + i, reflected.x, reflected.y, reflected.z);
            }
            int faceCount = mesh.faceCount();
            int[] sourceFace = new int[faceCount * 2];
            int[] faceOperand = new int[faceCount * 2];
            int[][] original = mesh.faceCornerBuffers(dense);
            int[] sizes = Arrays.copyOf(original[0], faceCount * 2);
            int cornerCount = original[1].length;
            int[] corners = Arrays.copyOf(original[1], cornerCount * 2);
            int first = 0;
            for (int fi = 0; fi < faceCount; fi++) {
                sourceFace[fi] = mesh.faceIdAt(fi);
                sourceFace[faceCount + fi] = sourceFace[fi];
                faceOperand[faceCount + fi] = 1;
                int size = sizes[fi];
                sizes[faceCount + fi] = size;
                for (int k = 0; k < size; k++) {
                    corners[cornerCount + first + k] = n + corners[first + size - 1 - k];
                }
                first += size;
            }
            HalfEdgeMesh editable = HalfEdgeMeshOps.bulkAllocateMixed(positions, sizes, corners);
            editable.recordSources(sourceVertex, null, sourceFace);
            editable.recordOperands(vertexOperand, faceOperand);
            editable.computeNormals();
            output = GeometryBundle.ofMesh(editable);
        }
        GeometryBundle other = base.transformLabels(mirror);
        GeometryBundle doubled = SlotCarry.carryVertices(List.of(base, other), output, true).carryEdgesAndFaces();
        MeshTopology combined = output.mesh();

        if (doubled.slots().get(AssignBezierHandlesNode.SLOT_HANDLES_START) instanceof PackedPoints start
                && doubled.slots().get(AssignBezierHandlesNode.SLOT_HANDLES_END) instanceof PackedPoints end) {
            Vector3f flip = switch (axis.toUpperCase()) {
                case Y -> new Vector3f(1f, -1f, 1f);
                case Z -> new Vector3f(1f, 1f, -1f);
                default -> new Vector3f(-1f, 1f, 1f);
            };
            for (int edge = 0; edge < combined.edgeCount(); edge++) {
                int edgeId = combined.edgeIdAt(edge);
                if (combined.halfEdgeVertex(combined.edgeHalfEdge(edgeId)) >= n) {
                    start.set(edgeId, start.get(edgeId, 0) * flip.x, start.get(edgeId, 1) * flip.y,
                            start.get(edgeId, 2) * flip.z);
                    end.set(edgeId, end.get(edgeId, 0) * flip.x, end.get(edgeId, 1) * flip.y,
                            end.get(edgeId, 2) * flip.z);
                }
            }
        }

        GeometryBundle out = md > 0f
                ? SlotCarry.carry(List.of(doubled), GeometryBundle.ofMesh(MeshMergeByDistance.merge(combined, md)))
                : doubled;
        ctx.setOutput(GEOMETRY.name, out);
    }

}
