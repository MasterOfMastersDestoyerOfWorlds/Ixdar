package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.IntField;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.modifier.ScatterPointsNode;
import ixdar.nodegraph.nodes.primitives.TorusMeshNode;

/**
 * {@code scatter_points} over a torus: Poisson-disk points weighted by density, each with its
 * surface normal, a heading on the tangent plane, its face and a stable index.
 */
class ScatterPointsTest {

    private static final float MAJOR = 1f;

    private static final float MINOR = 0.35f;

    private static final int POINTS = 300;

    private static final float EPSILON = 1e-4f;

    private static final GeometryBundle TORUS_SURFACE = new MapNodeContext(new TorusMeshNode())
            .with(TorusMeshNode.MAJOR_SEGMENTS, 48)
            .with(TorusMeshNode.MINOR_SEGMENTS, 24)
            .eval().output(TorusMeshNode.MESH, GeometryBundle.class);

    private static MapNodeContext scatter(Object... settings) {
        MapNodeContext run = new MapNodeContext(new ScatterPointsNode())
                .with(ScatterPointsNode.SURFACE, TORUS_SURFACE)
                .with(ScatterPointsNode.COUNT, POINTS);
        for (int setting = 0; setting < settings.length; setting += 2) {
            run.setInput((String) settings[setting], settings[setting + 1]);
        }
        return run.eval();
    }

    private static PackedPoints pointsOf(MapNodeContext run) {
        return ((CurveGeometry) run.output(ScatterPointsNode.GEOMETRY, GeometryBundle.class).slots()
                .get(CurveGeometry.SLOT)).positions;
    }

    @Test
    void pointsLieOnTheSurfaceAndKeepTheirDistance() {
        PackedPoints points = pointsOf(scatter(ScatterPointsNode.MIN_DISTANCE.name, 0.05f));

        assertEquals(POINTS, points.size(), "as many points as asked when there is room");
        for (int point = 0; point < points.size(); point++) {
            Vector3f at = points.at(point);
            float tube = (float) Math.hypot(Math.hypot(at.x, at.z) - MAJOR, at.y);
            assertEquals(MINOR, tube, 0.03f, "point " + point + " sits on the torus, up to its facets");
            for (int other = point + 1; other < points.size(); other++) {
                assertTrue(at.distance(points.at(other)) >= 0.05f - EPSILON, "points " + point + " and " + other);
            }
        }
    }

    @Test
    void sameSeedSamePointsAndAnotherSeedMovesThem() {
        PackedPoints first = pointsOf(scatter(ScatterPointsNode.SEED.name, 4));
        PackedPoints again = pointsOf(scatter(ScatterPointsNode.SEED.name, 4));
        PackedPoints other = pointsOf(scatter(ScatterPointsNode.SEED.name, 5));

        assertEquals(0f, first.at(0).distance(again.at(0)), 0f);
        assertTrue(first.at(0).distance(other.at(0)) > EPSILON);
    }

    @Test
    void zeroDensityOnOneSideLeavesThatSideBare() {
        MeshTopology mesh = TORUS_SURFACE.mesh();
        float[] density = new float[mesh.vertexCount()];
        PackedPoints positions = mesh.packedPositions(null);
        for (int vertex = 0; vertex < density.length; vertex++) {
            density[vertex] = positions.get(vertex, 0) > 0f ? 1f : 0f;
        }
        PackedPoints points = pointsOf(scatter(ScatterPointsNode.DENSITY.name, new FloatField(density)));

        assertTrue(points.size() > 0);
        for (int point = 0; point < points.size(); point++) {
            assertTrue(points.get(point, 0) > -MINOR, "point " + point + " is on the dense side");
        }
    }

    @Test
    void everyPointCarriesItsNormalHeadingFaceAndIndex() {
        MapNodeContext run = scatter(ScatterPointsNode.DIRECTION.name, new Vector3Value(0f, 0f, -1f));
        PackedPoints points = pointsOf(run);
        Vector3Field normals = run.output(ScatterPointsNode.NORMAL, Vector3Field.class);
        Vector3Field headings = run.output(ScatterPointsNode.DIRECTION_OUT, Vector3Field.class);
        IntField faces = run.output(ScatterPointsNode.FACE_INDEX, IntField.class);
        IntField indices = run.output(ScatterPointsNode.INDEX, IntField.class);

        assertEquals(points.size(), normals.length());
        assertEquals(points.size(), headings.length());
        assertEquals(points.size(), faces.length());
        assertEquals(points.size(), indices.length());
        for (int point = 0; point < points.size(); point++) {
            Vector3f normal = normals.points().at(point);
            Vector3f heading = headings.points().at(point);
            assertEquals(1f, normal.length(), EPSILON, "unit normal");
            assertEquals(1f, heading.length(), EPSILON, "unit heading");
            assertEquals(0f, normal.dot(heading), 1e-3f, "heading lies on the tangent plane");
            assertTrue(faces.get(point) >= 0 && faces.get(point) < TORUS_SURFACE.mesh().faceCount(), "face in range");
            assertEquals(point, indices.get(point), "index in drawing order");
        }
    }

    @Test
    void theHeadingFollowsTheDirectionWhereItIsNotAlongTheNormal() {
        MapNodeContext run = scatter(ScatterPointsNode.DIRECTION.name, new Vector3Value(0f, 0f, -1f));
        Vector3Field normals = run.output(ScatterPointsNode.NORMAL, Vector3Field.class);
        Vector3Field headings = run.output(ScatterPointsNode.DIRECTION_OUT, Vector3Field.class);
        int following = 0;
        int sloped = 0;
        for (int point = 0; point < headings.length(); point++) {
            if (Math.abs(normals.points().at(point).z) < 0.9f) {
                sloped++;
                following += headings.points().at(point).z < 0f ? 1 : 0;
            }
        }

        assertTrue(sloped > POINTS / 2, "most points are not facing -Z");
        assertEquals(sloped, following, "each such heading points toward -Z");
    }
}
