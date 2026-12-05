package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.CurveToMeshNode;

/**
 * Times {@code curve_to_mesh} sweeping a circular cross-section along a long helix, the frame
 * transport and quad loop every profile kind shares. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=CurveToMeshSweepBenchmark
 * </pre>
 */
public final class CurveToMeshSweepBenchmark {

    private static final int HELIX_SAMPLES = 200_000;

    private static final int RESOLUTION = 12;

    private static final float HELIX_STEP = 0.01f;

    private static final float HELIX_RISE = 0.0001f;

    private static final int REPEATS = 5;

    /**
     * Sweeps the circle along the helix several times; every run must emit one ring per sample and
     * a centre vertex for each of the two caps.
     */
    @Test
    public void sweepCircleAlongHelix() {
        float[] xyz = new float[HELIX_SAMPLES * PackedPoints.XYZ];
        for (int sample = 0; sample < HELIX_SAMPLES; sample++) {
            xyz[sample * PackedPoints.XYZ] = (float) Math.cos(sample * HELIX_STEP);
            xyz[sample * PackedPoints.XYZ + 1] = (float) Math.sin(sample * HELIX_STEP);
            xyz[sample * PackedPoints.XYZ + 2] = sample * HELIX_RISE;
        }
        PackedPoints points = PackedPoints.view(xyz, 0, PackedPoints.XYZ, HELIX_SAMPLES);
        GeometryBundle curve = GeometryBundle.empty().withSlot(CurveGeometry.SLOT,
                CurveGeometry.singlePolyline(points, false));
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            GeometryBundle swept = new MapNodeContext(new CurveToMeshNode())
                    .with(CurveToMeshNode.CURVE, curve)
                    .with(CurveToMeshNode.RESOLUTION, RESOLUTION)
                    .eval()
                    .output(CurveToMeshNode.GEOMETRY, GeometryBundle.class);
            assertEquals(HELIX_SAMPLES * RESOLUTION + 2, swept.mesh().vertexCount(), "a ring per sample plus two caps");
        }
    }
}
