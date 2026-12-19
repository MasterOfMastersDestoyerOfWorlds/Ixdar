package ixdar.geometry.mesh.csg;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;
import ixdar.numeric.graph.Buckets;
import ixdar.numeric.graph.UnionFind;

/**
 * Groups a boolean operand's shells that pass through each other, which Manifold's input contract
 * excludes (https://github.com/elalish/manifold/wiki/Manifold-Library), so the backend can unite
 * each group first. Box-meeting triangle pairs get {@link TriangleGeometry#crossing} through a
 * {@link TriangleBvh}.
 */
public final class OperandShellOverlap {

    public static final int THREE = HalfEdgeMesh.TRIANGLE_CORNERS;

    public static final double RELATIVE_TOLERANCE_OF_DIAGONAL = 1e-5;

    public static final int LEAF_TRIANGLES = 4;

    private static final int BOX_VALUES = 6;

    /** Shell of each operand vertex, shells numbered from 0 by their first vertex. */
    public int[] shellOfVertex;

    /** Separate even touching and nested shells when each represents an independent solid. */
    public boolean separateMeetingBoxes;

    /** Crossing group of each shell, groups numbered from 0; filled by {@link #group}. */
    public int[] groupOfShell;

    /**
     * Layer of each shell, a greedy colouring of the crossing graph from the most crossed shell
     * down: no two shells of one layer cross, so a layer may be composed without a boolean. Filled
     * by {@link #group}.
     */
    public int[] layerOfShell;

    private final QuadTriangulation operand;

    /**
     * Store the operand to inspect.
     *
     * @param operand triangulated solid about to be handed to the kernel
     */
    public OperandShellOverlap(QuadTriangulation operand) {
        this.operand = operand;
    }

    /**
     * The operand's triangles split into layers no two of whose shells cross, so each layer is a
     * valid solid for the kernel and the union of the layers is the solid the operand stands for.
     *
     * @param triangleCorners the operand's corner table as handed to the kernel, three per triangle in
     *     the operand's triangle order
     * @return one corner table per layer; the table itself alone when no shells cross
     */
    public long[][] layeredCorners(long[] triangleCorners) {
        int[] pairs = crossingPairs();
        if (pairs.length == 0) {
            return new long[][] {triangleCorners};
        }
        group(pairs);
        int layers = Arrays.stream(layerOfShell).max().orElse(0) + 1;
        int[] cornersInLayer = new int[layers];
        int triangleCount = operand.triangles.length / THREE;
        for (int triangle = 0; triangle < triangleCount; triangle++) {
            cornersInLayer[layerOfShell[shellOfVertex[operand.triangles[triangle * THREE]]]] += THREE;
        }
        long[][] corners = new long[layers][];
        for (int layer = 0; layer < layers; layer++) {
            corners[layer] = new long[cornersInLayer[layer]];
        }
        int[] fill = new int[layers];
        for (int triangle = 0; triangle < triangleCount; triangle++) {
            int layer = layerOfShell[shellOfVertex[operand.triangles[triangle * THREE]]];
            System.arraycopy(triangleCorners, triangle * THREE, corners[layer], fill[layer], THREE);
            fill[layer] += THREE;
        }
        return corners;
    }

    /**
     * The pairs of shells that pass through each other, each pair once.
     *
     * @return two shell numbers per crossing pair; empty when no shells cross
     */
    public int[] crossingPairs() {
        int vertexCount = operand.positions.size();
        int triangleCount = operand.triangles.length / THREE;
        int[] parent = UnionFind.singletons(vertexCount);
        for (int corner = 0; corner < operand.triangles.length; corner += THREE) {
            UnionFind.union(parent, operand.triangles[corner], operand.triangles[corner + 1]);
            UnionFind.union(parent, operand.triangles[corner + 1], operand.triangles[corner + 2]);
        }
        shellOfVertex = UnionFind.classes(parent, vertex -> true);
        int shells = Arrays.stream(shellOfVertex).max().orElse(-1) + 1;
        if (shells < 2) {
            return new int[0];
        }

        double[] shellBox = new double[shells * BOX_VALUES];
        for (int shell = 0; shell < shells; shell++) {
            Arrays.fill(shellBox, shell * BOX_VALUES, shell * BOX_VALUES + THREE, Double.MAX_VALUE);
            Arrays.fill(shellBox, shell * BOX_VALUES + THREE, (shell + 1) * BOX_VALUES, -Double.MAX_VALUE);
        }
        double[] extent = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
            -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            int box = shellOfVertex[vertex] * BOX_VALUES;
            for (int axis = 0; axis < THREE; axis++) {
                double value = operand.positions.get(vertex, axis);
                shellBox[box + axis] = Math.min(shellBox[box + axis], value);
                shellBox[box + THREE + axis] = Math.max(shellBox[box + THREE + axis], value);
                extent[axis] = Math.min(extent[axis], value);
                extent[THREE + axis] = Math.max(extent[THREE + axis], value);
            }
        }
        double tolerance = Math.sqrt(Math.pow(extent[THREE] - extent[0], 2)
                + Math.pow(extent[THREE + 1] - extent[1], 2) + Math.pow(extent[THREE + 2] - extent[2], 2))
                * RELATIVE_TOLERANCE_OF_DIAGONAL;

        int[] meetingPairs = new int[THREE * THREE];
        int pairCount = 0;
        Integer[] byMinX = new Integer[shells];
        for (int shell = 0; shell < shells; shell++) {
            byMinX[shell] = shell;
        }
        Arrays.sort(byMinX, (first, second) -> Double.compare(shellBox[first * BOX_VALUES],
                shellBox[second * BOX_VALUES]));
        for (int first = 0; first < shells; first++) {
            int one = byMinX[first] * BOX_VALUES;
            for (int second = first + 1; second < shells
                    && shellBox[byMinX[second] * BOX_VALUES] <= shellBox[one + THREE] + tolerance; second++) {
                int other = byMinX[second] * BOX_VALUES;
                boolean meet = true;
                for (int axis = 1; axis < THREE && meet; axis++) {
                    meet = shellBox[one + axis] <= shellBox[other + THREE + axis] + tolerance
                            && shellBox[other + axis] <= shellBox[one + THREE + axis] + tolerance;
                }
                if (meet) {
                    if (pairCount + 2 > meetingPairs.length) {
                        meetingPairs = Arrays.copyOf(meetingPairs, meetingPairs.length * 2);
                    }
                    meetingPairs[pairCount++] = one / BOX_VALUES;
                    meetingPairs[pairCount++] = other / BOX_VALUES;
                }
            }
        }
        if (separateMeetingBoxes) {
            return Arrays.copyOf(meetingPairs, pairCount);
        }
        int[] neighbourStart = Buckets.starts(meetingPairs, pairCount, shells);
        int[] pairEntries = Buckets.items(meetingPairs, pairCount, neighbourStart);
        int[] shellOfTriangle = new int[triangleCount];
        int[] candidates = new int[triangleCount];
        int candidateCount = 0;
        for (int triangle = 0; triangle < triangleCount; triangle++) {
            int shell = shellOfVertex[operand.triangles[triangle * THREE]];
            shellOfTriangle[triangle] = shell;
            boolean near = false;
            for (int entry = neighbourStart[shell]; entry < neighbourStart[shell + 1] && !near; entry++) {
                int box = meetingPairs[pairEntries[entry] ^ 1] * BOX_VALUES;
                near = true;
                for (int axis = 0; axis < THREE && near; axis++) {
                    double low = Double.MAX_VALUE;
                    double high = -Double.MAX_VALUE;
                    for (int corner = 0; corner < THREE; corner++) {
                        double value = operand.positions.get(operand.triangles[triangle * THREE + corner], axis);
                        low = Math.min(low, value);
                        high = Math.max(high, value);
                    }
                    near = low <= shellBox[box + THREE + axis] + tolerance && shellBox[box + axis] <= high + tolerance;
                }
            }
            if (near) {
                candidates[candidateCount++] = triangle;
            }
        }
        if (candidateCount == 0) {
            return new int[0];
        }

        TriangleBvh tree = new TriangleBvh();
        tree.positions = operand.positions;
        tree.triangleCorners = operand.triangles;
        tree.triangleCount = triangleCount;
        tree.filedOnly = Arrays.copyOf(candidates, candidateCount);
        tree.leafTriangles = LEAF_TRIANGLES;
        tree.build();
        int[] stack = new int[Math.max(1, tree.nodeCount)];
        Set<Long> crossingPairs = new HashSet<>();
        for (int slot = 0; slot < candidateCount; slot++) {
            int one = candidates[slot];
            long first = shellOfTriangle[one];
            int other;
            do {
                other = tree.firstMeetingBox(one, (float) tolerance, stack, candidate -> candidate > one
                        && shellOfTriangle[candidate] != first
                        && !crossingPairs.contains(Math.min(first, shellOfTriangle[candidate]) * shells
                                + Math.max(first, shellOfTriangle[candidate]))
                        && TriangleGeometry.crossing(operand.positions, operand.triangles, one, candidate, tolerance));
                if (other >= 0) {
                    crossingPairs.add(Math.min(first, shellOfTriangle[other]) * shells
                            + Math.max(first, shellOfTriangle[other]));
                }
            } while (other >= 0);
        }
        int[] pairs = new int[crossingPairs.size() * 2];
        int pairCursor = 0;
        for (long pair : crossingPairs) {
            pairs[pairCursor++] = (int) (pair / shells);
            pairs[pairCursor++] = (int) (pair % shells);
        }
        return pairs;
    }

    /**
     * Fills {@link #groupOfShell} and {@link #layerOfShell} from the crossing pairs: shells crossing
     * directly or through a chain share a group, and crossing shells never share a layer.
     *
     * @param pairs what {@link #crossingPairs} returned
     * @return the number of groups holding two or more shells
     */
    public int group(int[] pairs) {
        int shells = Arrays.stream(shellOfVertex).max().orElse(-1) + 1;
        int[] groupParent = UnionFind.singletons(shells);
        for (int pair = 0; pair < pairs.length; pair += 2) {
            UnionFind.union(groupParent, pairs[pair], pairs[pair + 1]);
        }
        groupOfShell = UnionFind.classes(groupParent, shell -> true);
        int[] crossedStart = Buckets.starts(pairs, pairs.length, shells);
        int[] crossedEntries = Buckets.items(pairs, pairs.length, crossedStart);
        Integer[] byCrossings = new Integer[shells];
        for (int shell = 0; shell < shells; shell++) {
            byCrossings[shell] = shell;
        }
        Arrays.sort(byCrossings, (first, second) -> Integer.compare(crossedStart[second + 1] - crossedStart[second],
                crossedStart[first + 1] - crossedStart[first]));
        Arrays.fill(layerOfShell = new int[shells], -1);
        boolean[] taken = new boolean[shells + 1];
        for (int shell : byCrossings) {
            Arrays.fill(taken, false);
            for (int entry = crossedStart[shell]; entry < crossedStart[shell + 1]; entry++) {
                int layer = layerOfShell[pairs[crossedEntries[entry] ^ 1]];
                if (layer >= 0) {
                    taken[layer] = true;
                }
            }
            int layer = 0;
            while (taken[layer]) {
                layer++;
            }
            layerOfShell[shell] = layer;
        }
        int[] shellsInGroup = new int[shells];
        for (int group : groupOfShell) {
            shellsInGroup[group]++;
        }
        return (int) Arrays.stream(shellsInGroup).filter(count -> count > 1).count();
    }
}
