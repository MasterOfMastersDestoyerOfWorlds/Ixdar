package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.numeric.graph.UnionFind;

/**
 * Makes sharp edges hard: a vertex is split into one copy per group of faces around it that meet
 * across edges flatter than the angle, so smooth normals shade each group flat. The surface and
 * its faces are unchanged.
 */
public final class MeshSharpEdgeSplit {
    private MeshSharpEdgeSplit() {
    }

    /**
     * Splits the vertices of every edge whose two faces' normals differ by more than the angle.
     * Boundary and non-manifold edges never join the faces beside them.
     *
     * @param mesh         the mesh to split
     * @param angleDegrees dihedral angle above which an edge is sharp
     * @return a new mesh with normals computed, vertices duplicated along sharp edges
     */
    public static HalfEdgeMesh split(MeshTopology mesh, float angleDegrees) {
        PackedPoints source = mesh.packedPositions(null);
        int[][] buffers = mesh.faceCornerBuffers(mesh.activeIndexById());
        int[] faceSizes = buffers[0];
        int[] corner = buffers[1];
        int faces = faceSizes.length;
        int slots = corner.length;
        int[] next = new int[slots];
        int[] faceOfSlot = new int[slots];
        for (int face = 0, start = 0; face < faces; start += faceSizes[face++]) {
            for (int k = 0; k < faceSizes[face]; k++) {
                next[start + k] = start + (k + 1) % faceSizes[face];
                faceOfSlot[start + k] = face;
            }
        }
        Vector3f[] normal = new Vector3f[faces];
        Arrays.setAll(normal, face -> new Vector3f());
        long[] edgeKey = new long[slots];
        Map<Long, Integer> slotsOnEdge = new HashMap<>();
        for (int slot = 0; slot < slots; slot++) {
            int a = corner[slot];
            int b = corner[next[slot]];
            Vector3f from = source.at(a);
            Vector3f to = source.at(b);
            normal[faceOfSlot[slot]].add((from.y - to.y) * (from.z + to.z), (from.z - to.z) * (from.x + to.x),
                    (from.x - to.x) * (from.y + to.y));
            edgeKey[slot] = (long) Math.min(a, b) << Integer.SIZE | Math.max(a, b);
            slotsOnEdge.merge(edgeKey[slot], 1, Integer::sum);
        }
        for (Vector3f faceNormal : normal) {
            if (faceNormal.lengthSquared() > 0f) {
                faceNormal.normalize();
            }
        }
        int[] group = UnionFind.singletons(slots);
        float smoothDot = (float) Math.cos(Math.toRadians(angleDegrees));
        Map<Long, Integer> firstSlotOnEdge = new HashMap<>();
        for (int slot = 0; slot < slots; slot++) {
            if (slotsOnEdge.get(edgeKey[slot]) != 2) {
                continue;
            }
            Integer other = firstSlotOnEdge.remove(edgeKey[slot]);
            if (other == null) {
                firstSlotOnEdge.put(edgeKey[slot], slot);
                continue;
            }
            if (normal[faceOfSlot[slot]].dot(normal[faceOfSlot[other]]) >= smoothDot) {
                boolean sameDirection = corner[slot] == corner[other];
                UnionFind.union(group, slot, sameDirection ? other : next[other]);
                UnionFind.union(group, next[slot], sameDirection ? next[other] : other);
            }
        }
        PackedPoints points = new PackedPoints(0);
        int[] vertexOfRoot = new int[slots];
        Arrays.fill(vertexOfRoot, -1);
        int[] flat = new int[slots];
        for (int slot = 0; slot < slots; slot++) {
            int root = UnionFind.find(group, slot);
            if (vertexOfRoot[root] < 0) {
                vertexOfRoot[root] = points.append(source.at(corner[slot]));
            }
            flat[slot] = vertexOfRoot[root];
        }
        HalfEdgeMesh split = HalfEdgeMeshOps.bulkAllocateMixed(points, faceSizes, flat);
        split.computeNormals();
        return split;
    }
}
