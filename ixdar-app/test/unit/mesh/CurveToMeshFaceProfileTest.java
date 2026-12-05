package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.nodegraph.nodes.curve.CurveToMeshNode;

/**
 * A square mesh-face profile swept along a helix through {@code curve_to_mesh}, which absorbed the
 * removed {@code curve_sweep}: the counts and volume below are what {@code curve_sweep} produced
 * on master for the same helix and square.
 */
class CurveToMeshFaceProfileTest {

    private static final int HELIX_SAMPLES = 40;

    private static final float HELIX_RADIUS = 1f;

    private static final float HELIX_RISE = 0.05f;

    private static final float HELIX_STEP = 0.2f;

    private static final float SQUARE_HALF_SIDE = 0.1f;

    private static final int MASTER_VERTICES = 162;

    private static final int MASTER_FACES = 164;

    private static final double MASTER_SIGNED_VOLUME = 0.31996724226579926;

    private static final int OPEN_TUBE_VERTICES = 160;

    private static final int OPEN_TUBE_FACES = 156;

    private static final float HALF_SCALE = 0.5f;

    private static final double VOLUME_TOLERANCE = 1e-5;

    @Test
    void squareFaceAlongHelixReproducesCurveSweepOnMaster() {
        HalfEdgeMesh mesh = sweep(true, null);

        assertEquals(MASTER_VERTICES, mesh.vertexCount(), "vertex count");
        assertEquals(MASTER_FACES, mesh.faceCount(), "face count");
        assertEquals(MASTER_SIGNED_VOLUME, mesh.signedVolume(), VOLUME_TOLERANCE, "signed volume");
    }

    @Test
    void fillCapsOffLeavesTheFaceProfileTubeOpen() {
        HalfEdgeMesh mesh = sweep(false, null);

        assertEquals(OPEN_TUBE_VERTICES, mesh.vertexCount(), "no cap centres");
        assertEquals(OPEN_TUBE_FACES, mesh.faceCount(), "four quads per helix segment and no caps");
    }

    @Test
    void radiusClosureScalesTheFaceProfileAboutItsCentroid() {
        FloatCurveKernel half = new FloatCurveKernel(new float[] {0f, 1f}, new float[] {HALF_SCALE, HALF_SCALE});
        HalfEdgeMesh mesh = sweep(true, half);

        assertEquals(MASTER_SIGNED_VOLUME * HALF_SCALE * HALF_SCALE, mesh.signedVolume(), VOLUME_TOLERANCE,
                "the section area scales with the square of the closure");
    }

    /**
     * Sweep the square face along the helix through the node's port interface.
     *
     * @param fillCaps      the node's fill_caps input
     * @param radiusClosure the radius_closure input, or null for none
     * @return the swept mesh
     */
    private static HalfEdgeMesh sweep(boolean fillCaps, FloatCurveKernel radiusClosure) {
        PackedPoints points = new PackedPoints(HELIX_SAMPLES);
        for (int sample = 0; sample < HELIX_SAMPLES; sample++) {
            float angle = sample * HELIX_STEP;
            points.set(sample, (float) (HELIX_RADIUS * Math.cos(angle)), (float) (HELIX_RADIUS * Math.sin(angle)),
                    sample * HELIX_RISE);
        }
        GeometryBundle curve = GeometryBundle.empty().withSlot(CurveGeometry.SLOT,
                CurveGeometry.singlePolyline(points, false));
        HalfEdgeMesh square = new HalfEdgeMesh();
        int a = square.addVertex(-SQUARE_HALF_SIDE, -SQUARE_HALF_SIDE, 0f);
        int b = square.addVertex(SQUARE_HALF_SIDE, -SQUARE_HALF_SIDE, 0f);
        int c = square.addVertex(SQUARE_HALF_SIDE, SQUARE_HALF_SIDE, 0f);
        int d = square.addVertex(-SQUARE_HALF_SIDE, SQUARE_HALF_SIDE, 0f);
        square.addFace(a, b, c, d);
        square.computeNormals();
        MapNodeContext context = new MapNodeContext(new CurveToMeshNode())
                .with(CurveToMeshNode.CURVE, curve)
                .with(CurveToMeshNode.PROFILE_FACE, GeometryBundle.ofMesh(square))
                .with(CurveToMeshNode.FILL_CAPS, fillCaps);
        if (radiusClosure != null) {
            context.with(CurveToMeshNode.RADIUS_CLOSURE, radiusClosure);
        }
        return (HalfEdgeMesh) context.eval().output(CurveToMeshNode.GEOMETRY, GeometryBundle.class).mesh();
    }
}
