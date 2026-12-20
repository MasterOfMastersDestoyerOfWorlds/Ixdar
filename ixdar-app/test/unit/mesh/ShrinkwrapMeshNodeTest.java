package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshProjection;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.modifier.MergeByDistanceNode;
import ixdar.nodegraph.nodes.modifier.ShrinkwrapMeshNode;
import ixdar.nodegraph.nodes.primitives.QuadSphereMeshNode;

/**
 * Shrinkwrap: a small sphere wrapped onto a larger one lands on its surface, along its normals or along a given
 * direction; along a direction every vertex moves only on its own line.
 */
class ShrinkwrapMeshNodeTest {

    static final int COARSE = 16;

    static final int FINE = 64;

    private static final float INNER_SIZE = 1f;

    private static final float OUTER_SIZE = 3f;

    private static final float KEEP = 0.1f;

    private static final float FACET_SAG_FRACTION_OF_RADIUS = 0.03f;

    private static final float ROUNDING = 1e-4f;

    @Test
    void projectionTracksPositionAndFaceChanges() {
        HalfEdgeMesh target = new HalfEdgeMesh();
        target.addVertex(-1f, -1f, 1f);
        target.addVertex(1f, -1f, 1f);
        target.addVertex(0f, 1f, 1f);
        target.addFace(0, 1, 2);
        PackedPoints origins = new PackedPoints(1);
        PackedPoints directions = new PackedPoints(1);
        directions.set(0, 0f, 0f, 1f);
        assertEquals(1f, MeshProjection.along(origins, directions, target).offset[0], ROUNDING);
        directions.set(0, 0f, 0f, -1f);
        assertEquals(-1f, MeshProjection.along(origins, directions, target).offset[0], ROUNDING);
        target.setVertexPosition(2, 0f, 1f, 3f);
        assertEquals(-2f, MeshProjection.along(origins, directions, target).offset[0], ROUNDING);
        target.removeFace(0);
        target.addFace(0, 2, 1);
        assertEquals(target.faceIdAt(0), MeshProjection.along(origins, directions, target).hitFace[0]);
    }

    @Test
    void aSphereWrappedOntoALargerOneAlongItsNormalsOrAlongOneAxisLiesOnIt() {
        MeshTopology before = sphere(INNER_SIZE, COARSE).mesh();
        Vector3Value[] directions = {new Vector3Value(0f, 0f, 0f), new Vector3Value(0f, 0f, 1f)};
        float[] keeps = {KEEP, 0f};
        int[] targetResolutions = {COARSE, FINE};
        Vector3f start = new Vector3f();
        Vector3f end = new Vector3f();
        float outerRadius = OUTER_SIZE / 2f;
        for (int run = 0; run < directions.length; run++) {
            MeshTopology after = new MapNodeContext(new ShrinkwrapMeshNode())
                    .with(ShrinkwrapMeshNode.GEOMETRY, sphere(INNER_SIZE, COARSE))
                    .with(ShrinkwrapMeshNode.TARGET, sphere(OUTER_SIZE, targetResolutions[run]))
                    .with(ShrinkwrapMeshNode.OFFSET, keeps[run])
                    .with(ShrinkwrapMeshNode.DIRECTION, directions[run]).eval()
                    .output(ShrinkwrapMeshNode.GEOMETRY_OUT, GeometryBundle.class).mesh();
            boolean alongAxis = directions[run].z() != 0f;
            for (int activeVertex = 0; activeVertex < after.vertexCount(); activeVertex++) {
                before.vertexPosition(before.vertexIdAt(activeVertex), start);
                after.vertexPosition(after.vertexIdAt(activeVertex), end);
                float radius = end.length() - keeps[run];
                assertTrue(radius <= outerRadius + ROUNDING
                        && radius >= outerRadius * (1f - FACET_SAG_FRACTION_OF_RADIUS),
                        "run " + run + ", vertex " + activeVertex + " is off the target: " + radius);
                assertTrue(!alongAxis || Math.abs(end.x - start.x) < ROUNDING && Math.abs(end.y - start.y) < ROUNDING,
                        "vertex " + activeVertex + " left its line along z: " + start + " -> " + end);
            }
        }
    }

    /**
     * A closed quad sphere centred on the origin, its seams welded.
     *
     * @param size       the sphere's diameter
     * @param resolution quads round the equator; {@link #FINE} keeps a ray cast off the radial line within the facet
     *                   sag of the true sphere
     * @return the sphere
     */
    static GeometryBundle sphere(float size, int resolution) {
        GeometryBundle ball = new MapNodeContext(new QuadSphereMeshNode())
                .with(QuadSphereMeshNode.SIZE, size).with(QuadSphereMeshNode.RESOLUTION, resolution).eval()
                .output(QuadSphereMeshNode.MESH, GeometryBundle.class);
        return new MapNodeContext(new MergeByDistanceNode())
                .with(MergeByDistanceNode.GEOMETRY, ball)
                .with(MergeByDistanceNode.DISTANCE, 1e-4f).eval()
                .output(MergeByDistanceNode.GEOMETRY_OUT, GeometryBundle.class);
    }
}
