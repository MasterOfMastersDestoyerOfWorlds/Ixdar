package ixdar.geometry.mesh.data.bundle;

import java.util.Map;
import java.util.TreeMap;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.ops.MeshVertexOffset;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.Vector3Field;

/** Named sparse position differences in one topology and coordinate frame. Publish only after building the collection. */
public final class ShapeDeltas {
    public static final String SLOT = "_shape_deltas";
    public static final String INCOMPATIBLE = "Shape keys require matching vertex and face order";
    public final String topology;
    public final int vertexCount;
    public final Map<String, int[]> indices = new TreeMap<>();
    public final Map<String, PackedPoints> offsets = new TreeMap<>();

    /**
     * Start a set of targets sharing one vertex order.
     *
     * @param mesh rest mesh
     */
    public ShapeDeltas(MeshTopology mesh) {
        topology = mesh.topologySignature();
        vertexCount = mesh.vertexCount();
    }

    /**
     * Store only nonzero displacements from a computed or imported target.
     *
     * @param name control name
     * @param dense one displacement per active vertex
     * @throws IllegalArgumentException for ambiguous names, invalid lengths or nonfinite offsets
     */
    public void captureTarget(String name, PackedPoints dense) {
        if (name.isBlank() || !name.equals(name.trim()) || name.contains(";") || name.contains("=")
                || name.contains("\n") || name.contains("\r") || indices.containsKey(name)
                || dense.size() != vertexCount) {
            throw new IllegalArgumentException("Invalid or duplicate shape key " + name);
        }
        int count = 0;
        Vector3f point = new Vector3f();
        for (int i = 0; i < dense.size(); i++) {
            dense.get(i, point);
            if (!point.isFinite()) {
                throw new IllegalArgumentException("Nonfinite displacement for " + name);
            }
            if (point.x != 0 || point.y != 0 || point.z != 0) {
                count++;
            }
        }
        int[] vertices = new int[count];
        PackedPoints samples = new PackedPoints(count);
        int at = 0;
        for (int i = 0; i < dense.size(); i++) {
            dense.get(i, point);
            if (point.x != 0 || point.y != 0 || point.z != 0) {
                vertices[at] = i;
                samples.set(at++, point);
            }
        }
        indices.put(name, vertices);
        offsets.put(name, samples);
    }

    /**
     * Add the named displacements in deterministic order and write the masked result into a fresh field.
     *
     * @param base geometry to deform
     * @param weights one factor per active name
     * @param strength overall factor
     * @param mask scalar or per-vertex region influence
     * @param field receives the combined offsets
     * @return the original bundle for an exact zero, otherwise a displaced mesh with its slots
     * @throws IllegalArgumentException for an incompatible mesh, mask or nonfinite output
     */
    public GeometryBundle applyKeys(GeometryBundle base, Map<String, Float> weights, float strength, Object mask,
            Vector3Field field) {
        MeshTopology mesh = base.mesh();
        int count = mesh.vertexCount();
        if (!topology.equals(mesh.topologySignature())) {
            throw new IllegalArgumentException(INCOMPATIBLE);
        }
        if (!Float.isFinite(strength) || mask instanceof FloatField values && values.length() != count
                || !indices.keySet().containsAll(weights.keySet())) {
            throw new IllegalArgumentException("Invalid shape weight, name or mask");
        }
        PackedPoints result = field.points();
        Vector3f point = new Vector3f();
        for (var entry : indices.entrySet()) {
            float weight = weights.getOrDefault(entry.getKey(), 0f) * strength;
            if (!Float.isFinite(weight)) {
                throw new IllegalArgumentException("Nonfinite weight for " + entry.getKey());
            }
            if (weight != 0) {
                int[] vertices = entry.getValue();
                PackedPoints samples = offsets.get(entry.getKey());
                for (int i = 0; i < vertices.length; i++) {
                    result.add(vertices[i], samples.get(i, point), weight);
                }
            }
        }
        boolean moved = false;
        Vector3f rest = new Vector3f();
        for (int i = 0; i < count; i++) {
            float amount = FieldBroadcast.floatAt(mask, i, 1f);
            if (!(amount >= 0 && amount <= 1)) {
                throw new IllegalArgumentException("Invalid shape mask");
            }
            result.get(i, point).mul(amount);
            result.set(i, point);
            moved |= point.x != 0 || point.y != 0 || point.z != 0;
            if (!point.add(mesh.vertexPosition(mesh.vertexIdAt(i), rest)).isFinite()) {
                throw new IllegalArgumentException("Nonfinite shape result");
            }
        }
        return moved ? base.withMesh(MeshVertexOffset.apply(mesh, field)) : base;
    }
}
