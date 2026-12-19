package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** Ordered level sets, including partial contours for inspection and the first usable axial sample. */
final class TubeContours {
    public final List<PackedPoints> lines = new ArrayList<>();
    public final List<Boolean> closed = new ArrayList<>();
    public final List<Float> levels = new ArrayList<>();
    public int first;
    public boolean closedPath;
    public final Map<Long, List<Long>> edges = new HashMap<>();

    public final long[] triangleEdges;
    public final List<List<Long>> rims = new ArrayList<>();

    TubeContours(int[] faces, boolean findRims) {
        if (faces.length == 0) {
            throw new IllegalArgumentException("A tube requires at least one face.");
        }
        triangleEdges = new long[faces.length];
        Map<Long, Integer> counts = new HashMap<>();
        for (int i = 0; i < faces.length; i += 3) {
            for (int j = 0; j < 3; j++) {
                long edge = EdgeKey.undirected(faces[i + j], faces[i + (j + 1) % 3]);
                triangleEdges[i + j] = edge;
                if (findRims) {
                    counts.merge(edge, 1, Integer::sum);
                }
            }
        }
        counts.forEach((key, count) -> {
            if (count > 2) {
                throw new IllegalArgumentException("A tube edge cannot belong to more than two faces.");
            }
            if (count == 1) {
                connect(key >>> Integer.SIZE, key.intValue());
            }
        });
        while (!edges.isEmpty()) {
            rims.add(takePath(false));
        }
        if (rims.size() > 2) {
            throw new IllegalArgumentException("A manifold tube has at most two open rims.");
        }
    }

    public void connect(long a, long b) {
        edges.computeIfAbsent(a, key -> new ArrayList<>(2)).add(b);
        edges.computeIfAbsent(b, key -> new ArrayList<>(2)).add(a);
    }

    public List<Long> takePath(boolean allowOpen) {
        long endpoint = allowOpen ? edges.entrySet().stream().filter(e -> e.getValue().size() == 1)
                .mapToLong(Map.Entry::getKey).min().orElse(-1) : -1;
        closedPath = endpoint < 0;
        List<Long> path = new ArrayList<>();
        long start = endpoint >= 0 ? endpoint : edges.keySet().stream().mapToLong(Long::longValue).min().orElseThrow();
        long current = start;
        long previous = -1;
        do {
            List<Long> neighbors = edges.remove(current);
            if (endpoint >= 0 && neighbors != null && neighbors.size() == 1 && current != start) {
                path.add(current);
                break;
            }
            if (neighbors == null || neighbors.size() != 2 && current != endpoint) {
                throw new IllegalArgumentException("Expected an unbranched contour on the tube.");
            }
            path.add(current);
            long next = neighbors.getFirst() == previous ? neighbors.getLast() : neighbors.getFirst();
            previous = current;
            current = next;
        } while (current != start);
        return path;
    }

    public CurveGeometry geometry() {
        boolean[] loops = new boolean[lines.size()];
        float[] values = new float[lines.size()];
        for (int i = 0; i < loops.length; i++) {
            loops[i] = closed.get(i);
            values[i] = levels.get(i);
        }
        CurveGeometry contours = CurveGeometry.of(lines, loops);
        return new CurveGeometry(contours.positions, contours.curveOffsets, loops, Map.of(), Map.of("level", values));
    }
}
