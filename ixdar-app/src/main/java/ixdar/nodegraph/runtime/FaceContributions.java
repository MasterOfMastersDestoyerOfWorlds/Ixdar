package ixdar.nodegraph.runtime;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import ixdar.geometry.mesh.csg.MeshBooleanResult;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.Vector3Field;

/** Preserve local displacement and cut coverage before graph evaluation releases intermediate outputs. */
public final class FaceContributions {
    public final Map<MeshTopology, Map<GraphNodeContext, BitSet>> surfaces = new WeakHashMap<>();
    public final Map<GraphNodeContext, BitSet> active = new HashMap<>();

    /**
     * Propagate active samples backwards through field branches, and face IDs forwards through cuts.
     * @param node just evaluated statement
     */
    public void record(GraphNodeContext node) {
        String fieldPort = switch (node.type) {
            case "input_face_index" -> "face_index";
            case "input_vertex_index" -> "vertex_index";
            case "fill_curve" -> "shape_index";
            default -> NodeGraphRuntime.RESULT;
        };
        FloatField field = node.getOutput(fieldPort, FloatField.class);
        if (field != null) {
            BitSet mask = new BitSet(field.length());
            for (int index = 0; index < field.length(); index++) {
                if (field.get(index) != 0) {
                    mask.set(index);
                }
            }
            active.put(node, mask);
        }
        GeometryBundle output = node.getOutput(NodeGraphRuntime.GEOMETRY, GeometryBundle.class);
        if (output == null || output.joinParts().getFirst() != output || output.mesh() == null) {
            return;
        }
        MeshTopology mesh = output.mesh();
        Map<GraphNodeContext, BitSet> faces = new LinkedHashMap<>();
        Vector3Field offset = node.getInput("offset", Vector3Field.class);
        if (node.type.equals("set_position") && offset != null
                && offset.length() == mesh.vertexCount()) {
            int[] dense = new int[mesh.vertexIdBound()];
            BitSet moved = new BitSet();
            for (int index = 0; index < offset.length(); index++) {
                dense[mesh.vertexIdAt(index)] = index;
                if (offset.getX(index) != 0 || offset.getY(index) != 0 || offset.getZ(index) != 0) {
                    moved.set(index);
                }
            }
            ArrayDeque<GraphNodeContext> queue = new ArrayDeque<>();
            Map<GraphNodeContext, BitSet> samples = new LinkedHashMap<>();
            samples.put(node, moved);
            queue.add(node);
            while (!queue.isEmpty()) {
                GraphNodeContext current = queue.removeFirst();
                for (String port : current.inputSources.keySet()) {
                    GraphNodeContext input = current.inputSource(port);
                    if (input == null) {
                        continue;
                    }
                    BitSet inherited = (BitSet) samples.get(current).clone();
                    if (current == node && port.equals(NodeGraphRuntime.GEOMETRY)) {
                        inherited.set(0, offset.length());
                    }
                    if (active.containsKey(input)) {
                        inherited.and(active.get(input));
                    }
                    BitSet seen = samples.computeIfAbsent(input, key -> new BitSet());
                    inherited.andNot(seen);
                    if (!inherited.isEmpty()) {
                        seen.or(inherited);
                        queue.add(input);
                    }
                }
            }
            samples.forEach((source, mask) -> {
                BitSet covered = new BitSet();
                for (int index = 0; index < mesh.faceCount(); index++) {
                    int face = mesh.faceIdAt(index);
                    for (int corner = 0; corner < mesh.faceVertexCount(face); corner++) {
                        if (mask.get(dense[mesh.faceVertexAt(face, corner)])) {
                            covered.set(face);
                            break;
                        }
                    }
                }
                faces.put(source, covered);
            });
        } else if (node.type.equals("mesh_boolean") && mesh instanceof HalfEdgeMesh result
                && result.faceLayer(MeshBooleanResult.FACE_ORIGIN_LAYER) >= 0) {
            int[] operands = result.faceLayers[result.faceLayer(HalfEdgeMesh.SOURCE_OPERAND)];
            int[] sources = result.faceLayers[result.faceLayer(HalfEdgeMesh.SOURCE_FACE)];
            int[] origins = result.faceLayers[result.faceLayer(MeshBooleanResult.FACE_ORIGIN_LAYER)];
            BitSet changed = new BitSet();
            for (int operand = 0; operand < 2; operand++) {
                String port = operand == 0 ? "mesh_a" : "mesh_b";
                GeometryBundle bundle = node.getInput(port, GeometryBundle.class);
                GraphNodeContext root = node.inputSource(port);
                if (bundle == null || root == null) {
                    continue;
                }
                Map<GraphNodeContext, BitSet> previous = surfaces.get(bundle.mesh());
                Iterable<GraphNodeContext> branch = previous == null ? root.contributors(false) : previous.keySet();
                for (GraphNodeContext source : branch) {
                    BitSet covered = faces.computeIfAbsent(source, key -> new BitSet());
                    for (int index = 0; index < mesh.faceCount(); index++) {
                        int face = mesh.faceIdAt(index);
                        boolean cut = origins[face] == MeshBooleanResult.ORIGIN_NEW;
                        if (cut || operands[face] == MeshBooleanResult.ORIGIN_B) {
                            changed.set(face);
                        }
                        if (operands[face] == operand && (previous == null
                                || sources[face] >= 0 && previous.get(source).get(sources[face]))
                                || cut && operand == 1 && previous == null) {
                            covered.set(face);
                        }
                    }
                }
            }
            faces.put(node, changed);
        }
        if (!faces.isEmpty()) {
            surfaces.put(mesh, faces);
        }
    }
}
