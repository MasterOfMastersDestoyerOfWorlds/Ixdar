package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.query.SurfaceConnection;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.bundle.RingBundle;
import ixdar.geometry.mesh.data.rings.RingRegions;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.field.IntField;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.selection.RingRegionsNode;

/**
 * Ring regions on a procedural capped cylinder: three horizontal rings cut it into four bands with
 * the right bounding rings and sides, and an open ring is reported and walls nothing.
 */
class RingRegionsTest {

    static final int SEGMENTS_AROUND = 12;

    static final int SIDE_ROWS = 8;

    static final int TORUS_AROUND = 16;

    static final int TORUS_TUBE = 8;

    private static final int[] RING_VERTEX_ROWS = { 2, 4, 6 };

    private static final String[] RING_LABELS = { "ring_a", "ring_b", "ring_c" };

    private static final float CYLINDER_HEIGHT = 4f;

    private static final String LINE_BREAK = "\n";

    private static final String SHIN_TAG = "shin";

    private static final String LOWER_BAND_POINT = "point 1,0,1.5";

    @Test
    void threeRingsCutACylinderIntoFourRegions() {
        MeshTopology cylinder = cappedCylinder();
        RingRegions regions = new RingRegions(cylinder, RING_LABELS, ringMarks(cylinder, -1))
                .build();

        assertEquals(4, regions.regionCount, String.join(LINE_BREAK, regions.reportLines()));
        assertTrue(regions.problems.isEmpty(), regions.problems.toString());
        int bottom = regionAt(regions, 0f);
        int lowerBand = regionAt(regions, 1.5f);
        int upperBand = regionAt(regions, 2.5f);
        int top = regionAt(regions, CYLINDER_HEIGHT);
        assertArrayEquals(new int[] { 0 }, regions.boundingRingsByRegion[bottom]);
        assertArrayEquals(new int[] { 0, 1 }, regions.boundingRingsByRegion[lowerBand]);
        assertArrayEquals(new int[] { 1, 2 }, regions.boundingRingsByRegion[upperBand]);
        assertArrayEquals(new int[] { 2 }, regions.boundingRingsByRegion[top]);
        assertEquals(RingRegions.SIDE_DISTAL, regions.sideByRingRegion[0][bottom]);
        assertEquals(RingRegions.SIDE_PROXIMAL, regions.sideByRingRegion[0][lowerBand]);
        assertEquals(RingRegions.SIDE_DISTAL, regions.sideByRingRegion[2][top]);

        boolean[] picked = regions.select(LOWER_BAND_POINT + "; region " + top);
        assertTrue(picked[lowerBand] && picked[top]);
        assertEquals(2, count(picked));
    }

    @Test
    void anOpenRingIsReportedAndMakesNoRegion() {
        MeshTopology cylinder = cappedCylinder();
        RingRegions regions = new RingRegions(cylinder, RING_LABELS, ringMarks(cylinder, 1))
                .build();

        assertEquals(3, regions.regionCount, String.join(LINE_BREAK, regions.reportLines()));
        assertFalse(regions.ringIsWall[1]);
        assertEquals(1, regions.problems.size(), regions.problems.toString());
        assertTrue(regions.problems.get(0).startsWith("ring_b is open: 2 loose end(s)"),
                regions.problems.get(0));
        int middle = regionAt(regions, 2f);
        assertArrayEquals(new int[] { 0, 2 }, regions.boundingRingsByRegion[middle]);
    }

    @Test
    void theNodeLabelsFacesAndFeedsTheSelectionToFaceAndTagConsumers() {
        MeshTopology cylinder = cappedCylinder();
        boolean[][] marks = ringMarks(cylinder, -1);
        GeometryBundle bundle = GeometryBundle.ofMesh(cylinder);
        for (int ring = 0; ring < RING_LABELS.length; ring++) {
            bundle = EdgeMarks.with(bundle, RING_LABELS[ring], marks[ring]);
        }
        MapNodeContext context = new MapNodeContext(new RingRegionsNode())
                .with(RingRegionsNode.GEOMETRY, bundle)
                .with(RingRegionsNode.SELECT, LOWER_BAND_POINT)
                .with(RingRegionsNode.LABEL, SHIN_TAG)
                .eval();

        assertEquals(4, context.output(RingRegionsNode.REGION_COUNT, Integer.class));
        IntField region = context.output(RingRegionsNode.REGION, IntField.class);
        BoolField selection = context.output(RingRegionsNode.SELECTION, BoolField.class);
        assertEquals(cylinder.faceCount(), region.length());
        GeometryBundle out = context.output(RingRegionsNode.GEOMETRY_OUT, GeometryBundle.class);
        RingRegions regions = (RingRegions) out.slots().get(RingRegions.SLOT);
        int lowerBand = regionAt(regions, 1.5f);
        int selected = 0;
        for (int activeFace = 0; activeFace < cylinder.faceCount(); activeFace++) {
            boolean expected = region.get(activeFace) == lowerBand;
            assertEquals(expected, selection.data()[activeFace]);
            selected += expected ? 1 : 0;
        }
        int bandRows = RING_VERTEX_ROWS[1] - RING_VERTEX_ROWS[0];
        assertEquals(2 * SEGMENTS_AROUND * bandRows, selected);
        MeshLabels tags = MeshLabels.of(out);
        assertEquals(selected, count(tags.activeFaceMask(tags.indexOf(SHIN_TAG), cylinder)),
                "the tag holds exactly the selected faces");
        assertEquals(SEGMENTS_AROUND * (bandRows + 1), count(tags.vertexMask(SHIN_TAG, cylinder)),
                "and the vertices those faces touch");
        assertTrue(context.output(RingRegionsNode.REPORT, String.class)
                .startsWith("4 region(s) from 3 closed ring(s) of 3"));
    }

    @Test
    void twoRingsAroundAHandleCutItIntoTwoStretchesAndAreReported() {
        MeshTopology torus = torus();
        int[] ringColumns = { 2, 6 };
        boolean[][] marks = new boolean[2][];
        for (int ring = 0; ring < 2; ring++) {
            marks[ring] = meridian(torus, ringColumns[ring]);
        }
        RingRegions regions = new RingRegions(torus, new String[] { RING_LABELS[0],
            RING_LABELS[1] }, marks).build();

        assertEquals(2, regions.regionCount);
        assertFalse(regions.ringSeparates[0] || regions.ringSeparates[1]);
        assertTrue(regions.problems.isEmpty(), regions.problems.toString());
        boolean[] stretch = regions.select("point 0,3,0");
        assertEquals(1, count(stretch));
        assertEquals(2 * TORUS_TUBE * (ringColumns[1] - ringColumns[0]),
                regions.regionFaceCount[stretch[0] ? 0 : 1]);
    }

    /**
     * TOOL-49: one ring round the torus's tube splits nothing, and the join it reports lies on the
     * far side of the torus, the handle that keeps its two sides one region.
     */
    @Test
    void aRingThatSplitsNothingReportsAPointOnTheHandleJoiningItsSides() {
        MeshTopology torus = torus();
        RingRegions regions = new RingRegions(torus, new String[] { RING_LABELS[0] },
                new boolean[][] { meridian(torus, 0) }).build();
        regions.measureJoins(new SurfaceConnection(torus));

        assertTrue(regions.ringSplitsNothing[0]);
        float[] joined = Arrays.copyOf(regions.ringJoinPoint, RingRegions.TRIANGLE_CORNERS);
        assertTrue(joined[0] < -1f, "the join is not on the far side: " + Arrays.toString(joined));
        assertTrue(regions.ringJoinPathLength[0] > Math.PI,
                "the path does not go round the handle: " + regions.ringJoinPathLength[0]);

        RingRegions cut = new RingRegions(torus, new String[] { RING_LABELS[0], RING_LABELS[1] },
                new boolean[][] { meridian(torus, 0), meridian(torus, TORUS_AROUND / 2) }).build();
        cut.measureJoins(new SurfaceConnection(torus));
        assertTrue(Float.isNaN(cut.ringJoinPoint[0]) && Float.isNaN(cut.ringJoinPoint[RingRegions.TRIANGLE_CORNERS]),
                "two rings that cut the torus in two report a join: " + Arrays.toString(cut.ringJoinPoint));
    }

    /**
     * A torus of major radius 2 and tube radius 1 round z, {@link #TORUS_AROUND} columns of
     * {@link #TORUS_TUBE} vertices each; vertex {@code column * TORUS_TUBE + minor}.
     */
    static MeshTopology torus() {
        return GeometryFixtures.geometry("upright_torus.dsl", Map.of("ring.major_segments", TORUS_AROUND,
                "ring.minor_segments", TORUS_TUBE)).mesh();
    }

    /**
     * The edge loop round the torus's tube at one column, as a ring's mask.
     *
     * @param torus  the {@link #torus}
     * @param column column of the loop's vertices
     * @return the edge-id-indexed mask
     */
    static boolean[] meridian(MeshTopology torus, int column) {
        boolean[] marks = new boolean[RingBundle.edgeIdCeiling(torus)];
        for (int minor = 0; minor < TORUS_TUBE; minor++) {
            marks[torus.edgeBetween(torus.vertexIdAt(column * TORUS_TUBE + minor),
                    torus.vertexIdAt(column * TORUS_TUBE + (minor + 1) % TORUS_TUBE))] = true;
        }
        return marks;
    }

    /**
     * A closed cylinder of radius 1 along z, its side split into triangles and each end capped
     * by a fan around a centre vertex; side vertex {@code row * SEGMENTS_AROUND + segment}.
     */
    static MeshTopology cappedCylinder() {
        return GeometryFixtures.geometry("ring_rows.dsl", Map.of("tube.segments", SEGMENTS_AROUND,
                "tube.rings", SIDE_ROWS,
                "disk.angular_segments", SEGMENTS_AROUND)).mesh();
    }

    /**
     * One edge-id-indexed mask per ring, each the loop of edges around its vertex row.
     *
     * @param mesh     the cylinder
     * @param openRing ring to leave one edge short of closing, or -1 for none
     */
    private static boolean[][] ringMarks(MeshTopology mesh, int openRing) {
        boolean[][] marks = new boolean[RING_VERTEX_ROWS.length][RingBundle.edgeIdCeiling(mesh)];
        for (int ring = 0; ring < RING_VERTEX_ROWS.length; ring++) {
            int rowStart = RING_VERTEX_ROWS[ring] * SEGMENTS_AROUND;
            int segments = ring == openRing ? SEGMENTS_AROUND - 1 : SEGMENTS_AROUND;
            for (int segment = 0; segment < segments; segment++) {
                int edgeId = mesh.edgeBetween(mesh.vertexIdAt(rowStart + segment),
                        mesh.vertexIdAt(rowStart + (segment + 1) % SEGMENTS_AROUND));
                assertTrue(edgeId != MeshTopology.NONE);
                marks[ring][edgeId] = true;
            }
        }
        return marks;
    }

    /** The region holding the face nearest the cylinder's surface at height {@code z}. */
    private static int regionAt(RingRegions regions, float z) {
        int activeFace = regions.nearestActiveFace(new Vector3f(1f, 0f, z));
        return regions.regionByActiveFace[activeFace];
    }

    private static int count(boolean[] flags) {
        int total = 0;
        for (boolean flag : flags) {
            total += flag ? 1 : 0;
        }
        return total;
    }
}
