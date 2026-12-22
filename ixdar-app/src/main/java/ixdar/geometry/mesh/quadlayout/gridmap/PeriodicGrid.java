package ixdar.geometry.mesh.quadlayout.gridmap;

import org.joml.Vector2d;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.quadlayout.extraction.PatchGridExtraction;

/** One rectangular fundamental domain with both pairs of opposite sides identified. */
public final class PeriodicGrid {

    private static final int MINIMUM_COLUMNS = 4;

    private final int columns;
    private final int rows;
    private final Vector2d first;
    private final Vector2d second;
    private final Vector3f[] samples;

    PeriodicGrid(Vector2d first, Vector2d second, double target) {
        this.first = first;
        this.second = second;
        if (!(target > 0) || !Double.isFinite(target)) {
            throw new IllegalArgumentException("Invalid periodic grid spacing " + target);
        }
        columns = Math.max(MINIMUM_COLUMNS, Math.toIntExact(Math.round(first.length() / target)));
        rows = Math.toIntExact(Math.round(columns * second.length() / first.length()));
        samples = new Vector3f[Math.multiplyExact(columns, rows)];
    }

    /**
     * Counts the quads, one per sample since neither axis duplicates its endpoint.
     *
     * @return number of grid cells
     */
    public int size() {
        return samples.length;
    }

    /**
     * Rasterizes one source face onto the wrapped grid.
     *
     * @param mesh original field mesh
     * @param chart developed parameter domain
     * @param face source face id
     * @throws IllegalStateException on a degenerate or inverted triangle
     */
    public void sample(HalfEdgeMesh mesh, PeriodicChart chart, int face) {
        Vector2d[] triangle = new Vector2d[HalfEdgeMesh.TRIANGLE_CORNERS];
        Vector3f[] positions = new Vector3f[triangle.length];
        double det = PeriodicChart.determinant(first, second);
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (int corner = 0; corner < triangle.length; corner++) {
            Vector2d point = chart.point(face, corner);
            double x = columns * PeriodicChart.determinant(point, second) / det;
            double y = rows * PeriodicChart.determinant(first, point) / det;
            triangle[corner] = new Vector2d(x, y);
            positions[corner] = mesh.vertexPosition(mesh.faceVertexAt(face, corner));
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        Vector2d b = triangle[1].sub(triangle[0]);
        Vector2d c = triangle[2].sub(triangle[0]);
        double area = PeriodicChart.determinant(b, c);
        if (!(area > 0)) {
            throw new IllegalStateException("Degenerate periodic map on face " + face);
        }
        for (long x = (long) Math.floor(minX); x <= Math.ceil(maxX); x++) {
            for (long y = (long) Math.floor(minY); y <= Math.ceil(maxY); y++) {
                Vector2d delta = new Vector2d(x, y).sub(triangle[0]);
                double u = PeriodicChart.determinant(delta, c) / area;
                double v = PeriodicChart.determinant(b, delta) / area;
                double w = 1 - u - v;
                if (Math.min(w, Math.min(u, v)) < -PatchGridExtraction.BARYCENTRIC_TOLERANCE) {
                    continue;
                }
                int slot = Math.floorMod(y, rows) * columns + Math.floorMod(x, columns);
                if (samples[slot] == null) {
                    samples[slot] = new Vector3f(positions[0]).mul((float) w)
                            .fma((float) u, positions[1]).fma((float) v, positions[2]);
                }
            }
        }
    }

    /**
     * Verifies coverage before exposing the patch.
     *
     * @throws IllegalStateException when a grid point has no finite preimage
     */
    public void requireComplete() {
        for (int index = 0; index < samples.length; index++) {
            if (samples[index] == null || !samples[index].isFinite()) {
                throw new IllegalStateException("Missing periodic preimage at grid point " + index);
            }
        }
    }

    /**
     * Appends the wrapped faces to a dense output mesh without duplicating a seam.
     *
     * @param mesh destination quad mesh
     */
    public void appendTo(HalfEdgeMesh mesh) {
        int base = mesh.vertexCount();
        for (Vector3f point : samples) {
            mesh.addVertex(point);
        }
        for (int row = 0; row < rows; row++) {
            int here = base + row * columns;
            int next = base + ((row + 1) % rows) * columns;
            for (int column = 0; column < columns; column++) {
                int right = (column + 1) % columns;
                mesh.addFace(here + column, here + right, next + right, next + column);
            }
        }
    }
}
