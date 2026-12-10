package ixdar.geometry.mesh.data.ops;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.numeric.graph.UnionFind;

/**
 * Pairs the boundary vertices of two seams by arc length, so seams of different lengths ease
 * together as gathered seams do, for a stitch constraint to pull to zero distance.
 */
public final class SeamPairs {

    private static final int MIN_LOOP = 3;

    /** One run of selected boundary vertices in walking order, with each one's share of the run's length. */
    private record Chain(int[] vertices, float[] share, boolean loop, Vector3f centre) {
    }

    private SeamPairs() {
    }

    /**
     * Pairs the selected boundary vertices of each piece's seams with those of the other pieces.
     *
     * @param sheet     the sheet, one or several joined pieces, whose boundary the seams lie on
     * @param positions the position of every active vertex
     * @param selected  per active vertex, whether it lies on a seam to sew
     * @return pairs of active vertex indices from different pieces: each run of selected boundary
     *         vertices is paired with the nearest run of another piece, none when there is no such run
     */
    public static int[][] pair(MeshTopology sheet, PackedPoints positions, boolean[] selected) {
        List<int[]> ends = edgeEnds(sheet);
        List<int[]> boundary = new ArrayList<>();
        int[] piece = UnionFind.singletons(selected.length);
        for (int edge = 0; edge < ends.size(); edge++) {
            UnionFind.union(piece, ends.get(edge)[0], ends.get(edge)[1]);
            if (sheet.isBoundaryEdge(sheet.edgeIdAt(edge))) {
                boundary.add(ends.get(edge));
            }
        }
        List<Chain> runs = chains(boundary, selected, positions);
        Set<Long> done = new HashSet<>();
        Set<Long> seen = new HashSet<>();
        List<int[]> pairs = new ArrayList<>();
        for (int run = 0; run < runs.size(); run++) {
            Chain mine = runs.get(run);
            int best = -1;
            for (int other = 0; other < runs.size(); other++) {
                boolean elsewhere = UnionFind.find(piece, runs.get(other).vertices[0])
                        != UnionFind.find(piece, mine.vertices[0]);
                if (elsewhere && (best < 0 || mine.centre.distanceSquared(runs.get(other).centre)
                        < mine.centre.distanceSquared(runs.get(best).centre))) {
                    best = other;
                }
            }
            if (best >= 0 && done.add((long) Math.min(run, best) << Integer.SIZE | Math.max(run, best))) {
                stitch(runs.get(Math.min(run, best)), runs.get(Math.max(run, best)), positions, seen, pairs);
            }
        }
        return pairs.toArray(new int[0][]);
    }

    /**
     * Pairs the seams of each numbered group on its own, so two named seams are sewn to each other
     * and never to a third.
     *
     * @param sheet     the sheet, one or several joined pieces
     * @param positions the position of every active vertex
     * @param group     per active vertex, the seam it lies on, 0 for none
     * @return the pairs of every group, as {@link #pair} returns them for one
     */
    public static int[][] pairGroups(MeshTopology sheet, PackedPoints positions, int[] group) {
        Set<Integer> ids = new TreeSet<>();
        for (int id : group) {
            if (id > 0) {
                ids.add(id);
            }
        }
        List<int[]> all = new ArrayList<>();
        for (int id : ids) {
            boolean[] selected = new boolean[group.length];
            for (int vertex = 0; vertex < group.length; vertex++) {
                selected[vertex] = group[vertex] == id;
            }
            all.addAll(List.of(pair(sheet, positions, selected)));
        }
        return all.toArray(new int[0][]);
    }

    /**
     * The two active vertex indices of every edge, in active edge order.
     *
     * @param sheet the mesh
     * @return one pair per edge
     */
    public static List<int[]> edgeEnds(MeshTopology sheet) {
        int[] activeOfId = sheet.activeIndexById();
        List<int[]> pairs = new ArrayList<>();
        for (int activeEdge = 0; activeEdge < sheet.edgeCount(); activeEdge++) {
            int halfEdge = sheet.edgeHalfEdgeAtActiveIndex(activeEdge);
            pairs.add(new int[] {activeOfId[sheet.halfEdgeVertex(halfEdge)],
                activeOfId[sheet.halfEdgeEndVertex(halfEdge)]});
        }
        return pairs;
    }

    private static List<Chain> chains(List<int[]> boundary, boolean[] selected, PackedPoints positions) {
        Map<Integer, List<Integer>> next = new HashMap<>();
        for (int[] edge : boundary) {
            if (selected[edge[0]] && selected[edge[1]]) {
                next.computeIfAbsent(edge[0], key -> new ArrayList<>()).add(edge[1]);
                next.computeIfAbsent(edge[1], key -> new ArrayList<>()).add(edge[0]);
            }
        }
        Set<Integer> visited = new HashSet<>();
        List<Chain> result = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) {
            for (Map.Entry<Integer, List<Integer>> entry : next.entrySet()) {
                boolean endpoint = entry.getValue().size() == 1;
                if (visited.contains(entry.getKey()) || endpoint != (pass == 0)) {
                    continue;
                }
                List<Integer> walk = new ArrayList<>();
                int previous = -1;
                int current = entry.getKey();
                while (current >= 0) {
                    visited.add(current);
                    walk.add(current);
                    int following = -1;
                    for (int neighbour : next.get(current)) {
                        if (neighbour != previous && !visited.contains(neighbour)) {
                            following = neighbour;
                        }
                    }
                    previous = current;
                    current = following;
                }
                boolean loop = walk.size() >= MIN_LOOP && next.get(walk.get(walk.size() - 1)).contains(walk.get(0));
                result.add(chain(walk.stream().mapToInt(Integer::intValue).toArray(), loop, positions));
            }
        }
        return result;
    }

    private static Chain chain(int[] vertices, boolean loop, PackedPoints positions) {
        float[] share = new float[vertices.length];
        Vector3f centre = new Vector3f();
        Vector3f point = new Vector3f();
        float length = 0f;
        for (int index = 0; index < vertices.length; index++) {
            share[index] = length;
            centre.add(positions.get(vertices[index], point));
            if (index + 1 < vertices.length || loop) {
                length += (float) Math.sqrt(positions.distanceSquared(vertices[index],
                        vertices[(index + 1) % vertices.length]));
            }
        }
        for (int index = 0; index < vertices.length; index++) {
            share[index] = length > 0f ? share[index] / length : 0f;
        }
        return new Chain(vertices, share, loop, centre.div(vertices.length));
    }

    /** Pairs two chains, trying every start and both directions of a loop or the two directions of a run. */
    private static void stitch(Chain a, Chain b, PackedPoints positions, Set<Long> seen, List<int[]> pairs) {
        boolean swap = a.loop && !b.loop;
        Chain fixed = swap ? b : a;
        Chain moving = swap ? a : b;
        int starts = moving.loop ? moving.vertices.length : 1;
        float bestCost = Float.POSITIVE_INFINITY;
        int bestStart = 0;
        int bestDirection = 1;
        for (int direction = -1; direction <= 1; direction += 2) {
            for (int start = 0; start < starts; start++) {
                int first = moving.loop || direction > 0 ? start : moving.vertices.length - 1;
                float cost = match(fixed, moving, first, direction, positions, null);
                if (cost < bestCost) {
                    bestCost = cost;
                    bestStart = first;
                    bestDirection = direction;
                }
            }
        }
        List<int[]> found = new ArrayList<>();
        match(fixed, moving, bestStart, bestDirection, positions, found);
        for (int[] pair : found) {
            int low = swap ? pair[1] : pair[0];
            int high = swap ? pair[0] : pair[1];
            if (seen.add((long) low << Integer.SIZE | high)) {
                pairs.add(new int[] {low, high});
            }
        }
    }

    /**
     * Matches each vertex of either chain to the vertex of the other nearest its share of the length,
     * and returns the total distance of those matches.
     */
    private static float match(Chain fixed, Chain moving, int start, int direction, PackedPoints positions,
            List<int[]> found) {
        int count = moving.vertices.length;
        int[] order = new int[count];
        float[] share = new float[count];
        float run = 0f;
        for (int index = 0; index < count; index++) {
            order[index] = moving.vertices[Math.floorMod(start + direction * index, count)];
            if (index > 0) {
                run += (float) Math.sqrt(positions.distanceSquared(order[index - 1], order[index]));
            }
        }
        float total = run;
        if (moving.loop) {
            total += (float) Math.sqrt(positions.distanceSquared(order[count - 1], order[0]));
        }
        run = 0f;
        for (int index = 0; index < count; index++) {
            run += index > 0 ? (float) Math.sqrt(positions.distanceSquared(order[index - 1], order[index])) : 0f;
            share[index] = total > 0f ? run / total : 0f;
        }
        float cost = 0f;
        for (int index = 0; index < fixed.vertices.length + count; index++) {
            boolean fromFixed = index < fixed.vertices.length;
            int own = fromFixed ? index : index - fixed.vertices.length;
            int other = fromFixed ? closestShare(share, fixed.share[own]) : closestShare(fixed.share, share[own]);
            int fixedVertex = fromFixed ? fixed.vertices[own] : fixed.vertices[other];
            int movingVertex = fromFixed ? order[other] : order[own];
            cost += (float) Math.sqrt(positions.distanceSquared(fixedVertex, movingVertex));
            if (found != null) {
                found.add(new int[] {fixedVertex, movingVertex});
            }
        }
        return cost;
    }

    private static int closestShare(float[] share, float target) {
        int best = 0;
        for (int index = 1; index < share.length; index++) {
            if (Math.abs(share[index] - target) < Math.abs(share[best] - target)) {
                best = index;
            }
        }
        return best;
    }
}
