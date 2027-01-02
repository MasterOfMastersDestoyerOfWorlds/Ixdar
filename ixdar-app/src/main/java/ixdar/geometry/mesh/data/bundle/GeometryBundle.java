package ixdar.geometry.mesh.data.bundle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.joml.Matrix4fc;

import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.ops.MeshAppend;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;

/**
 * Mesh plus named slots for stub fields (float arrays, flags, etc.) used by the
 * geometry-node graph.
 */
public final class GeometryBundle {

    private MeshTopology mesh;
    private Map<String, Object> slots;

    /**
     * A deferred join's parts, each a built bundle, in order; null once built and for every other
     * bundle. A chain of joins extends this list instead of copying.
     */
    private volatile List<GeometryBundle> pendingParts;

    /**
     * Wrap a mesh and a slot map; the slot map is defensively copied as immutable.
     *
     * @param mesh underlying topology
     * @param slots arbitrary named auxiliary data
     */
    public GeometryBundle(MeshTopology mesh, Map<String, Object> slots) {
        this.mesh = mesh;
        this.slots = Map.copyOf(slots);
    }

    /**
     * A join built on first read, by one concatenation of the parts' meshes and one slot carry. An
     * unbuilt join among the parts adds its own parts, so a chain of joins copies each face once.
     *
     * @param parts the bundles to join, in order; each non-null and with vertices
     * @return the deferred join
     */
    public static GeometryBundle joinOf(List<GeometryBundle> parts) {
        List<GeometryBundle> flat = new ArrayList<>();
        for (GeometryBundle part : parts) {
            List<GeometryBundle> inner = part.pendingParts;
            if (inner != null) {
                flat.addAll(inner);
            } else {
                flat.add(part);
            }
        }
        GeometryBundle joined = new GeometryBundle(null, Map.of());
        joined.pendingParts = List.copyOf(flat);
        return joined;
    }

    /**
     * The built bundles this one consists of, read without building a deferred join, which would
     * copy every face of a chain of joins once per link.
     *
     * @return a deferred join's parts in order, or this bundle alone once built and for any other
     */
    public List<GeometryBundle> joinParts() {
        List<GeometryBundle> parts = pendingParts;
        return parts != null ? parts : List.of(this);
    }

    /**
     * Whether the bundle's mesh has any vertex, answered for an unbuilt join without building it.
     *
     * @return true when the mesh has at least one vertex
     */
    public boolean hasVertices() {
        List<GeometryBundle> parts = pendingParts;
        if (parts == null) {
            MeshTopology built = mesh();
            return built != null && built.vertexCount() > 0;
        }
        for (GeometryBundle part : parts) {
            if (part.hasVertices()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Build a bundle wrapping {@code mesh} with no slots.
     *
     * @param mesh non-null topology to wrap
     * @return bundle with empty slot map
     */
    public static GeometryBundle ofMesh(MeshTopology mesh) {
        Objects.requireNonNull(mesh, "mesh");
        return new GeometryBundle(mesh, Map.of());
    }

    /**
     * Bundle holding an empty mesh and no slots.
     *
     * @return a fresh "no geometry" bundle
     */
    public static GeometryBundle empty() {
        return new GeometryBundle(new HalfEdgeMesh(), Map.of());
    }

    /**
     * Underlying topology.
     *
     * @return mesh passed at construction, or a deferred join's, built on this first read
     */
    public MeshTopology mesh() {
        if (pendingParts != null) {
            synchronized (this) {
                List<GeometryBundle> parts = pendingParts;
                if (parts != null) {
                    List<MeshTopology> meshes = new ArrayList<>(parts.size());
                    for (GeometryBundle part : parts) {
                        meshes.add(part.mesh());
                    }
                    GeometryBundle built = SlotCarry.carryVertices(parts, ofMesh(MeshAppend.join(meshes)), true)
                            .carryEdgesAndFaces();
                    slots = built.slots;
                    mesh = built.mesh;
                    pendingParts = null;
                }
            }
        }
        return mesh;
    }

    /**
     * Immutable view of the bundle's named auxiliary data.
     *
     * @return slot map (read-only)
     */
    public Map<String, Object> slots() {
        mesh();
        return slots;
    }

    /**
    }

    /**
     * Map label anchors into the same coordinate frame as the output vertices.
     *
     * @param transform position transform applied to this operand
     * @return bundle with independent transformed labels, or this bundle if unlabelled
     */
    public GeometryBundle transformLabels(Matrix4fc transform) {
        MeshLabels tags = MeshLabels.stored(this);
        if (tags == null || !tags.hasPoints()) {
            return this;
        }
        MeshLabels moved = new MeshLabels(tags, tags.faceIdBound);
        for (PackedPoints points : moved.pointsByLabel) {
            if (points != null) {
                points.transformPositions(transform);
            }
        }
        return withSlot(MeshLabels.SLOT, moved);
    }

    /**
     * Return a copy with {@code key} mapped to {@code value} (other slots preserved).
     *
     * @param key slot name
     * @param value slot value (any object)
     * @return new bundle sharing this mesh
     */
    public GeometryBundle withSlot(String key, Object value) {
        HashMap<String, Object> next = new HashMap<>(slots());
        next.put(key, value);
        return new GeometryBundle(mesh, next);
    }

    /**
     * Return a copy without {@code key}, for an op whose output cannot carry that slot.
     *
     * @param key slot name to drop, which need not be present
     * @return new bundle sharing this mesh
     */
    public GeometryBundle withoutSlot(String key) {
        if (!slots().containsKey(key)) {
            return this;
        }
        HashMap<String, Object> next = new HashMap<>(slots);
        next.remove(key);
        return new GeometryBundle(mesh, next);
    }

    /**
     * Return a copy that swaps in {@code newMesh} but keeps the existing slots.
     *
     * @param newMesh replacement topology
     * @return new bundle sharing this slot map
     */
    public GeometryBundle withMesh(MeshTopology newMesh) {
        return new GeometryBundle(newMesh, slots());
    }
}
