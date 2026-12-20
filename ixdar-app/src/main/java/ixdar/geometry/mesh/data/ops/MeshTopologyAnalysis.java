package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;
import java.util.Comparator;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.numeric.graph.UnionFind;

/**
 * Element counts, edge-connected shells and boundary loops of a mesh, as parallel arrays indexed
 * by shell or by loop, largest first. Read from face corners, since a {@code HalfEdgeMesh} cannot
 * hold the non-manifold edges this counts.
 */
public final class MeshTopologyAnalysis {

    public static final int FLOATS_PER_EDGE_ENDS = 6;

    private static final int KEY_SHIFT = 32;

    private static final long KEY_MASK = 0xffffffffL;

    private static final float SMALLEST_CELL = 1e-8f;

    private static final int BOUNDS_FLOATS = 6;

    private static final double TETRAHEDRON_VOLUME_DIVISOR = 6.0;

    /** Distance below which two vertices count as sharing a position; not positive skips the scan. */
    public double duplicateTolerance = 1e-6;

    /** Live vertices of the analysed mesh. */
    public int vertexCount;

    /** Distinct undirected edges the faces run along. */
    public int edgeCount;

    /** Live faces of the analysed mesh. */
    public int faceCount;

    /** Face sides, i.e. corners summed over every face. */
    public int faceSideCount;

    /** Triangles the faces fan into, {@code corners - 2} per face. */
    public int triangleCount;

    /** Edges with exactly one incident face. */
    public int boundaryEdgeCount;

    /** Edges with three or more incident face sides. */
    public int nonManifoldEdgeCount;

    /** Edges two sides of the same shell run the same way along, which no orientation can fix. */
    public int unorientedEdgeCount;

    /** Vertices no face touches. */
    public int isolatedVertexCount;

    /** Boundary vertices with more than one outgoing boundary edge, which no loop walk can pass. */
    public int nonManifoldBoundaryVertexCount;

    /** Boundary edges the loop walk could not place on a closed loop. */
    public int unwalkedBoundaryEdgeCount;

    /** Vertices sharing a position with another vertex, at {@link #duplicateTolerance}. */
    public int duplicatePositionVertexCount;

    /** Position clusters the duplicate scan found, i.e. the vertex count a weld would leave. */
    public int distinctPositionCount;

    /** Edge-connected face components. */
    public int shellCount;

    /** Closed boundary loops across every shell. */
    public int boundaryLoopCount;

    /** Whole-mesh Euler characteristic, vertices minus edges plus faces. */
    public int eulerCharacteristic;

    /**
     * Faces whose winding points into the volume the mesh encloses, by ray parity on both sides of
     * each face's first fan triangle; meaningful when the mesh is closed.
     */
    public int inwardFaceCount;

    /** Faces of each shell, largest shell first. */
    public int[] shellFaceCounts = new int[0];

    /** Vertices of each shell; a vertex two shells share is counted in both. */
    public int[] shellVertexCounts = new int[0];

    /** Edges of each shell. */
    public int[] shellEdgeCounts = new int[0];

    /** Boundary edges of each shell. */
    public int[] shellBoundaryEdgeCounts = new int[0];

    /** Closed boundary loops of each shell. */
    public int[] shellBoundaryLoopCounts = new int[0];

    /** Euler characteristic of each shell, from that shell's own vertex, edge and face counts. */
    public int[] shellEulerCharacteristics = new int[0];

    /**
     * Signed volume of each shell, summed in double about the shell's own centroid so world position
     * cannot change it: positive when the faces wind outward, negative when inward, closed shells only.
     */
    public double[] shellSignedVolumes = new double[0];

    /** Faces of each shell that wind inward by ray parity, as {@link #inwardFaceCount} counts them. */
    public int[] shellInwardFaceCounts = new int[0];

    /** Edges of each shell that two of its sides run the same way along, as {@link #unorientedEdgeCount}. */
    public int[] shellUnorientedEdgeCounts = new int[0];

    /** Faces of each shell whose stored vertex normals, summed, point against the face's winding. */
    public int[] shellReversedNormalFaceCounts = new int[0];

    /**
     * Faces of each shell facing into its volume by ray parity over that shell alone, so other
     * shells overlapping it do not count; see {@link #foldedFaceCount}.
     */
    public int[] shellOwnInwardFaceCounts = new int[0];

    /** Faces of each shell facing out of its volume by ray parity over that shell alone. */
    public int[] shellOwnOutwardFaceCounts = new int[0];

    /**
     * Deepest of each shell's {@link #shellOwnInwardFaceCounts} faces: the largest distance from
     * one to the nearest other face of the shell along its parity line; see {@link #foldDepth}.
     */
    public double[] shellOwnInwardDepths = new double[0];

    /** Deepest of each shell's {@link #shellOwnOutwardFaceCounts} faces, as {@link #shellOwnInwardDepths}. */
    public double[] shellOwnOutwardDepths = new double[0];

    /** Lower then upper corner of each shell's bounding box, six floats per shell. */
    public float[] shellBounds = new float[0];

    /** Edges of each boundary loop, longest loop first. */
    public int[] loopEdgeCounts = new int[0];

    /** Summed edge length of each boundary loop. */
    public double[] loopPerimeters = new double[0];

    /** Vector-area estimate of each boundary loop, exact when the loop is planar. */
    public double[] loopAreas = new double[0];

    /** Shell index of each boundary loop, into the {@code shell*} arrays. */
    public int[] loopShells = new int[0];

    /**
     * Faces of each orientation patch, the faces joined across manifold edges they wind
     * consistently, largest patch first.
     */
    public int[] patchFaceCounts = new int[0];

    /** Faces of each patch of {@link #patchFaceCounts} that wind inward by ray parity. */
    public int[] patchInwardFaceCounts = new int[0];

    /** Lower then upper corner of each patch's bounding box, six floats per patch. */
    public float[] patchBounds = new float[0];

    /** Whether each face's stored vertex normals, summed, point against its winding normal. */
    private boolean[] normalAgainstWinding = new boolean[0];

    /** Dense vertex index of every vertex id, or -1 where the id is not live. */
    private int[] denseVertexOfId = new int[0];

    /** Position of each dense vertex, split by axis. */
    private float[] positionX = new float[0];

    /** Position of each dense vertex, split by axis. */
    private float[] positionY = new float[0];

    /** Position of each dense vertex, split by axis. */
    private float[] positionZ = new float[0];

    /** Offset of each face's corners into {@link #faceCorners}, with a trailing total. */
    private int[] faceCornerStart = new int[0];

    /** Dense corner vertices of every face, in winding order. */
    private int[] faceCorners = new int[0];

    /** Edge index of each face side, parallel to {@link #faceCorners}. */
    private int[] edgeOfFaceSide = new int[0];

    /** Incident face sides of each edge. */
    private int[] edgeFaceUses = new int[0];

    /** One incident face per edge. */
    private int[] edgeFirstFace = new int[0];

    /** Lower dense vertex of each edge. */
    private int[] edgeLowVertex = new int[0];

    /** Higher dense vertex of each edge. */
    private int[] edgeHighVertex = new int[0];

    /** Face sides that run their edge from its lower dense vertex to its higher one. */
    private int[] edgeForwardUses = new int[0];

    /** Next vertex around the hole from each dense vertex, or -1 when it is not on a boundary. */
    private int[] boundaryNextVertex = new int[0];

    /** Face bounding the boundary edge that leaves each dense vertex, or -1. */
    private int[] boundaryFaceOfVertex = new int[0];

    /** Dense vertices with a second outgoing boundary edge, which stops the loop walk. */
    private boolean[] ambiguousBoundaryVertex = new boolean[0];

    /** Whether each face winds into the volume, the faces {@link #inwardFaceCount} counts. */
    private boolean[] inwardOfFace = new boolean[0];

    /** Shell index of each face, in largest-first shell order. */
    private int[] shellOfFace = new int[0];

    /** Shell that last counted each dense vertex, offset by one so zero means none. */
    private int[] vertexShellStamp = new int[0];

    /**
     * Fills every count and table from {@code mesh}. Safe to call again on another mesh; each run
     * rebuilds its own scratch.
     *
     * @param mesh mesh to analyse; treated read-only
     */
    public void analyze(MeshTopology mesh) {
        readVertices(mesh);
        readFaces(mesh);
        buildEdges();
        findShells();
        walkBoundaryLoops();
        countDuplicatePositions();
        eulerCharacteristic = vertexCount - edgeCount + faceCount;
        TriangleBvh soup = new TriangleBvh();
        soup.positions = new PackedPoints(vertexCount);
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            soup.positions.set(activeVertex, positionX[activeVertex], positionY[activeVertex],
                    positionZ[activeVertex]);
        }
        soup.triangleCorners = new int[triangleCount * TriangleBvh.TRIANGLE_CORNERS];
        soup.triangleGroup = new int[triangleCount];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int start = faceCornerStart[activeFace];
            for (int corner = 2; corner < faceCornerStart[activeFace + 1] - start; corner++) {
                soup.triangleCorners[soup.triangleCount * TriangleBvh.TRIANGLE_CORNERS] =
                        faceCorners[start];
                soup.triangleCorners[soup.triangleCount * TriangleBvh.TRIANGLE_CORNERS + 1] =
                        faceCorners[start + corner - 1];
                soup.triangleCorners[soup.triangleCount * TriangleBvh.TRIANGLE_CORNERS + 2] =
                        faceCorners[start + corner];
                soup.triangleGroup[soup.triangleCount++] = activeFace;
            }
        }
        soup.buildColumns();
        byte[] shellFacing = new byte[triangleCount];
        double[] shellCrossingGap = new double[triangleCount];
        int[] facing = soup.facing(null, shellOfFace, shellFacing, shellCrossingGap);
        inwardOfFace = new boolean[faceCount];
        inwardFaceCount = 0;
        int triangle = 0;
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int corners = faceCornerStart[activeFace + 1] - faceCornerStart[activeFace];
            if (corners > 2) {
                inwardOfFace[activeFace] = facing[triangle] == TriangleBvh.FACING_INTO_VOLUME;
                inwardFaceCount += inwardOfFace[activeFace] ? 1 : 0;
                int ownShell = shellFacing[triangle];
                shellOwnInwardFaceCounts[shellOfFace[activeFace]] += ownShell == TriangleBvh.FACING_INTO_VOLUME ? 1 : 0;
                shellOwnOutwardFaceCounts[shellOfFace[activeFace]] += ownShell == TriangleBvh.FACING_OUT_OF_VOLUME ? 1 : 0;
                double[] depths = ownShell == TriangleBvh.FACING_INTO_VOLUME ? shellOwnInwardDepths : shellOwnOutwardDepths;
                depths[shellOfFace[activeFace]] = Math.max(depths[shellOfFace[activeFace]], shellCrossingGap[triangle]);
                triangle += corners - 2;
            }
        }
        int[] patchParent = UnionFind.singletons(Math.max(1, faceCount));
        for (int side = 0; side < faceSideCount; side++) {
            int edge = edgeOfFaceSide[side];
            if (edgeFaceUses[edge] == 2 && edgeForwardUses[edge] == 1) {
                int activeFace = Arrays.binarySearch(faceCornerStart, 0, faceCount + 1, side);
                activeFace = activeFace >= 0 ? activeFace : -activeFace - 2;
                UnionFind.union(patchParent, activeFace, edgeFirstFace[edge]);
            }
        }
        int[] facesOfRoot = new int[Math.max(1, faceCount)];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            facesOfRoot[UnionFind.find(patchParent, activeFace)]++;
        }
        long[] patchOrder = new long[faceCount];
        int patches = 0;
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            if (facesOfRoot[activeFace] > 0 && UnionFind.find(patchParent, activeFace) == activeFace) {
                patchOrder[patches++] = ((long) (Integer.MAX_VALUE - facesOfRoot[activeFace])
                        << KEY_SHIFT) | activeFace;
            }
        }
        Arrays.sort(patchOrder, 0, patches);
        int[] patchOfRoot = new int[Math.max(1, faceCount)];
        for (int patch = 0; patch < patches; patch++) {
            patchOfRoot[(int) (patchOrder[patch] & KEY_MASK)] = patch;
        }
        patchFaceCounts = new int[patches];
        patchInwardFaceCounts = new int[patches];
        patchBounds = new float[patches * BOUNDS_FLOATS];
        for (int patch = 0; patch < patches; patch++) {
            Arrays.fill(patchBounds, patch * BOUNDS_FLOATS, patch * BOUNDS_FLOATS + BOUNDS_FLOATS / 2,
                    Float.POSITIVE_INFINITY);
            Arrays.fill(patchBounds, patch * BOUNDS_FLOATS + BOUNDS_FLOATS / 2,
                    (patch + 1) * BOUNDS_FLOATS, Float.NEGATIVE_INFINITY);
        }
        shellSignedVolumes = new double[shellCount];
        shellInwardFaceCounts = new int[shellCount];
        shellBounds = new float[shellCount * BOUNDS_FLOATS];
        for (int slot = 0; slot < shellBounds.length; slot++) {
            shellBounds[slot] = slot % BOUNDS_FLOATS < BOUNDS_FLOATS / 2 ? Float.POSITIVE_INFINITY
                    : Float.NEGATIVE_INFINITY;
        }
        double[] shellCentroid = new double[shellCount * 3];
        int[] shellCornerCounts = new int[shellCount];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int shell = shellOfFace[activeFace];
            for (int side = faceCornerStart[activeFace]; side < faceCornerStart[activeFace + 1];
                    side++) {
                shellCentroid[shell * 3] += positionX[faceCorners[side]];
                shellCentroid[shell * 3 + 1] += positionY[faceCorners[side]];
                shellCentroid[shell * 3 + 2] += positionZ[faceCorners[side]];
                shellCornerCounts[shell]++;
            }
        }
        for (int slot = 0; slot < shellCentroid.length; slot++) {
            shellCentroid[slot] /= Math.max(1, shellCornerCounts[slot / 3]);
        }
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int patch = patchOfRoot[UnionFind.find(patchParent, activeFace)];
            patchFaceCounts[patch]++;
            patchInwardFaceCounts[patch] += inwardOfFace[activeFace] ? 1 : 0;
            int shell = shellOfFace[activeFace];
            shellInwardFaceCounts[shell] += inwardOfFace[activeFace] ? 1 : 0;
            int shellBox = shell * BOUNDS_FLOATS;
            int box = patch * BOUNDS_FLOATS;
            for (int side = faceCornerStart[activeFace]; side < faceCornerStart[activeFace + 1];
                    side++) {
                float[][] axes = { positionX, positionY, positionZ };
                for (int slot = 0; slot < BOUNDS_FLOATS; slot++) {
                    float value = axes[slot % axes.length][faceCorners[side]];
                    boolean upper = slot >= axes.length;
                    patchBounds[box + slot] = upper ? Math.max(patchBounds[box + slot], value)
                            : Math.min(patchBounds[box + slot], value);
                    shellBounds[shellBox + slot] = upper ? Math.max(shellBounds[shellBox + slot], value)
                            : Math.min(shellBounds[shellBox + slot], value);
                }
            }
            double originX = shellCentroid[shell * 3];
            double originY = shellCentroid[shell * 3 + 1];
            double originZ = shellCentroid[shell * 3 + 2];
            int anchor = faceCorners[faceCornerStart[activeFace]];
            double anchorX = positionX[anchor] - originX;
            double anchorY = positionY[anchor] - originY;
            double anchorZ = positionZ[anchor] - originZ;
            for (int side = faceCornerStart[activeFace] + 2; side < faceCornerStart[activeFace + 1];
                    side++) {
                int second = faceCorners[side - 1];
                int third = faceCorners[side];
                double secondX = positionX[second] - originX;
                double secondY = positionY[second] - originY;
                double secondZ = positionZ[second] - originZ;
                double thirdX = positionX[third] - originX;
                double thirdY = positionY[third] - originY;
                double thirdZ = positionZ[third] - originZ;
                shellSignedVolumes[shell] += (anchorX * (secondY * thirdZ - secondZ * thirdY)
                        - anchorY * (secondX * thirdZ - secondZ * thirdX)
                        + anchorZ * (secondX * thirdY - secondY * thirdX))
                        / TETRAHEDRON_VOLUME_DIVISOR;
            }
        }
    }

    /**
     * Reads positions into dense arrays and records where each vertex id landed.
     *
     * @param mesh mesh being analysed
     */
    private void readVertices(MeshTopology mesh) {
        vertexCount = mesh.vertexCount();
        positionX = new float[vertexCount];
        positionY = new float[vertexCount];
        positionZ = new float[vertexCount];
        int maxVertexId = -1;
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            maxVertexId = Math.max(maxVertexId, mesh.vertexIdAt(activeVertex));
        }
        denseVertexOfId = new int[maxVertexId + 1];
        Arrays.fill(denseVertexOfId, -1);
        Vector3f position = new Vector3f();
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            int vertexId = mesh.vertexIdAt(activeVertex);
            denseVertexOfId[vertexId] = activeVertex;
            mesh.vertexPosition(vertexId, position);
            positionX[activeVertex] = position.x;
            positionY[activeVertex] = position.y;
            positionZ[activeVertex] = position.z;
        }
    }

    /**
     * Flattens every face's corner vertices into one dense array in winding order.
     *
     * @param mesh mesh being analysed
     */
    private void readFaces(MeshTopology mesh) {
        faceCount = mesh.faceCount();
        faceCornerStart = new int[faceCount + 1];
        triangleCount = 0;
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int corners = mesh.faceVertexCount(mesh.faceIdAt(activeFace));
            faceCornerStart[activeFace + 1] = faceCornerStart[activeFace] + corners;
            triangleCount += Math.max(0, corners - 2);
        }
        faceSideCount = faceCornerStart[faceCount];
        faceCorners = new int[faceSideCount];
        normalAgainstWinding = new boolean[faceCount];
        Vector3f stored = new Vector3f();
        Vector3f sum = new Vector3f();
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            int start = faceCornerStart[activeFace];
            int corners = faceCornerStart[activeFace + 1] - start;
            sum.zero();
            for (int corner = 0; corner < corners; corner++) {
                faceCorners[start + corner] = denseVertexOfId[mesh.faceVertexAt(faceId, corner)];
                sum.add(mesh.vertexNormal(mesh.faceVertexAt(faceId, corner), stored));
            }
            double windingX = 0;
            double windingY = 0;
            double windingZ = 0;
            for (int corner = 0; corner < corners; corner++) {
                int from = faceCorners[start + corner];
                int to = faceCorners[start + (corner + 1) % corners];
                windingX += (positionY[from] - positionY[to]) * (positionZ[from] + positionZ[to]);
                windingY += (positionZ[from] - positionZ[to]) * (positionX[from] + positionX[to]);
                windingZ += (positionX[from] - positionX[to]) * (positionY[from] + positionY[to]);
            }
            normalAgainstWinding[activeFace] = windingX * sum.x + windingY * sum.y + windingZ * sum.z < 0;
        }
    }

    /**
     * Assigns an edge index to every distinct vertex pair the faces run along, counting the sides
     * on each edge and recording the directed boundary edge leaving each vertex.
     */
    private void buildEdges() {
        int capacity = 1;
        while (capacity < Math.max(1, faceSideCount) * 2) {
            capacity <<= 1;
        }
        int mask = capacity - 1;
        long[] slotKeys = new long[capacity];
        int[] slotEdge = new int[capacity];
        Arrays.fill(slotKeys, Long.MIN_VALUE);
        edgeOfFaceSide = new int[faceSideCount];
        edgeFaceUses = new int[faceSideCount];
        edgeFirstFace = new int[faceSideCount];
        edgeLowVertex = new int[faceSideCount];
        edgeHighVertex = new int[faceSideCount];
        edgeForwardUses = new int[faceSideCount];
        Arrays.fill(edgeFirstFace, -1);
        edgeCount = 0;
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int start = faceCornerStart[activeFace];
            int corners = faceCornerStart[activeFace + 1] - start;
            for (int corner = 0; corner < corners; corner++) {
                int from = faceCorners[start + corner];
                int to = faceCorners[start + (corner + 1) % corners];
                long key = from < to
                        ? ((long) from << KEY_SHIFT) | to
                        : ((long) to << KEY_SHIFT) | from;
                int slot = (int) (MeshMergeByDistance.mixKey(key) & mask);
                while (slotKeys[slot] != Long.MIN_VALUE && slotKeys[slot] != key) {
                    slot = (slot + 1) & mask;
                }
                if (slotKeys[slot] == Long.MIN_VALUE) {
                    slotKeys[slot] = key;
                    slotEdge[slot] = edgeCount++;
                    edgeLowVertex[slotEdge[slot]] = Math.min(from, to);
                    edgeHighVertex[slotEdge[slot]] = Math.max(from, to);
                }
                int edge = slotEdge[slot];
                edgeOfFaceSide[start + corner] = edge;
                edgeFaceUses[edge]++;
                if (from < to) {
                    edgeForwardUses[edge]++;
                }
                if (edgeFirstFace[edge] < 0) {
                    edgeFirstFace[edge] = activeFace;
                }
            }
        }
        boundaryEdgeCount = 0;
        nonManifoldEdgeCount = 0;
        unorientedEdgeCount = 0;
        for (int edge = 0; edge < edgeCount; edge++) {
            int uses = edgeFaceUses[edge];
            if (uses == 1) {
                boundaryEdgeCount++;
            } else if (uses > 2) {
                nonManifoldEdgeCount++;
            } else if (edgeForwardUses[edge] != 1) {
                unorientedEdgeCount++;
            }
        }
        markBoundaryTraversal();
    }

    /**
     * The edges a half-edge mesh cannot hold, in edge order: three or more faces on one edge, or two
     * faces that run it the same way.
     *
     * @param limit most edges to return
     * @return six floats per edge, its two end positions, at most {@code limit} edges
     */
    public float[] unpairableEdgePositions(int limit) {
        float[] ends = new float[limit * FLOATS_PER_EDGE_ENDS];
        int found = 0;
        for (int edge = 0; edge < edgeCount && found < limit; edge++) {
            boolean unpairable = edgeFaceUses[edge] > 2 || edgeFaceUses[edge] == 2 && edgeForwardUses[edge] != 1;
            if (unpairable) {
                int low = edgeLowVertex[edge];
                int high = edgeHighVertex[edge];
                int at = found++ * FLOATS_PER_EDGE_ENDS;
                ends[at] = positionX[low];
                ends[at + 1] = positionY[low];
                ends[at + 2] = positionZ[low];
                ends[at + 3] = positionX[high];
                ends[at + 4] = positionY[high];
                ends[at + 5] = positionZ[high];
            }
        }
        return Arrays.copyOf(ends, found * FLOATS_PER_EDGE_ENDS);
    }

    /**
     * Where the faces {@link #inwardFaceCount} counts sit, in face order.
     *
     * @param limit most faces to return
     * @return three floats per face, the average of its corners, at most {@code limit} faces
     */
    public float[] inwardFaceCentroids(int limit) {
        float[][] axes = {positionX, positionY, positionZ};
        float[] centroids = new float[Math.min(limit, inwardFaceCount) * axes.length];
        int found = 0;
        for (int activeFace = 0; activeFace < faceCount && found * axes.length < centroids.length; activeFace++) {
            if (inwardOfFace[activeFace]) {
                int start = faceCornerStart[activeFace];
                int end = faceCornerStart[activeFace + 1];
                for (int axis = 0; axis < axes.length; axis++) {
                    for (int side = start; side < end; side++) {
                        centroids[found * axes.length + axis] += axes[axis][faceCorners[side]] / (end - start);
                    }
                }
                found++;
            }
        }
        return centroids;
    }

    /** Records, per vertex, the boundary edge that leaves it, and where two of them collide. */
    private void markBoundaryTraversal() {
        boundaryNextVertex = new int[vertexCount];
        boundaryFaceOfVertex = new int[vertexCount];
        ambiguousBoundaryVertex = new boolean[vertexCount];
        Arrays.fill(boundaryNextVertex, -1);
        Arrays.fill(boundaryFaceOfVertex, -1);
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int start = faceCornerStart[activeFace];
            int corners = faceCornerStart[activeFace + 1] - start;
            for (int corner = 0; corner < corners; corner++) {
                if (edgeFaceUses[edgeOfFaceSide[start + corner]] != 1) {
                    continue;
                }
                int from = faceCorners[start + corner];
                int to = faceCorners[start + (corner + 1) % corners];
                if (boundaryNextVertex[to] >= 0) {
                    ambiguousBoundaryVertex[to] = true;
                } else {
                    boundaryNextVertex[to] = from;
                    boundaryFaceOfVertex[to] = activeFace;
                }
            }
        }
        nonManifoldBoundaryVertexCount = 0;
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            if (ambiguousBoundaryVertex[activeVertex]) {
                nonManifoldBoundaryVertexCount++;
            }
        }
    }

    /**
     * Unions faces across every shared edge, orders the resulting shells largest first and fills
     * the per-shell vertex, edge and Euler tables.
     */
    private void findShells() {
        int[] parent = UnionFind.singletons(Math.max(1, faceCount));
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int start = faceCornerStart[activeFace];
            int corners = faceCornerStart[activeFace + 1] - start;
            for (int corner = 0; corner < corners; corner++) {
                int edge = edgeOfFaceSide[start + corner];
                if (edgeFaceUses[edge] > 1) {
                    UnionFind.union(parent, activeFace, edgeFirstFace[edge]);
                }
            }
        }
        shellOfFace = UnionFind.classes(parent, activeFace -> activeFace < faceCount);
        int discovered = Arrays.stream(shellOfFace).max().orElse(-1) + 1;
        shellCount = discovered;
        int[] facesPerDiscovered = new int[discovered];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            facesPerDiscovered[shellOfFace[activeFace]]++;
        }
        int[] order = ranked(discovered, shell -> -facesPerDiscovered[shell]);
        int[] rankOfDiscovered = new int[discovered];
        for (int rank = 0; rank < discovered; rank++) {
            rankOfDiscovered[order[rank]] = rank;
        }
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            shellOfFace[activeFace] = rankOfDiscovered[shellOfFace[activeFace]];
        }
        shellFaceCounts = new int[discovered];
        shellVertexCounts = new int[discovered];
        shellEdgeCounts = new int[discovered];
        shellBoundaryEdgeCounts = new int[discovered];
        shellBoundaryLoopCounts = new int[discovered];
        shellUnorientedEdgeCounts = new int[discovered];
        shellReversedNormalFaceCounts = new int[discovered];
        shellOwnInwardFaceCounts = new int[discovered];
        shellOwnOutwardFaceCounts = new int[discovered];
        shellOwnInwardDepths = new double[discovered];
        shellOwnOutwardDepths = new double[discovered];
        shellEulerCharacteristics = new int[discovered];
        vertexShellStamp = new int[vertexCount];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int shell = shellOfFace[activeFace];
            shellFaceCounts[shell]++;
            shellReversedNormalFaceCounts[shell] += normalAgainstWinding[activeFace] ? 1 : 0;
            int start = faceCornerStart[activeFace];
            int corners = faceCornerStart[activeFace + 1] - start;
            for (int corner = 0; corner < corners; corner++) {
                int activeVertex = faceCorners[start + corner];
                if (vertexShellStamp[activeVertex] != shell + 1) {
                    vertexShellStamp[activeVertex] = shell + 1;
                    shellVertexCounts[shell]++;
                }
            }
        }
        isolatedVertexCount = 0;
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            if (vertexShellStamp[activeVertex] == 0) {
                isolatedVertexCount++;
            }
        }
        for (int edge = 0; edge < edgeCount; edge++) {
            int shell = shellOfFace[edgeFirstFace[edge]];
            shellEdgeCounts[shell]++;
            if (edgeFaceUses[edge] == 1) {
                shellBoundaryEdgeCounts[shell]++;
            } else if (edgeFaceUses[edge] == 2 && edgeForwardUses[edge] != 1) {
                shellUnorientedEdgeCounts[shell]++;
            }
        }
        for (int shell = 0; shell < discovered; shell++) {
            shellEulerCharacteristics[shell] =
                    shellVertexCounts[shell] - shellEdgeCounts[shell] + shellFaceCounts[shell];
        }
    }

    /**
     * Follows the boundary traversal into closed loops, measuring each loop's perimeter and
     * vector area, and orders the loops longest first.
     */
    private void walkBoundaryLoops() {
        boolean[] walked = new boolean[vertexCount];
        int[] loop = new int[vertexCount];
        int[] discoveredEdgeCounts = new int[vertexCount];
        double[] discoveredPerimeters = new double[vertexCount];
        double[] discoveredAreas = new double[vertexCount];
        int[] discoveredShells = new int[vertexCount];
        int discovered = 0;
        int loopEdgeTotal = 0;
        for (int start = 0; start < vertexCount; start++) {
            if (boundaryNextVertex[start] < 0 || walked[start]) {
                continue;
            }
            int length = 0;
            boolean closed = true;
            int activeVertex = start;
            do {
                if (walked[activeVertex] || ambiguousBoundaryVertex[activeVertex]
                        || length >= vertexCount) {
                    closed = false;
                    break;
                }
                walked[activeVertex] = true;
                loop[length++] = activeVertex;
                activeVertex = boundaryNextVertex[activeVertex];
            } while (activeVertex != start && activeVertex >= 0);
            if (!closed || activeVertex != start) {
                continue;
            }
            loopEdgeTotal += length;
            double perimeter = 0;
            double areaX = 0;
            double areaY = 0;
            double areaZ = 0;
            for (int index = 0; index < length; index++) {
                int here = loop[index];
                int next = loop[(index + 1) % length];
                double deltaX = positionX[next] - positionX[here];
                double deltaY = positionY[next] - positionY[here];
                double deltaZ = positionZ[next] - positionZ[here];
                perimeter += Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);
                areaX += (double) positionY[here] * positionZ[next]
                        - (double) positionZ[here] * positionY[next];
                areaY += (double) positionZ[here] * positionX[next]
                        - (double) positionX[here] * positionZ[next];
                areaZ += (double) positionX[here] * positionY[next]
                        - (double) positionY[here] * positionX[next];
            }
            discoveredEdgeCounts[discovered] = length;
            discoveredPerimeters[discovered] = perimeter;
            discoveredAreas[discovered] =
                    0.5 * Math.sqrt(areaX * areaX + areaY * areaY + areaZ * areaZ);
            discoveredShells[discovered] = shellOfFace[boundaryFaceOfVertex[loop[0]]];
            discovered++;
        }
        boundaryLoopCount = discovered;
        unwalkedBoundaryEdgeCount = boundaryEdgeCount - loopEdgeTotal;
        int[] order = ranked(discovered, hole -> -discoveredEdgeCounts[hole]);
        loopEdgeCounts = new int[discovered];
        loopPerimeters = new double[discovered];
        loopAreas = new double[discovered];
        loopShells = new int[discovered];
        for (int rank = 0; rank < discovered; rank++) {
            int hole = order[rank];
            loopEdgeCounts[rank] = discoveredEdgeCounts[hole];
            loopPerimeters[rank] = discoveredPerimeters[hole];
            loopAreas[rank] = discoveredAreas[hole];
            loopShells[rank] = discoveredShells[hole];
            shellBoundaryLoopCounts[discoveredShells[hole]]++;
        }
    }

    /**
     * Clusters vertices closer than {@link #duplicateTolerance} through a cell grid, leaving the
     * cluster count and the surplus vertices a weld at that distance would remove.
     */
    private void countDuplicatePositions() {
        distinctPositionCount = vertexCount;
        duplicatePositionVertexCount = 0;
        if (duplicateTolerance <= 0 || vertexCount == 0) {
            return;
        }
        float cell = Math.max((float) duplicateTolerance, SMALLEST_CELL);
        int[] cellX = new int[vertexCount];
        int[] cellY = new int[vertexCount];
        int[] cellZ = new int[vertexCount];
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            cellX[activeVertex] = (int) Math.floor(positionX[activeVertex] / cell);
            cellY[activeVertex] = (int) Math.floor(positionY[activeVertex] / cell);
            cellZ[activeVertex] = (int) Math.floor(positionZ[activeVertex] / cell);
        }
        int capacity = 1;
        while (capacity < vertexCount * 2) {
            capacity <<= 1;
        }
        int mask = capacity - 1;
        long[] gridKeys = new long[capacity];
        int[] gridHead = new int[capacity];
        Arrays.fill(gridKeys, Long.MIN_VALUE);
        Arrays.fill(gridHead, -1);
        int[] nextInCell = new int[vertexCount];
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            long key = MeshMergeByDistance.packCell(cellX[activeVertex], cellY[activeVertex],
                    cellZ[activeVertex]);
            int slot = (int) (MeshMergeByDistance.mixKey(key) & mask);
            while (gridKeys[slot] != Long.MIN_VALUE && gridKeys[slot] != key) {
                slot = (slot + 1) & mask;
            }
            gridKeys[slot] = key;
            nextInCell[activeVertex] = gridHead[slot];
            gridHead[slot] = activeVertex;
        }
        int[] parent = UnionFind.singletons(vertexCount);
        double toleranceSquared = duplicateTolerance * duplicateTolerance;
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            for (int stepX = -1; stepX <= 1; stepX++) {
                for (int stepY = -1; stepY <= 1; stepY++) {
                    for (int stepZ = -1; stepZ <= 1; stepZ++) {
                        long key = MeshMergeByDistance.packCell(cellX[activeVertex] + stepX,
                                cellY[activeVertex] + stepY, cellZ[activeVertex] + stepZ);
                        int slot = (int) (MeshMergeByDistance.mixKey(key) & mask);
                        while (gridKeys[slot] != Long.MIN_VALUE && gridKeys[slot] != key) {
                            slot = (slot + 1) & mask;
                        }
                        if (gridKeys[slot] != key) {
                            continue;
                        }
                        for (int other = gridHead[slot]; other >= 0; other = nextInCell[other]) {
                            if (other <= activeVertex) {
                                continue;
                            }
                            double deltaX = positionX[activeVertex] - positionX[other];
                            double deltaY = positionY[activeVertex] - positionY[other];
                            double deltaZ = positionZ[activeVertex] - positionZ[other];
                            if (deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ
                                    < toleranceSquared) {
                                UnionFind.union(parent, activeVertex, other);
                            }
                        }
                    }
                }
            }
        }
        int clusters = 0;
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            if (UnionFind.find(parent, activeVertex) == activeVertex) {
                clusters++;
            }
        }
        distinctPositionCount = clusters;
        duplicatePositionVertexCount = vertexCount - clusters;
    }

    /**
     * Whether a shell is turned inside out: closed and consistently wound, with a negative signed
     * volume and most faces inward by ray parity, so a cavity's shell, facing into its void, is not.
     *
     * @param shell index into the {@code shell*} arrays
     * @return true when the shell's faces point into its own solid
     */
    public boolean isWoundInward(int shell) {
        return shellBoundaryEdgeCounts[shell] == 0 && shellUnorientedEdgeCounts[shell] == 0
                && shellSignedVolumes[shell] < 0 && 2 * shellInwardFaceCounts[shell] > shellFaceCounts[shell];
    }

    /**
     * Whether a shell shades inside out: most of its faces carry stored normals against their
     * winding, which a renderer lighting by those normals draws as the inside.
     *
     * @param shell index into the {@code shell*} arrays
     * @return true when more than half the shell's faces have reversed normals
     */
    public boolean isShadedInward(int shell) {
        return 2 * shellReversedNormalFaceCounts[shell] > shellFaceCounts[shell];
    }

    /**
     * Shells turned inside out, by winding ({@link #isWoundInward}) or by stored normals
     * ({@link #isShadedInward}), after {@link #analyze}.
     *
     * @return how many shells are turned inside out either way
     */
    public int inwardShellCount() {
        int inward = 0;
        for (int shell = 0; shell < shellFaceCounts.length; shell++) {
            inward += isWoundInward(shell) || isShadedInward(shell) ? 1 : 0;
        }
        return inward;
    }

    /**
     * Faces a closed, consistently wound shell folds through itself: those whose parity over the
     * shell alone disagrees with the sign of its volume, as where a press pushes the surface
     * through its neighbours. Zero for an open or unoriented shell, whose parity means nothing.
     *
     * @param shell index into the {@code shell*} arrays
     * @return the shell's folded faces
     */
    public int foldedFaceCount(int shell) {
        if (shellBoundaryEdgeCounts[shell] != 0 || shellUnorientedEdgeCounts[shell] != 0
                || shellSignedVolumes[shell] == 0) {
            return 0;
        }
        return shellSignedVolumes[shell] > 0 ? shellOwnInwardFaceCounts[shell]
                : shellOwnOutwardFaceCounts[shell];
    }

    /**
     * How deep a shell's fold runs: of its folded faces, the largest distance from one to the
     * nearest other face of the shell along its parity line.
     *
     * @param shell index into the {@code shell*} arrays
     * @return the depth in mesh units, zero when the shell has no folded face
     */
    public double foldDepth(int shell) {
        if (foldedFaceCount(shell) == 0) {
            return 0;
        }
        return shellSignedVolumes[shell] > 0 ? shellOwnInwardDepths[shell] : shellOwnOutwardDepths[shell];
    }

    /**
     * Folded faces of every shell, by {@link #foldedFaceCount(int)}, after {@link #analyze}.
     *
     * @return the mesh's folded faces
     */
    public int foldedFaceCount() {
        int folded = 0;
        for (int shell = 0; shell < shellFaceCounts.length; shell++) {
            folded += foldedFaceCount(shell);
        }
        return folded;
    }

    /**
     * Indices ordered by a key, ascending, ties by index.
     *
     * @param count indices to order
     * @param key   per index its key
     * @return the indices in that order
     */
    public static int[] ranked(int count, IntUnaryOperator key) {
        return IntStream.range(0, count).boxed().sorted(Comparator.comparingInt(key::applyAsInt))
                .mapToInt(Integer::intValue).toArray();
    }

    /**
     * The whole analysis as text, counts first and then the shell and loop tables. Byte-stable
     * across runs over the same mesh.
     *
     * @return multi-line report ending in a newline
     */
    public String toText() {
        StringBuilder text = new StringBuilder();
        text.append("mesh topology\n");
        appendCount(text, "vertexCount", vertexCount);
        appendCount(text, "edgeCount", edgeCount);
        appendCount(text, "faceCount", faceCount);
        appendCount(text, "faceSideCount", faceSideCount);
        appendCount(text, "triangleCount", triangleCount);
        appendCount(text, "eulerCharacteristic", eulerCharacteristic);
        appendCount(text, "inwardFaceCount", inwardFaceCount);
        appendCount(text, "boundaryEdgeCount", boundaryEdgeCount);
        appendCount(text, "nonManifoldEdgeCount", nonManifoldEdgeCount);
        appendCount(text, "unorientedEdgeCount", unorientedEdgeCount);
        appendCount(text, "isolatedVertexCount", isolatedVertexCount);
        appendCount(text, "nonManifoldBoundaryVertexCount", nonManifoldBoundaryVertexCount);
        appendCount(text, "unwalkedBoundaryEdgeCount", unwalkedBoundaryEdgeCount);
        appendCount(text, "duplicatePositionVertexCount", duplicatePositionVertexCount);
        appendCount(text, "distinctPositionCount", distinctPositionCount);
        appendCount(text, "shellCount", shellCount);
        appendCount(text, "boundaryLoopCount", boundaryLoopCount);
        for (int shell = 0; shell < shellFaceCounts.length; shell++) {
            text.append("  shell ").append(shell)
                    .append(" faces=").append(shellFaceCounts[shell])
                    .append(" vertices=").append(shellVertexCounts[shell])
                    .append(" edges=").append(shellEdgeCounts[shell])
                    .append(" boundaryEdges=").append(shellBoundaryEdgeCounts[shell])
                    .append(" loops=").append(shellBoundaryLoopCounts[shell])
                    .append(" euler=").append(shellEulerCharacteristics[shell])
                    .append(" inwardFaces=").append(shellInwardFaceCounts[shell])
                    .append(" unorientedEdges=").append(shellUnorientedEdgeCounts[shell])
                    .append(" foldedFaces=").append(foldedFaceCount(shell))
                    .append('\n');
        }
        for (int loop = 0; loop < loopEdgeCounts.length; loop++) {
            text.append("  loop ").append(loop)
                    .append(" edges=").append(loopEdgeCounts[loop])
                    .append(" perimeter=").append((float) loopPerimeters[loop])
                    .append(" area=").append((float) loopAreas[loop])
                    .append(" shell=").append(loopShells[loop])
                    .append('\n');
        }
        return text.toString();
    }

    /**
     * Appends one {@code name=value} line at the report's indent.
     *
     * @param text builder to append to
     * @param name field name to print
     * @param value value to print
     */
    private static void appendCount(StringBuilder text, String name, int value) {
        text.append("  ").append(name).append('=').append(value).append('\n');
    }
}
