package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.modifier.ExtrudeMeshNode;
import ixdar.nodegraph.nodes.primitives.CubeMeshNode;

/**
 * extrude_mesh moves faces along their outward normal for a positive offset and against it for a negative one, as its port doc
 * says: a standard cube, whose faces wind counter-clockwise seen from outside, grows when its faces are pushed out.
 */
class ExtrudeMeshDirectionTest {

    private static final float HALF = 1f;

    @Test
    void aPositiveOffsetPushesTheFacesOfACubeOutward() {
        assertEquals(HALF + 1f, farthest(extruded(1f, false)), 1e-4f);
        assertTrue(farthest(extruded(1f, true)) > HALF + 0.5f);
    }

    @Test
    void aNegativeOffsetPushesTheFacesOfACubeInward() {
        assertTrue(farthest(extruded(-0.25f, false)) <= HALF + 1e-4f);
        assertTrue(extruded(-0.25f, false).signedVolume() < 8.0);
    }

    private static MeshTopology extruded(float offset, boolean region) {
        GeometryBundle cube = new MapNodeContext(new CubeMeshNode()).with(CubeMeshNode.SIZE, 2f).eval()
                .output(CubeMeshNode.MESH, GeometryBundle.class);
        return new MapNodeContext(new ExtrudeMeshNode()).with(ExtrudeMeshNode.GEOMETRY, cube).with(ExtrudeMeshNode.OFFSET, offset)
                .with(ExtrudeMeshNode.REGION, region).eval().output(ExtrudeMeshNode.GEOMETRY_OUT, GeometryBundle.class).mesh();
    }

    private static float farthest(MeshTopology mesh) {
        float farthest = 0f;
        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            Vector3f at = mesh.vertexPosition(mesh.vertexIdAt(vertex), new Vector3f());
            farthest = Math.max(farthest, Math.max(Math.abs(at.x), Math.max(Math.abs(at.y), Math.abs(at.z))));
        }
        return farthest;
    }
}
