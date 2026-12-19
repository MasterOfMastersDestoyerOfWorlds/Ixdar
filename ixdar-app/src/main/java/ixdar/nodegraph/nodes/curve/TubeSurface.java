package ixdar.nodegraph.nodes.curve;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.Vector3Value;

/** Closest points on this island only. A nearby crossing must not steal its shading data. */
final class TubeSurface {
    private static final Vector3Value ZERO = new Vector3Value(0, 0, 0);
    public final TriangleBvh tree = new TriangleBvh();
    public final int[] stack;

    TubeSurface(PackedPoints points, int[] faces) {
        tree.positions = points;
        tree.triangleCorners = faces;
        tree.triangleCount = faces.length / TriangleBvh.TRIANGLE_CORNERS;
        tree.build();
        stack = new int[tree.nodeCount];
    }

    public TubeSections[] project(TubeSections[] rings, Object field, int[] source) {
        boolean smooth = field == null;
        TubeSections[] result = rings.clone();
        Vector3f hit = new Vector3f();
        Vector3f value = new Vector3f();
        Vector3f sample = new Vector3f();
        float[] weights = new float[TriangleBvh.TRIANGLE_CORNERS];
        int margin = smooth ? 1 : 0;
        for (int i = margin; i < rings.length - margin; i++) {
            PackedPoints ring = rings[i].ring();
            PackedPoints values = new PackedPoints(ring.size());
            for (int j = 0; j < ring.size(); j++) {
                Vector3f point = ring.at(j);
                if (smooth) {
                    Vector3f midpoint = rings[i - 1].ring().at(j).lerp(rings[i + 1].ring().at(j), 0.5f);
                    point.lerp(midpoint, 0.5f);
                }
                int first = tree.nearestSurfacePoint(point, hit, stack) * TriangleBvh.TRIANGLE_CORNERS;
                if (smooth) {
                    values.set(j, hit);
                    continue;
                }
                if (!TriangleGeometry.barycentric(tree.positions.at(tree.triangleCorners[first]),
                        tree.positions.at(tree.triangleCorners[first + 1]), tree.positions.at(tree.triangleCorners[first + 2]),
                        hit, weights)) {
                    throw new IllegalArgumentException("Cannot sample a degenerate triangle.");
                }
                sample.zero();
                for (int k = 0; k < TriangleBvh.TRIANGLE_CORNERS; k++) {
                    int vertex = tree.triangleCorners[first + k];
                    FieldBroadcast.vec3At(field, source == null ? vertex : source[vertex], ZERO, value);
                    sample.fma(weights[k], value);
                }
                values.set(j, sample);
            }
            result[i] = new TubeSections(values, smooth ? values.centroid() : new Vector3f());
        }
        return result;
    }
}
