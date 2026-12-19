package ixdar.nodegraph.nodes.curve;

import java.util.Arrays;
import java.util.List;

import org.joml.Vector3f;

import ixdar.numeric.graph.Dijkstra;
import ixdar.geometry.mesh.data.representation.MeshTopology;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/** One arc-length sampled ring in a stack of aligned contours (Narayan2023 sections 2.2-2.3). */
record TubeSections(PackedPoints ring, Vector3f center) {
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Expected one loop per section. Split branches, remove holes and check the tube ends.");
    }

    public static TubeContours contours(MeshTopology mesh, PackedPoints points, int[] faces, int samples, String mode,
            int[][] polygons, boolean uniform) {
        boolean geodesic = mode.equals(TubeToCurvesNode.GEODESIC);
        boolean inspect = geodesic || mode.equals(TubeToCurvesNode.RAW) || mode.equals(TubeToCurvesNode.CLOSED);
        TubeContours contours = new TubeContours(faces, !inspect || geodesic);
        long[] triangleEdges = contours.triangleEdges;
        List<List<Long>> ends = contours.rims;
        double[] field;
        if (geodesic) {
            if (ends.isEmpty()) {
                throw new IllegalArgumentException("Geodesic comparison needs an open tube.");
            }
            int[] sources = ends.getFirst().stream().mapToInt(v -> mesh.vertexIdAt(v.intValue())).toArray();
            double[] distances = Dijkstra.forest(mesh, sources, Dijkstra.edgeLengths(mesh)).distance;
            field = new double[mesh.vertexCount()];
            Arrays.setAll(field, i -> distances[mesh.vertexIdAt(i)]);
        } else {
            field = new TubeField(points, faces, polygons).solve();
        }
        var range = Arrays.stream(field).summaryStatistics();
        double span = range.getMax() - range.getMin();
        if (!(span > 0) || !Double.isFinite(span)) {
            throw invalid();
        }
        for (int i = 0; i < field.length; i++) {
            field[i] = (field[i] - range.getMin()) / span;
        }
        double start = 0;
        double finish = 1;
        if (!inspect && ends.size() == 1 && field[ends.getFirst().getFirst().intValue()] > 0.5) {
            for (int i = 0; i < field.length; i++) {
                field[i] = 1 - field[i];
            }
        }
        if (!inspect && !ends.isEmpty()) {
            ends.sort((a, b) -> Double.compare(field[a.getFirst().intValue()], field[b.getFirst().intValue()]));
            start = ends.getFirst().stream().mapToDouble(v -> field[v.intValue()]).max().orElseThrow();
            if (ends.size() == 2) {
                finish = ends.getLast().stream().mapToDouble(v -> field[v.intValue()]).min().orElseThrow();
            }
            if (start >= finish) {
                throw invalid();
            }
        }
        for (int section = 0; section < samples; section++) {
            if (!inspect && (!ends.isEmpty() && section == 0 || ends.size() == 2 && section == samples - 1)) {
                List<Long> vertices = ends.get(section == 0 ? 0 : 1);
                PackedPoints line = new PackedPoints(vertices.size());
                for (int i = 0; i < vertices.size(); i++) {
                    line.set(i, points.at(vertices.get(i).intValue()));
                }
                contours.lines.add(line);
                continue;
            }
            double t = inspect || ends.isEmpty() ? (section + 0.5) / samples : section / (samples - ends.size() * 0.5);
            double level = geodesic || uniform ? t : (1 - Math.cos(Math.PI * t)) / 2;
            if (!inspect && (level <= start || level >= finish)) {
                if (level <= start) {
                    contours.first = section;
                }
                continue;
            }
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
                            contours.connect(first, edge);
                        }
                    }
                }
            }
            if (inspect && contours.edges.isEmpty()) {
                continue;
            }
            do {
                if (contours.edges.isEmpty()) {
                    throw invalid();
                }
                List<Long> keys = contours.takePath(inspect);
                boolean closed = contours.closedPath;
                if (!inspect && !contours.edges.isEmpty()) {
                    throw invalid();
                }
                if (!closed && mode.equals(TubeToCurvesNode.CLOSED)) {
                    continue;
                }
                PackedPoints line = new PackedPoints(keys.size());
                for (int i = 0; i < keys.size(); i++) {
                    long key = keys.get(i);
                    int a = (int) (key >>> Integer.SIZE);
                    int b = (int) key;
                    float fraction = (float) ((level - field[a]) / (field[b] - field[a]));
                    line.set(i, points.at(a).lerp(points.at(b), fraction));
                }
                contours.lines.add(line);
                if (inspect) {
                    contours.closed.add(closed);
                    contours.levels.add((float) level);
                }
            } while (!contours.edges.isEmpty());
        }
        if (contours.lines.size() < (inspect ? 1 : 3)) {
            throw invalid();
        }
        return contours;
    }

    public static TubeSections[] aligned(TubeContours contours, int samples) {
        List<PackedPoints> lines = contours.lines;
        int size = lines.stream().mapToInt(PackedPoints::size).max().orElseThrow();
        TubeSections[] result = new TubeSections[samples];
        int index = 0;
        for (int i = 0; i < lines.size(); i++) {
            PackedPoints ring = CurveGeometry.singlePolyline(lines.get(i), true).resampled(size).positions;
            if (i > 0) {
                ring = align(result[index].ring, ring);
            }
            Vector3f center = ring.centroid();
            int target = i == 0 ? 0 : i == lines.size() - 1 ? samples - 1 : contours.first + i;
            result[target] = new TubeSections(ring, center);
            for (int j = index + 1; j < target; j++) {
                float t = (float) (j - index) / (target - index);
                PackedPoints bridge = new PackedPoints(size);
                for (int k = 0; k < size; k++) {
                    bridge.set(k, result[index].ring.at(k).lerp(ring.at(k), t));
                }
                result[j] = new TubeSections(bridge, new Vector3f(result[index].center).lerp(center, t));
            }
            index = target;
        }
        return result;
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

    public void sample(double turn, float radius, Vector3f out) {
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
