package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.numeric.graph.Buckets;
import ixdar.numeric.graph.UnionFind;
import ixdar.platform.Platforms;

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
        int[] faceStart = new int[buffers[0].length + 1];
        for (int face = 0; face < buffers[0].length; face++) {
            faceStart[face + 1] = faceStart[face] + buffers[0][face];
        }
        int[] splitVertex = splitAtOffsets(faceStart, buffers[1],
                faceNormalsAtOffsets(source, faceStart, buffers[1]), angleDegrees);
        PackedPoints points = new PackedPoints(0);
        for (int slot = 0; slot < splitVertex.length; slot++) {
            if (splitVertex[slot] == points.size()) {
                points.append(source.at(buffers[1][slot]));
            }
        }
        HalfEdgeMesh split = HalfEdgeMeshOps.bulkAllocateMixed(points, buffers[0], splitVertex);
        split.computeNormals();
        return split;
    }

    /**
     * Each face's unit normal by Newell's sum over its corner loop, zero for a degenerate face.
     *
     * @param positions dense vertex positions
     * @param faceStart first corner per face followed by the corner count
     * @param corner    dense vertex of every corner, faces end to end
     * @return one normal per face
     */
    public static PackedPoints faceNormalsAtOffsets(PackedPoints positions, int[] faceStart, int[] corner) {
        PackedPoints normal = new PackedPoints(faceStart.length - 1);
        IntStream faces = IntStream.range(0, normal.size());
        (Platforms.isInitialized() ? Platforms.get().parallel(faces) : faces).forEach(face -> {
            int start = faceStart[face];
            int end = faceStart[face + 1];
            Vector3f from = new Vector3f();
            Vector3f to = new Vector3f();
            Vector3f sum = new Vector3f();
            for (int slot = start; slot < end; slot++) {
                positions.get(corner[slot], from);
                positions.get(corner[slot + 1 < end ? slot + 1 : start], to);
                sum.add((from.y - to.y) * (from.z + to.z), (from.z - to.z) * (from.x + to.x),
                        (from.x - to.x) * (from.y + to.y));
            }
            normal.set(face, sum);
        });
        normal.normalizeEach();
        return normal;
    }

    /**
     * The split vertex of every face corner: corners of one vertex share it when their faces are
     * joined around that vertex by manifold edges whose dihedral angle is at most the angle.
     *
     * @param faceStart    first corner per face followed by the corner count
     * @param corner       dense vertex of every corner, faces end to end
     * @param faceNormal   unit normal of every face; a zero normal joins no neighbour
     * @param angleDegrees dihedral angle above which an edge is sharp
     * @return per corner its split vertex, dense and numbered in first-corner order
     */
    public static int[] splitAtOffsets(int[] faceStart, int[] corner, PackedPoints faceNormal,
            float angleDegrees) {
        int slots = corner.length;
        int[] faceOfSlot = new int[slots];
        int vertices = 0;
        for (int face = 0; face + 1 < faceStart.length; face++) {
            Arrays.fill(faceOfSlot, faceStart[face], faceStart[face + 1], face);
        }
        int[] edgeEnd = new int[slots];
        for (int slot = 0; slot < slots; slot++) {
            edgeEnd[slot] = Math.min(corner[slot], corner[following(slot, faceOfSlot, faceStart)]);
            vertices = Math.max(vertices, corner[slot] + 1);
        }
        int[] bucketStart = Buckets.starts(edgeEnd, slots, vertices);
        int[] slotsByLowEnd = Buckets.items(edgeEnd, slots, bucketStart);
        int[] highEnd = edgeEnd;
        for (int slot = 0; slot < slots; slot++) {
            highEnd[slot] = Math.max(corner[slot], corner[following(slot, faceOfSlot, faceStart)]);
        }
        int[] group = UnionFind.singletons(slots);
        float smoothDot = (float) Math.cos(Math.toRadians(angleDegrees));
        Vector3f normal = new Vector3f();
        Vector3f otherNormal = new Vector3f();
        for (int vertex = 0; vertex < vertices; vertex++) {
            int end = bucketStart[vertex + 1];
            for (int sorted = bucketStart[vertex] + 1; sorted < end; sorted++) {
                int moving = slotsByLowEnd[sorted];
                int hole = sorted;
                while (hole > bucketStart[vertex] && highEnd[slotsByLowEnd[hole - 1]] > highEnd[moving]) {
                    slotsByLowEnd[hole] = slotsByLowEnd[hole - 1];
                    hole--;
                }
                slotsByLowEnd[hole] = moving;
            }
            for (int runStart = bucketStart[vertex], runEnd; runStart < end; runStart = runEnd) {
                runEnd = runStart + 1;
                while (runEnd < end && highEnd[slotsByLowEnd[runEnd]] == highEnd[slotsByLowEnd[runStart]]) {
                    runEnd++;
                }
                if (runEnd - runStart != 2) {
                    continue;
                }
                int slot = slotsByLowEnd[runStart];
                int other = slotsByLowEnd[runStart + 1];
                faceNormal.get(faceOfSlot[slot], normal);
                if (normal.dot(faceNormal.get(faceOfSlot[other], otherNormal)) < smoothDot) {
                    continue;
                }
                int slotNext = following(slot, faceOfSlot, faceStart);
                int otherNext = following(other, faceOfSlot, faceStart);
                boolean sameDirection = corner[slot] == corner[other];
                UnionFind.union(group, slot, sameDirection ? other : otherNext);
                UnionFind.union(group, slotNext, sameDirection ? otherNext : other);
            }
        }
        int[] vertexOfRoot = highEnd;
        Arrays.fill(vertexOfRoot, -1);
        int[] splitVertex = slotsByLowEnd;
        int splitCount = 0;
        for (int slot = 0; slot < slots; slot++) {
            int root = UnionFind.find(group, slot);
            if (vertexOfRoot[root] < 0) {
                vertexOfRoot[root] = splitCount++;
            }
            splitVertex[slot] = vertexOfRoot[root];
        }
        return splitVertex;
    }

    /**
     * The corner after {@code slot} around its face, wrapping from the last corner to the first.
     *
     * @param slot       a corner
     * @param faceOfSlot face of every corner
     * @param faceStart  first corner of every face, one past the last at the end
     * @return the next corner of the same face
     */
    private static int following(int slot, int[] faceOfSlot, int[] faceStart) {
        return slot + 1 < faceStart[faceOfSlot[slot] + 1] ? slot + 1 : faceStart[faceOfSlot[slot]];
    }
}
