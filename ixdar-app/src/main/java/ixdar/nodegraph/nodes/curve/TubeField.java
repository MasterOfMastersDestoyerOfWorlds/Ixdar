package ixdar.nodegraph.nodes.curve;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.joml.Vector3d;

import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.numeric.sparse.DirectSolver;
import ixdar.numeric.sparse.matrix.NormalMatrix;
import ixdar.numeric.sparse.ordering.OrderingMethod;

/** Narayan2023 section 2.1 on triangulated polygons, using cotangent stiffness and lumped mass. */
final class TubeField {
    private static final int MAX_ITERATIONS = 128;
    private static final double TOLERANCE = Math.ulp(1f);
    private final double[] mass;
    private final double[] diagonal;
    private final Map<Long, Double> upper = new HashMap<>();
    private final int[] parents;

    TubeField(PackedPoints points, int[] faces) {
        mass = new double[points.size()];
        diagonal = new double[mass.length];
        parents = new int[mass.length];
        Arrays.setAll(parents, i -> i);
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
            // The factors 1/6 in mass and 1/2 in stiffness only rescale the eigenvalue.
            mass[a] += area;
            mass[b] += area;
            mass[c] += area;
            double dot = ab.dot(ac);
            edge(b, c, dot / area);
            edge(a, c, (ab.lengthSquared() - dot) / area);
            edge(a, b, (ac.lengthSquared() - dot) / area);
        }
        for (int i = 0; i < mass.length; i++) {
            if (mass[i] == 0 || root(i) != root(0)) {
                throw new IllegalArgumentException("Separate disconnected tubes and remove unused vertices.");
            }
        }
    }

    private int root(int i) {
        while (parents[i] != i) {
            parents[i] = parents[parents[i]];
            i = parents[i];
        }
        return i;
    }

    static long key(int a, int b) {
        return ((long) Math.min(a, b) << Integer.SIZE) | Math.max(a, b);
    }

    private void edge(int a, int b, double weight) {
        parents[root(a)] = root(b);
        diagonal[a] += weight;
        diagonal[b] += weight;
        upper.merge(key(a, b), -weight, Double::sum);
    }

    double[] solve() {
        NormalMatrix matrix = new NormalMatrix(diagonal, upper, new double[mass.length]);
        boolean[] fixed = new boolean[mass.length];
        fixed[0] = true;
        var factor = DirectSolver.factorize(matrix, fixed, OrderingMethod.AMD);
        try {
            double[] mode = iterate(matrix, factor, fixed, new Random(0));
            double[] check = iterate(matrix, factor, fixed, new Random(1));
            if (difference(mode, check) > Math.sqrt(TOLERANCE)) {
                throw ambiguous();
            }
            return mode;
        } finally {
            DirectSolver.releaseHandle(factor);
        }
    }

    private static IllegalArgumentException ambiguous() {
        return new IllegalArgumentException("Ambiguous longitudinal direction. Use a single elongated tube with two distinct ends.");
    }

    private double[] iterate(NormalMatrix matrix, DirectSolver.CholeskyHandle factor, boolean[] fixed, Random random) {
        double[] current = random.doubles(mass.length).toArray();
        double[] rhs = new double[mass.length];
        double[] zero = new double[mass.length];
        double[] next = new double[mass.length];
        normalize(current);
        // Pin one vertex to solve the singular system. Removing the weighted mean afterwards
        // cancels that arbitrary constant and keeps the next RHS orthogonal to the nullspace.
        for (int step = 0; step < MAX_ITERATIONS; step++) {
            for (int i = 0; i < mass.length; i++) {
                rhs[i] = mass[i] * current[i];
            }
            DirectSolver.solveCompact(factor, matrix, rhs, next, zero, fixed);
            normalize(next);
            if (difference(current, next) <= TOLERANCE) {
                return next;
            }
            double[] swap = current;
            current = next;
            next = swap;
        }
        throw ambiguous();
    }

    private double difference(double[] a, double[] b) {
        double error = 0;
        for (int i = 0; i < a.length; i++) {
            error = Math.max(error, Math.abs(a[i] - b[i]));
        }
        return error;
    }

    private void normalize(double[] values) {
        double total = 0;
        double sum = 0;
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < values.length; i++) {
            total += mass[i];
            sum += mass[i] * values[i];
            low = Math.min(low, values[i]);
            high = Math.max(high, values[i]);
        }
        double mean = sum / total;
        double scale = values[0] > mean ? low - high : high - low;
        if (!Double.isFinite(scale) || scale == 0) {
            throw ambiguous();
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = (values[i] - mean) / scale;
        }
    }
}
