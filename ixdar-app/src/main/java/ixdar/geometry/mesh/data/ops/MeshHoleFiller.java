package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.joml.Vector3d;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;
import ixdar.numeric.sparse.AdaptiveSolver;
import ixdar.platform.Platforms;

/**
 * Fills one boundary loop after Liepa 2003 (Filling holes in meshes, SGP): minimum-area
 * triangulation, density refinement, biharmonic fairing.
 *
 * <p>Local indices run loop, then the surrounding ring the fairing holds fixed with it, then the
 * vertices minted here. The caller maps them back.
 */
public final class MeshHoleFiller {

    public static final int TRIANGLE_CORNERS = 3;

    public static final int MAX_LOOP_LENGTH = 4096;

    private static final double REFINE_ALPHA = 1.4142135623730951;

    private static final int DEFAULT_REFINE_ROUNDS = 8;

    private static final int DEFAULT_FAIRING_ITERATIONS = 4000;

    private static final double FAIRING_TOLERANCE = 1e-12;

    private static final double FAIRING_NORM_FLOOR = 1e-300;

    private static final int RELAX_PASSES = 8;

    private static final int GROWTH = 2;

    private static final int PARALLEL_LOOP_LENGTH = 256;

    private static final int SPLIT_LOOP_LENGTH = 256;

    private static final int CUT_SHARE = 4;

    private static final int PACKED_VERTEX_BITS = 20;

    private static final int PACKED_POSITION_BITS = 23;

    private static final int MAX_FAIRING_BACKTRACK_STEPS = 8;

    private static final double DIHEDRAL_TIE_TOLERANCE = 1e-6;

    /** Loop vertex positions in traversal order. */
    public PackedPoints loopPositions = new PackedPoints(0);

    /** Outward unit normal of the adjacent surface face across each loop edge, or empty when unknown. */
    public PackedPoints loopEdgeNormals = new PackedPoints(0);

    /** Mean incident mesh edge length per loop vertex, the density the refinement matches. */
    public double[] loopSigma = new double[0];

    /** Surrounding-ring vertex positions; held fixed with the loop so the patch meets the
     * surface's tangent rather than flattening against it. */
    public PackedPoints ringPositions = new PackedPoints(0);

    /** Vertices in the surrounding ring; local indices {@code [loopLength, loopLength + ringCount)}. */
    public int ringCount;

    /**
     * The mesh faces round the loop vertices as local corners, three per face: they give the loop
     * vertices their whole one-ring, and its cotangent weights, in the fairing operator.
     */
    public int[] surfaceTriangles = new int[0];

    /** Vertices in the loop. */
    public int loopLength;

    /**
     * Packed {@code (min, max)} local index pairs the triangulation may not use as a chord because
     * the mesh already carries that edge elsewhere. Sorted ascending.
     */
    public long[] forbiddenChords = new long[0];

    /** Cap on the fairing solve's conjugate-gradient iterations; zero skips the solve. */
    public int fairingIterations = DEFAULT_FAIRING_ITERATIONS;

    /** Refinement rounds; zero fills with the bare minimum-area triangulation. */
    public int refineRounds = DEFAULT_REFINE_ROUNDS;

    /** Whether {@link #build()} produced a triangulation. */
    public boolean filled;

    /** Local vertex indices, three per triangle. */
    public int[] triangles = new int[0];

    /** Triangles in {@link #triangles}. */
    public int triangleCount;

    /** Local vertex positions, loop vertices first, then the ring, then minted ones. */
    public PackedPoints vertexPositions = new PackedPoints(0);

    /** Density scale per local vertex, parallel to {@link #vertexPositions}. */
    public double[] vertexSigma = new double[0];

    /** Local vertices, {@link #loopLength} of which are the loop's own. */
    public int vertexCount;

    /** Neighbour list offsets used by the fairing pass, {@code vertexCount + 1} long. */
    private int[] neighbourStart = new int[0];

    /** Neighbour vertex indices used by the fairing pass. */
    private int[] neighbours = new int[0];

    /** Harmonic weight per neighbour entry, parallel to {@link #neighbours}. */
    private double[] weights = new double[0];

    /** Per local vertex the sum of its neighbour weights, {@code ω(v)}. */
    private double[] weightSums = new double[0];

    /** The minted vertices and their neighbours, whose umbrellas the fairing operator forms. */
    private int[] umbrellaRows = new int[0];

    /** Umbrella per local vertex, written for {@link #umbrellaRows} only. */
    private double[] umbrellaScratch = new double[0];

    /**
     * Triangulate, refine and fair the loop. Leaves {@link #filled} false when no triangulation
     * avoids the chords the mesh already carries.
     */
    public void build() {
        filled = false;
        triangleCount = 0;
        vertexCount = loopLength;
        if (loopLength < TRIANGLE_CORNERS || loopLength > MAX_LOOP_LENGTH) {
            return;
        }
        int fixedCount = loopLength + ringCount;
        vertexPositions = PackedPoints.concat(loopPositions.slice(0, loopLength), ringPositions.slice(0, ringCount));
        vertexSigma = Arrays.copyOf(loopSigma, fixedCount);
        vertexCount = fixedCount;
        if (!triangulate()) {
            return;
        }
        filled = true;
        refine();
        fair();
    }

    /**
     * L03 section 4 triangulation of the loop by interval dynamic programming, minimizing the
     * maximum dihedral angle first and total area on ties, skipping forbidden chords and flat
     * triangles.
     *
     * @return whether a triangulation exists under those restrictions
     */
    private boolean triangulate() {
        triangles = new int[(loopLength - 2) * TRIANGLE_CORNERS];
        triangleCount = 0;
        PackedPoints edgeNormals = loopEdgeNormals.size() == loopLength
                ? loopEdgeNormals : new PackedPoints(loopLength);
        return triangulate(IntStream.range(0, loopLength).toArray(), edgeNormals);
    }

    /**
     * Appends an L03 section 4 dihedral-and-area triangulation of one polygon over loop vertices,
     * cutting a polygon longer than {@link #SPLIT_LOOP_LENGTH} along a short chord first.
     *
     * @param polygon     loop indices in loop order; its last vertex joins back to its first
     * @param edgeNormals outward unit normal of the adjacent face per polygon edge, or zero
     * @return whether a triangulation exists under the chord restrictions
     */
    private boolean triangulate(int[] polygon, PackedPoints edgeNormals) {
        int n = polygon.length;
        if (n > SPLIT_LOOP_LENGTH) {
            int cutFrom = -1;
            int cutTo = -1;
            double shortest = Double.POSITIVE_INFINITY;
            for (int from = 0; from < n; from++) {
                for (int to = from + n / CUT_SHARE; to <= from + n - n / CUT_SHARE && to < n; to++) {
                    double length = loopPositions.distanceSquared(polygon[to], polygon[from]);
                    if (length < shortest && Arrays.binarySearch(forbiddenChords,
                            EdgeKey.undirected(polygon[from], polygon[to])) < 0) {
                        shortest = length;
                        cutFrom = from;
                        cutTo = to;
                    }
                }
            }
            if (cutFrom >= 0) {
                int before = triangleCount;
                int firstLength = cutTo - cutFrom + 1;
                PackedPoints firstNormals = new PackedPoints(firstLength);
                for (int index = 0; index < firstLength - 1; index++) {
                    firstNormals.set(index, edgeNormals.at(cutFrom + index));
                }
                int[] other = new int[n - (cutTo - cutFrom) + 1];
                System.arraycopy(polygon, cutTo, other, 0, n - cutTo);
                System.arraycopy(polygon, 0, other, n - cutTo, cutFrom + 1);
                PackedPoints otherNormals = new PackedPoints(other.length);
                for (int index = 0; index < n - cutTo; index++) {
                    otherNormals.set(index, edgeNormals.at(cutTo + index));
                }
                for (int index = 0; index < cutFrom; index++) {
                    otherNormals.set(n - cutTo + index, edgeNormals.at(index));
                }
                if (triangulate(Arrays.copyOfRange(polygon, cutFrom, cutTo + 1), firstNormals)
                        && triangulate(other, otherNormals)) {
                    return true;
                }
                triangleCount = before;
            }
        }
        double[][] areaCost = new double[n][n];
        double[][] areaToEnd = new double[n][n];
        double[][] dihedralCost = new double[n][n];
        double[][] dihedralToEnd = new double[n][n];
        double[][] normalX = new double[n][n];
        double[][] normalY = new double[n][n];
        double[][] normalZ = new double[n][n];
        int[][] split = new int[n][n];
        boolean[][] feasible = new boolean[n][n];
        boolean[][] feasibleToEnd = new boolean[n][n];
        for (int start = 0; start + 1 < n; start++) {
            feasible[start][start + 1] = true;
            feasibleToEnd[start + 1][start] = true;
            normalX[start][start + 1] = edgeNormals.get(start, 0);
            normalY[start][start + 1] = edgeNormals.get(start, 1);
            normalZ[start][start + 1] = edgeNormals.get(start, 2);
        }
        double closingNormalX = edgeNormals.get(n - 1, 0);
        double closingNormalY = edgeNormals.get(n - 1, 1);
        double closingNormalZ = edgeNormals.get(n - 1, 2);
        float[] xyz = loopPositions.array();
        int firstPoint = loopPositions.first();
        int stride = loopPositions.stride();
        for (int span = 2; span < n; span++) {
            int spanLength = span;
            IntStream starts = IntStream.range(0, n - span);
            (n >= PARALLEL_LOOP_LENGTH ? Platforms.get().parallel(starts) : starts).forEach(start -> {
                int end = start + spanLength;
                if (!(start == 0 && end == n - 1) && Arrays.binarySearch(forbiddenChords,
                        EdgeKey.undirected(polygon[start], polygon[end])) >= 0) {
                    return;
                }
                int atStart = firstPoint + polygon[start] * stride;
                int atEnd = firstPoint + polygon[end] * stride;
                double startX = xyz[atStart];
                double startY = xyz[atStart + 1];
                double startZ = xyz[atStart + 2];
                double acrossX = (double) xyz[atEnd] - startX;
                double acrossY = (double) xyz[atEnd + 1] - startY;
                double acrossZ = (double) xyz[atEnd + 2] - startZ;
                double bestDihedral = Double.POSITIVE_INFINITY;
                double bestArea = Double.POSITIVE_INFINITY;
                double bestNormalX = 0;
                double bestNormalY = 0;
                double bestNormalZ = 0;
                int bestSplit = -1;
                double[] areaFromStart = areaCost[start];
                double[] areaIntoEnd = areaToEnd[end];
                double[] dihedralFromStart = dihedralCost[start];
                double[] dihedralIntoEnd = dihedralToEnd[end];
                boolean[] feasibleFromStart = feasible[start];
                boolean[] feasibleToEndRow = feasibleToEnd[end];
                boolean closingEdge = start == 0 && end == n - 1;
                for (int middle = start + 1; middle < end; middle++) {
                    if (!feasibleFromStart[middle] || !feasibleToEndRow[middle]) {
                        continue;
                    }
                    double subDihedral = Math.max(dihedralFromStart[middle], dihedralIntoEnd[middle]);
                    if (subDihedral > bestDihedral + DIHEDRAL_TIE_TOLERANCE) {
                        continue;
                    }
                    int atMiddle = firstPoint + polygon[middle] * stride;
                    double alongX = (double) xyz[atMiddle] - startX;
                    double alongY = (double) xyz[atMiddle + 1] - startY;
                    double alongZ = (double) xyz[atMiddle + 2] - startZ;
                    double crossX = alongY * acrossZ - alongZ * acrossY;
                    double crossY = alongZ * acrossX - alongX * acrossZ;
                    double crossZ = alongX * acrossY - alongY * acrossX;
                    double doubleArea = Math.sqrt(crossX * crossX + crossY * crossY + crossZ * crossZ);
                    if (doubleArea == 0) {
                        continue;
                    }
                    double unitX = crossX / doubleArea;
                    double unitY = crossY / doubleArea;
                    double unitZ = crossZ / doubleArea;
                    double dihedral = Math.max(subDihedral,
                            Math.max(dihedralBend(unitX, unitY, unitZ,
                                            normalX[start][middle], normalY[start][middle], normalZ[start][middle]),
                                    dihedralBend(unitX, unitY, unitZ,
                                            normalX[middle][end], normalY[middle][end], normalZ[middle][end])));
                    if (closingEdge) {
                        dihedral = Math.max(dihedral,
                                dihedralBend(unitX, unitY, unitZ, closingNormalX, closingNormalY, closingNormalZ));
                    }
                    double candidateArea = areaFromStart[middle] + areaIntoEnd[middle] + 0.5 * doubleArea;
                    boolean better = dihedral + DIHEDRAL_TIE_TOLERANCE < bestDihedral
                            || (Math.abs(dihedral - bestDihedral) <= DIHEDRAL_TIE_TOLERANCE
                                    && candidateArea < bestArea);
                    if (better) {
                        bestDihedral = dihedral;
                        bestArea = candidateArea;
                        bestNormalX = unitX;
                        bestNormalY = unitY;
                        bestNormalZ = unitZ;
                        bestSplit = middle;
                    }
                }
                if (bestSplit >= 0) {
                    feasible[start][end] = true;
                    feasibleToEnd[end][start] = true;
                    areaCost[start][end] = bestArea;
                    areaToEnd[end][start] = bestArea;
                    dihedralCost[start][end] = bestDihedral;
                    dihedralToEnd[end][start] = bestDihedral;
                    normalX[start][end] = bestNormalX;
                    normalY[start][end] = bestNormalY;
                    normalZ[start][end] = bestNormalZ;
                    split[start][end] = bestSplit;
                }
            });
        }
        if (!feasible[0][n - 1]) {
            return false;
        }
        emit(polygon, split, 0, n - 1);
        return true;
    }

    /**
     * Monotone dihedral bend {@code 1 - dot(n1, n2)} in {@code [0, 2]} between a triangle's unit
     * normal and an adjacent face's unit normal, or zero when the adjacent normal is absent.
     *
     * @param unitX     triangle normal x
     * @param unitY     triangle normal y
     * @param unitZ     triangle normal z
     * @param adjacentX adjacent normal x
     * @param adjacentY adjacent normal y
     * @param adjacentZ adjacent normal z
     * @return bend in {@code [0, 2]}
     */
    private static double dihedralBend(double unitX, double unitY, double unitZ,
            double adjacentX, double adjacentY, double adjacentZ) {
        if (adjacentX * adjacentX + adjacentY * adjacentY + adjacentZ * adjacentZ == 0) {
            return 0;
        }
        return Math.max(0.0, 1.0 - (unitX * adjacentX + unitY * adjacentY + unitZ * adjacentZ));
    }

    /**
     * Walks the dynamic program's split table, appending one triangle per interval.
     *
     * @param polygon loop index per polygon position
     * @param split best split position per interval
     * @param start interval start
     * @param end interval end
     */
    private void emit(int[] polygon, int[][] split, int start, int end) {
        if (end <= start + 1) {
            return;
        }
        int middle = split[start][end];
        emit(polygon, split, start, middle);
        emit(polygon, split, middle, end);
        triangles[triangleCount * TRIANGLE_CORNERS] = polygon[start];
        triangles[triangleCount * TRIANGLE_CORNERS + 1] = polygon[middle];
        triangles[triangleCount * TRIANGLE_CORNERS + 2] = polygon[end];
        triangleCount++;
    }

    /**
     * Liepa's density refinement: split a patch triangle at its centroid whenever the centroid
     * stands further from every corner than the local edge scale allows, then relax the patch's
     * interior edges toward Delaunay and repeat.
     */
    private void refine() {
        for (int round = 0; round < refineRounds; round++) {
            boolean split = false;
            int existing = triangleCount;
            for (int triangle = 0; triangle < existing; triangle++) {
                if (splitAtCentroid(triangle)) {
                    split = true;
                }
            }
            if (!split) {
                return;
            }
            relax();
        }
    }

    /**
     * Splits one patch triangle into three at its centroid when Liepa's density test asks for it.
     *
     * @param triangle patch triangle index
     * @return whether the triangle was split
     */
    private boolean splitAtCentroid(int triangle) {
        int cornerA = triangles[triangle * TRIANGLE_CORNERS];
        int cornerB = triangles[triangle * TRIANGLE_CORNERS + 1];
        int cornerC = triangles[triangle * TRIANGLE_CORNERS + 2];
        Vector3f centre = vertexPositions.gather(Arrays.copyOfRange(triangles, triangle * TRIANGLE_CORNERS,
                (triangle + 1) * TRIANGLE_CORNERS)).centroid();
        double centroidSigma = (vertexSigma[cornerA] + vertexSigma[cornerB] + vertexSigma[cornerC])
                / TRIANGLE_CORNERS;
        if (!denser(cornerA, centre, centroidSigma) || !denser(cornerB, centre, centroidSigma)
                || !denser(cornerC, centre, centroidSigma)) {
            return false;
        }
        if (vertexCount == vertexSigma.length) {
            vertexSigma = Arrays.copyOf(vertexSigma, Math.max(vertexCount * GROWTH, vertexCount + 1));
        }
        int centroid = vertexPositions.append(centre);
        vertexSigma[vertexCount++] = centroidSigma;
        triangles[triangle * TRIANGLE_CORNERS + 2] = centroid;
        addTriangle(cornerB, cornerC, centroid);
        addTriangle(cornerC, cornerA, centroid);
        return true;
    }

    /**
     * Liepa's per-corner density test for a candidate centroid.
     *
     * @param corner patch vertex the centroid is measured against
     * @param centroid candidate position
     * @param centroidSigma density scale the candidate would take
     * @return true when the scaled distance beats both density scales
     */
    private boolean denser(int corner, Vector3f centroid, double centroidSigma) {
        double scaled = REFINE_ALPHA * Math.sqrt(vertexPositions.distanceSquared(corner, centroid));
        return scaled > vertexSigma[corner] && scaled > centroidSigma;
    }

    /**
     * Flips patch edges toward the Delaunay criterion, leaving loop edges and any flip that would
     * duplicate an existing edge alone.
     */
    private void relax() {
        for (int pass = 0; pass < RELAX_PASSES; pass++) {
            long[] edgeKeys = new long[triangleCount * TRIANGLE_CORNERS];
            int[] cornerOfEdge = new int[edgeKeys.length];
            for (int triangle = 0; triangle < triangleCount; triangle++) {
                for (int corner = 0; corner < TRIANGLE_CORNERS; corner++) {
                    int slot = triangle * TRIANGLE_CORNERS + corner;
                    int from = triangles[slot];
                    int to = triangles[triangle * TRIANGLE_CORNERS + (corner + 1) % TRIANGLE_CORNERS];
                    edgeKeys[slot] = EdgeKey.undirected(from, to);
                    cornerOfEdge[slot] = slot;
                }
            }
            sortByKey(edgeKeys, cornerOfEdge);
            boolean[] touched = new boolean[triangleCount];
            Set<Long> created = new HashSet<>();
            boolean flipped = false;
            int index = 0;
            while (index < edgeKeys.length) {
                int runEnd = index;
                while (runEnd < edgeKeys.length && edgeKeys[runEnd] == edgeKeys[index]) {
                    runEnd++;
                }
                if (runEnd - index == 2) {
                    int firstTriangle = cornerOfEdge[index] / TRIANGLE_CORNERS;
                    int secondTriangle = cornerOfEdge[index + 1] / TRIANGLE_CORNERS;
                    if (!touched[firstTriangle] && !touched[secondTriangle]
                            && flipEdge(cornerOfEdge[index], cornerOfEdge[index + 1], edgeKeys,
                                    created)) {
                        touched[firstTriangle] = true;
                        touched[secondTriangle] = true;
                        flipped = true;
                    }
                }
                index = runEnd;
            }
            if (!flipped) {
                return;
            }
        }
    }

    /**
     * Flips the patch edge shared by the two corner slots when the opposite angles exceed a
     * straight angle, the replacement edge does not already exist and both new triangles have area.
     *
     * @param firstSlot corner slot of one incident triangle
     * @param secondSlot corner slot of the other incident triangle
     * @param edgeKeys sorted patch edge keys, used to reject a duplicate replacement
     * @param created replacement edges this pass already minted
     * @return whether the flip happened
     */
    private boolean flipEdge(int firstSlot, int secondSlot, long[] edgeKeys, Set<Long> created) {
        int firstTriangle = firstSlot / TRIANGLE_CORNERS;
        int secondTriangle = secondSlot / TRIANGLE_CORNERS;
        int firstCorner = firstSlot % TRIANGLE_CORNERS;
        int secondCorner = secondSlot % TRIANGLE_CORNERS;
        int startVertex = triangles[firstSlot];
        int endVertex = triangles[firstTriangle * TRIANGLE_CORNERS + (firstCorner + 1) % TRIANGLE_CORNERS];
        int firstApex = triangles[firstTriangle * TRIANGLE_CORNERS
                + (firstCorner + 2) % TRIANGLE_CORNERS];
        int secondApex = triangles[secondTriangle * TRIANGLE_CORNERS
                + (secondCorner + 2) % TRIANGLE_CORNERS];
        if (firstApex == secondApex) {
            return false;
        }
        if (TriangleGeometry.cornerAngle(vertexPositions, firstApex, startVertex, endVertex)
                + TriangleGeometry.cornerAngle(vertexPositions, secondApex, startVertex, endVertex) <= Math.PI) {
            return false;
        }
        long replacement = EdgeKey.undirected(firstApex, secondApex);
        if (Arrays.binarySearch(edgeKeys, replacement) >= 0
                || Arrays.binarySearch(forbiddenChords, replacement) >= 0) {
            return false;
        }
        Vector3d newFirst = TriangleGeometry.cross(vertexPositions, startVertex, secondApex, firstApex);
        Vector3d newSecond = TriangleGeometry.cross(vertexPositions, secondApex, endVertex, firstApex);
        double newFirstLength = newFirst.length();
        double newSecondLength = newSecond.length();
        if (newFirstLength == 0 || newSecondLength == 0) {
            return false;
        }
        newFirst.div(newFirstLength);
        newSecond.div(newSecondLength);
        Vector3d oldFirst = TriangleGeometry.cross(vertexPositions, startVertex, endVertex, firstApex);
        Vector3d oldSecond = TriangleGeometry.cross(vertexPositions, endVertex, startVertex, secondApex);
        double oldFirstLength = oldFirst.length();
        double oldSecondLength = oldSecond.length();
        if (oldFirstLength > 0 && oldSecondLength > 0) {
            oldFirst.div(oldFirstLength);
            oldSecond.div(oldSecondLength);
            double newDihedralDot = newFirst.dot(newSecond);
            double oldDihedralDot = oldFirst.dot(oldSecond);
            if (newDihedralDot < Math.min(oldDihedralDot, 0.0)
                    || newFirst.dot(oldFirst) + newFirst.dot(oldSecond) <= 0
                    || newSecond.dot(oldFirst) + newSecond.dot(oldSecond) <= 0) {
                return false;
            }
        }
        if (!created.add(replacement)) {
            return false;
        }
        triangles[firstTriangle * TRIANGLE_CORNERS] = startVertex;
        triangles[firstTriangle * TRIANGLE_CORNERS + 1] = secondApex;
        triangles[firstTriangle * TRIANGLE_CORNERS + 2] = firstApex;
        triangles[secondTriangle * TRIANGLE_CORNERS] = secondApex;
        triangles[secondTriangle * TRIANGLE_CORNERS + 1] = endVertex;
        triangles[secondTriangle * TRIANGLE_CORNERS + 2] = firstApex;
        return true;
    }

    /**
     * L03 section 6: solves {@code U²(x) = 0} for the harmonic umbrella over the minted vertices,
     * holding the loop and the surrounding ring fixed so the patch leaves the surface along its
     * tangent. Matrix-free conjugate gradient on the symmetric form of that system.
     */
    private void fair() {
        int fixedCount = loopLength + ringCount;
        if (vertexCount == fixedCount || fairingIterations <= 0) {
            return;
        }
        buildNeighbours();
        boolean[] needed = new boolean[vertexCount];
        for (int vertex = fixedCount; vertex < vertexCount; vertex++) {
            needed[vertex] = true;
            for (int index = neighbourStart[vertex]; index < neighbourStart[vertex + 1]; index++) {
                needed[neighbours[index]] = true;
            }
        }
        umbrellaRows = IntStream.range(0, vertexCount)
                .filter(vertex -> needed[vertex]).toArray();
        umbrellaScratch = new double[vertexCount];
        double[] oldNormalX = new double[triangleCount];
        double[] oldNormalY = new double[triangleCount];
        double[] oldNormalZ = new double[triangleCount];
        for (int triangle = 0; triangle < triangleCount; triangle++) {
            int base = triangle * TRIANGLE_CORNERS;
            Vector3d cross = TriangleGeometry.cross(vertexPositions, triangles[base], triangles[base + 1],
                    triangles[base + 2]);
            oldNormalX[triangle] = cross.x;
            oldNormalY[triangle] = cross.y;
            oldNormalZ[triangle] = cross.z;
        }
        int mintedCount = vertexCount - fixedCount;
        PackedPoints beforeFair = vertexPositions.slice(fixedCount, mintedCount).copy();
        for (int axis = 0; axis < PackedPoints.XYZ; axis++) {
            solveCoordinate(axis, fixedCount);
        }
        PackedPoints afterFair = vertexPositions.slice(fixedCount, mintedCount).copy();
        double scale = 1.0;
        for (int step = 0; step <= MAX_FAIRING_BACKTRACK_STEPS; step++) {
            boolean inverted = false;
            for (int triangle = 0; triangle < triangleCount; triangle++) {
                double oldLenSq = oldNormalX[triangle] * oldNormalX[triangle]
                        + oldNormalY[triangle] * oldNormalY[triangle]
                        + oldNormalZ[triangle] * oldNormalZ[triangle];
                if (oldLenSq == 0.0) {
                    continue;
                }
                int base = triangle * TRIANGLE_CORNERS;
                Vector3d cross = TriangleGeometry.cross(vertexPositions, triangles[base], triangles[base + 1],
                        triangles[base + 2]);
                if (cross.x * oldNormalX[triangle] + cross.y * oldNormalY[triangle]
                        + cross.z * oldNormalZ[triangle] <= 0.0) {
                    inverted = true;
                    break;
                }
            }
            if (!inverted) {
                break;
            }
            scale = step == MAX_FAIRING_BACKTRACK_STEPS ? 0.0 : scale * 0.5;
            for (int minted = 0; minted < mintedCount; minted++) {
                float x = (float) (beforeFair.get(minted, 0)
                        + scale * (afterFair.get(minted, 0) - beforeFair.get(minted, 0)));
                float y = (float) (beforeFair.get(minted, 1)
                        + scale * (afterFair.get(minted, 1) - beforeFair.get(minted, 1)));
                float z = (float) (beforeFair.get(minted, 2)
                        + scale * (afterFair.get(minted, 2) - beforeFair.get(minted, 2)));
                vertexPositions.set(fixedCount + minted, x, y, z);
            }
        }
    }

    /**
     * Runs the fairing solve for one coordinate of {@link #vertexPositions} in double, writing the
     * result back over the minted vertices.
     *
     * @param axis the coordinate solved: 0 for x, 1 for y, 2 for z; vertices below
     *     {@code fixedCount} are the Dirichlet data and are not written
     * @param fixedCount local vertices held fixed: the loop and the surrounding ring
     */
    private void solveCoordinate(int axis, int fixedCount) {
        int unknowns = vertexCount - fixedCount;
        double[] boundaryOnly = new double[vertexCount];
        for (int vertex = 0; vertex < fixedCount; vertex++) {
            boundaryOnly[vertex] = vertexPositions.get(vertex, axis);
        }
        double[] rightHandSide = new double[unknowns];
        double[] scratch = new double[vertexCount];
        applyNormalOperator(boundaryOnly, scratch);
        for (int unknown = 0; unknown < unknowns; unknown++) {
            rightHandSide[unknown] = -scratch[fixedCount + unknown];
        }

        double[] solution = new double[unknowns];
        for (int unknown = 0; unknown < unknowns; unknown++) {
            solution[unknown] = vertexPositions.get(fixedCount + unknown, axis);
        }
        double[] full = new double[vertexCount];
        AdaptiveSolver.preconditionedConjugateGradient(
                (source, destination) -> applyToUnknowns(source, full, scratch, fixedCount,
                        destination),
                rightHandSide, solution, null,
                (residual, output) -> System.arraycopy(residual, 0, output, 0, unknowns),
                fairingIterations, FAIRING_TOLERANCE, FAIRING_NORM_FLOOR);
        for (int unknown = 0; unknown < unknowns; unknown++) {
            vertexPositions.set(fixedCount + unknown, axis, (float) solution[unknown]);
        }
    }

    /**
     * Applies the normal operator to a vector supported on the unknowns alone.
     *
     * @param unknownValues one value per unknown
     * @param full scratch of {@link #vertexCount} entries, overwritten with the embedded vector
     * @param scratch scratch of {@link #vertexCount} entries, overwritten with the operator's output
     * @param fixedCount local vertices held fixed
     * @param destination filled with the unknown rows of the result
     */
    private void applyToUnknowns(double[] unknownValues, double[] full, double[] scratch,
            int fixedCount, double[] destination) {
        System.arraycopy(unknownValues, 0, full, fixedCount, unknownValues.length);
        applyNormalOperator(full, scratch);
        System.arraycopy(scratch, fixedCount, destination, 0, unknownValues.length);
    }

    /**
     * Applies L03's second-order umbrella scaled by {@code ω(v)} at each minted vertex,
     * {@code Σ ω(v, vi) U(vi) - ω(v) U(v)}: that is {@code L D⁻¹ L} for the symmetric weight
     * matrix {@code L}, so conjugate gradient applies.
     *
     * @param source one value per local vertex
     * @param destination filled with the operator's output, one value per local vertex
     */
    private void applyNormalOperator(double[] source, double[] destination) {
        int fixedCount = loopLength + ringCount;
        double[] umbrella = umbrellaScratch;
        for (int vertex : umbrellaRows) {
            double sum = 0;
            for (int index = neighbourStart[vertex]; index < neighbourStart[vertex + 1]; index++) {
                sum += weights[index] * source[neighbours[index]];
            }
            umbrella[vertex] = sum / weightSums[vertex] - source[vertex];
        }
        for (int vertex = fixedCount; vertex < vertexCount; vertex++) {
            double sum = 0;
            for (int index = neighbourStart[vertex]; index < neighbourStart[vertex + 1]; index++) {
                sum += weights[index] * umbrella[neighbours[index]];
            }
            destination[vertex] = sum - weightSums[vertex] * umbrella[vertex];
        }
    }

    /**
     * Builds the adjacency of the patch and the surrounding faces in compressed row form, each
     * neighbour listed once, with L03's harmonic weight {@code cot α + cot β} per entry, or uniform
     * weights for all when some vertex's do not sum positive.
     */
    private void buildNeighbours() {
        int[] all = IntStream.concat(Arrays.stream(triangles, 0, triangleCount * TRIANGLE_CORNERS),
                Arrays.stream(surfaceTriangles)).toArray();
        int[] degree = new int[vertexCount + 1];
        for (int corner : all) {
            degree[corner] += 2;
        }
        neighbourStart = new int[vertexCount + 1];
        int running = 0;
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            neighbourStart[vertex] = running;
            running += degree[vertex];
        }
        neighbourStart[vertexCount] = running;
        int[] cursor = Arrays.copyOf(neighbourStart, vertexCount);
        int[] raw = new int[running];
        Map<Long, Double> cotangents = new HashMap<>();
        for (int slot = 0; slot < all.length; slot++) {
            int first = slot - slot % TRIANGLE_CORNERS;
            int from = all[first + (slot + 1) % TRIANGLE_CORNERS];
            int to = all[first + (slot + 2) % TRIANGLE_CORNERS];
            raw[cursor[all[slot]]++] = from;
            raw[cursor[all[slot]]++] = to;
            Vector3d toFrom = new Vector3d(vertexPositions.at(from)).sub(new Vector3d(vertexPositions.at(all[slot])));
            Vector3d toTo = new Vector3d(vertexPositions.at(to)).sub(new Vector3d(vertexPositions.at(all[slot])));
            double sine = toFrom.cross(toTo, new Vector3d()).length();
            if (sine > 0) {
                cotangents.merge(EdgeKey.undirected(from, to), toFrom.dot(toTo) / sine, Double::sum);
            }
        }
        neighbours = new int[running];
        int packed = 0;
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            int start = neighbourStart[vertex];
            int end = neighbourStart[vertex + 1];
            Arrays.sort(raw, start, end);
            neighbourStart[vertex] = packed;
            for (int index = start; index < end; index++) {
                if (index == start || raw[index] != raw[index - 1]) {
                    neighbours[packed++] = raw[index];
                }
            }
        }
        neighbourStart[vertexCount] = packed;
        weights = new double[packed];
        weightSums = new double[vertexCount];
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            for (int index = neighbourStart[vertex]; index < neighbourStart[vertex + 1]; index++) {
                weights[index] = cotangents.getOrDefault(EdgeKey.undirected(vertex, neighbours[index]), 0.0);
                weightSums[vertex] += weights[index];
            }
        }
        if (IntStream.range(0, vertexCount).filter(vertex -> vertex < loopLength || vertex >= loopLength + ringCount)
                .anyMatch(vertex -> !(weightSums[vertex] > 0))) {
            Arrays.fill(weights, 1);
            for (int vertex = 0; vertex < vertexCount; vertex++) {
                weightSums[vertex] = neighbourStart[vertex + 1] - neighbourStart[vertex];
            }
        }
    }

    /**
     * Appends a patch triangle.
     *
     * @param cornerA first corner
     * @param cornerB second corner
     * @param cornerC third corner
     */
    private void addTriangle(int cornerA, int cornerB, int cornerC) {
        if ((triangleCount + 1) * TRIANGLE_CORNERS > triangles.length) {
            triangles = Arrays.copyOf(triangles,
                    Math.max(triangles.length * GROWTH, (triangleCount + 1) * TRIANGLE_CORNERS));
        }
        triangles[triangleCount * TRIANGLE_CORNERS] = cornerA;
        triangles[triangleCount * TRIANGLE_CORNERS + 1] = cornerB;
        triangles[triangleCount * TRIANGLE_CORNERS + 2] = cornerC;
        triangleCount++;
    }

    /**
     * Sorts a key array ascending, carrying a payload array along, by insertion order over a
     * permutation so the payload stays paired with its key.
     *
     * @param keys keys to sort in place
     * @param payload values to permute the same way
     */
    private static void sortByKey(long[] keys, int[] payload) {
        long vertexLimit = 1L << PACKED_VERTEX_BITS;
        boolean packable = keys.length < 1 << PACKED_POSITION_BITS;
        for (int index = 0; index < keys.length && packable; index++) {
            packable = EdgeKey.maxVertex(keys[index]) < vertexLimit;
        }
        if (packable) {
            long[] packed = new long[keys.length];
            for (int index = 0; index < keys.length; index++) {
                packed[index] = (long) EdgeKey.minVertex(keys[index]) << (PACKED_VERTEX_BITS + PACKED_POSITION_BITS)
                        | (long) EdgeKey.maxVertex(keys[index]) << PACKED_POSITION_BITS | index;
            }
            Arrays.sort(packed);
            long[] originalKeys = keys.clone();
            int[] originalPayload = payload.clone();
            for (int index = 0; index < keys.length; index++) {
                int from = (int) (packed[index] & ((1L << PACKED_POSITION_BITS) - 1));
                keys[index] = originalKeys[from];
                payload[index] = originalPayload[from];
            }
            return;
        }
        long[] originalKeys = keys.clone();
        Integer[] order = new Integer[keys.length];
        for (int index = 0; index < keys.length; index++) {
            order[index] = index;
        }
        Arrays.sort(order, (left, right) -> Long.compare(originalKeys[left], originalKeys[right]));
        int[] originalPayload = payload.clone();
        for (int index = 0; index < keys.length; index++) {
            keys[index] = originalKeys[order[index]];
            payload[index] = originalPayload[order[index]];
        }
    }
}
