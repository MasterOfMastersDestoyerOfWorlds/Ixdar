package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.CornerTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.numeric.graph.UnionFind;

/**
 * The fans of a bevelled polygon mesh: the corners around one vertex that stay joined because the edges between them are not
 * bevelled. Each fan gets one output vertex, pulled back from its bevelled edges along {@link #offset}.
 */
public final class BevelFans {
    public static final float PARALLEL_TOLERANCE = 1e-6f;

    public static final float ROOM_SHARE = 0.49f;

    public final int[] cornerFan;

    public final int count;

    /** Direction each fan's vertex moves, of length one over the cosine of half the angle between its first two bevelled edges. */
    public final Vector3f[] offset;

    /** Per fan, the number of edge sides at its vertex that are boundary or bevelled; zero means the vertex is interior to a flat patch. */
    public final int[] openSides;

    /**
     * Per fan, the furthest its vertex may pull back from its bevelled edges (in units of {@link #offset}) before a face it touches
     * folds over.
     */
    public final float[] limit;

    /**
     * Classifies every edge and groups the corners into fans.
     *
     * @param in input positions
     * @param vertexOfCorner input corners as vertex indices
     * @param topology the corner connectivity of the input
     * @param twin per corner, its twin, or a negative value on a boundary or non-manifold edge
     * @param selected output, per corner, whether the edge it starts is bevelled (filled in, one entry per corner)
     * @param faceSelected per face, whether its edges may be bevelled
     * @param faceOperand optional source labels restricting bevels to their boundaries
     * @param cosThreshold two faces whose normals have a dot product at most this bevel their shared edge
     */
    public BevelFans(PackedPoints in, int[] vertexOfCorner, CornerTopology topology, int[] twin, boolean[] selected,
            boolean[] faceSelected, int[] faceOperand, float cosThreshold) {
        int corners = vertexOfCorner.length;
        Vector3f[] faceNormals = new Vector3f[faceSelected.length];
        for (int face = 0; face < faceNormals.length; face++) {
            faceNormals[face] = new Vector3f();
            for (int corner = topology.faceStart[face]; corner < topology.faceStart[face + 1]; corner++) {
                faceNormals[face].add(in.at(vertexOfCorner[corner]).cross(in.at(vertexOfCorner[topology.next(corner)])));
            }
            faceNormals[face].normalize();
        }
        int[] parent = UnionFind.singletons(corners);
        for (int corner = 0; corner < corners; corner++) {
            int other = twin[corner];
            if (other < 0 || twin[other] != corner) {
                continue;
            }
            int faceA = topology.face(corner);
            int faceB = topology.face(other);
            selected[corner] = faceNormals[faceA].dot(faceNormals[faceB]) <= cosThreshold
                    && (faceSelected[faceA] || faceSelected[faceB])
                    && (faceOperand == null || faceOperand[faceA] != faceOperand[faceB]);
            if (!selected[corner]) {
                UnionFind.union(parent, corner, topology.next(other));
            }
        }
        int[] fanIndex = new int[corners];
        Arrays.fill(fanIndex, -1);
        cornerFan = new int[corners];
        int fans = 0;
        for (int corner = 0; corner < corners; corner++) {
            int root = UnionFind.find(parent, corner);
            if (fanIndex[root] < 0) {
                fanIndex[root] = fans++;
            }
            cornerFan[corner] = fanIndex[root];
        }
        count = fans;
        offset = new Vector3f[fans];
        Vector3f[] firstInward = new Vector3f[fans];
        int[] bevelSlots = new int[fans];
        openSides = new int[fans];
        float[] shortestEdge = new float[fans];
        Arrays.fill(shortestEdge, Float.MAX_VALUE);
        for (int fan = 0; fan < fans; fan++) {
            offset[fan] = new Vector3f();
            firstInward[fan] = new Vector3f();
        }
        for (int corner = 0; corner < corners; corner++) {
            int fan = cornerFan[corner];
            Vector3f origin = in.at(vertexOfCorner[corner]);
            for (int side = 0; side < 2; side++) {
                boolean forward = side == 0;
                int edgeCorner = forward ? corner : topology.previous(corner);
                Vector3f along = forward ? in.at(vertexOfCorner[topology.next(corner)]).sub(origin)
                        : new Vector3f(origin).sub(in.at(vertexOfCorner[topology.previous(corner)]));
                shortestEdge[fan] = Math.min(shortestEdge[fan], along.length());
                if (twin[edgeCorner] >= 0 && !selected[edgeCorner]) {
                    continue;
                }
                openSides[fan]++;
                Vector3f inward = faceNormals[topology.face(corner)].cross(along, new Vector3f());
                if (!selected[edgeCorner] || inward.lengthSquared() == 0f) {
                    continue;
                }
                inward.normalize();
                if (bevelSlots[fan] == 0) {
                    firstInward[fan].set(inward);
                    offset[fan].set(inward);
                } else if (bevelSlots[fan] == 1 && 1f + firstInward[fan].dot(inward) > PARALLEL_TOLERANCE) {
                    offset[fan].set(firstInward[fan]).add(inward).div(1f + firstInward[fan].dot(inward));
                }
                bevelSlots[fan]++;
            }
        }
        limit = new float[fans];
        for (int fan = 0; fan < fans; fan++) {
            limit[fan] = ROOM_SHARE * shortestEdge[fan] / Math.max(offset[fan].length(), PARALLEL_TOLERANCE);
        }
        for (int face = 0; face < faceNormals.length; face++) {
            for (int edgeCorner = topology.faceStart[face]; edgeCorner < topology.faceStart[face + 1]; edgeCorner++) {
                int endCorner = topology.next(edgeCorner);
                Vector3f start = in.at(vertexOfCorner[edgeCorner]);
                Vector3f inward = faceNormals[face].cross(in.at(vertexOfCorner[endCorner]).sub(start), new Vector3f());
                if (inward.lengthSquared() == 0f) {
                    continue;
                }
                inward.normalize();
                for (int corner = topology.faceStart[face]; corner < topology.faceStart[face + 1]; corner++) {
                    float room = ROOM_SHARE * in.at(vertexOfCorner[corner]).sub(start).dot(inward);
                    if (corner == edgeCorner || corner == endCorner || room <= 0f) {
                        continue;
                    }
                    limitApproach(cornerFan[corner], -offset[cornerFan[corner]].dot(inward), room);
                    limitApproach(cornerFan[edgeCorner], offset[cornerFan[edgeCorner]].dot(inward), room);
                    limitApproach(cornerFan[endCorner], offset[cornerFan[endCorner]].dot(inward), room);
                }
            }
        }
    }

    /**
     * Lowers a fan's limit so that, moving at the given rate toward a line across a face, it covers at most the given room.
     *
     * @param fan the fan
     * @param rate distance gained toward the line per unit of the fan's pull-back; zero or less means it moves away
     * @param room the share of the corner-to-line distance this fan may close
     */
    private void limitApproach(int fan, float rate, float room) {
        if (rate > 0f) {
            limit[fan] = Math.min(limit[fan], room / rate);
        }
    }
}
