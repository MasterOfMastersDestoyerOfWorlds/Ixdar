package ixdar.geometry.mesh.data.representation;

import java.util.concurrent.atomic.AtomicReference;

import org.joml.Vector3f;


/**
 * The indexed form of a mesh {@link HalfEdgeMesh} cannot hold: a raw scan with non-manifold or
 * degenerate edges, or repaired output with unoriented edges. Only the loaders and mesh repair
 * build one. Edge connectivity is derived from the face buffer on the first topology query.
 */
public final class ArrayMesh implements MeshTopology {
    /** Vertex positions by vertex id; ids are dense. */
    public final PackedPoints positions;

    /** Corners of every face end to end, {@link #vertsPerFace} per face, as vertex ids. */
    public final int[] faceIndices;

    public final int vertsPerFace;

    private final PackedPoints normals;
    private final PackedPoints faceNormals;

    private final AtomicReference<CornerTopology> topology = new AtomicReference<>();

    private float radiusCached;
    private PackedPoints boundsCached;
    private double signedVolumeCached = Double.NaN;
    private volatile float[] vertexAreasCached;

    /**
     * Keeps caller-owned buffers without copying. {@code normals} may be null and is
     * then allocated as zeros.
     *
     * @param positions    one point per vertex
     * @param normals      one normal per vertex, or {@code null} to allocate zeros
     * @param faceIndices  vertex indices grouped by {@code vertsPerFace}
     * @param vertsPerFace fixed face arity (e.g. 3 for triangles, 4 for quads)
     * @throws IllegalArgumentException if {@code faceIndices.length} is not a
     *                                  multiple of {@code vertsPerFace}
     */
    public ArrayMesh(PackedPoints positions, PackedPoints normals, int[] faceIndices, int vertsPerFace) {
        if (faceIndices.length % vertsPerFace != 0) {
            throw new IllegalArgumentException("faceIndices must group by vertsPerFace");
        }
        this.positions = positions;
        this.normals = normals != null ? normals : new PackedPoints(positions.size());
        this.faceNormals = new PackedPoints(faceIndices.length / vertsPerFace);
        this.faceIndices = faceIndices;
        this.vertsPerFace = vertsPerFace;
    }

    /**
     * Recomputes per-face and per-vertex normals in place. Face normal is the unit
     * cross product of the first two edges, {@code +y} for a degenerate face; vertex normals are
     * the sum of the incident unit face normals, then normalized.
     */
    public void computeNormals() {
        int[] firstTriangles = faceIndices;
        if (vertsPerFace != 3) {
            firstTriangles = new int[3 * faceCount()];
            for (int corner = 0; corner < firstTriangles.length; corner++) {
                firstTriangles[corner] = faceIndices[corner / 3 * vertsPerFace + corner % 3];
            }
        }
        faceNormals.copyFrom(TriangleGeometry.normals(positions, firstTriangles, new Vector3f(0f, 1f, 0f)));
        PackedPoints summed = new PackedPoints(normals.size());
        Vector3f faceNormal = new Vector3f();
        for (int faceId = 0; faceId < faceCount(); faceId++) {
            faceNormal(faceId, faceNormal);
            for (int corner = 0; corner < vertsPerFace; corner++) {
                summed.add(faceVertexAt(faceId, corner), faceNormal);
            }
        }
        summed.normalizeEach();
        normals.copyFrom(summed);
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexCount() {
        return positions.size();
    }

    /** {@inheritDoc}. */
    @Override
    public int edgeCount() {
        return topology().edgeCount;
    }

    /** {@inheritDoc}. */
    @Override
    public int faceCount() {
        return faceIndices.length / vertsPerFace;
    }

    /** {@inheritDoc}. */
    @Override
    public int halfEdgeCount() {
        return faceIndices.length;
    }

    /** {@inheritDoc} Ids are dense, so the bound is the count. */
    @Override
    public int vertexIdBound() {
        return vertexCount();
    }

    /** {@inheritDoc} Ids are dense, so the bound is the count. */
    @Override
    public int edgeIdBound() {
        return edgeCount();
    }

    /** {@inheritDoc} Ids are dense, so the bound is the count. */
    @Override
    public int faceIdBound() {
        return faceCount();
    }

    /** {@inheritDoc} Ids are dense, so the bound is the count. */
    @Override
    public int halfEdgeIdBound() {
        return halfEdgeCount();
    }

    /** {@inheritDoc} Identity mapping: vertex ids are dense indices. */
    @Override
    public int vertexIdAt(int activeIndex) {
        return activeIndex;
    }

    /** {@inheritDoc} Identity mapping: edge ids are dense indices. */
    @Override
    public int edgeIdAt(int activeIndex) {
        return activeIndex;
    }

    /** {@inheritDoc} Identity mapping: face ids are dense indices. */
    @Override
    public int faceIdAt(int activeIndex) {
        return activeIndex;
    }

    /** {@inheritDoc} Identity mapping: half-edge ids are dense indices. */
    @Override
    public int halfEdgeIdAt(int activeIndex) {
        return activeIndex;
    }

    /** {@inheritDoc}. */
    @Override
    public boolean hasVertex(int vertexId) {
        return vertexId >= 0 && vertexId < vertexCount();
    }

    /** {@inheritDoc}. */
    @Override
    public boolean hasEdge(int edgeId) {
        return edgeId >= 0 && edgeId < topology().edgeCount;
    }

    /** {@inheritDoc}. */
    @Override
    public boolean hasFace(int faceId) {
        return faceId >= 0 && faceId < faceCount();
    }

    /** {@inheritDoc}. */
    @Override
    public boolean hasHalfEdge(int halfEdgeId) {
        return halfEdgeId >= 0 && halfEdgeId < halfEdgeCount();
    }

    /** {@inheritDoc}. */
    @Override
    public Vector3f vertexPosition(int vertexId, Vector3f dest) {
        return dest.set(positions.get(vertexId, 0), positions.get(vertexId, 1), positions.get(vertexId, 2));
    }

    /** {@inheritDoc}. */
    @Override
    public Vector3f vertexNormal(int vertexId, Vector3f dest) {
        return dest.set(normals.get(vertexId, 0), normals.get(vertexId, 1), normals.get(vertexId, 2));
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexOutgoingHalfEdge(int vertexId) {
        CornerTopology built = topology();
        int s = built.vertexOutgoingOffsets[vertexId];
        if (s >= built.vertexOutgoingOffsets[vertexId + 1]) {
            return MeshTopology.NONE;
        }
        return built.vertexOutgoingHalfEdges[s];
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexOutgoingHalfEdgeCount(int vertexId) {
        int[] offsets = topology().vertexOutgoingOffsets;
        return offsets[vertexId + 1] - offsets[vertexId];
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexOutgoingHalfEdgeAt(int vertexId, int adjacencyIndex) {
        CornerTopology built = topology();
        int base = built.vertexOutgoingOffsets[vertexId];
        int n = built.vertexOutgoingOffsets[vertexId + 1] - base;
        if (adjacencyIndex < 0 || adjacencyIndex >= n) {
            throw new IndexOutOfBoundsException();
        }
        return built.vertexOutgoingHalfEdges[base + adjacencyIndex];
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexEdgeCount(int vertexId) {
        int[] offsets = topology().vertexEdgeOffsets;
        return offsets[vertexId + 1] - offsets[vertexId];
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexEdgeAt(int vertexId, int adjacencyIndex) {
        CornerTopology built = topology();
        int base = built.vertexEdgeOffsets[vertexId];
        int n = built.vertexEdgeOffsets[vertexId + 1] - base;
        if (adjacencyIndex < 0 || adjacencyIndex >= n) {
            throw new IndexOutOfBoundsException();
        }
        return built.vertexEdges[base + adjacencyIndex];
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexFaceCount(int vertexId) {
        int[] offsets = topology().vertexFaceOffsets;
        return offsets[vertexId + 1] - offsets[vertexId];
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexFaceAt(int vertexId, int adjacencyIndex) {
        CornerTopology built = topology();
        int base = built.vertexFaceOffsets[vertexId];
        int n = built.vertexFaceOffsets[vertexId + 1] - base;
        if (adjacencyIndex < 0 || adjacencyIndex >= n) {
            throw new IndexOutOfBoundsException();
        }
        return built.vertexFaces[base + adjacencyIndex];
    }

    /** {@inheritDoc}. */
    @Override
    public boolean isBoundaryVertex(int vertexId) {
        for (int i = 0; i < vertexEdgeCount(vertexId); i++) {
            if (isBoundaryEdge(vertexEdgeAt(vertexId, i))) {
                return true;
            }
        }
        return false;
    }

    /** {@inheritDoc}. */
    @Override
    public int edgeHalfEdge(int edgeId) {
        return topology().edgeHalfEdge[edgeId];
    }

    /** {@inheritDoc}. */
    @Override
    public int edgeHalfEdgeAtActiveIndex(int activeIndex) {
        return topology().edgeHalfEdge[edgeIdAt(activeIndex)];
    }

    /** {@inheritDoc}. */
    @Override
    public boolean isBoundaryEdge(int edgeId) {
        CornerTopology built = topology();
        return built.halfEdgeTwin[built.edgeHalfEdge[edgeId]] == MeshTopology.NONE;
    }

    /** {@inheritDoc}. */
    @Override
    public float edgeLength(int edgeId) {
        int halfEdge = topology().edgeHalfEdge[edgeId];
        int tail = halfEdgeVertex(halfEdge);
        int head = halfEdgeEndVertex(halfEdge);
        float dx = positions.get(head, 0) - positions.get(tail, 0);
        float dy = positions.get(head, 1) - positions.get(tail, 1);
        float dz = positions.get(head, 2) - positions.get(tail, 2);
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** {@inheritDoc}. */
    @Override
    public Vector3f edgeMidpoint(int edgeId, Vector3f dest) {
        int halfEdge = topology().edgeHalfEdge[edgeId];
        int tail = halfEdgeVertex(halfEdge);
        int head = halfEdgeEndVertex(halfEdge);
        return dest.set(positions.get(tail, 0) + positions.get(head, 0),
                positions.get(tail, 1) + positions.get(head, 1),
                positions.get(tail, 2) + positions.get(head, 2)).mul(0.5f);
    }

    /** {@inheritDoc}. */
    @Override
    public int faceHalfEdge(int faceId) {
        return faceId * vertsPerFace;
    }

    /** {@inheritDoc}. */
    @Override
    public int faceHalfEdgeCount(int faceId) {
        return vertsPerFace;
    }

    /** {@inheritDoc}. */
    @Override
    public int faceHalfEdgeAt(int faceId, int adjacencyIndex) {
        if (adjacencyIndex < 0 || adjacencyIndex >= vertsPerFace) {
            throw new IndexOutOfBoundsException();
        }
        return faceId * vertsPerFace + adjacencyIndex;
    }

    /** {@inheritDoc}. */
    @Override
    public int faceVertexCount(int faceId) {
        return vertsPerFace;
    }

    /** {@inheritDoc}. */
    @Override
    public int faceVertexAt(int faceId, int adjacencyIndex) {
        return faceIndices[faceId * vertsPerFace + adjacencyIndex];
    }

    /** {@inheritDoc}. */
    @Override
    public int faceEdgeCount(int faceId) {
        return faceVertexCount(faceId);
    }

    /** {@inheritDoc}. */
    @Override
    public int faceEdgeAt(int faceId, int adjacencyIndex) {
        return topology().halfEdgeEdge[faceHalfEdgeAt(faceId, adjacencyIndex)];
    }

    /**
     * {@inheritDoc} Returns the most recently computed face normal (see
     * {@link #computeNormals()}).
     */
    @Override
    public Vector3f faceNormal(int faceId, Vector3f dest) {
        return dest.set(faceNormals.get(faceId, 0), faceNormals.get(faceId, 1), faceNormals.get(faceId, 2));
    }

    /**
     * {@inheritDoc} Returns the most recently computed face normal (see
     * {@link #computeNormals()}).
     */
    @Override
    public Vector3f faceNormalAtActiveIndex(int activeIndex, Vector3f dest) {
        return faceNormal(activeIndex, dest);
    }

    /** {@inheritDoc}. */
    @Override
    public int halfEdgeVertex(int halfEdgeId) {
        return faceIndices[halfEdgeId];
    }

    /** {@inheritDoc}. */
    @Override
    public int halfEdgeEndVertex(int halfEdgeId) {
        return halfEdgeVertex(halfEdgeNext(halfEdgeId));
    }

    /** {@inheritDoc}. */
    @Override
    public int halfEdgeTwin(int halfEdgeId) {
        return topology().halfEdgeTwin[halfEdgeId];
    }

    /**
     * {@inheritDoc} Cycles within the owning face (face id =
     * {@code halfEdgeId / vertsPerFace}).
     */
    @Override
    public int halfEdgeNext(int halfEdgeId) {
        int vpf = vertsPerFace;
        int f = halfEdgeId / vpf;
        int k = halfEdgeId % vpf;
        return f * vpf + (k + 1) % vpf;
    }

    /** {@inheritDoc} Cycles within the owning face. */
    @Override
    public int halfEdgePrev(int halfEdgeId) {
        int vpf = vertsPerFace;
        int f = halfEdgeId / vpf;
        int k = halfEdgeId % vpf;
        return f * vpf + (k + vpf - 1) % vpf;
    }

    /** {@inheritDoc}. */
    @Override
    public int halfEdgeFace(int halfEdgeId) {
        return halfEdgeId / vertsPerFace;
    }

    /** {@inheritDoc}. */
    @Override
    public int halfEdgeEdge(int halfEdgeId) {
        return topology().halfEdgeEdge[halfEdgeId];
    }

    /** {@inheritDoc}. */
    @Override
    public boolean isBoundaryHalfEdge(int halfEdgeId) {
        return topology().halfEdgeTwin[halfEdgeId] == MeshTopology.NONE;
    }

    /** {@inheritDoc} Computed on first use, with the radius about its centre. */
    @Override
    public PackedPoints bounds() {
        if (boundsCached == null) {
            PackedPoints box = vertexCount() == 0 ? new PackedPoints(2) : positions.bounds();
            radiusCached = (float) positions.maxDistance(box.centroid());
            boundsCached = box;
        }
        return boundsCached;
    }

    /** {@inheritDoc} Cached after the first call, like the bounds. */
    @Override
    public float radius() {
        bounds();
        return radiusCached;
    }

    /** {@inheritDoc} Cached after the first call, like the bounds. */
    @Override
    public double signedVolume() {
        if (Double.isNaN(signedVolumeCached)) {
            signedVolumeCached = MeshTopology.super.signedVolume();
        }
        return signedVolumeCached;
    }

    /** {@inheritDoc} Cached after the first call; each call returns a fresh copy. */
    @Override
    public float[] vertexAreas() {
        float[] areas = vertexAreasCached;
        if (areas == null) {
            areas = MeshTopology.super.vertexAreas();
            vertexAreasCached = areas;
        }
        return areas.clone();
    }

    /**
     * The twin, edge and adjacency arrays, built on the first call. Racing first calls both build;
     * one result wins.
     *
     * @return the built topology of this mesh's face buffer
     */
    private CornerTopology topology() {
        CornerTopology built = topology.get();
        if (built != null) {
            return built;
        }
        CornerTopology candidate = CornerTopology.uniform(faceIndices, vertsPerFace, vertexCount());
        CornerTopology winner = topology.compareAndExchange(null, candidate);
        return winner != null ? winner : candidate;
    }
}
