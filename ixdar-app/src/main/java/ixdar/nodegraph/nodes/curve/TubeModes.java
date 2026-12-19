package ixdar.nodegraph.nodes.curve;

import java.util.Arrays;
import java.util.Random;

import ixdar.numeric.sparse.DirectSolver;
import ixdar.numeric.sparse.matrix.NormalMatrix;

/** Constant mode removed analytically, then four simultaneous inverse iterations.
 * The small Rayleigh-Ritz problem separates the lowest nonconstant mode from the
 * remaining candidates. The full sparse factorization is shared across all solves. */
final class TubeModes {
    private static final int MODES = 4;
    private static final int ITERATIONS = 96;
    private static final double RESIDUAL = 1e-8;
    public final double[] mass;
    public final double total;

    public final NormalMatrix matrix;
    public final DirectSolver.CholeskyHandle factor;
    public final boolean[] fixed;
    public final double[] rhs;
    public final double[] zero;

    TubeModes(double[] mass, NormalMatrix matrix, DirectSolver.CholeskyHandle factor, boolean[] fixed) {
        this.matrix = matrix;
        this.factor = factor;
        this.fixed = fixed;
        rhs = new double[mass.length];
        zero = new double[mass.length];
        this.mass = mass;
        double area = 0;
        for (double m : mass) {
            area += m;
        }
        total = area;
    }

    public void inverseStep(double[] input, double[] output) {
        for (int i = 0; i < mass.length; i++) {
            rhs[i] = mass[i] * input[i];
        }
        DirectSolver.solveCompact(factor, matrix, rhs, output, zero, fixed);
    }

    public double[] lowest() {
        int n = mass.length;
        int size = Math.min(MODES, n - 1);
        double[][] basis = new double[size][];
        double[][] inverse = new double[size][n];
        double[][] projected = new double[size][size];
        double[][] rotation = new double[size][size];
        double[][][] matrices = { projected, rotation };
        Random random = new Random(0);
        for (int k = 0; k < size; k++) {
            basis[k] = random.doubles(n).toArray();
        }
        for (int step = 0; step < ITERATIONS; step++) {
            for (int k = 0; k < size; k++) {
                double[] v = basis[k];
                center(v, false);
                for (int j = 0; j < k; j++) {
                    double amount = dot(v, basis[j]);
                    for (int i = 0; i < v.length; i++) {
                        v[i] -= amount * basis[j][i];
                    }
                }
                double length = Math.sqrt(dot(v, v));
                if (!(length > 0) || !Double.isFinite(length)) {
                    throw new IllegalArgumentException("Degenerate polygonal eigenbasis.");
                }
                for (int i = 0; i < v.length; i++) {
                    v[i] /= length;
                }
                inverseStep(basis[k], inverse[k]);
                center(inverse[k], false);
                for (int j = 0; j <= k; j++) {
                    projected[k][j] = projected[j][k] = dot(inverse[k], basis[j]);
                }
            }
            for (int i = 0; i < size; i++) {
                Arrays.fill(rotation[i], 0);
                rotation[i][i] = 1;
            }
            for (int pass = 0; pass < 12; pass++) {
                for (int p = 0; p < size; p++) {
                    for (int q = p + 1; q < size; q++) {
                        if (Math.abs(projected[p][q]) <= Math.ulp(Math.max(projected[p][p], projected[q][q]))) {
                            continue;
                        }
                        double angle = 0.5 * Math.atan2(2 * projected[p][q], projected[p][p] - projected[q][q]);
                        double c = Math.cos(angle);
                        double s = Math.sin(angle);
                        for (double[][] rows : matrices) {
                            for (double[] row : rows) {
                                double x = row[p];
                                row[p] = c * x + s * row[q];
                                row[q] = c * row[q] - s * x;
                            }
                        }
                        for (int i = 0; i < size; i++) {
                            double x = projected[p][i];
                            projected[p][i] = c * x + s * projected[q][i];
                            projected[q][i] = c * projected[q][i] - s * x;
                        }
                        projected[p][q] = projected[q][p] = 0;
                    }
                }
            }
            int best = 0;
            for (int k = 1; k < size; k++) {
                if (projected[k][k] > projected[best][best]) {
                    best = k;
                }
            }
            double mu = projected[best][best];
            double error = 0;
            double[] mode = new double[n];
            for (int i = 0; i < n; i++) {
                double solved = 0;
                for (int k = 0; k < size; k++) {
                    mode[i] += rotation[k][best] * basis[k][i];
                    solved += rotation[k][best] * inverse[k][i];
                }
                double diff = solved / mu - mode[i];
                error += mass[i] * diff * diff;
            }
            if (error < RESIDUAL * RESIDUAL) {
                boolean distinct = true;
                for (int k = 0; k < size; k++) {
                    if (k != best && mu - projected[k][k] <= RESIDUAL * mu) {
                        distinct = false;
                    }
                }
                if (distinct) {
                    return mode;
                }
            }
            double[][] swap = inverse;
            inverse = basis;
            basis = swap;
        }
        throw new IllegalArgumentException("No distinct longitudinal eigenmode. Check the tube length and cross section.");
    }

    private double dot(double[] a, double[] b) {
        double result = 0;
        for (int i = 0; i < mass.length; i++) {
            result += mass[i] * a[i] * b[i];
        }
        return result;
    }

    public void center(double[] values, boolean normalize) {
        double sum = 0;
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < values.length; i++) {
            sum += mass[i] * values[i];
            if (normalize) {
                low = Math.min(low, values[i]);
                high = Math.max(high, values[i]);
            }
        }
        double mean = sum / total;
        double scale = normalize ? (values[0] > mean ? low - high : high - low) : 1;
        if (!Double.isFinite(scale) || scale == 0) {
            throw new IllegalArgumentException("The longitudinal mode must have a finite, nonzero range.");
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = (values[i] - mean) / scale;
        }
    }
}
