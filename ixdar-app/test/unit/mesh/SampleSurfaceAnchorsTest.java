package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.paths.query.NearestVertex;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.SurfaceAnchors;
import ixdar.geometry.mesh.data.paths.geodesic.TracedSurfacePath;
import ixdar.geometry.mesh.data.paths.spline.SurfaceSpline;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.nodes.modifier.SampleSurfaceAnchorsNode;

class SampleSurfaceAnchorsTest {
    private static final String TRIANGLE = "pin,0,0,1,2,";
    private static final String CENTER = TRIANGLE + "0.25,0.25,0.5";
    private static final float EPSILON = 1e-6f;
    private final HalfEdgeMesh mesh = new HalfEdgeMesh();

    SampleSurfaceAnchorsTest() {
        mesh.addVertex(0, 0, 0);
        mesh.addVertex(4, 0, 0);
        mesh.addVertex(0, 2, 0);
        mesh.addFace(0, 1, 2);
    }

    private MapNodeContext query(String rows) {
        return new MapNodeContext(new SampleSurfaceAnchorsNode())
                .with(SampleSurfaceAnchorsNode.SURFACE, GeometryBundle.ofMesh(mesh))
                .with(SampleSurfaceAnchorsNode.ANCHORS, rows).eval();
    }

    @Test
    void outputsOrderedPointsAndUnitNormalsWithoutEditingTheMesh() {
        var result = query(CENTER + ";edge,0,0,1,2,.5,.5,0;corner,0,0,1,2,0,0,1");
        assertEquals("pin;edge;corner", result.output(SampleSurfaceAnchorsNode.NAMES, String.class));
        var points = (CurveGeometry) result.output(SampleSurfaceAnchorsNode.POINTS, GeometryBundle.class)
                .slots().get(CurveGeometry.SLOT);
        assertEquals(3, points.positions.size());
        assertEquals(1, points.positions.get(0, 0));
        assertEquals(1, points.positions.get(0, 1));
        assertEquals(2, points.positions.get(1, 0));
        assertEquals(2, points.positions.get(2, 1));
        var normal = result.output(SampleSurfaceAnchorsNode.NORMAL, Vector3Field.class);
        assertEquals(1, normal.getZ(2), EPSILON);
        assertEquals(new Vector3f(4, 0, 0), mesh.vertexPosition(1));
        assertEquals(1, mesh.faceCount());
    }

    @Test
    void followsRotationTranslationAndLocalDeformation() {
        mesh.setVertexPosition(0, 1, 2, 3);
        mesh.setVertexPosition(1, 1, 2, -1);
        mesh.setVertexPosition(2, 1, 4, 3);
        var result = query(CENTER);
        var pos = result.output(SampleSurfaceAnchorsNode.POSITION, Vector3Field.class);
        assertEquals(1, pos.getX(0));
        assertEquals(3, pos.getY(0));
        assertEquals(2, pos.getZ(0));
        assertEquals(1, result.output(SampleSurfaceAnchorsNode.NORMAL, Vector3Field.class).getX(0), EPSILON);
        mesh.setVertexPosition(2, 1, 6, 3);
        assertEquals(4, query(CENTER).output(SampleSurfaceAnchorsNode.POSITION, Vector3Field.class).getY(0));
    }

    @Test
    void acceptsSparseIdsAndRejectsRemovedFaces() {
        int last = mesh.addVertex(4, 2, 0);
        int face = mesh.addFace(2, 1, last);
        mesh.removeFace(0);
        mesh.removeVertex(0);
        assertThrows(IllegalArgumentException.class, () -> query(CENTER));
        var result = query("other," + face + ",2,1," + last + ",0,0,1");
        assertEquals(4, result.output(SampleSurfaceAnchorsNode.POSITION, Vector3Field.class).getX(0));
    }

    @Test
    void rejectsInvalidWeightsNamesAndTopology() {
        for (String row : new String[] { "", "short", CENTER + ";" + CENTER, "p,0,1,2,0,1,0,0",
                "p,42,0,1,2,1,0,0", TRIANGLE + "NaN,0,0", TRIANGLE + "0,0,0",
                TRIANGLE + "-1,1,1", TRIANGLE + "1,0,Infinity", TRIANGLE + "x,0,0" }) {
            assertThrows(IllegalArgumentException.class, () -> query(row), row);
        }
        mesh.setVertexPosition(2, 2, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> query(CENTER));
    }

    @Test
    void ringSculptAndDslShareTheSamePolygonAttachment() {
        int far = mesh.addVertex(4, 2, 0);
        mesh.removeFace(0);
        int face = mesh.addFace(0, 1, far, 2);
        int edge = mesh.edgeBetween(0, 1);
        PackedPoints points = new PackedPoints(3);
        points.set(0, mesh.vertexPosition(2));
        points.set(1, new Vector3f(2, 0, 0));
        points.set(2, new Vector3f(1, 1.5f, 0));
        var path = new TracedSurfacePath(points, points, new int[] {2, -1, -1},
                new int[] {-1, edge, -1}, new int[] {-1, -1, face}, new double[] {-1, 0.5, -1}, false);
        var stroke = new SurfaceAnchors(3);
        var saved = path.anchors.resolve(mesh, path.surfacePositions);
        assertEquals(edge, path.anchors.edgeId[1]);
        assertEquals(-1, path.anchors.faceId[1]);
        var projector = NearestVertex.over(mesh);
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            if (i > 0) {
                rows.append(';');
            }
            rows.append(saved.row(mesh, i, "p" + i));
            assertEquals(face, stroke.anchor(mesh, projector, points.at(i), i));
        }
        assertEquals(1, stroke.fan[2]);
        mesh.setVertexPosition(2, 0, 2, 4);
        var field = query(rows.toString()).output(SampleSurfaceAnchorsNode.POSITION, Vector3Field.class);
        for (int i = 0; i < 3; i++) {
            Vector3f actual = stroke.sample(mesh, i, new Vector3f(), null);
            assertEquals(0, actual.distance(field.getX(i), field.getY(i), field.getZ(i)), EPSILON);
        }
        assertEquals(4, field.getZ(0), EPSILON);
        assertEquals(2, field.getX(1), EPSILON);
        assertEquals(2, field.getZ(2), EPSILON);
        assertThrows(IllegalArgumentException.class, () -> query("old," + face + ",0,1," + far + ",1,0,0"));
    }

    @Test
    void authoredVertexTracksPoseAndRejectsReorderedCorners() {
        var controls = new PackedPoints(3);
        controls.set(0, mesh.vertexPosition(1));
        controls.set(1, mesh.vertexPosition(2));
        controls.set(2, mesh.vertexPosition(0));
        var spline = SurfaceSpline.through(mesh, controls, 3);
        String row = spline.anchors.row(mesh, 0, "ring");
        mesh.setVertexPosition(1, 4, 0, 3);
        assertEquals(3, spline.anchors.sample(mesh, 0, new Vector3f(), null).z);
        assertEquals(3, query(row).output(SampleSurfaceAnchorsNode.POSITION, Vector3Field.class).getZ(0));
        var reversed = new HalfEdgeMesh();
        reversed.addVertex(0, 0, 0);
        reversed.addVertex(4, 0, 0);
        reversed.addVertex(0, 2, 0);
        reversed.addFace(0, 2, 1);
        assertThrows(IllegalArgumentException.class, () -> spline.anchors.sample(reversed, 0, new Vector3f(), null));
    }
}
