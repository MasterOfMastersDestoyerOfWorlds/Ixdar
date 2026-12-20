package ixdar.geometry.mesh.data.representation;

import java.util.Arrays;
import java.util.Objects;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.platform.Platforms;


/**
 * Indexed polygons, including raw scans with non-manifold or degenerate edges.
 * Only mixed widths require face offsets. Edge IDs, twins, outgoing
 * corners and incident faces share one topology. Incident edge and vertex-pair queries also
 * build a packed vertex-to-edge index.
 */
public final class ArrayMesh implements MeshTopology {
    /** Vertex positions by vertex id; ids are dense. */
    public final PackedPoints positions;

    /** Corners of every face end to end as vertex ids. */
    public final int[] faceIndices;

    /** Fixed face width, or zero for variable-width polygons. */
    public final int vertsPerFace;
    private final int[] faceStart;

    private volatile PackedPoints normals;
    private PackedPoints faceNormals;

    private volatile CornerTopology topology;

    private volatile int[] incidentEdges;

    private TriangleBvh projectionTree;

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
        this(positions, normals, faceIndices, vertsPerFace, null, false);
    }

    /**
     * Index variable-width polygons without building adjacency.
     *
     * @param positions dense vertex coordinates
     * @param normals optional vertex normals
     * @param faceIndices vertex IDs in corner order
     * @param faceSizes widths of successive faces, consumed during construction
     */
    public ArrayMesh(PackedPoints positions, PackedPoints normals, int[] faceIndices, int[] faceSizes) {
        this(positions, normals, faceIndices, 0, Objects.requireNonNull(faceSizes), false);
    }

    private ArrayMesh(PackedPoints positions, PackedPoints normals, int[] faceIndices, int vertsPerFace,
            int[] faceSizes, boolean deferNormals) {
        if (faceSizes == null && (vertsPerFace <= 0 || faceIndices.length % vertsPerFace != 0)) {
            throw new IllegalArgumentException("faceIndices must group by vertsPerFace");
        }
        faceStart = faceSizes == null ? null : new int[faceSizes.length + 1];
        if (faceSizes != null) {
            for (int face = 0; face < faceSizes.length; face++) {
                int size = faceSizes[face];
                if (size < 3 || size > faceIndices.length - faceStart[face]) {
                    throw new IllegalArgumentException("Invalid polygon width at face " + face);
                }
                faceStart[face + 1] = faceStart[face] + size;
            }
            if (faceStart[faceSizes.length] != faceIndices.length) {
                throw new IllegalArgumentException("Unused polygon corners");
            }
        }
        this.positions = positions;
        this.faceIndices = faceIndices;
        this.vertsPerFace = vertsPerFace;
        if (!deferNormals) {
            this.faceNormals = new PackedPoints(faceCount());
            this.normals = normals != null ? normals : new PackedPoints(positions.size());
        }
    }

    /**
     * Keep ordered polygon buffers and compute area normals on first read.
     *
     * @param positions dense output coordinates
     * @param faceIndices vertex IDs in corner order
     * @param faceSizes widths of successive polygons
     * @return joined geometry with lazy connectivity
     */
    public static ArrayMesh assembled(PackedPoints positions, int[] faceIndices, int[] faceSizes) {
        return new ArrayMesh(positions, null, faceIndices, 0, Objects.requireNonNull(faceSizes), true);
    }

    /**
     * Keep assembled buffers and compute area-weighted normals on first read.
     *
     * @param positions dense output positions
     * @param faceIndices validated output vertex IDs in face order
     * @param vertsPerFace uniform output face width
     * @return packed geometry with lazy connectivity
     */
    public static ArrayMesh assembled(PackedPoints positions, int[] faceIndices, int vertsPerFace) {
        return new ArrayMesh(positions, null, faceIndices, vertsPerFace, null, true);
    }

    /**
     * Load decoded fixed-width faces directly, without constructing editable topology.
     * The mesh keeps the position and index buffers. Connectivity stays lazy.
     *
     * @param positions decoded points
     * @param normals optional vertex normals in vertex order
     * @param faceIndices ordered vertex indices
     * @param vertsPerFace corners per face
     * @return the indexed mesh with face and vertex normals
     * @throws IllegalArgumentException for malformed faces or invalid indices
     */
    public static ArrayMesh fromDecoded(PackedPoints positions, PackedPoints normals, int[] faceIndices,
            int vertsPerFace) {
        if (vertsPerFace < 3) {
            throw new IllegalArgumentException("Expected at least three corners per face");
        }
        for (int vertex : faceIndices) {
            if (vertex < 0 || vertex >= positions.size()) {
                throw new IllegalArgumentException("Invalid vertex index " + vertex);
            }
        }
        ArrayMesh mesh = new ArrayMesh(positions, null, faceIndices, vertsPerFace);
        if (vertsPerFace == 3 && normals != null && normals.size() == positions.size()) {
            mesh.faceNormals.copyFrom(TriangleGeometry.normals(positions, faceIndices, new Vector3f(0f, 1f, 0f)));
            mesh.normals.copyFrom(normals);
        } else {
            mesh.computeNormals();
            if (normals != null) {
                int given = Math.min(normals.size(), positions.size());
                mesh.normals.slice(0, given).copyFrom(normals.slice(0, given));
            }
        }
        return mesh;
    }

    /**
     * Recomputes per-face and per-vertex normals in place. Face normal is the unit
     * cross product of the first two edges, {@code +y} for a degenerate face; vertex normals are
     * the sum of the incident unit face normals, then normalized.
     */
    public synchronized void computeNormals() {
        int[] firstTriangles = faceIndices;
        if (vertsPerFace != 3) {
            firstTriangles = new int[3 * faceCount()];
            for (int corner = 0; corner < firstTriangles.length; corner++) {
                firstTriangles[corner] = faceVertexAt(corner / 3, corner % 3);
            }
        }
        faceNormals = TriangleGeometry.normals(positions, firstTriangles, new Vector3f(0f, 1f, 0f));
        PackedPoints summed = new PackedPoints(vertexCount());
        Vector3f faceNormal = new Vector3f();
        for (int faceId = 0; faceId < faceCount(); faceId++) {
            faceNormals.get(faceId, faceNormal);
            for (int corner = 0; corner < faceVertexCount(faceId); corner++) {
                summed.add(faceVertexAt(faceId, corner), faceNormal);
            }
        }
        summed.normalizeEach();
        if (normals == null) {
            normals = summed;
        } else {
            normals.copyFrom(summed);
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean hasDenseTriangleFaces() {
        return vertsPerFace == 3;
    }

    /** {@inheritDoc} */
    @Override
    public TriangleView readTriangles(int[] faceOfTriangle) {
        if (!hasDenseTriangleFaces()) {
            return new TriangleView(positions, triangulate(TriangulationRule.FAN, faceOfTriangle));
        }
        return new TriangleView(positions, faceIndices, faceOfTriangle);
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
        return faceStart == null ? faceIndices.length / vertsPerFace : faceStart.length - 1;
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
        return normalAt(vertexId, false, dest);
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
        Objects.checkIndex(vertexId, vertexCount());
        int[] offsets = incidentEdges();
        return offsets[vertexId + 1] - offsets[vertexId];
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexEdgeAt(int vertexId, int adjacencyIndex) {
        Objects.checkIndex(vertexId, vertexCount());
        int[] edges = incidentEdges();
        int base = edges[vertexId];
        int n = edges[vertexId + 1] - base;
        if (adjacencyIndex < 0 || adjacencyIndex >= n) {
            throw new IndexOutOfBoundsException();
        }
        return edges[base + adjacencyIndex];
    }

    /** {@inheritDoc}. */
    @Override
    public int edgeBetween(int vertexA, int vertexB) {
        Objects.checkIndex(vertexA, vertexCount());
        int[] edges = incidentEdges();
        CornerTopology built = topology();
        for (int slot = edges[vertexA]; slot < edges[vertexA + 1]; slot++) {
            int edge = edges[slot];
            int corner = built.edgeHalfEdge[edge];
            int other = faceIndices[corner] == vertexA ? faceIndices[halfEdgeNext(corner)] : faceIndices[corner];
            if (other == vertexB) {
                return edge;
            }
        }
        return NONE;
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexFaceCount(int vertexId) {
        return vertexOutgoingHalfEdgeCount(vertexId);
    }

    /** {@inheritDoc}. */
    @Override
    public int vertexFaceAt(int vertexId, int adjacencyIndex) {
        return halfEdgeFace(vertexOutgoingHalfEdgeAt(vertexId, adjacencyIndex));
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

    /** {@inheritDoc} */
    @Override
    public int edgeFace(int edgeId, int side) {
        CornerTopology built = topology();
        int corner = built.edgeHalfEdge[edgeId];
        if (side != 0) {
            corner = built.halfEdgeTwin[corner];
        }
        if (corner == NONE) {
            return NONE;
        }
        return vertsPerFace == 3 ? corner / 3 : built.face(corner);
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
        return faceStart == null ? faceId * vertsPerFace : faceStart[faceId];
    }

    /** {@inheritDoc}. */
    @Override
    public int faceHalfEdgeCount(int faceId) {
        return faceVertexCount(faceId);
    }

    /** {@inheritDoc}. */
    @Override
    public int faceHalfEdgeAt(int faceId, int adjacencyIndex) {
        if (adjacencyIndex < 0 || adjacencyIndex >= faceVertexCount(faceId)) {
            throw new IndexOutOfBoundsException();
        }
        return faceHalfEdge(faceId) + adjacencyIndex;
    }

    /** {@inheritDoc}. */
    @Override
    public int faceVertexCount(int faceId) {
        return faceStart == null ? vertsPerFace : faceStart[faceId + 1] - faceStart[faceId];
    }

    /** {@inheritDoc}. */
    @Override
    public int faceVertexAt(int faceId, int adjacencyIndex) {
        return faceIndices[faceHalfEdge(faceId) + adjacencyIndex];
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
        return normalAt(faceId, true, dest);
    }

    /**
     * {@inheritDoc} Returns the most recently computed face normal (see
     * {@link #computeNormals()}).
     */
    @Override
    public Vector3f faceNormalAtActiveIndex(int activeIndex, Vector3f dest) {
        return normalAt(activeIndex, true, dest);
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

    /** {@inheritDoc} Cycles within the owning face. */
    @Override
    public int halfEdgeNext(int halfEdgeId) {
        if (faceStart != null) {
            return topology().next(halfEdgeId);
        }
        int vpf = vertsPerFace;
        int f = halfEdgeId / vpf;
        int k = halfEdgeId % vpf;
        return f * vpf + (k + 1) % vpf;
    }

    /** {@inheritDoc} Cycles within the owning face. */
    @Override
    public int halfEdgePrev(int halfEdgeId) {
        if (faceStart != null) {
            return topology().previous(halfEdgeId);
        }
        int vpf = vertsPerFace;
        int f = halfEdgeId / vpf;
        int k = halfEdgeId % vpf;
        return f * vpf + (k + vpf - 1) % vpf;
    }

    /** {@inheritDoc}. */
    @Override
    public int halfEdgeFace(int halfEdgeId) {
        return faceStart == null ? halfEdgeId / vertsPerFace : topology().face(halfEdgeId);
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
     * Publish both layers through the vertex buffer after the first normal request.
     * Intermediate transforms and joins often read only coordinates and corners.
     *
     * @param id dense element index
     * @param face whether to read a face rather than a vertex
     * @param dest receiver
     * @return the requested normal in the receiver
     */
    private Vector3f normalAt(int id, boolean face, Vector3f dest) {
        PackedPoints vertices = normals;
        if (vertices == null) {
            synchronized (this) {
                vertices = normals;
                if (vertices == null) {
                    vertices = new PackedPoints(vertexCount());
                    faceNormals = new PackedPoints(faceCount());
                    HalfEdgeMeshOps.computeNormals(this, vertices, faceNormals);
                    normals = vertices;
                }
            }
        }
        return (face ? faceNormals : vertices).get(id, dest);
    }

    /**
     * Publish one complete set of twin, edge and outgoing corner arrays per mesh.
     *
     * @return the built topology of this mesh's face buffer
     */
    private CornerTopology topology() {
        CornerTopology built = topology;
        if (built != null) {
            return built;
        }
        synchronized (this) {
            if (topology == null) {
                topology = faceStart == null ? CornerTopology.uniform(faceIndices, vertsPerFace, vertexCount())
                        : new CornerTopology(faceIndices, faceStart, 0, vertexCount());
            }
            return topology;
        }
    }

    /**
     * Count endpoints into a prefix table, then fill from the back in descending edge order.
     * Each cursor finishes at the first entry of its vertex, preserving ascending edge IDs.
     *
     * @return offsets followed by incident edge IDs in the same array
     */
    private int[] incidentEdges() {
        int[] ready = incidentEdges;
        if (ready != null) {
            return ready;
        }
        synchronized (this) {
            if (incidentEdges == null) {
                int[] corners = topology().edgeHalfEdge;
                int start = vertexCount() + 1;
                int[] entries = new int[start + 2 * corners.length];
                for (int corner : corners) {
                    entries[faceIndices[corner]]++;
                    entries[faceIndices[halfEdgeNext(corner)]]++;
                }
                int end = start;
                for (int vertex = 0; vertex < start; vertex++) {
                    end += entries[vertex];
                    entries[vertex] = end;
                }
                for (int edge = corners.length - 1; edge >= 0; edge--) {
                    int corner = corners[edge];
                    entries[--entries[faceIndices[corner]]] = edge;
                    entries[--entries[faceIndices[halfEdgeNext(corner)]]] = edge;
                }
                incidentEdges = entries;
            }
            return incidentEdges;
        }
    }

    /** {@inheritDoc} */
    @Override
    public void copyTriangleConnectivity(int[] tail, int[] next, int[] face, int[] first) {
        if (!hasDenseTriangleFaces()) {
            throw new IllegalStateException("Expected dense triangles");
        }
        CornerTopology built = topology();
        Platforms.get().parallel(IntStream.range(0, faceCount())).forEach(id -> {
            int previous = NONE;
            for (int side = 0; side < 3; side++) {
                int corner = 3 * id + side;
                int edge = built.halfEdgeEdge[corner];
                int half = (edge << 1) | (built.edgeHalfEdge[edge] == corner ? 0 : 1);
                tail[half] = faceIndices[corner];
                face[half] = id;
                if (built.halfEdgeTwin[corner] == NONE) {
                    tail[half ^ 1] = faceIndices[halfEdgeNext(corner)];
                    face[half ^ 1] = NONE;
                    next[half ^ 1] = NONE;
                }
                if (side == 0) {
                    first[id] = half;
                } else {
                    next[previous] = half;
                }
                previous = half;
            }
            next[previous] = first[id];
        });
    }

    /**
     * Reuse the triangle index while the caller-owned positions and corners match its snapshot.
     *
     * @return ray target with a face ID for every triangle
     */
    @Override
    public synchronized TriangleBvh projectionTree() {
        if (vertsPerFace != 3) {
            return TriangleBvh.over(this, new int[triangleCount()]);
        }
        if (projectionTree != null && projectionTree.positions.size() == positions.size()
                && Arrays.equals(projectionTree.triangleCorners, faceIndices)) {
            boolean same = true;
            for (int point = 0; same && point < positions.size(); point++) {
                for (int axis = 0; axis < PackedPoints.XYZ; axis++) {
                    same &= projectionTree.positions.get(point, axis) == positions.get(point, axis);
                }
            }
            if (same) {
                return projectionTree;
            }
        }
        projectionTree = TriangleBvh.over(this, new int[triangleCount()]);
        return projectionTree;
    }
}
