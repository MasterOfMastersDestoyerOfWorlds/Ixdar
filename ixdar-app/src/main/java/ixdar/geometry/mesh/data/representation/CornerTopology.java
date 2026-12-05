package ixdar.geometry.mesh.data.representation;

import java.util.Arrays;

import ixdar.numeric.graph.Buckets;

/**
 * Immutable connectivity of a face buffer with any corner counts, each corner read as the half-edge it starts; non-manifold
 * edges pair the first opposite half-edge found.
 */
public final class CornerTopology {
    /** Index of each face's first corner, plus the corner total at the end. */
    public final int[] faceStart;

    public final int[] halfEdgeTwin;

    public final int[] halfEdgeEdge;

    public final int[] edgeHalfEdge;

    public final int edgeCount;

    public final int[] vertexFaceOffsets;

    public final int[] vertexFaces;

    public final int[] vertexEdgeOffsets;

    public final int[] vertexEdges;

    public final int[] vertexOutgoingOffsets;

    public final int[] vertexOutgoingHalfEdges;

    private final int[] faceIndices;

    /** Corners per face when every face has the same count, else 0 and {@link #cornerFace} holds each corner's face. */
    private final int uniformCorners;

    private final int[] cornerFace;

    private CornerTopology(int[] faceIndices, int[] faceStart, int uniformCorners, int vertexCount) {
        this.faceIndices = faceIndices;
        this.faceStart = faceStart;
        this.uniformCorners = uniformCorners;
        int halfEdgeCount = faceIndices.length;
        if (uniformCorners > 0) {
            cornerFace = null;
        } else {
            cornerFace = new int[halfEdgeCount];
            for (int faceId = 0; faceId + 1 < faceStart.length; faceId++) {
                Arrays.fill(cornerFace, faceStart[faceId], faceStart[faceId + 1], faceId);
            }
        }
        vertexOutgoingOffsets = Buckets.starts(faceIndices, halfEdgeCount, vertexCount);
        vertexOutgoingHalfEdges = Buckets.items(faceIndices, halfEdgeCount, vertexOutgoingOffsets);

        halfEdgeTwin = new int[halfEdgeCount];
        Arrays.fill(halfEdgeTwin, MeshTopology.NONE);
        for (int halfEdgeId = 0; halfEdgeId < halfEdgeCount; halfEdgeId++) {
            if (halfEdgeTwin[halfEdgeId] != MeshTopology.NONE) {
                continue;
            }
            int start = faceIndices[halfEdgeId];
            int end = faceIndices[next(halfEdgeId)];
            for (int slot = vertexOutgoingOffsets[end]; slot < vertexOutgoingOffsets[end + 1]; slot++) {
                int candidate = vertexOutgoingHalfEdges[slot];
                if (faceIndices[next(candidate)] == start) {
                    halfEdgeTwin[halfEdgeId] = candidate;
                    halfEdgeTwin[candidate] = halfEdgeId;
                    break;
                }
            }
        }

        int edges = 0;
        for (int halfEdgeId = 0; halfEdgeId < halfEdgeCount; halfEdgeId++) {
            int twin = halfEdgeTwin[halfEdgeId];
            if (twin == MeshTopology.NONE || halfEdgeId < twin) {
                edges++;
            }
        }
        edgeCount = edges;
        halfEdgeEdge = new int[halfEdgeCount];
        edgeHalfEdge = new int[edgeCount];
        int[] edgeEnds = new int[2 * edgeCount];
        int edgeId = 0;
        for (int halfEdgeId = 0; halfEdgeId < halfEdgeCount; halfEdgeId++) {
            int twin = halfEdgeTwin[halfEdgeId];
            if (twin == MeshTopology.NONE || halfEdgeId < twin) {
                halfEdgeEdge[halfEdgeId] = edgeId;
                edgeHalfEdge[edgeId] = halfEdgeId;
                if (twin != MeshTopology.NONE) {
                    halfEdgeEdge[twin] = edgeId;
                }
                edgeEnds[2 * edgeId] = faceIndices[halfEdgeId];
                edgeEnds[2 * edgeId + 1] = faceIndices[next(halfEdgeId)];
                edgeId++;
            }
        }

        vertexFaceOffsets = vertexOutgoingOffsets;
        vertexFaces = new int[halfEdgeCount];
        for (int slot = 0; slot < halfEdgeCount; slot++) {
            vertexFaces[slot] = face(vertexOutgoingHalfEdges[slot]);
        }

        vertexEdgeOffsets = Buckets.starts(edgeEnds, edgeEnds.length, vertexCount);
        vertexEdges = Buckets.items(edgeEnds, edgeEnds.length, vertexEdgeOffsets);
        for (int slot = 0; slot < vertexEdges.length; slot++) {
            vertexEdges[slot] >>= 1;
        }
    }

    /**
     * Builds the connectivity of faces that all have the same corner count.
     *
     * @param faceIndices corners of every face end to end, as vertex ids
     * @param cornersPerFace corners of each face
     * @param vertexCount number of vertices
     * @return the connectivity
     */
    public static CornerTopology uniform(int[] faceIndices, int cornersPerFace, int vertexCount) {
        int[] starts = new int[faceIndices.length / cornersPerFace + 1];
        for (int faceId = 1; faceId < starts.length; faceId++) {
            starts[faceId] = faceId * cornersPerFace;
        }
        return new CornerTopology(faceIndices, starts, cornersPerFace, vertexCount);
    }

    /**
     * Builds the connectivity of faces with mixed corner counts.
     *
     * @param faceIndices corners of every face end to end, as vertex ids
     * @param faceSizes corner count of each face
     * @param vertexCount number of vertices
     * @return the connectivity
     */
    public static CornerTopology mixed(int[] faceIndices, int[] faceSizes, int vertexCount) {
        int[] starts = new int[faceSizes.length + 1];
        for (int faceId = 0; faceId < faceSizes.length; faceId++) {
            starts[faceId + 1] = starts[faceId] + faceSizes[faceId];
        }
        return new CornerTopology(faceIndices, starts, 0, vertexCount);
    }

    /**
     * The face that owns a corner.
     *
     * @param corner index into the face buffer
     * @return its face
     */
    public int face(int corner) {
        return uniformCorners > 0 ? corner / uniformCorners : cornerFace[corner];
    }

    /**
     * The next corner around the face that owns {@code corner}.
     *
     * @param corner index into the face buffer
     * @return the successor corner within the same face
     */
    public int next(int corner) {
        int base = faceStart[face(corner)];
        int size = faceStart[face(corner) + 1] - base;
        return base + (corner - base + 1) % size;
    }

    /**
     * The previous corner around the face that owns {@code corner}.
     *
     * @param corner index into the face buffer
     * @return the predecessor corner within the same face
     */
    public int previous(int corner) {
        int base = faceStart[face(corner)];
        int size = faceStart[face(corner) + 1] - base;
        return base + (corner - base + size - 1) % size;
    }

    /**
     * The corners whose edge three or more face sides share. Computed on each call.
     *
     * @return per corner, whether its edge is non-manifold
     */
    public boolean[] nonManifoldCorners() {
        boolean[] crowded = new boolean[faceIndices.length];
        for (int halfEdgeId = 0; halfEdgeId < faceIndices.length; halfEdgeId++) {
            int[] ends = {faceIndices[halfEdgeId], faceIndices[next(halfEdgeId)]};
            int sides = 0;
            for (int from = 0; from < 2; from++) {
                int tail = ends[from];
                for (int slot = vertexOutgoingOffsets[tail]; slot < vertexOutgoingOffsets[tail + 1]; slot++) {
                    sides += faceIndices[next(vertexOutgoingHalfEdges[slot])] == ends[1 - from] ? 1 : 0;
                }
            }
            crowded[halfEdgeId] = sides > 2;
        }
        return crowded;
    }
}
