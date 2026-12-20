package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.geometry.ConvexHullNode;

/** The convex hull: closed, wound outward, resting on the outermost points and spanning everything inside. */
class ConvexHullNodeTest {

    private static final int CUBE_CORNERS = 8;

    private static final int CUBE_TRIANGLES = 12;

    private static final float ROUNDING = 1e-5f;

    @Test
    void theHullOfACubeAndPointsInsideItIsTheCubesEightCornersAndTwelveTriangles() {
        PackedPoints points = new PackedPoints();
        for (int corner = 0; corner < CUBE_CORNERS; corner++) {
            points.append(corner & 1, corner >> 1 & 1, corner >> 2 & 1);
        }
        points.append(0.5f, 0.5f, 0.5f);
        points.append(0.2f, 0.7f, 0.4f);
        points.append(0.5f, 0.5f, 1f);
        MeshTopology hull = hull(points);
        assertEquals(CUBE_CORNERS, hull.vertexCount());
        assertEquals(CUBE_TRIANGLES, hull.faceCount());
        assertClosedAndOutward(hull, new Vector3f(0.5f, 0.5f, 0.5f));
    }

    @Test
    void theHullOfATetrahedronAndAPointInsideItIsTheTetrahedron() {
        PackedPoints points = new PackedPoints();
        points.append(0f, 0f, 0f);
        points.append(0.25f, 0.25f, 0.25f);
        points.append(1f, 0f, 0f);
        points.append(0f, 1f, 0f);
        points.append(0f, 0f, 1f);
        MeshTopology hull = hull(points);
        assertEquals(4, hull.vertexCount());
        assertEquals(4, hull.faceCount());
        assertClosedAndOutward(hull, new Vector3f(0.2f, 0.2f, 0.2f));
    }

    @Test
    void pointsOnOnePlaneCannotEncloseASolid() {
        PackedPoints points = new PackedPoints();
        points.append(0f, 0f, 0f);
        points.append(1f, 0f, 0f);
        points.append(0f, 1f, 0f);
        points.append(1f, 1f, 0f);
        assertThrows(IllegalArgumentException.class, () -> hull(points));
    }

    private static MeshTopology hull(PackedPoints points) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        for (int i = 0; i < points.size(); i++) {
            mesh.addVertex(points.at(i));
        }
        return new MapNodeContext(new ConvexHullNode()).with(ConvexHullNode.GEOMETRY, GeometryBundle.ofMesh(mesh))
                .eval().output(ConvexHullNode.MESH, GeometryBundle.class).mesh();
    }

    @Test
    void theHullOfASphereKeepsEveryVertexOfItClosedAndOutward() {
        GeometryBundle welded = ShrinkwrapMeshNodeTest.sphere(2f, ShrinkwrapMeshNodeTest.COARSE);
        MeshTopology hull = new MapNodeContext(new ConvexHullNode())
                .with(ConvexHullNode.GEOMETRY, welded).eval()
                .output(ConvexHullNode.MESH, GeometryBundle.class).mesh();
        assertEquals(welded.mesh().vertexCount(), hull.vertexCount());
        assertClosedAndOutward(hull, new Vector3f());
    }

    private static void assertClosedAndOutward(MeshTopology hull, Vector3f inside) {
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        for (int activeVertex = 0; activeVertex < hull.vertexCount(); activeVertex++) {
            int vertexId = hull.vertexIdAt(activeVertex);
            assertFalse(hull.isBoundaryVertex(vertexId), "vertex " + activeVertex + " is on an open edge");
            hull.vertexPosition(vertexId, position).sub(inside);
            hull.vertexNormal(vertexId, normal);
            assertTrue(normal.dot(position) > ROUNDING, "vertex " + activeVertex + " faces inward");
        }
    }
}
