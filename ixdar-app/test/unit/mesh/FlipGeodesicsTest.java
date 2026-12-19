package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.paths.geodesic.FlipGeodesics;
import ixdar.geometry.mesh.data.paths.geodesic.GeodesicSeedPath;
import ixdar.geometry.mesh.data.paths.geodesic.IntrinsicPathTracer;
import ixdar.geometry.mesh.data.paths.geodesic.IntrinsicTriangulation;
import ixdar.geometry.mesh.data.paths.query.NearestVertex;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.paths.geodesic.TracedSurfacePath;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.primitives.IcosphereMeshNode;
import ixdar.nodegraph.nodes.primitives.TorusMeshNode;

/**
 * FlipOut on procedurally built surfaces: a torus tube loop reaches the meridian, a sphere path
 * reaches the great circle, repeat runs agree exactly, and a sliver strip still terminates.
 */
class FlipGeodesicsTest {

    private static final float MAJOR_RADIUS = 1.0f;

    private static final float MINOR_RADIUS = 0.35f;

    private static final int MAJOR_SEGMENTS = 64;

    private static final int MINOR_SEGMENTS = 48;

    private static final float SPHERE_RADIUS = 1.0f;

    private static final int SPHERE_SUBDIVISIONS = 4;

    private static final double CLOSURE_KINK_LIMIT = 5e-3;

    private static final String MESH_PORT = "mesh";

    @Test
    void flippedSignpostsMatchTheRewiredCorners() {
        SurfaceMetric metric = SurfaceMetric.of(torus());
        IntrinsicTriangulation intrinsic = IntrinsicTriangulation.over(metric);
        int flipped = 0;
        for (int edge = 0; edge < metric.edgeLength.length; edge++) {
            if (!intrinsic.flipIfPossible(edge)) {
                continue;
            }
            flipped++;
            for (int side = 0; side < 2; side++) {
                int halfEdge = (edge << 1) | side;
                int clockwise = intrinsic.clockwiseNeighbor(halfEdge);
                double expected = intrinsic.standardizeAngle(intrinsic.halfEdgeTail(halfEdge),
                        intrinsic.signpostAngle(clockwise) + intrinsic.cornerAngle(clockwise));
                assertEquals(expected, intrinsic.signpostAngle(halfEdge));
            }
        }
        assertTrue(flipped > IntrinsicTriangulation.INITIAL_OVERLAY_CAPACITY);
        intrinsic.discardFlips();
        for (int halfEdge = 0; halfEdge < metric.signpostAngle.length; halfEdge++) {
            assertEquals(metric.signpostAngle[halfEdge], intrinsic.signpostAngle(halfEdge));
        }
    }

    @Test
    void torusLoopTightensToTheMinimalMeridian() {
        MeshTopology torus = torus();
        IntrinsicTriangulation intrinsic = IntrinsicTriangulation.over(SurfaceMetric.of(torus));
        int[] seed = GeodesicSeedPath.throughVertices(intrinsic, wobblyTubeWaypoints(torus), true);
        FlipGeodesics flipper = new FlipGeodesics();
        double seedLength = 0.0;
        for (int halfEdge : seed) {
            seedLength += intrinsic.edgeLength(halfEdge >> 1);
        }

        flipper.shorten(intrinsic, seed, true, FlipGeodesics.UNBOUNDED_ITERATIONS);

        double analytic = 2.0 * Math.PI * MINOR_RADIUS;
        double tightened = flipper.pathLength();
        System.out.println("[torus] seed=" + seedLength + " tightened=" + tightened
                + " analytic=" + analytic + " flips=" + flipper.flipCount
                + " shortens=" + flipper.shortenCount
                + " minWedge=" + flipper.minimumWedgeAngle() + " pi=" + Math.PI);
        assertTrue(Math.abs(tightened - analytic) / analytic < 0.005,
                "tightened loop " + tightened + " is not within 0.5% of the analytic meridian "
                        + analytic);
        assertTrue(Math.PI - flipper.minimumWedgeAngle() < CLOSURE_KINK_LIMIT,
                "the tightest wedge is " + flipper.minimumWedgeAngle() + ", further than "
                        + CLOSURE_KINK_LIMIT + " from pi");
    }

    @Test
    void spherePathTightensToTheGreatCircle() {
        MeshTopology sphere = icosphere();
        IntrinsicTriangulation intrinsic = IntrinsicTriangulation.over(SurfaceMetric.of(sphere));
        NearestVertex grid = NearestVertex.over(sphere);
        int startVertexId = grid.find(new Vector3f(0f, SPHERE_RADIUS, 0f));
        int endVertexId = grid.find(new Vector3f(0.83f, 0.21f, 0.51f));
        Vector3f startPosition = sphere.vertexPosition(startVertexId);
        Vector3f endPosition = sphere.vertexPosition(endVertexId);
        int[] seed = GeodesicSeedPath.throughVertices(intrinsic,
                new int[] { startVertexId, endVertexId }, false);
        FlipGeodesics flipper = new FlipGeodesics();

        flipper.shorten(intrinsic, seed, false, FlipGeodesics.UNBOUNDED_ITERATIONS);

        double cosine = startPosition.dot(endPosition)
                / (startPosition.length() * endPosition.length());
        double greatCircle = SPHERE_RADIUS * Math.acos(Math.max(-1.0, Math.min(1.0, cosine)));
        double tightened = flipper.pathLength();
        System.out.println("[sphere] tightened=" + tightened + " greatCircle=" + greatCircle
                + " flips=" + flipper.flipCount + " minWedge=" + flipper.minimumWedgeAngle());
        assertTrue(Math.abs(tightened - greatCircle) / greatCircle < 0.005,
                "tightened path " + tightened + " is not within 0.5% of the great-circle distance "
                        + greatCircle);
        double minimumWedge = flipper.minimumWedgeAngle();
        assertTrue(Double.isInfinite(minimumWedge) || Math.abs(minimumWedge - Math.PI) < 1e-6,
                "the tightest wedge on the open path is " + minimumWedge + ", not pi");
    }

    @Test
    void repeatRunsProduceAnIdenticalPolyline() {
        PackedPoints first = tightenedTorusPolyline();
        PackedPoints second = tightenedTorusPolyline();
        assertEquals(first.size(), second.size(), "the two runs traced a different point count");
        assertArrayEquals(first.toArray(), second.toArray(), 0f,
                "the two runs traced different polyline coordinates");
    }

    @Test
    void tracedPolylineFollowsTheIntrinsicLoop() {
        MeshTopology torus = torus();
        SurfaceMetric metric = SurfaceMetric.of(torus);
        IntrinsicTriangulation intrinsic = IntrinsicTriangulation.over(metric);
        IntrinsicPathTracer tracer = IntrinsicPathTracer.over(metric);
        int[] seed = GeodesicSeedPath.throughVertices(intrinsic, wobblyTubeWaypoints(torus), true);
        FlipGeodesics flipper = new FlipGeodesics();

        int[] tightened = flipper.shorten(intrinsic, seed, true,
                FlipGeodesics.UNBOUNDED_ITERATIONS);
        TracedSurfacePath traced = tracer.trace(intrinsic, tightened, true).measure();

        System.out.println("[trace] points=" + traced.pointCount + " polyline="
                + traced.length + " intrinsic=" + flipper.pathLength());
        assertTrue(traced.pointCount > tightened.length,
                "the trace crossed no original edges: " + traced.pointCount + " points for "
                        + tightened.length + " intrinsic edges");
        double relativeError = Math.abs(traced.length - flipper.pathLength())
                / flipper.pathLength();
        assertTrue(relativeError < 1e-6,
                "the traced polyline is " + traced.length
                        + " but the intrinsic loop is " + flipper.pathLength());
    }

    @Test
    void sliverStripStillTerminatesAndShortens() {
        MeshTopology strip = perturbedSliverStrip();
        IntrinsicTriangulation intrinsic = IntrinsicTriangulation.over(SurfaceMetric.of(strip));
        int startVertexId = strip.vertexIdAt(0);
        int endVertexId = strip.vertexIdAt(strip.vertexCount() - 1);
        int[] seed = GeodesicSeedPath.throughVertices(intrinsic,
                new int[] { startVertexId, endVertexId }, false);
        double seedLength = 0.0;
        for (int halfEdge : seed) {
            seedLength += intrinsic.edgeLength(halfEdge >> 1);
        }
        FlipGeodesics flipper = new FlipGeodesics();

        int[] tightened = flipper.shorten(intrinsic, seed, false,
                FlipGeodesics.UNBOUNDED_ITERATIONS);

        System.out.println("[sliver] seed=" + seedLength + " tightened=" + flipper.pathLength()
                + " flips=" + flipper.flipCount);
        assertTrue(tightened.length > 0, "the sliver strip path vanished");
        assertTrue(flipper.pathLength() <= seedLength + 1e-9,
                "tightening lengthened the sliver strip path: " + flipper.pathLength() + " > "
                        + seedLength);
    }

    private static PackedPoints tightenedTorusPolyline() {
        MeshTopology torus = torus();
        SurfaceMetric metric = SurfaceMetric.of(torus);
        IntrinsicTriangulation intrinsic = IntrinsicTriangulation.over(metric);
        IntrinsicPathTracer tracer = IntrinsicPathTracer.over(metric);
        int[] seed = GeodesicSeedPath.throughVertices(intrinsic, wobblyTubeWaypoints(torus), true);
        FlipGeodesics flipper = new FlipGeodesics();
        int[] tightened = flipper.shorten(intrinsic, seed, true,
                FlipGeodesics.UNBOUNDED_ITERATIONS);
        TracedSurfacePath traced = tracer.trace(intrinsic, tightened, true);
        return traced.positions;
    }

    /**
     * Three points spread around the tube at different angles the long way round, so the seed
     * walk between them wobbles instead of following one meridian.
     */
    private static int[] wobblyTubeWaypoints(MeshTopology torus) {
        List<Integer> waypoints = new ArrayList<>();
        double[] tubeAngles = { 0.0, 2.0 * Math.PI / 3.0, 4.0 * Math.PI / 3.0 };
        double[] ringAngles = { 0.0, 0.35, -0.3 };
        NearestVertex grid = NearestVertex.over(torus);
        for (int index = 0; index < tubeAngles.length; index++) {
            double distanceFromAxis = MAJOR_RADIUS + MINOR_RADIUS * Math.cos(tubeAngles[index]);
            float x = (float) (distanceFromAxis * Math.cos(ringAngles[index]));
            float y = (float) (MINOR_RADIUS * Math.sin(tubeAngles[index]));
            float z = (float) (distanceFromAxis * Math.sin(ringAngles[index]));
            waypoints.add(grid.find(new Vector3f(x, y, z)));
        }
        int[] ids = new int[waypoints.size()];
        for (int index = 0; index < ids.length; index++) {
            ids[index] = waypoints.get(index);
        }
        return ids;
    }

    private static MeshTopology torus() {
        TorusMeshNode node = new TorusMeshNode();
        MapNodeContext ctx = new MapNodeContext(node);
        ctx.setInput("major_radius", MAJOR_RADIUS);
        ctx.setInput("minor_radius", MINOR_RADIUS);
        ctx.setInput("major_segments", MAJOR_SEGMENTS);
        ctx.setInput("minor_segments", MINOR_SEGMENTS);
        ctx.setInput("triangulate", true);
        node.evaluate(ctx);
        return ctx.getOutput(MESH_PORT, GeometryBundle.class).mesh();
    }

    private static MeshTopology icosphere() {
        IcosphereMeshNode node = new IcosphereMeshNode();
        MapNodeContext ctx = new MapNodeContext(node);
        ctx.setInput("radius", SPHERE_RADIUS);
        ctx.setInput("subdivisions", SPHERE_SUBDIVISIONS);
        node.evaluate(ctx);
        return ctx.getOutput(MESH_PORT, GeometryBundle.class).mesh();
    }

    /**
     * A long thin grid strip whose interior vertices are jittered enough to make near-degenerate
     * triangles, the robustness case the paper calls out for degenerate wedges.
     */
    private static MeshTopology perturbedSliverStrip() {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int columns = 40;
        int rows = 3;
        long randomState = 0x5DEECE66DL;
        int[][] grid = new int[columns][rows];
        for (int column = 0; column < columns; column++) {
            for (int row = 0; row < rows; row++) {
                randomState = randomState * 6364136223846793005L + 1442695040888963407L;
                double jitter = ((randomState >>> 11) / (double) (1L << 53)) - 0.5;
                boolean interior = column > 0 && column < columns - 1 && row > 0 && row < rows - 1;
                float x = (float) (column + (interior ? 0.98 * jitter : 0.0));
                float z = (float) (0.02 * row + (interior ? 0.0015 * jitter : 0.0));
                grid[column][row] = mesh.addVertex(x, 0f, z);
            }
        }
        for (int column = 0; column < columns - 1; column++) {
            for (int row = 0; row < rows - 1; row++) {
                mesh.addFace(grid[column][row], grid[column + 1][row], grid[column + 1][row + 1]);
                mesh.addFace(grid[column][row], grid[column + 1][row + 1], grid[column][row + 1]);
            }
        }
        mesh.computeNormals();
        return mesh;
    }
}
