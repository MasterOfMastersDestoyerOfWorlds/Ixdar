package ixdar.nodegraph.nodes.curve;

import unit.mesh.GeometryFixtures;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.data.representation.PackedPoints;

public final class PolygonTubeFieldTest {
    private static TubeField quad(float height, int... order) {
        PackedPoints p = GeometryFixtures.points(0, 0, 0, 2, 0, 0, 2, 1, height, 0, 1, 0);
        return new TubeField(p, null, new int[][] { { order.length }, order });
    }

    private static double[] apply(TubeField field, double... x) {
        double[] y = new double[x.length];
        for (int i = 0; i < y.length; i++) {
            y[i] = field.diagonal[i] * x[i];
            for (int j = 0; j < x.length; j++) {
                y[i] += field.upper.getOrDefault(EdgeKey.undirected(i, j), 0.0) * x[j];
            }
        }
        return y;
    }

    @Test
    void rectangleHasLinearPrecisionAndPenalizesTheCheckerboard() {
        TubeField field = quad(0, 0, 1, 2, 3);
        assertArrayEquals(new double[] { 0.5, 0.5, 0.5, 0.5 }, field.mass, 1e-12);
        assertArrayEquals(new double[4], apply(field, 1, 1, 1, 1), 1e-12);
        assertArrayEquals(new double[] { -0.5, 0.5, 0.5, -0.5 }, apply(field, 0, 2, 2, 0), 1e-12);
        assertArrayEquals(new double[] { 6, -6, 6, -6 }, apply(field, 1, -1, 1, -1), 1e-12);
    }

    @Test
    void nonplanarPolygonIgnoresTheStartingCornerAndWinding() {
        TubeField a = quad(0.7f, 0, 1, 2, 3);
        TubeField b = quad(0.7f, 1, 2, 3, 0);
        TubeField c = quad(0.7f, 3, 2, 1, 0);
        double[] values = { -1, 0.6, 1.2, 0.1 };
        assertArrayEquals(a.mass, b.mass, 1e-12);
        assertArrayEquals(apply(a, values), apply(b, values), 1e-12);
        assertArrayEquals(apply(a, values), apply(c, values), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> quad(0, 0, 1, 3, 2));
    }

    @Test
    void squarePrismRecoversTheLongitudinalNeumannMode() {
        int steps = 12;
        PackedPoints square = GeometryFixtures.points(0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1);
        PackedPoints p = new PackedPoints(4 * (steps + 1));
        int[] sizes = new int[4 * steps];
        int[] corners = new int[4 * sizes.length];
        for (int layer = 0; layer <= steps; layer++) {
            for (int side = 0; side < 4; side++) {
                int a = layer * 4 + side;
                int b = layer * 4 + (side + 1) % 4;
                p.set(a, square.get(side, 0), layer, square.get(side, 2));
                if (layer < steps) {
                    sizes[a] = 4;
                    corners[4 * a] = a;
                    corners[4 * a + 1] = b;
                    corners[4 * a + 2] = b + 4;
                    corners[4 * a + 3] = a + 4;
                }
            }
        }
        TubeField field = new TubeField(p, null, new int[][] { sizes, corners });
        double[] mode = field.solve();
        double[] applied = apply(field, mode);
        double eigenvalue = 2 - 2 * Math.cos(Math.PI / steps);
        for (int j = 0; j < mode.length; j++) {
            assertEquals(-0.5 * Math.cos(Math.PI * (j / 4) / steps), mode[j], 1e-6);
            assertEquals(eigenvalue * field.mass[j] * mode[j], applied[j], 1e-6);
        }
    }
}
