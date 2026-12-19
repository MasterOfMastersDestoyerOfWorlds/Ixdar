package ixdar.nodegraph.nodes.curve;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.joml.Vector3d;

import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.numeric.graph.UnionFind;
import ixdar.numeric.sparse.DirectSolver;
import ixdar.numeric.sparse.matrix.NormalMatrix;
import ixdar.numeric.sparse.ordering.OrderingMethod;

/** Narayan2023 section 2.1 with fan cotangents or original polygon face operators. */
final class TubeField {
    private static final double STABILIZATION = 1.5;
    private static final int MAX_ITERATIONS = 128;
    private static final double TOLERANCE = Math.ulp(1f);
    public final double[] mass;
    public final double[] diagonal;
    public final Map<Long, Double> upper = new HashMap<>();
    public final boolean polygonal;
    public final int[] parents;

    /** Assemble the lumped mass and stiffness from fan triangles or the packed face sizes and corners
     * of MeshTopology.faceCornerBuffers. Polygon stabilization follows de Goes et al. (2020), equations 7, 12 and 13. */
    TubeField(PackedPoints points, int[] faces, int[][] polygons) {
        polygonal = polygons != null;
        mass = new double[points.size()];
        diagonal = new double[mass.length];
        parents = UnionFind.singletons(mass.length);
        if (polygonal) {
            int[] corners = polygons[1];
            int offset = 0;
            for (int n : polygons[0]) {
                Vector3d[] edges = new Vector3d[n];
                Vector3d areaVector = new Vector3d();
                Vector3d origin = new Vector3d(points.at(corners[offset]));
                for (int i = 0; i < n; i++) {
                    Vector3d a = new Vector3d(points.at(corners[offset + i]));
                    edges[i] = new Vector3d(points.at(corners[offset + (i + 1) % n])).sub(a);
                    areaVector.add(a.sub(origin).cross(edges[i]));
                }
                double twiceArea = areaVector.length();
                if (!(twiceArea > 0) || !Double.isFinite(twiceArea)) {
                    throw new IllegalArgumentException("Remove polygons with zero or non-finite vector area.");
                }
                double area = twiceArea / 2;
                Vector3d normal = areaVector.div(twiceArea);
                Vector3d[] gradient = new Vector3d[n];
                Vector3d[] correction = new Vector3d[n];
                for (int i = 0; i < n; i++) {
                    mass[corners[offset + i]] += area / n;
                    Vector3d before = edges[(i + n - 1) % n];
                    gradient[i] = new Vector3d(before).add(edges[i]).cross(normal).div(twiceArea);
                    correction[i] = new Vector3d(edges[i]).sub(before);
                    for (Vector3d edge : edges) {
                        correction[i].fma(edge.dot(gradient[i]), edge);
                    }
                }
                for (int i = 0; i < n; i++) {
                    Vector3d incidence = new Vector3d(edges[(i + n - 1) % n]).sub(edges[i]);
                    for (int j = i + 1; j < n; j++) {
                        double adjacent = j == i + 1 || i == 0 && j == n - 1 ? -1 : 0;
                        double penalty = adjacent - incidence.dot(gradient[j]) + gradient[i].dot(correction[j]);
                        double stiffness = area * gradient[i].dot(gradient[j]) + STABILIZATION * penalty;
                        edge(corners[offset + i], corners[offset + j], -stiffness);
                    }
                }
                offset += n;
            }
        } else {
            for (int i = 0; i < faces.length; i += 3) {
                int a = faces[i];
                int b = faces[i + 1];
                int c = faces[i + 2];
                Vector3d ab = new Vector3d(points.at(b)).sub(points.at(a));
                Vector3d ac = new Vector3d(points.at(c)).sub(points.at(a));
                double area = ab.cross(ac, new Vector3d()).length();
                if (!(area > 0) || !Double.isFinite(area)) {
                    throw new IllegalArgumentException("Remove collapsed or non-finite tube triangles.");
                }
                mass[a] += area;
                mass[b] += area;
                mass[c] += area;
                double dot = ab.dot(ac);
                edge(b, c, dot / area);
                edge(a, c, (ab.lengthSquared() - dot) / area);
                edge(a, b, (ac.lengthSquared() - dot) / area);
            }
        }
        for (int i = 0; i < mass.length; i++) {
            if (mass[i] == 0 || UnionFind.find(parents, i) != UnionFind.find(parents, 0)) {
                throw new IllegalArgumentException("Separate disconnected tubes and remove unused vertices.");
            }
        }
    }

    private void edge(int a, int b, double weight) {
        UnionFind.union(parents, b, a);
        diagonal[a] += weight;
        diagonal[b] += weight;
        upper.merge(EdgeKey.undirected(a, b), -weight, Double::sum);
    }

    public double[] solve() {
        NormalMatrix matrix = new NormalMatrix(diagonal, upper, new double[mass.length]);
        boolean[] fixed = new boolean[mass.length];
        fixed[0] = true;
        var factor = DirectSolver.factorize(matrix, fixed, OrderingMethod.AMD);
        try {
            TubeModes modes = new TubeModes(mass, matrix, factor, fixed);
            if (polygonal) {
                double[] mode = modes.lowest();
                modes.center(mode, true);
                return mode;
            }
            double[][] solutions = new double[2][];
            for (int seed = 0; seed < solutions.length; seed++) {
                double[] current = new Random(seed).doubles(mass.length).toArray();
                double[] next = new double[mass.length];
                modes.center(current, true);
                for (int step = 0; step < MAX_ITERATIONS; step++) {
                    modes.inverseStep(current, next);
                    modes.center(next, true);
                    if (difference(current, next) <= TOLERANCE) {
                        solutions[seed] = next;
                        break;
                    }
                    double[] swap = current;
                    current = next;
                    next = swap;
                }
                if (solutions[seed] == null) {
                    throw ambiguous();
                }
            }
            if (difference(solutions[0], solutions[1]) > Math.sqrt(TOLERANCE)) {
                throw ambiguous();
            }
            return solutions[0];
        } finally {
            DirectSolver.releaseHandle(factor);
        }
    }

    private static IllegalArgumentException ambiguous() {
        return new IllegalArgumentException("Ambiguous longitudinal direction. Use a single elongated tube with two distinct ends.");
    }

    private double difference(double[] a, double[] b) {
        double error = 0;
        for (int i = 0; i < a.length; i++) {
            error = Math.max(error, Math.abs(a[i] - b[i]));
        }
        return error;
    }
}
