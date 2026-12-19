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
import ixdar.nodegraph.nodes.modifier.MergeByDistanceNode;
import ixdar.nodegraph.nodes.modifier.ShrinkwrapMeshNode;
import ixdar.nodegraph.nodes.primitives.QuadSphereMeshNode;

/** Shrinkwrap along normals: a small sphere wrapped onto a larger one lands on its surface. */
class ShrinkwrapMeshNodeTest {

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
    void aSphereWrappedOntoALargerOneLiesOnItAtTheKeptDistance() {
        GeometryBundle wrapped = new MapNodeContext(new ShrinkwrapMeshNode())
                .with(ShrinkwrapMeshNode.GEOMETRY, sphere(INNER_SIZE))
                .with(ShrinkwrapMeshNode.TARGET, sphere(OUTER_SIZE))
                .with(ShrinkwrapMeshNode.OFFSET, KEEP).eval()
                .output(ShrinkwrapMeshNode.GEOMETRY_OUT, GeometryBundle.class);
        MeshTopology mesh = wrapped.mesh();
        Vector3f position = new Vector3f();
        float outerRadius = OUTER_SIZE / 2f;
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            float radius = mesh.vertexPosition(mesh.vertexIdAt(activeVertex), position).length() - KEEP;
            assertTrue(radius <= outerRadius + ROUNDING
                    && radius >= outerRadius * (1f - FACET_SAG_FRACTION_OF_RADIUS),
                    "vertex " + activeVertex + " is off the target: " + radius);
        }
    }

    private static GeometryBundle sphere(float size) {
        GeometryBundle ball = new MapNodeContext(new QuadSphereMeshNode())
                .with(QuadSphereMeshNode.SIZE, size).with(QuadSphereMeshNode.RESOLUTION, 16).eval()
                .output(QuadSphereMeshNode.MESH, GeometryBundle.class);
        return new MapNodeContext(new MergeByDistanceNode())
                .with(MergeByDistanceNode.GEOMETRY, ball)
                .with(MergeByDistanceNode.DISTANCE, 1e-4f).eval()
                .output(MergeByDistanceNode.GEOMETRY_OUT, GeometryBundle.class);
    }
}
