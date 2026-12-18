package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** One arc-length sampled ring in a stack of aligned contours (Narayan2023 sections 2.2-2.3). */
record TubeSections(PackedPoints ring, Vector3f center) {
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Expected one loop per section. Split branches, remove holes and check the tube ends.");
    }

    static TubeSections[] trace(PackedPoints points, int[] faces, int samples) {
        if (faces.length == 0) {
            throw invalid();
        }
        double[] field = new TubeField(points, faces).solve();
        long[] triangleEdges = new long[faces.length];
        for (int i = 0; i < faces.length; i += 3) {
            for (int j = 0; j < 3; j++) {
                triangleEdges[i + j] = TubeField.key(faces[i + j], faces[i + (j + 1) % 3]);
            }
        }
        List<List<Long>> ends = boundaries(triangleEdges);
        List<PackedPoints> lines = new ArrayList<>();
        double low = Arrays.stream(field).min().orElseThrow();
        double high = Arrays.stream(field).max().orElseThrow();
        if (!ends.isEmpty()) {
            ends.sort((a, b) -> Double.compare(field[a.getFirst().intValue()], field[b.getFirst().intValue()]));
            double start = ends.getFirst().stream().mapToDouble(v -> field[v.intValue()]).max().orElseThrow();
            double finish = ends.getLast().stream().mapToDouble(v -> field[v.intValue()]).min().orElseThrow();
            if (start >= finish) {
                throw invalid();
            }
            // A single endpoint value closes partial contours right up to each open rim.
            for (long v : ends.getFirst()) {
                field[(int) v] = low;
            }
            for (long v : ends.getLast()) {
                field[(int) v] = high;
            }
        }
        for (int i = 0; i < samples; i++) {
            if (!ends.isEmpty() && (i == 0 || i == samples - 1)) {
                lines.add(boundary(points, ends.get(i == 0 ? 0 : 1)));
            } else {
                double t = ends.isEmpty() ? (i + 0.5) / samples : (double) i / (samples - 1);
                // Invert the cosine profile of a tube's first Neumann mode near the ends.
                double level = low + (high - low) * (1 - Math.cos(Math.PI * t)) / 2;
                lines.add(contour(points, triangleEdges, field, level));
            }
        }
        int size = lines.stream().mapToInt(PackedPoints::size).max().orElseThrow();
        TubeSections[] result = new TubeSections[samples];
        for (int i = 0; i < samples; i++) {
            PackedPoints ring = CurveGeometry.singlePolyline(lines.get(i), true).resampled(size).positions;
            if (i > 0) {
                ring = align(result[i - 1].ring, ring);
            }
            Vector3f center = new Vector3f();
            for (int k = 0; k < size; k++) {
                center.add(ring.at(k));
            }
            result[i] = new TubeSections(ring, center.div(size));
        }
        return result;
    }

    private static PackedPoints boundary(PackedPoints points, List<Long> vertices) {
        PackedPoints line = new PackedPoints(vertices.size());
        for (int i = 0; i < vertices.size(); i++) {
            line.set(i, points.at(vertices.get(i).intValue()));
        }
        return line;
    }

    private static List<List<Long>> boundaries(long[] triangleEdges) {
        Map<Long, Integer> counts = new HashMap<>();
        for (long edge : triangleEdges) {
            counts.merge(edge, 1, Integer::sum);
        }
        Map<Long, List<Long>> edges = new HashMap<>();
        counts.forEach((key, count) -> {
            if (count > 2) {
                throw invalid();
            }
            if (count == 1) {
                connect(edges, key >>> Integer.SIZE, key.intValue());
            }
        });
        List<List<Long>> loops = new ArrayList<>();
        while (!edges.isEmpty()) {
            loops.add(loop(edges));
        }
        if (!loops.isEmpty() && loops.size() != 2) {
            throw invalid();
        }
        return loops;
    }

    private static void connect(Map<Long, List<Long>> edges, long a, long b) {
        edges.computeIfAbsent(a, key -> new ArrayList<>(2)).add(b);
        edges.computeIfAbsent(b, key -> new ArrayList<>(2)).add(a);
    }

    private static List<Long> loop(Map<Long, List<Long>> edges) {
        List<Long> path = new ArrayList<>();
        long start = edges.keySet().stream().mapToLong(Long::longValue).min().orElseThrow(TubeSections::invalid);
        long current = start;
        long previous = -1;
        do {
            List<Long> neighbors = edges.remove(current);
            if (neighbors == null || neighbors.size() != 2) {
                throw invalid();
            }
            path.add(current);
            long next = neighbors.getFirst() == previous ? neighbors.getLast() : neighbors.getFirst();
            previous = current;
            current = next;
        } while (current != start);
        return path;
    }

    private static PackedPoints contour(PackedPoints points, long[] triangleEdges, double[] field, double level) {
        Map<Long, List<Long>> edges = new HashMap<>();
        for (int i = 0; i < triangleEdges.length; i += 3) {
            long first = -1;
            for (int j = 0; j < 3; j++) {
                long edge = triangleEdges[i + j];
                int a = (int) (edge >>> Integer.SIZE);
                int b = (int) edge;
                if ((field[a] < level) != (field[b] < level)) {
                    if (first == -1) {
                        first = edge;
                    } else {
                        connect(edges, first, edge);
                    }
                }
            }
        }
        List<Long> keys = loop(edges);
        if (!edges.isEmpty()) {
            throw invalid();
        }
        PackedPoints line = new PackedPoints(keys.size());
        for (int i = 0; i < keys.size(); i++) {
            long key = keys.get(i);
            int a = (int) (key >>> Integer.SIZE);
            int b = (int) key;
            float t = (float) ((level - field[a]) / (field[b] - field[a]));
            line.set(i, points.at(a).lerp(points.at(b), t));
        }
        return line;
    }

    private static PackedPoints align(PackedPoints previous, PackedPoints next) {
        int size = next.size();
        double best = Double.POSITIVE_INFINITY;
        int offset = 0;
        int step = 1;
        for (int sign = -1; sign <= 1; sign += 2) {
            for (int shift = 0; shift < size; shift++) {
                double cost = 0;
                for (int i = 0; i < size && cost < best; i++) {
                    int k = (size + shift + sign * i) % size;
                    for (int axis = 0; axis < CurveGeometry.XYZ; axis++) {
                        double d = previous.get(i, axis) - next.get(k, axis);
                        cost += d * d;
                    }
                }
                if (cost < best) {
                    best = cost;
                    offset = shift;
                    step = sign;
                }
            }
        }
        PackedPoints aligned = new PackedPoints(size);
        for (int i = 0; i < size; i++) {
            aligned.set(i, next.at((size + offset + step * i) % size));
        }
        // Refine the integer seam by a fractional edge to avoid a sawtooth on long strands.
        double numerator = 0;
        double denominator = 0;
        for (int i = 0; i < size; i++) {
            Vector3f tangent = aligned.at((i + 1) % size).sub(aligned.at((i + size - 1) % size)).mul(0.5f);
            numerator += tangent.dot(previous.at(i).sub(aligned.at(i)));
            denominator += tangent.lengthSquared();
        }
        if (denominator == 0) {
            throw invalid();
        }
        float delta = (float) (numerator / denominator);
        int skip = delta >= 0 ? 1 : size - 1;
        PackedPoints raw = aligned.copy();
        for (int i = 0; i < size; i++) {
            aligned.set(i, raw.at(i).lerp(raw.at((i + skip) % size), Math.min(1, Math.abs(delta))));
        }
        return aligned;
    }

    void sample(double turn, float radius, Vector3f out) {
        double coordinate = turn * ring.size();
        int left = (int) coordinate;
        int right = (left + 1) % ring.size();
        float fraction = (float) (coordinate - left);
        for (int axis = 0; axis < CurveGeometry.XYZ; axis++) {
            float a = ring.get(left, axis);
            out.setComponent(axis, a + (ring.get(right, axis) - a) * fraction);
        }
        out.lerp(center, 1 - radius);
    }
}
