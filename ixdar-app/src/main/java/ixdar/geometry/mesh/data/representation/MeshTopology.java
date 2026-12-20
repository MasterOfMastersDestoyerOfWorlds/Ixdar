package ixdar.geometry.mesh.data.representation;

import java.util.Arrays;
import java.util.stream.IntStream;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.platform.Platforms;

/**
 * Read-only mesh topology and geometry interface used by the editor and
 * geometry algorithms. Surfaces vertices, edges, faces, and (where
 * supported) half-edges with stable integer ids and adjacency lookups.
 */
public interface MeshTopology {
    int NONE = -1;

    long ORDER_FACTOR = 1000003L;

    /** The |x| of an axis past which {@link #tangentFrame(Vector3f)} crosses it with y, not x. */
    float FRAME_HELPER_LIMIT = 0.9f;

    int QUAD_CORNERS = 4;

    float PLANAR_FACE_MIN_LENGTH_SQUARED = 1e-20f;

    double TETRAHEDRA_PER_PARALLELEPIPED = 6.0;

    /**
     * Fingerprint ordered face corners independently of positions and sparse IDs.
     *
     * @return vertex count, face count and order fingerprint separated by colons
     */
    default String topologySignature() {
        int count = vertexCount();
        long signature = count;
        for (int[] buffer : faceCornerBuffers(activeIndexById())) {
            for (int value : buffer) {
                signature = ORDER_FACTOR * signature + value;
            }
        }
        return count + ":" + faceCount() + ":" + signature;
    }

    /**
     * Whether each active face is a triangle with its active index as ID.
     * No edge numbering or manifold guarantee is implied.
     *
     * @return true when dense triangle traversal is available
     */
    boolean hasDenseTriangleFaces();

    /**
     * Copy dense triangle connectivity into independent writable buffers. Each edge e owns
     * slots 2e and 2e+1, the first starting at its representative half-edge's tail.
     * A missing side has NONE for its face and successor. Requires dense triangle faces
     * and dense vertex and edge IDs.
     *
     * @param tail vertex IDs by directed edge
     * @param next successors by directed edge
     * @param face incident faces by directed edge
     * @param first first directed edge per face
     */
    void copyTriangleConnectivity(int[] tail, int[] next, int[] face, int[] first);

    /**
     * Access the spatial index for the current geometry.
     *
     * @return read-only triangle index and source face mapping
     */
    TriangleBvh projectionTree();

    /**
     * Gather adjacent vertex IDs in active vertex order using original edges, so polygon
     * diagonals are excluded. Removed IDs have no row.
     *
     * @param starts receives one offset per live vertex and the final entry count
     * @return owned neighbour IDs, grouped by vertex
     */
    default int[] copyEdgeNeighbours(int[] starts) {
        starts[0] = 0;
        for (int row = 0; row < vertexCount(); row++) {
            starts[row + 1] = starts[row] + vertexEdgeCount(vertexIdAt(row));
        }
        int[] neighbours = new int[starts[vertexCount()]];
        Platforms.get().parallel(IntStream.range(0, vertexCount())).forEach(row -> {
            int vertex = vertexIdAt(row);
            int first = starts[row];
            for (int slot = first; slot < starts[row + 1]; slot++) {
                neighbours[slot] = edgeOtherVertex(vertexEdgeAt(vertex, slot - first), vertex);
            }
        });
        return neighbours;
    }

    /**
     * Read fan triangles without requesting a mutable copy. Positions are indexed by
     * live vertex ID. Discard the view before editing positions or topology.
     *
     * @param faceOfTriangle optional caller-owned output for original face IDs
     * @return a read-only view in the same order as fan triangulation
     */
    TriangleView readTriangles(int[] faceOfTriangle);

    /**
     * Gather unique neighbours along original mesh edges, excluding fan diagonals.
     * On dense triangles the fan already describes those same edges.
     *
     * @return packed rows indexed by vertex ID
     */
    default VertexAdjacency vertexAdjacency() {
        return hasDenseTriangleFaces() ? readTriangles(null).vertexAdjacency() : new VertexAdjacency(this);
    }

    /**
     * Live vertex count for this mesh.
     *
     * @return number of live vertices in the mesh
     */
    int vertexCount();

    /**
     * Live edge count for this mesh.
     *
     * @return number of live edges in the mesh
     */
    int edgeCount();

    /**
     * Live face count for this mesh.
     *
     * @return number of live faces in the mesh
     */
    int faceCount();

    /**
     * Live half-edge count for this mesh.
     *
     * @return number of live half-edges (0 if the implementation does not store them)
     */
    int halfEdgeCount();

    /**
     * One past the largest vertex id this mesh has issued, so an array indexed by vertex id has
     * this length; ids of removed vertices are unused slots.
     *
     * @return the vertex id bound, at least {@link #vertexCount()}
     */
    int vertexIdBound();

    /**
     * One past the largest edge id this mesh has issued, so an array indexed by edge id has this
     * length; ids of removed edges are unused slots.
     *
     * @return the edge id bound, at least {@link #edgeCount()}
     */
    int edgeIdBound();

    /**
     * One past the largest face id this mesh has issued, so an array indexed by face id has this
     * length; ids of removed faces are unused slots.
     *
     * @return the face id bound, at least {@link #faceCount()}
     */
    int faceIdBound();

    /**
     * One past the largest half-edge id this mesh has issued, so an array indexed by half-edge id
     * has this length; ids of removed half-edges are unused slots.
     *
     * @return the half-edge id bound, at least {@link #halfEdgeCount()}
     */
    int halfEdgeIdBound();

    /**
     * Vertex id at the given dense index in {@code [0, vertexCount())}.
     *
     * @param activeIndex packed index over live vertices
     * @return stable vertex id at that position
     */
    int vertexIdAt(int activeIndex);

    /**
     * Edge id at the given dense index in {@code [0, edgeCount())}.
     *
     * @param activeIndex packed index over live edges
     * @return stable edge id at that position
     */
    int edgeIdAt(int activeIndex);

    /**
     * Inverse of {@link #edgeIdAt}. Storage with sparse or reordered edge IDs overrides this.
     *
     * @param edgeId stable edge ID
     * @return active edge index or {@link #NONE} for an absent edge
     */
    default int activeEdgeIndexOf(int edgeId) {
        return edgeId >= 0 && edgeId < edgeCount() ? edgeId : NONE;
    }

    /**
     * Check an indexed surface for oriented edges and a single open or closed fan per used
     * vertex. A missing twin ends an open fan.
     *
     * @return whether all face corners participate in consistent vertex fans
     */
    default boolean hasManifoldFans() {
        int[] seen = new int[vertexIdBound()];
        for (int face = 0; face < faceCount(); face++) {
            int id = faceIdAt(face);
            int corners = faceVertexCount(id);
            if (corners < 3) {
                return false;
            }
            for (int i = 0; i < corners; i++) {
                int vertex = faceVertexAt(id, i);
                if (seen[vertex] == face + 1) {
                    return false;
                }
                seen[vertex] = face + 1;
            }
        }
        for (int index = 0; index < vertexCount(); index++) {
            int vertex = vertexIdAt(index);
            int degree = 0;
            int start = NONE;
            int first = NONE;
            for (int i = 0; i < vertexOutgoingHalfEdgeCount(vertex); i++) {
                int corner = vertexOutgoingHalfEdgeAt(vertex, i);
                if (halfEdgeFace(corner) == NONE) {
                    continue;
                }
                first = corner;
                degree++;
                int end = halfEdgeEndVertex(corner);
                if (seen[end] == ~vertex) {
                    return false;
                }
                seen[end] = ~vertex;
                int previousTwin = halfEdgeTwin(halfEdgePrev(corner));
                if (previousTwin == NONE || halfEdgeFace(previousTwin) == NONE) {
                    if (start != NONE) {
                        return false;
                    }
                    start = corner;
                }
            }
            boolean open = start != NONE;
            if (!open) {
                start = first;
            }
            int current = start;
            for (int step = 0; step < degree; step++) {
                int twin = halfEdgeTwin(current);
                current = twin == NONE || halfEdgeFace(twin) == NONE ? NONE : halfEdgeNext(twin);
                if ((current == NONE || current == start) && step + 1 < degree) {
                    return false;
                }
            }
            if (current != (open ? NONE : start)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Face id at the given dense index in {@code [0, faceCount())}.
     *
     * @param activeIndex packed index over live faces
     * @return stable face id at that position
     */
    int faceIdAt(int activeIndex);

    /**
     * Half-edge id at the given dense index in {@code [0, halfEdgeCount())}.
     *
     * @param activeIndex packed index over live half-edges
     * @return stable half-edge id at that position
     */
    int halfEdgeIdAt(int activeIndex);

    /**
     * Test whether the given id refers to a live vertex.
     *
     * @param vertexId candidate id
     * @return true if {@code vertexId} refers to a live vertex
     */
    boolean hasVertex(int vertexId);

    /**
     * Test whether the given id refers to a live edge.
     *
     * @param edgeId candidate id
     * @return true if {@code edgeId} refers to a live edge
     */
    boolean hasEdge(int edgeId);

    /**
     * Test whether the given id refers to a live face.
     *
     * @param faceId candidate id
     * @return true if {@code faceId} refers to a live face
     */
    boolean hasFace(int faceId);

    /**
     * Test whether the given id refers to a live half-edge.
     *
     * @param halfEdgeId candidate id
     * @return true if {@code halfEdgeId} refers to a live half-edge
     */
    boolean hasHalfEdge(int halfEdgeId);

    /**
     * Read the position of a vertex into {@code dest}.
     *
     * @param vertexId vertex to read
     * @param dest scratch vector to fill
     * @return {@code dest} for chaining
     */
    Vector3f vertexPosition(int vertexId, Vector3f dest);

    /**
     * The position of a vertex as a new vector, for callers outside per-vertex loops; a loop
     * reuses one scratch vector through {@link #vertexPosition(int, Vector3f)} instead.
     *
     * @param vertexId vertex to read
     * @return a new vector holding the vertex's position
     */
    default Vector3f vertexPosition(int vertexId) {
        return vertexPosition(vertexId, new Vector3f());
    }

    /**
     * Average live coordinates in active order without packing a temporary point array.
     *
     * @return vertex mean or the origin for an empty mesh
     */
    default Vector3f vertexCentroid() {
        double x = 0;
        double y = 0;
        double z = 0;
        Vector3f point = new Vector3f();
        int count = vertexCount();
        for (int active = 0; active < count; active++) {
            vertexPosition(vertexIdAt(active), point);
            x += point.x;
            y += point.y;
            z += point.z;
        }
        return count == 0 ? point : point.set((float) (x / count), (float) (y / count), (float) (z / count));
    }

    /**
     * Copy coordinates into an owned buffer indexed by stable vertex ID. Removed IDs
     * stay at the origin. Use vertexPosition for scoped reads without a snapshot.
     *
     * @return positions with one slot per ID below the vertex bound
     */
    default PackedPoints copyPositionsById() {
        PackedPoints positions = new PackedPoints(vertexIdBound());
        Vector3f point = new Vector3f();
        for (int active = 0; active < vertexCount(); active++) {
            int id = vertexIdAt(active);
            positions.set(id, vertexPosition(id, point));
        }
        return positions;
    }

    /**
     * Every live vertex's position packed xyz by dense index, the {@link #vertexIdAt} order.
     *
     * @param activeVertexById receives each vertex id's dense index when not null; sized to
     *                         {@link #vertexIdBound}
     * @return the positions, a new buffer indexed by dense vertex
     */
    default PackedPoints packedPositions(int[] activeVertexById) {
        Vector3f position = new Vector3f();
        PackedPoints xyz = new PackedPoints(vertexCount());
        for (int activeVertex = 0; activeVertex < vertexCount(); activeVertex++) {
            int vertexId = vertexIdAt(activeVertex);
            if (activeVertexById != null) {
                activeVertexById[vertexId] = activeVertex;
            }
            xyz.set(activeVertex, vertexPosition(vertexId, position));
        }
        return xyz;
    }

    /**
     * Every live face's corner count, then its corners as dense vertex indices, end to end in
     * {@link #faceIdAt} order: the flat buffers a bulk mesh build takes.
     *
     * @param activeVertexById dense vertex index by vertex id, as {@link #packedPositions} fills it
     * @return {@code [0]} the corner count per face, {@code [1]} all corners concatenated
     */
    default int[][] faceCornerBuffers(int[] activeVertexById) {
        int[] sizes = new int[faceCount()];
        int[] corners = new int[copyFaceSizesInto(sizes)];
        copyFaceCornersInto(activeVertexById, sizes, corners);
        return new int[][] { sizes, corners };
    }

    /**
     * Fill the first faceCount entries in active face order, preserving polygon boundaries.
     *
     * @param sizes caller-owned face sizes, possibly followed by room for copies
     * @return total corner count to reserve per copy
     */
    default int copyFaceSizesInto(int[] sizes) {
        int total = 0;
        for (int activeFace = 0; activeFace < faceCount(); activeFace++) {
            sizes[activeFace] = faceVertexCount(faceIdAt(activeFace));
            total += sizes[activeFace];
        }
        return total;
    }

    /**
     * Write original polygon corners directly into the start of an assembly buffer.
     *
     * @param activeVertexById dense output index by live vertex ID
     * @param sizes widths from {@link #copyFaceSizesInto} on the unchanged mesh
     * @param corners destination with room for at least the returned total
     */
    default void copyFaceCornersInto(int[] activeVertexById, int[] sizes, int[] corners) {
        int written = 0;
        for (int activeFace = 0; activeFace < faceCount(); activeFace++) {
            int face = faceIdAt(activeFace);
            for (int corner = 0; corner < sizes[activeFace]; corner++) {
                corners[written++] = activeVertexById[faceVertexAt(face, corner)];
            }
        }
    }

    /**
     * Unit direction of every vertex's first outgoing edge, the {@link #vertexIdAt} order.
     *
     * @return a new buffer indexed by dense vertex; +X for a vertex with no edge or a zero-length one
     */
    default PackedPoints firstEdgeDirections() {
        PackedPoints directions = new PackedPoints(vertexCount());
        Vector3f from = new Vector3f();
        Vector3f direction = new Vector3f();
        for (int activeVertex = 0; activeVertex < vertexCount(); activeVertex++) {
            int vertexId = vertexIdAt(activeVertex);
            direction.zero();
            if (vertexOutgoingHalfEdgeCount(vertexId) > 0) {
                vertexPosition(vertexId, from);
                int halfEdge = vertexOutgoingHalfEdgeAt(vertexId, 0);
                vertexPosition(halfEdgeEndVertex(halfEdgeTwin(halfEdge)), direction);
                direction.sub(from);
            }
            if (direction.lengthSquared() > 0f) {
                direction.normalize();
            } else {
                direction.set(1f, 0f, 0f);
            }
            directions.set(activeVertex, direction);
        }
        return directions;
    }

    /**
     * Each vertex id's dense index, the {@link #vertexIdAt} order.
     *
     * @return dense index by vertex id, {@link #vertexIdBound} long; {@link #NONE} for ids not live
     */
    default int[] activeIndexById() {
        int[] activeVertexById = new int[vertexIdBound()];
        Arrays.fill(activeVertexById, NONE);
        for (int activeVertex = 0; activeVertex < vertexCount(); activeVertex++) {
            activeVertexById[vertexIdAt(activeVertex)] = activeVertex;
        }
        return activeVertexById;
    }

    /**
     * The faces a per-vertex mask covers, as a tag or a point selection does: a face is covered
     * when every one of its corners is in the mask.
     *
     * @param pointMask one flag per active vertex, in {@link #vertexIdAt} order
     * @return one flag per active face, in {@link #faceIdAt} order
     */
    default boolean[] facesCoveredBy(boolean[] pointMask) {
        int[] activeVertexById = activeIndexById();
        boolean[] covered = new boolean[faceCount()];
        for (int activeFace = 0; activeFace < covered.length; activeFace++) {
            int faceId = faceIdAt(activeFace);
            covered[activeFace] = true;
            for (int corner = 0; corner < faceVertexCount(faceId) && covered[activeFace]; corner++) {
                covered[activeFace] = pointMask[activeVertexById[faceVertexAt(faceId, corner)]];
            }
        }
        return covered;
    }

    /**
     * Each live vertex's neighbours across its edges, in {@link #vertexEdgeAt} order.
     *
     * @return neighbours by dense vertex index, as dense indices
     */
    default int[][] oneRings() {
        int[] activeVertexById = activeIndexById();
        int[][] neighbours = new int[vertexCount()][];
        for (int activeVertex = 0; activeVertex < neighbours.length; activeVertex++) {
            int vertexId = vertexIdAt(activeVertex);
            neighbours[activeVertex] = new int[vertexEdgeCount(vertexId)];
            for (int adjacency = 0; adjacency < neighbours[activeVertex].length; adjacency++) {
                neighbours[activeVertex][adjacency] = activeVertexById[edgeOtherVertex(
                        vertexEdgeAt(vertexId, adjacency), vertexId)];
            }
        }
        return neighbours;
    }

    /**
     * Read the (cached) per-vertex normal into {@code dest}.
     *
     * @param vertexId vertex to read
     * @param dest scratch vector to fill
     * @return {@code dest} for chaining
     */
    Vector3f vertexNormal(int vertexId, Vector3f dest);

    /**
     * Pick a representative half-edge leaving {@code vertexId}.
     *
     * @param vertexId vertex to query
     * @return id of one outgoing half-edge, or {@link #NONE} if none
     */
    int vertexOutgoingHalfEdge(int vertexId);

    /**
     * Number of half-edges originating at {@code vertexId}.
     *
     * @param vertexId vertex to query
     * @return number of outgoing half-edges incident to {@code vertexId}
     */
    int vertexOutgoingHalfEdgeCount(int vertexId);

    /**
     * Outgoing half-edge of {@code vertexId} at a given adjacency slot.
     *
     * @param vertexId vertex to query
     * @param adjacencyIndex index in {@code [0, vertexOutgoingHalfEdgeCount(vertexId))}
     * @return outgoing half-edge id at that adjacency slot
     */
    int vertexOutgoingHalfEdgeAt(int vertexId, int adjacencyIndex);

    /**
     * Number of edges sharing {@code vertexId} as an endpoint.
     *
     * @param vertexId vertex to query
     * @return number of edges incident to {@code vertexId}
     */
    int vertexEdgeCount(int vertexId);

    /**
     * Incident edge of {@code vertexId} at a given adjacency slot.
     *
     * @param vertexId vertex to query
     * @param adjacencyIndex index in {@code [0, vertexEdgeCount(vertexId))}
     * @return incident edge id at that adjacency slot
     */
    int vertexEdgeAt(int vertexId, int adjacencyIndex);

    /**
     * Number of faces touching {@code vertexId}.
     *
     * @param vertexId vertex to query
     * @return number of faces incident to {@code vertexId}
     */
    int vertexFaceCount(int vertexId);

    /**
     * Incident face of {@code vertexId} at a given adjacency slot.
     *
     * @param vertexId vertex to query
     * @param adjacencyIndex index in {@code [0, vertexFaceCount(vertexId))}
     * @return incident face id at that adjacency slot
     */
    int vertexFaceAt(int vertexId, int adjacencyIndex);

    /**
     * Whether {@code vertexId} sits on the mesh boundary.
     *
     * @param vertexId vertex to query
     * @return true if any incident half-edge lies on the boundary
     */
    boolean isBoundaryVertex(int vertexId);

    /**
     * Pick a representative half-edge along {@code edgeId}.
     *
     * @param edgeId edge to query
     * @return id of one half-edge along {@code edgeId}
     */
    int edgeHalfEdge(int edgeId);

    /**
     * Half-edge of {@code edgeId} at the given dense index in {@code [0, edgeCount())}.
     *
     * @param activeIndex packed index over live edges
     * @return stable half-edge id at that position
     */
    int edgeHalfEdgeAtActiveIndex(int activeIndex);

    /**
     * Whether {@code edgeId} sits on the mesh boundary.
     *
     * @param edgeId edge to query
     * @return true if either side of the edge has no incident face
     */
    boolean isBoundaryEdge(int edgeId);

    /**
     * Endpoint of {@code edgeId} opposite {@code vertexId}.
     *
     * @param edgeId   edge to read
     * @param vertexId one endpoint of the edge
     * @return the other endpoint
     */
    default int edgeOtherVertex(int edgeId, int vertexId) {
        int halfEdge = edgeHalfEdge(edgeId);
        int tail = halfEdgeVertex(halfEdge);
        return tail == vertexId ? halfEdgeEndVertex(halfEdge) : tail;
    }

    /**
     * Edge joining two vertices, found among the first vertex's incident edges.
     *
     * @param vertexA first endpoint
     * @param vertexB second endpoint
     * @return the joining edge id, or {@link #NONE} when they share no edge
     */
    default int edgeBetween(int vertexA, int vertexB) {
        for (int index = 0; index < vertexEdgeCount(vertexA); index++) {
            int edgeId = vertexEdgeAt(vertexA, index);
            if (edgeOtherVertex(edgeId, vertexA) == vertexB) {
                return edgeId;
            }
        }
        return NONE;
    }

    /**
     * Face on one side of {@code edgeId}: side 0 is the face of
     * {@link #edgeHalfEdge}, side 1 the face of its twin.
     *
     * @param edgeId edge to read
     * @param side   0 or 1
     * @return the face on that side, or {@link #NONE} across a boundary
     */
    default int edgeFace(int edgeId, int side) {
        int halfEdge = edgeHalfEdge(edgeId);
        if (side != 0) {
            halfEdge = halfEdgeTwin(halfEdge);
        }
        return halfEdge == NONE ? NONE : halfEdgeFace(halfEdge);
    }

    /**
     * Euclidean distance between the endpoints of {@code edgeId}.
     *
     * @param edgeId edge to measure
     * @return the edge's length
     */
    float edgeLength(int edgeId);

    /**
     * Read the midpoint of {@code edgeId} into {@code dest}.
     *
     * @param edgeId edge to read
     * @param dest   scratch vector to fill
     * @return {@code dest} for chaining
     */
    Vector3f edgeMidpoint(int edgeId, Vector3f dest);

    /**
     * Pick a representative bounding half-edge of {@code faceId}.
     *
     * @param faceId face to query
     * @return id of one half-edge bounding {@code faceId}
     */
    int faceHalfEdge(int faceId);

    /**
     * Number of half-edges that bound {@code faceId}.
     *
     * @param faceId face to query
     * @return number of half-edges around the face (= polygon side count)
     */
    int faceHalfEdgeCount(int faceId);

    /**
     * Bounding half-edge of {@code faceId} at a given winding slot.
     *
     * @param faceId face to query
     * @param adjacencyIndex index in {@code [0, faceHalfEdgeCount(faceId))}
     * @return bounding half-edge id at that slot, in face winding order
     */
    int faceHalfEdgeAt(int faceId, int adjacencyIndex);

    /**
     * Number of corner vertices of {@code faceId}.
     *
     * @param faceId face to query
     * @return number of corner vertices of the face
     */
    int faceVertexCount(int faceId);

    /**
     * Corner vertex of {@code faceId} at a given winding slot.
     *
     * @param faceId face to query
     * @param adjacencyIndex index in {@code [0, faceVertexCount(faceId))}
     * @return corner vertex id at that slot, in face winding order
     */
    int faceVertexAt(int faceId, int adjacencyIndex);

    /**
     * Number of edges that bound {@code faceId}.
     *
     * @param faceId face to query
     * @return number of edges bounding the face
     */
    int faceEdgeCount(int faceId);

    /**
     * Bounding edge of {@code faceId} at a given winding slot.
     *
     * @param faceId face to query
     * @param adjacencyIndex index in {@code [0, faceEdgeCount(faceId))}
     * @return bounding edge id at that slot, in face winding order
     */
    int faceEdgeAt(int faceId, int adjacencyIndex);

    /**
     * Read the (cached) per-face normal into {@code dest}.
     *
     * @param faceId face to read
     * @param dest scratch vector to fill
     * @return {@code dest} for chaining
     */
    Vector3f faceNormal(int faceId, Vector3f dest);

    /**
     * Allocating form of {@link #faceNormal(int, Vector3f)}.
     *
     * @param faceId face to read
     * @return a new vector holding the cached normal
     */
    default Vector3f faceNormal(int faceId) {
        return faceNormal(faceId, new Vector3f());
    }

    /**
     * A face's corner positions in loop order, point {@code slot} for corner {@code slot}, so the
     * triangle maths of {@link TriangleGeometry} runs on the face directly.
     *
     * @param faceId live face to read
     * @return a new buffer of {@link #faceVertexCount} points
     */
    default PackedPoints facePoints(int faceId) {
        int corners = faceVertexCount(faceId);
        PackedPoints points = new PackedPoints(corners);
        for (int slot = 0; slot < corners; slot++) {
            points.set(slot, vertexPosition(faceVertexAt(faceId, slot)));
        }
        return points;
    }

    /**
     * A face's corners as planar coordinates about its {@link #faceCentroid}, in the basis
     * {@code uAxis}, {@code normal x uAxis}, where {@code uAxis} runs along the face's first edge.
     *
     * @param faceId live face to read
     * @param normal receives the face's unit normal
     * @param uAxis  receives the unit in-plane axis along the face's first edge
     * @return the u and v coordinate arrays, one entry per corner in loop order, or null for a face
     *         with fewer than three corners, no normal or a zero first edge
     */
    default float[][] facePlanarCoordinates(int faceId, Vector3f normal, Vector3f uAxis) {
        int corners = faceVertexCount(faceId);
        if (corners < 3) {
            return null;
        }
        faceNormal(faceId, normal);
        if (normal.lengthSquared() < PLANAR_FACE_MIN_LENGTH_SQUARED) {
            return null;
        }
        normal.normalize();
        uAxis.set(vertexPosition(faceVertexAt(faceId, 1))).sub(vertexPosition(faceVertexAt(faceId, 0)));
        uAxis.fma(-normal.dot(uAxis), normal);
        if (uAxis.lengthSquared() < PLANAR_FACE_MIN_LENGTH_SQUARED) {
            return null;
        }
        uAxis.normalize();
        Vector3f vAxis = normal.cross(uAxis, new Vector3f()).normalize();
        Vector3f centroid = faceCentroid(faceId);
        Vector3f corner = new Vector3f();
        float[] u = new float[corners];
        float[] v = new float[corners];
        for (int slot = 0; slot < corners; slot++) {
            vertexPosition(faceVertexAt(faceId, slot), corner).sub(centroid);
            u[slot] = uAxis.dot(corner);
            v[slot] = vAxis.dot(corner);
        }
        return new float[][] {u, v};
    }

    /**
     * The interior angle of a face at the source vertex of one of its half-edges, between that
     * half-edge and the previous one reversed.
     *
     * @param halfEdgeId half-edge leaving the corner, on the face measured
     * @return the angle in radians, 0 when an edge is degenerate
     */
    default double cornerAngle(int halfEdgeId) {
        Vector3f apex = vertexPosition(halfEdgeVertex(halfEdgeId));
        Vector3f toNext = vertexPosition(halfEdgeEndVertex(halfEdgeId)).sub(apex);
        Vector3f toPrev = vertexPosition(halfEdgeVertex(halfEdgePrev(halfEdgeId))).sub(apex);
        return toNext.lengthSquared() == 0f || toPrev.lengthSquared() == 0f ? 0.0 : toNext.angle(toPrev);
    }

    /**
     * {@link #tangentFrame(Vector3f)} about a vertex's cached normal.
     *
     * @param vertexId vertex to read
     * @return a new frame, columns tangent, bitangent, normal
     */
    default Matrix3f tangentFrame(int vertexId) {
        return tangentFrame(vertexNormal(vertexId, new Vector3f()).normalize());
    }

    /**
     * Removes a vector's component along a unit axis, leaving the part perpendicular to it.
     *
     * @param vector           vector to project, overwritten
     * @param axis             unit axis
     * @param minLengthSquared squared length the remainder must reach to count as a direction
     * @return true when the remainder is at least that long, false when it is degenerate
     */
    static boolean projectOffAxis(Vector3f vector, Vector3f axis, float minLengthSquared) {
        vector.fma(-vector.dot(axis), axis);
        return vector.lengthSquared() >= minLengthSquared;
    }

    /**
     * A right-handed orthonormal frame round a unit axis: the tangent is x with its component along
     * the axis removed, or y once the axis leans within {@link #FRAME_HELPER_LIMIT} of x, and the
     * bitangent is the axis crossed with the tangent.
     *
     * @param normal unit axis, the frame's third column
     * @return a new frame, columns tangent, bitangent, normal
     */
    static Matrix3f tangentFrame(Vector3f normal) {
        Vector3f tangent = Math.abs(normal.x) < FRAME_HELPER_LIMIT ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        tangent.fma(-tangent.dot(normal), normal).normalize();
        return new Matrix3f(tangent, normal.cross(tangent, new Vector3f()), normal);
    }

    /**
     * The axis a face's normal points along most strongly: the axis a planar projection of the
     * face drops so the projection never collapses.
     *
     * @param faceId face to query
     * @return 0 for x, 1 for y, 2 for z
     */
    default int faceDominantAxis(int faceId) {
        return faceNormal(faceId, new Vector3f()).maxComponent();
    }

    /**
     * Read the (cached) per-face normal into {@code dest}.
     *
     * @param activeIndex packed index over live faces
     * @param dest scratch vector to fill
     * @return {@code dest} for chaining
     */
    Vector3f faceNormalAtActiveIndex(int activeIndex, Vector3f dest);

    /**
     * Source vertex of {@code halfEdgeId}.
     *
     * @param halfEdgeId half-edge to query
     * @return source (origin) vertex id of {@code halfEdgeId}
     */
    int halfEdgeVertex(int halfEdgeId);

    /**
     * Destination vertex of {@code halfEdgeId}.
     *
     * @param halfEdgeId half-edge to query
     * @return destination (target) vertex id of {@code halfEdgeId}
     */
    int halfEdgeEndVertex(int halfEdgeId);

    /**
     * Twin (opposite) half-edge of {@code halfEdgeId}.
     *
     * @param halfEdgeId half-edge to query
     * @return id of the opposite half-edge (or {@link #NONE} on boundary)
     */
    int halfEdgeTwin(int halfEdgeId);

    /**
     * Next half-edge in the same face loop.
     *
     * @param halfEdgeId half-edge to query
     * @return id of the next half-edge around the same face
     */
    int halfEdgeNext(int halfEdgeId);

    /**
     * Previous half-edge in the same face loop.
     *
     * @param halfEdgeId half-edge to query
     * @return id of the previous half-edge around the same face
     */
    int halfEdgePrev(int halfEdgeId);

    /**
     * Face that {@code halfEdgeId} belongs to (its left side).
     *
     * @param halfEdgeId half-edge to query
     * @return id of the face on this side of the half-edge (or {@link #NONE} on boundary)
     */
    int halfEdgeFace(int halfEdgeId);

    /**
     * Undirected edge that {@code halfEdgeId} belongs to.
     *
     * @param halfEdgeId half-edge to query
     * @return id of the underlying edge that pairs this half-edge and its twin
     */
    int halfEdgeEdge(int halfEdgeId);

    /**
     * Whether {@code halfEdgeId} lies on the mesh boundary.
     *
     * @param halfEdgeId half-edge to query
     * @return true if {@code halfEdgeId} has no incident face
     */
    boolean isBoundaryHalfEdge(int halfEdgeId);

    /**
     * The axis-aligned box round every live vertex, cached until the geometry next changes.
     *
     * @return the mesh's own two-point buffer, minimum then maximum, both zero for a mesh with no
     *         vertices; not to be modified
     */
    PackedPoints bounds();

    /**
     * Read the axis-aligned bounding-box minimum into {@code dest}.
     *
     * @param dest scratch vector to fill
     * @return {@code dest} for chaining
     */
    default Vector3f boundsMin(Vector3f dest) {
        PackedPoints box = bounds();
        return dest.set(box.get(0, 0), box.get(0, 1), box.get(0, 2));
    }

    /**
     * Read the axis-aligned bounding-box maximum into {@code dest}.
     *
     * @param dest scratch vector to fill
     * @return {@code dest} for chaining
     */
    default Vector3f boundsMax(Vector3f dest) {
        PackedPoints box = bounds();
        return dest.set(box.get(1, 0), box.get(1, 1), box.get(1, 2));
    }

    /**
     * Read the bounding-box center into {@code dest}.
     *
     * @param dest scratch vector to fill
     * @return {@code dest} for chaining
     */
    default Vector3f center(Vector3f dest) {
        return dest.set(bounds().centroid());
    }

    /**
     * Bounding-sphere radius about {@link #center}, the default scene scale.
     *
     * @return the largest vertex distance from the box centre, at most half the box diagonal
     */
    float radius();

    /**
     * The bounding box's diagonal length, the scale mesh-relative tolerances are fractions of.
     *
     * @return the diagonal, 0 for a mesh with no vertices
     */
    default float boundsDiagonal() {
        return boundsMax(new Vector3f()).distance(boundsMin(new Vector3f()));
    }

    /**
     * Volume the faces enclose, summed over {@link TriangulationRule#FAN} triangles: positive when a
     * closed mesh winds outward, negative when inside out. Recomputed each call unless the
     * implementation caches it.
     *
     * @return the signed enclosed volume
     */
    default double signedVolume() {
        return TriangleView.signedVolume(this, null);
    }

    /**
     * Measure volume from triangles already gathered for another surface calculation.
     *
     * @param corners triangle vertex ids in fan order
     * @return oriented volume
     */
    default double signedVolume(int[] corners) {
        return TriangleView.signedVolume(this, corners);
    }

    /**
     * A face's area, summed over its {@link TriangulationRule#FAN} triangles: exact for a planar
     * polygon.
     *
     * @param faceId live face to measure
     * @return the area, 0 for a face of fewer than three corners
     */
    default double faceArea(int faceId) {
        int[] corners = new int[3 * Math.max(3, faceVertexCount(faceId))];
        int triangles = faceTriangleCorners(faceId, TriangulationRule.FAN, corners);
        PackedPoints points = facePoints(faceId);
        double area = 0.0;
        for (int slot = 0; slot < 3 * triangles; slot += 3) {
            area += TriangleGeometry.area(points, corners[slot], corners[slot + 1], corners[slot + 2]);
        }
        return area;
    }

    /**
     * The mean of a face's corner positions: the point a region pick stands for, which the
     * nearest-face lookup maps back to the face.
     *
     * @param faceId live face to measure
     * @return a new vector at the centroid, the origin for a face without corners
     */
    default Vector3f faceCentroid(int faceId) {
        int corners = faceVertexCount(faceId);
        Vector3d sum = new Vector3d();
        Vector3f corner = new Vector3f();
        for (int slot = 0; slot < corners; slot++) {
            sum.add(vertexPosition(faceVertexAt(faceId, slot), corner));
        }
        return corners == 0 ? new Vector3f() : new Vector3f(sum.div(corners));
    }

    /**
     * Every live face's {@link #faceCentroid}, worked in parallel.
     *
     * @return a new buffer indexed by active face
     */
    default PackedPoints faceCentroids() {
        PackedPoints centroids = new PackedPoints(faceCount());
        Platforms.get().parallel(IntStream.range(0, centroids.size()))
                .forEach(activeFace -> centroids.set(activeFace, faceCentroid(faceIdAt(activeFace))));
        return centroids;
    }

    /**
     * The mean length of the live edges.
     *
     * @return the mean, 0 for a mesh without edges
     */
    default double meanEdgeLength() {
        double sum = 0.0;
        for (int activeEdge = 0; activeEdge < edgeCount(); activeEdge++) {
            sum += edgeLength(edgeIdAt(activeEdge));
        }
        return edgeCount() == 0 ? 0.0 : sum / edgeCount();
    }

    /**
     * Each live vertex's lumped area, a third of every {@link TriangulationRule#FAN} triangle it is
     * a corner of, so the areas sum to the surface area. Recomputed each call unless the
     * implementation caches it.
     *
     * @return area by dense vertex index, the {@link #packedPositions} order; the caller's to keep
     */
    default float[] vertexAreas() {
        TriangleView triangles = readTriangles(null);
        int[] activeVertexById = null;
        for (int active = 0; active < vertexCount(); active++) {
            if (vertexIdAt(active) != active) {
                activeVertexById = activeIndexById();
                break;
            }
        }
        float[] area = new float[vertexCount()];
        for (int corner = 0; corner < triangles.cornerCount(); corner += 3) {
            int first = triangles.vertexId(corner);
            int second = triangles.vertexId(corner + 1);
            int third = triangles.vertexId(corner + 2);
            float share = (float) (triangles.area(corner) / 3.0);
            if (activeVertexById != null) {
                first = activeVertexById[first];
                second = activeVertexById[second];
                third = activeVertexById[third];
            }
            area[first] += share;
            area[second] += share;
            area[third] += share;
        }
        return area;
    }

    /**
     * Number of edges with a face on one side only.
     *
     * @return the boundary edge count, zero for a closed mesh
     */
    default int boundaryEdgeCount() {
        int boundary = 0;
        for (int activeEdge = 0; activeEdge < edgeCount(); activeEdge++) {
            boundary += isBoundaryEdge(edgeIdAt(activeEdge)) ? 1 : 0;
        }
        return boundary;
    }

    /**
     * Number of faces with fewer than three corners or whose first three corners are collinear or
     * coincide, so their first triangle has no area.
     *
     * @return the degenerate face count
     */
    default int degenerateFaceCount() {
        int degenerate = 0;
        Vector3f first = new Vector3f();
        Vector3f second = new Vector3f();
        Vector3f third = new Vector3f();
        for (int activeFace = 0; activeFace < faceCount(); activeFace++) {
            int faceId = faceIdAt(activeFace);
            if (faceVertexCount(faceId) < 3) {
                degenerate++;
                continue;
            }
            vertexPosition(faceVertexAt(faceId, 0), first);
            vertexPosition(faceVertexAt(faceId, 1), second).sub(first);
            vertexPosition(faceVertexAt(faceId, 2), third).sub(first);
            degenerate += second.cross(third).lengthSquared() == 0f ? 1 : 0;
        }
        return degenerate;
    }

    /**
     * Number of triangles {@link #triangulate} gives: {@code n - 2} for every face of {@code n}
     * corners.
     *
     * @return the triangle count over every live face
     */
    default int triangleCount() {
        int triangles = 0;
        for (int activeFace = 0; activeFace < faceCount(); activeFace++) {
            triangles += Math.max(0, faceVertexCount(faceIdAt(activeFace)) - 2);
        }
        return triangles;
    }

    /**
     * Every live face split into triangles by {@code rule}, faces in active order, each corner
     * written as its vertex id; a triangle face under {@link TriangulationRule#FAN} is itself.
     *
     * @param rule           how each face is split
     * @param faceOfTriangle receives the face id each triangle came from, at least
     *                       {@link #triangleCount()} long, or null when not wanted
     * @return corner vertex ids, three per triangle, {@link #triangleCount()} triangles
     */
    default int[] triangulate(TriangulationRule rule, int[] faceOfTriangle) {
        int[] triangles = new int[triangleCount() * 3];
        int[] corner = new int[3 * QUAD_CORNERS];
        int cursor = 0;
        int triangle = 0;
        for (int activeFace = 0; activeFace < faceCount(); activeFace++) {
            int faceId = faceIdAt(activeFace);
            int corners = faceVertexCount(faceId);
            if (corner.length < 3 * corners) {
                corner = new int[3 * corners];
            }
            int faceTriangles = faceTriangleCorners(faceId, rule, corner);
            for (int slot = 0; slot < 3 * faceTriangles; slot++) {
                triangles[cursor++] = faceVertexAt(faceId, corner[slot]);
            }
            for (int each = 0; faceOfTriangle != null && each < faceTriangles; each++) {
                faceOfTriangle[triangle + each] = faceId;
            }
            triangle += faceTriangles;
        }
        return triangles;
    }

    /**
     * {@link #triangleCorners} for one face of this mesh, a {@link TriangulationRule#SHORTER_DIAGONAL}
     * quad measured by its corner positions.
     *
     * @param faceId    face to split
     * @param rule      how the face is split
     * @param cornerOut receives the face's corner indices, three per triangle, at least
     *                  {@code 3 (corners - 2)} long
     * @return the triangles written
     */
    default int faceTriangleCorners(int faceId, TriangulationRule rule, int[] cornerOut) {
        int corners = faceVertexCount(faceId);
        boolean firstDiagonalShorter = true;
        if (rule == TriangulationRule.SHORTER_DIAGONAL && corners == QUAD_CORNERS) {
            Vector3f from = new Vector3f();
            Vector3f to = new Vector3f();
            vertexPosition(faceVertexAt(faceId, 0), from);
            vertexPosition(faceVertexAt(faceId, 2), to);
            float firstSquared = from.distanceSquared(to);
            vertexPosition(faceVertexAt(faceId, 1), from);
            vertexPosition(faceVertexAt(faceId, 3), to);
            firstDiagonalShorter = firstSquared <= from.distanceSquared(to);
        }
        return triangleCorners(rule, corners, firstDiagonalShorter, cornerOut);
    }

    /**
     * The one face triangulation: corner indices of the triangles {@code rule} splits a polygon
     * into, three per triangle wound like the polygon, fanned from corner 0, or from corner 1 for
     * a {@link TriangulationRule#SHORTER_DIAGONAL} quad whose 1-3 diagonal is the shorter.
     *
     * @param rule                 how the polygon is split
     * @param corners              the polygon's corner count
     * @param firstDiagonalShorter whether a quad's 0-2 diagonal is no longer than its 1-3; read
     *                             only by the shorter-diagonal rule
     * @param cornerOut            receives the corner indices, at least {@code 3 (corners - 2)}
     *                             long
     * @return the triangles written, {@code corners - 2} or none
     */
    static int triangleCorners(TriangulationRule rule, int corners, boolean firstDiagonalShorter,
            int[] cornerOut) {
        int apex = rule == TriangulationRule.SHORTER_DIAGONAL && corners == QUAD_CORNERS
                && !firstDiagonalShorter ? 1 : 0;
        int cursor = 0;
        for (int fan = 1; fan + 1 < corners; fan++) {
            cornerOut[cursor++] = apex;
            cornerOut[cursor++] = (apex + fan) % corners;
            cornerOut[cursor++] = (apex + fan + 1) % corners;
        }
        return Math.max(0, corners - 2);
    }
}
