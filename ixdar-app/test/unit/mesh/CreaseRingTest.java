package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.joml.Vector3f;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshProjection;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.rings.RingRegions;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.geometry.mesh.data.rings.AuthoredSplineRing;
import ixdar.geometry.mesh.data.rings.GeodesicRefit;
import ixdar.geometry.mesh.data.paths.geodesic.TracedSurfacePath;
import ixdar.geometry.mesh.data.rings.RingSegmentMode;
import ixdar.geometry.mesh.data.paths.query.SurfaceCreases;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceGeodesics;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.paths.spline.SurfaceSpline;
import ixdar.geometry.mesh.data.paths.spline.SurfaceSplineTracer;
import ixdar.geometry.mesh.data.paths.spline.SurfaceWaypoints;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.selection.SplineRingNode;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.platform.Platforms;
import ixdar.platform.gl.GL;
import ixdar.platform.Platform;
import ixdar.platform.input.Keys;
import ixdar.scenes.ring.RingScene;
import ixdar.tools.ControlHint;
import ixdar.tools.ring.RingTool;
import unit.GlStandIn;

/**
 * Crease rings on a tube with a tilted notch: the ring runs through the click and round the notch,
 * the geodesic one cuts across it, and crease mode drafts wherever geodesic mode would.
 */
class CreaseRingTest {

    private static final int XYZ = 3;

    private static final float TUBE_RADIUS = 1f;

    private static final float TUBE_HALF_LENGTH = 2f;

    private static final int TUBE_SIDES = 72;

    private static final int TUBE_RINGS = 161;

    private static final double NOTCH_TILT = 0.4;

    private static final double NOTCH_WIDTH = 0.06;

    private static final double NOTCH_DEPTH = 0.12;

    private static final int CLICK_SIDE = TUBE_SIDES / 4;

    private static final int CLICK_RING_OFFSET = 2;

    private static final int SCAN_SIDE_STEP = 6;

    private static final int SCAN_RING_REACH = 8;

    private static final double IN_NOTCH = 0.04;

    private static final double ACROSS_NOTCH = 0.2;

    private static final Vector3f AXIS = new Vector3f(1f, 0f, 0f);

    private static final double PLANE_SLACK = 1e-6;

    private static final double NOTCH_WAVE = 0.15;

    private static final int WAVE_LOBES = 3;

    private static final String GEODESIC_FIT_EDIT = "geodesic fit";

    private static final int CROWDED_ANCHORS = 24;

    private static final MeshTopology NOTCHED = tube(NOTCH_DEPTH);

    @Test
    void disconnectedFansShareAnAngleSumButOnlyTheReferenceFanHasSignposts() {
        float[] xyz = { 0, 0, 0, 1, 0, 0, 0, 1, 0, -1, 0, 0, 0, -1, 0 };
        PackedPoints points = PackedPoints.view(xyz, 0, XYZ);
        int[] corners = { 0, 1, 2, 0, 3, 4 };
        SurfaceMetric metric = SurfaceMetric.of(ArrayMesh.fromDecoded(points, null, corners, XYZ));
        int first = metric.faceHalfEdge[0];
        int second = metric.faceHalfEdge[1];
        assertEquals(metric.cornerAngle(first) + metric.cornerAngle(second), metric.vertexAngleSum[0]);
        assertEquals(0.0, metric.signpostAngle[first]);
        assertEquals(0.0, metric.signpostAngle[second]);
    }

    @Test
    void indexedAnalysisMatchesAnOpenTubeAndClosedTetrahedron() {
        PackedPoints tetrahedron = new PackedPoints(4);
        tetrahedron.set(1, 1f, 0f, 0f);
        tetrahedron.set(2, 0f, 1f, 0f);
        tetrahedron.set(3, 0f, 0f, 1f);
        int[] shell = { 0, 1, 2, 2, 1, 3, 0, 2, 3, 1, 0, 3 };
        for (MeshTopology mesh : List.of(NOTCHED, HalfEdgeMeshOps.bulkAllocate(tetrahedron, shell, XYZ))) {
            ArrayMesh array = ArrayMesh.fromDecoded(mesh.packedPositions(null), null,
                    mesh.triangulate(TriangulationRule.FAN, null), XYZ);
            SurfaceMetric metric = SurfaceMetric.of(array);
            assertArrayEquals(metricArrays(SurfaceMetric.of(mesh)), metricArrays(metric));
            double[] sums = new double[metric.vertexAngleSum.length];
            for (int half = 0; half < metric.halfEdgeTail.length; half++) {
                if (metric.halfEdgeNext[half] >= 0) {
                    sums[metric.halfEdgeTail[half]] += metric.cornerAngle(half);
                }
            }
            assertArrayEquals(sums, metric.vertexAngleSum);
            for (int first : metric.vertexReferenceHalfEdge) {
                if (first < 0) {
                    continue;
                }
                int current = first;
                double angle = 0;
                do {
                    assertEquals(angle, metric.signpostAngle[current]);
                    if (metric.halfEdgeNext[current] < 0) {
                        break;
                    }
                    angle += metric.cornerAngle(current);
                    current = metric.halfEdgeNext[metric.halfEdgeNext[current]] ^ 1;
                } while (current != first);
            }
            SurfaceCreases original = SurfaceCreases.of(mesh);
            SurfaceCreases indexed = SurfaceCreases.of(array);
            assertArrayEquals(new Object[] {original.valleyCurvature, original.alongCurvature,
                    original.valleyStrength, original.edgeCost}, new Object[] {indexed.valleyCurvature,
                            indexed.alongCurvature, indexed.valleyStrength, indexed.edgeCost});
            boolean[] wall = new boolean[mesh.edgeCount()];
            for (int side = 0; side < XYZ; side++) {
                wall[mesh.faceEdgeAt(0, side)] = true;
            }
            String[] labels = { "edge" };
            boolean[][] marks = { wall };
            RingRegions expected = new RingRegions(mesh, labels, marks).build();
            RingRegions actual = new RingRegions(array, labels, marks).build();
            for (int change = 0; change < 3; change++) {
                expected.measureFlatness(original);
                actual.measureFlatness(indexed);
                assertArrayEquals(expected.regionByActiveFace, actual.regionByActiveFace);
                assertArrayEquals(expected.regionArea, actual.regionArea);
                assertArrayEquals(expected.regionCreaseShare, actual.regionCreaseShare);
                assertArrayEquals(expected.regionLabelPoint, actual.regionLabelPoint);
                if (change == 0) {
                    actual.update(new String[0], new boolean[0][]);
                    expected.update(new String[0], new boolean[0][]);
                } else if (change == 1) {
                    actual.update(labels, marks);
                    expected.update(labels, marks);
                }
            }
        }
    }

    @Test
    void triangleCopyKeepsSeparateSidesAtAnEdgeSharedByThreeFaces() {
        int[] ids = {0, 1, 2, 1, 0, 3, 0, 1, 4};
        MeshTopology mesh = new ArrayMesh(new PackedPoints(5), null, ids, XYZ);
        int[] tails = new int[2 * mesh.edgeCount()];
        int[] next = new int[tails.length];
        int[] faces = new int[tails.length];
        int[] first = new int[mesh.faceCount()];
        mesh.copyTriangleConnectivity(tails, next, faces, first);
        for (int face = 0; face < first.length; face++) {
            int half = first[face];
            for (int side = 0; side < XYZ; side++) {
                assertEquals(ids[XYZ * face + side], tails[half]);
                assertEquals(face, faces[half]);
                assertEquals(tails[next[half]], tails[half ^ 1]);
                half = next[half];
            }
            assertEquals(first[face], half);
        }
        assertEquals(MeshTopology.NONE, faces[first[2] ^ 1]);
        assertEquals(MeshTopology.NONE, next[first[2] ^ 1]);
        tails[first[0]] = 4;
        assertEquals(0, mesh.faceVertexAt(0, 0));
    }

    @Test
    void indexedProjectionReusesTheTreeUntilItsTargetChanges() {
        PackedPoints positions = new PackedPoints(XYZ);
        positions.set(1, 1f, 0f, 0f);
        positions.set(2, 0f, 1f, 0f);
        int[] triangle = { 0, 1, 2 };
        ArrayMesh target = ArrayMesh.fromDecoded(positions, null, triangle, XYZ);
        PackedPoints origins = PackedPoints.view(new float[] {0.25f, 0.25f, 1f}, 0, XYZ);
        PackedPoints directions = PackedPoints.view(new float[] {0f, 0f, -1f}, 0, XYZ);
        MeshProjection expected = MeshProjection.along(origins, directions,
                HalfEdgeMeshOps.bulkAllocate(positions, triangle, XYZ));
        var tree = target.projectionTree();
        MeshProjection actual = MeshProjection.along(origins, directions, target);
        assertArrayEquals(expected.hitFace, actual.hitFace);
        assertArrayEquals(expected.offset, actual.offset);
        assertSame(tree, target.projectionTree());
        positions.set(0, 0f, 0f, 1f);
        assertEquals(0.5f, MeshProjection.along(origins, directions, target).offset[0]);
        assertNotSame(tree, target.projectionTree());
        var moved = target.projectionTree();
        triangle[1] = 2;
        triangle[2] = 1;
        assertNotSame(moved, target.projectionTree());
    }

    @Test
    void packedSurfaceMatchesTheGeneralRouteOnAnOpenTube() {
        int[] faces = NOTCHED.triangulate(TriangulationRule.FAN, null);
        HalfEdgeMesh packed = HalfEdgeMeshOps.bulkAllocate(NOTCHED.packedPositions(null), faces, XYZ);
        HalfEdgeMesh edited = new HalfEdgeMesh();
        for (int vertex = 0; vertex < packed.vertexCount(); vertex++) {
            edited.addVertex(packed.vertexPosition(vertex));
        }
        for (int i = 0; i < faces.length; i += XYZ) {
            edited.addFace(faces[i], faces[i + 1], faces[i + 2]);
        }
        assertTrue(packed.hasPackedTriangles());
        assertFalse(edited.hasPackedTriangles());
        SurfaceMetric fast = SurfaceMetric.of(packed);
        SurfaceMetric general = SurfaceMetric.of(edited);
        assertArrayEquals(metricArrays(general), metricArrays(fast));
        SurfaceCreases expected = SurfaceCreases.of(edited);
        SurfaceCreases actual = SurfaceCreases.of(packed);
        assertArrayEquals(new float[][] {expected.valleyCurvature, expected.alongCurvature, expected.valleyStrength},
                new float[][] {actual.valleyCurvature, actual.alongCurvature, actual.valleyStrength}, "crease fields");
        assertArrayEquals(expected.edgeCost, actual.edgeCost);
        packed.removeFace(0);
        assertFalse(packed.hasPackedTriangles());
        assertArrayEquals(general.halfEdgeFace, fast.halfEdgeFace);
    }

    /**
     * Group source mappings, triangle connectivity and geometry for deep comparison.
     *
     * @param metric surface measurement
     * @return all public measurement arrays in declaration order
     */
    private static Object[] metricArrays(SurfaceMetric metric) {
        return new Object[] {metric.sourceVertexId, metric.vertexIndexByVertexId, metric.sourceEdgeId,
                metric.sourceFaceId, metric.halfEdgeTail, metric.halfEdgeNext, metric.halfEdgeFace,
                metric.faceHalfEdge, metric.edgeLength, metric.signpostAngle, metric.vertexAngleSum,
                metric.vertexReferenceHalfEdge, metric.vertexIsBoundary};
    }

    @Test
    void sharedSpokesKeepTheSignedAndClippedFieldsIndependent() {
        float[] valley = new float[NOTCHED.vertexIdBound()];
        float[] along = new float[valley.length];
        for (int i = 0; i < valley.length; i++) {
            valley[i] = i % 7 - 3;
            along[i] = -(i % 5);
        }
        SurfaceCreases both = new SurfaceCreases(NOTCHED, valley, along, 0.0);
        SurfaceCreases single = new SurfaceCreases(NOTCHED, valley, null, 0.0);
        assertArrayEquals(single.valleyCurvature, both.valleyCurvature);
        for (int i = 0; i < along.length; i++) {
            along[i] = -along[i];
        }
        SurfaceCreases opposite = new SurfaceCreases(NOTCHED, along, null, 0.0);
        for (int i = 0; i < along.length; i++) {
            assertEquals(-opposite.valleyCurvature[i], both.alongCurvature[i], 0.0f);
        }
    }

    @Test
    void theCreaseRingRunsThroughTheClickAndRoundTheNotch() {
        MeshTopology tube = NOTCHED;
        SurfaceGeodesics geodesics = SurfaceGeodesics.over(SurfaceMetric.of(tube));
        int clicked = vertexAt(TUBE_RINGS / 2 + CLICK_RING_OFFSET, CLICK_SIDE);

        AuthoredSplineRing crease = new AuthoredSplineRing(geodesics);
        crease.mode = RingSegmentMode.CREASE;
        crease.creases = SurfaceCreases.of(tube);
        assertTrue(crease.trace(new int[] { clicked }, 1, AXIS,
                SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), crease.failure);
        assertArrayEquals(new int[] { clicked }, crease.authoredVertexId,
                "the crease ring moved its anchor off the click");
        assertEquals(1.0, Math.abs(AXIS.dot(crease.planeNormal)), PLANE_SLACK,
                "the crease ring left the click's girdling plane");
        double creaseOff = meanOffNotch(SurfaceSpline.of(crease.tracer));

        AuthoredSplineRing geodesic = new AuthoredSplineRing(geodesics);
        assertTrue(geodesic.trace(new int[] { clicked }, 1, AXIS,
                SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), geodesic.failure);
        double geodesicOff = meanOffNotch(SurfaceSpline.of(geodesic.tracer));

        String measured = String.format(Locale.ROOT, "crease ring %.4f, geodesic ring %.4f off "
                + "the notch on average", creaseOff, geodesicOff);
        assertTrue(creaseOff < IN_NOTCH, measured);
        assertTrue(geodesicOff > ACROSS_NOTCH, measured);
    }

    /**
     * Clicks round the tube either side of the notch: both halves of a ring that reach the notch
     * along one stem from the click would cross there, so every ring must stay simple.
     */
    @Test
    @Tag("heavy")
    void creaseRingsBesideTheNotchNeverRunOutAndBackAlongAStem() {
        MeshTopology tube = NOTCHED;
        AuthoredSplineRing crease =
                new AuthoredSplineRing(SurfaceGeodesics.over(SurfaceMetric.of(tube)));
        crease.mode = RingSegmentMode.CREASE;
        crease.creases = SurfaceCreases.of(tube);
        double ringSpacing = 2.0 * TUBE_HALF_LENGTH / (TUBE_RINGS - 1);
        for (int side = 0; side < TUBE_SIDES; side += SCAN_SIDE_STEP) {
            int notchRing = TUBE_RINGS / 2 + (int) Math.round(NOTCH_TILT
                    * Math.cos(2.0 * Math.PI * side / TUBE_SIDES) / ringSpacing);
            for (int offset = -SCAN_RING_REACH; offset <= SCAN_RING_REACH; offset += 2) {
                int clicked = vertexAt(notchRing + offset, side);
                String at = " clicking side " + side + ", " + offset + " rings off the notch";
                assertTrue(crease.trace(new int[] { clicked }, 1, AXIS,
                        SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), crease.failure + at);
                assertTrue(crease.simple, String.format(Locale.ROOT, "the crease ring crosses "
                        + "itself near %.3f,%.3f,%.3f", crease.crossings.firstCrossingXyz.x,
                        crease.crossings.firstCrossingXyz.y, crease.crossings.firstCrossingXyz.z)
                        + at);
                assertArrayEquals(new int[] { clicked }, crease.authoredVertexId, at);
            }
        }
    }

    @Test
    void theCreaseStatementReloadsTheCreaseRing() {
        MeshTopology tube = NOTCHED;
        SurfaceMetric metric = SurfaceMetric.of(tube);
        SurfaceCreases creases = SurfaceCreases.of(tube);
        AuthoredSplineRing crease = new AuthoredSplineRing(SurfaceGeodesics.over(metric));
        crease.mode = RingSegmentMode.CREASE;
        crease.creases = creases;
        assertTrue(crease.trace(new int[] { vertexAt(TUBE_RINGS / 2 + CLICK_RING_OFFSET,
                CLICK_SIDE) }, 1, AXIS, SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), crease.failure);
        SurfaceSpline live = SurfaceSpline.of(crease.tracer);
        Vector3f position = new Vector3f();
        tube.vertexPosition(crease.authoredVertexId[0], position);

        SplineRingNode node = new SplineRingNode();
        MapNodeContext ctx = new MapNodeContext(node);
        ctx.setInput(SplineRingNode.GEOMETRY.name, GeometryBundle.ofMesh(tube));
        ctx.setInput(SplineRingNode.POINTS.name, SurfaceWaypoints.format(position));
        ctx.setInput(SplineRingNode.NORMAL.name, SurfaceWaypoints.format(AXIS));
        ctx.setInput(SplineRingNode.METRIC.name, metric);
        ctx.setInput(SplineRingNode.MODE.name, RingSegmentMode.CREASE.dslName);
        ctx.setInput(SplineRingNode.CREASES.name, creases);
        node.evaluate(ctx);
        boolean[] marks = EdgeMarks.bools(
                ctx.getOutput(SplineRingNode.GEOMETRY.name, GeometryBundle.class),
                SplineRingNode.DEFAULT_MARK_LABEL);
        assertArrayEquals(live.marks.markedByEdgeId, marks, "the crease statement reloaded "
                + "another edge cycle; live " + EdgeMarks.fingerprint(tube, live.marks.markedByEdgeId)
                + " reloaded " + EdgeMarks.fingerprint(tube, marks));
    }

    @Test
    void inCreaseModeTheHoverAndTheClickRingThroughTheCursor() {
        Platform suitePlatform = Platforms.get();
        GL suiteGl = Platforms.gl();
        Platforms.init(suitePlatform, GlStandIn.create());
        try {
            MeshTopology tube = NOTCHED;
            int hovered = vertexAt(TUBE_RINGS / 2 + CLICK_RING_OFFSET, CLICK_SIDE);
            RingTool tool = toolOver(tube, hovered);
            List<ControlHint> controls = new ArrayList<>();
            tool.addControls(controls);

            press(controls, Keys.T);
            assertEquals(RingSegmentMode.CREASE, tool.newDraftMode(), tool.lastError);
            assertTrue(tool.draft == null, "T opened a draft");
            tool.perFrame();
            assertTrue(tool.previewValid, "no hover preview in crease mode: " + tool.lastError);
            assertTrue(meanOffNotch(tool.previewSpline) < IN_NOTCH,
                    "the crease-mode preview left the notch");
            assertEquals(hovered, tool.previewAuthoredVertexId);

            tool.requestClick();
            tool.perFrame();
            assertTrue(tool.draft != null, "the click drafted no ring: " + tool.lastError);
            assertEquals("", tool.lastError);
            assertArrayEquals(new int[] { hovered }, tool.draftAuthoredVertexId,
                    "the click anchored the ring off the cursor");
            assertEquals(tool.closedRing.previewPlaneNormal, tool.draftBaseNormal,
                    "the click drafted on another plane than the hover");
            assertEquals(RingSegmentMode.CREASE, tool.draftMode);
            assertTrue(meanOffNotch(tool.draft) < IN_NOTCH,
                    "the drafted ring left the notch");
            press(controls, Keys.T);
            assertEquals(RingSegmentMode.GEODESIC, tool.draftMode, tool.lastError);
            assertEquals(RingSegmentMode.GEODESIC, tool.newDraftMode(), "T left the next mode");
            assertTrue(meanOffNotch(tool.draft) < IN_NOTCH, "the geodesic fit left the notch");
            press(controls, Keys.T);
            assertEquals(RingSegmentMode.CREASE, tool.draftMode, tool.lastError);
            assertTrue(meanOffNotch(tool.draft) < IN_NOTCH,
                    "switching the mode back left the notch");
            SurfaceSpline groove = tool.draft;

            assertTrue(tool.confirmDraft(), tool.lastError);
            assertEquals(RingSegmentMode.CREASE, tool.confirmedRings.get(0).mode);
            assertEquals(RingSegmentMode.CREASE, tool.newDraftMode(), "confirm lost the mode");
            assertTrue(tool.reopenRing(0), tool.lastError);
            assertEquals(RingSegmentMode.CREASE, tool.draftMode, "re-open lost the ring's mode");
            assertArrayEquals(groove.marks.markedByEdgeId, tool.draft.marks.markedByEdgeId);
            assertTrue(tool.undo(), tool.lastError);
            assertTrue(tool.undo(), tool.lastError);
            assertEquals(RingSegmentMode.CREASE, tool.draftMode, "undo lost the draft's mode");
            for (String edit : new String[] { "segment mode crease", GEODESIC_FIT_EDIT,
                "draft opened" }) {
                assertEquals(edit, tool.history.nextUndoName());
                assertTrue(tool.undo(), tool.lastError);
            }
            assertTrue(tool.draft == null, "undo kept the click's draft");
            assertEquals(RingSegmentMode.CREASE, tool.newDraftMode(), "undo lost the mode");
        } finally {
            Platforms.init(suitePlatform, suiteGl);
        }
    }

    @Test
    void onASmoothStretchCreaseModeStillDraftsThroughTheCursor() {
        Platform suitePlatform = Platforms.get();
        GL suiteGl = Platforms.gl();
        Platforms.init(suitePlatform, GlStandIn.create());
        try {
            int hovered = vertexAt(TUBE_RINGS / 2, CLICK_SIDE);
            RingTool tool = toolOver(tube(0.0), hovered);
            List<ControlHint> controls = new ArrayList<>();
            tool.perFrame();
            assertTrue(tool.previewValid, "no geodesic preview on the plain tube");
            tool.addControls(controls);
            press(controls, Keys.T);
            tool.perFrame();
            assertTrue(tool.previewValid, "crease mode previewed nothing where geodesic mode "
                    + "does: " + tool.lastError);

            tool.requestClick();
            tool.perFrame();
            assertTrue(tool.draft != null, "the click drafted no ring: " + tool.lastError);
            assertArrayEquals(new int[] { hovered }, tool.draftAuthoredVertexId);
            assertEquals(RingSegmentMode.CREASE, tool.draftMode,
                    "crease mode drafted a geodesic ring");
        } finally {
            Platforms.init(suitePlatform, suiteGl);
        }
    }

    /**
     * A ring tool over a surface whose cursor rests on one vertex, looking straight down at it
     * along the tube's radius; the GPU pick and the camera are stood in for.
     */
    private static RingTool toolOver(MeshTopology tube, int hoveredVertexId) {
        Vector3f position = new Vector3f();
        tube.vertexPosition(hoveredVertexId, position);
        float radial = (float) Math.hypot(position.y, position.z);
        RingScene scene = new RingScene() {
            @Override
            public MeshTopology getMesh() {
                return tube;
            }

            @Override
            public MeshTopology halfEdgeSurface() {
                return tube;
            }

            @Override
            public boolean pickCursor(HalfEdgeMeshRuntime pickRuntime, MeshTopology surface) {
                cursorVertexId = hoveredVertexId;
                cursorFaceId = surface.vertexFaceAt(hoveredVertexId, 0);
                cursorPoint.set(position);
                cursorRayDirection.set(0f, -position.y / radial, -position.z / radial);
                return true;
            }

            @Override
            public double worldPerPixel() {
                return 0.0;
            }
        };
        scene.meshRuntime = new HalfEdgeMeshRuntime();
        scene.initPoints();
        scene.setTools();
        scene.switchTool(scene.defaultTool);
        RingTool tool = scene.ringTool;
        tool.geodesics = SurfaceGeodesics.over(SurfaceMetric.of(tube));
        tool.active = true;
        return tool;
    }

    @Test
    void aRidgeDoesNotAttractTheCreaseRing() {
        MeshTopology tube = tube(-NOTCH_DEPTH);
        AuthoredSplineRing crease =
                new AuthoredSplineRing(SurfaceGeodesics.over(SurfaceMetric.of(tube)));
        crease.mode = RingSegmentMode.CREASE;
        crease.creases = SurfaceCreases.of(tube);
        assertTrue(crease.trace(new int[] { vertexAt(TUBE_RINGS / 2, CLICK_SIDE) }, 1, AXIS,
                SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), crease.failure);
        assertTrue(meanOffNotch(SurfaceSpline.of(crease.tracer)) > IN_NOTCH,
                "the crease ring followed the ridge");
    }

    /**
     * An open tube along x, wound with outward normals as a scan is, with a Gaussian notch of
     * {@code depth} round its tilted centre line; a negative depth raises a ridge instead.
     */
    private static MeshTopology tube(double depth) {
        return wavedTube(depth, 0.0);
    }

    /**
     * The notched tube with its notch waved along the tube by {@code wave} at
     * {@link #WAVE_LOBES} lobes round it, a groove no plane follows.
     */
    private static MeshTopology wavedTube(double depth, double wave) {
        PackedPoints positions = new PackedPoints(TUBE_SIDES * TUBE_RINGS);
        for (int ring = 0; ring < TUBE_RINGS; ring++) {
            double x = -TUBE_HALF_LENGTH + 2.0 * TUBE_HALF_LENGTH * ring / (TUBE_RINGS - 1);
            for (int side = 0; side < TUBE_SIDES; side++) {
                double angle = 2.0 * Math.PI * side / TUBE_SIDES;
                double fromNotch = (x - notchX(angle, wave)) / NOTCH_WIDTH;
                double radius = TUBE_RADIUS - depth * Math.exp(-fromNotch * fromNotch);
                positions.set(TUBE_SIDES * ring + side, (float) x,
                        (float) (radius * Math.cos(angle)), (float) (radius * Math.sin(angle)));
            }
        }
        int[] faces = new int[2 * XYZ * TUBE_SIDES * (TUBE_RINGS - 1)];
        int corner = 0;
        for (int ring = 0; ring + 1 < TUBE_RINGS; ring++) {
            for (int side = 0; side < TUBE_SIDES; side++) {
                int here = vertexAt(ring, side);
                int ahead = vertexAt(ring, (side + 1) % TUBE_SIDES);
                int over = vertexAt(ring + 1, side);
                int overAhead = vertexAt(ring + 1, (side + 1) % TUBE_SIDES);
                faces[corner++] = here;
                faces[corner++] = overAhead;
                faces[corner++] = over;
                faces[corner++] = here;
                faces[corner++] = ahead;
                faces[corner++] = overAhead;
            }
        }
        return HalfEdgeMeshOps.buildFromIndexedMesh(positions, faces);
    }

    private static void press(List<ControlHint> controls, Keys key) {
        for (ControlHint hint : controls) {
            if (hint.key == key && !hint.controlHeld) {
                hint.action.perform();
                return;
            }
        }
        throw new AssertionError("no control on key " + key);
    }

    private static int vertexAt(int ring, int side) {
        return TUBE_SIDES * ring + side;
    }

    /** Mean distance along the tube from each traced point to the notch's centre line. */
    private static double meanOffNotch(SurfaceSpline spline) {
        return meanOffWave(spline, 0.0);
    }

    /** Mean distance along the tube from each traced point to the waved notch's centre line. */
    private static double meanOffWave(SurfaceSpline spline, double wave) {
        PackedPoints polyline = spline.path.positions;
        int points = spline.path.pointCount;
        double total = 0.0;
        for (int point = 0; point < points; point++) {
            double angle = Math.atan2(polyline.get(point, 2), polyline.get(point, 1));
            total += Math.abs(polyline.get(point, 0) - notchX(angle, wave));
        }
        return total / points;
    }

    /** Where along the tube the notch's centre line runs at an angle round it. */
    private static double notchX(double angle, double wave) {
        return NOTCH_TILT * Math.cos(angle) + wave * Math.sin(WAVE_LOBES * angle);
    }


    /**
     * One click on the waved notch: the crease ring follows it, the geodesic ring through that one
     * anchor cuts across, and the re-fit adds anchors until the geodesic ring follows the groove.
     */
    @Test
    void theRefitAddsAnchorsUntilTheGeodesicRingFollowsTheWavedGroove() {
        MeshTopology tube = wavedTube(NOTCH_DEPTH, NOTCH_WAVE);
        AuthoredSplineRing ring = creaseRingOn(tube, new int[] { waveClick(tube, 0) });
        double creaseOff = meanOffWave(SurfaceSpline.of(ring.tracer), NOTCH_WAVE);
        assertTrue(ring.refitGeodesic(AXIS, SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH),
                ring.failure);
        assertEquals(RingSegmentMode.GEODESIC, ring.mode);
        double geodesicOff = meanOffWave(SurfaceSpline.of(ring.tracer), NOTCH_WAVE);
        String measured = String.format(Locale.ROOT, "%d anchors, deviation %.4f, tolerance %.4f,"
                + " crease ring %.4f and geodesic ring %.4f off the groove on average",
                ring.authoredVertexId.length, ring.refit.deviation, ring.refit.tolerance, creaseOff,
                geodesicOff);
        assertTrue(ring.authoredVertexId.length > 1, "no anchor added: " + measured);
        assertTrue(ring.refit.deviation <= ring.refit.tolerance, measured);
        assertTrue(geodesicOff < IN_NOTCH, measured);
        assertTrue(ring.simple, measured);
        AuthoredSplineRing reloaded = new AuthoredSplineRing(ring.tracer.geodesics);
        assertTrue(reloaded.trace(ring.authoredVertexId, ring.authoredVertexId.length, AXIS,
                SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), reloaded.failure);
        assertArrayEquals(SurfaceSpline.of(ring.tracer).marks.markedByEdgeId,
                SurfaceSpline.of(reloaded.tracer).marks.markedByEdgeId,
                "the geodesic ring's anchors re-trace another ring");
    }

    /** Crowded crease anchors along the groove: the re-fit keeps far fewer, the lead first. */
    @Test
    void theRefitDropsAnchorsTheGeodesicRingDoesNotNeed() {
        MeshTopology tube = wavedTube(NOTCH_DEPTH, NOTCH_WAVE);
        int[] crowded = new int[CROWDED_ANCHORS];
        for (int anchor = 0; anchor < CROWDED_ANCHORS; anchor++) {
            crowded[anchor] = waveClick(tube, TUBE_SIDES * anchor / CROWDED_ANCHORS);
        }
        AuthoredSplineRing ring = creaseRingOn(tube, crowded);
        assertEquals(CROWDED_ANCHORS, ring.authoredVertexId.length, "the crease ring lost anchors");
        assertTrue(ring.refitGeodesic(AXIS, SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH),
                ring.failure);
        String measured = String.format(Locale.ROOT, "%d anchors kept of %d, deviation %.4f, "
                + "tolerance %.4f", ring.authoredVertexId.length, CROWDED_ANCHORS,
                ring.refit.deviation, ring.refit.tolerance);
        assertTrue(ring.authoredVertexId.length < CROWDED_ANCHORS, measured);
        assertTrue(ring.refit.deviation <= ring.refit.tolerance, measured);
        assertEquals(crowded[0], ring.authoredVertexId[0], "the lead anchor moved: " + measured);
        assertTrue(meanOffWave(SurfaceSpline.of(ring.tracer), NOTCH_WAVE) < IN_NOTCH, measured);
    }

    /** A curve no spline the trace allows comes near: the re-fit refuses and says why. */
    @Test
    void theRefitRefusesWhenNoGeodesicSplineReachesTheTolerance() {
        PackedPoints square = new PackedPoints(4);
        square.set(1, 1, 0, 0);
        square.set(2, 1, 1, 0);
        square.set(3, 0, 1, 0);
        PackedPoints farPoints = new PackedPoints(3);
        farPoints.set(0, 5, 5, 5);
        farPoints.set(1, 6, 5, 5);
        farPoints.set(2, 6, 6, 5);
        TracedSurfacePath far = new TracedSurfacePath(farPoints, new int[] { -1, -1, -1 },
                new int[] { -1, -1, -1 }, new double[3], true);
        GeodesicRefit refit = new GeodesicRefit();
        assertFalse(refit.refit(square, new int[] { 10, 11, 12, 13 }, true, new int[] { 10 },
                PLANE_SLACK, anchors -> far));
        assertTrue(refit.failure.startsWith("no geodesic spline comes within"), refit.failure);
        assertEquals(0, refit.anchors.length);
    }

    @Test
    void aGeodesicRingIsNotRefitted() {
        MeshTopology tube = NOTCHED;
        AuthoredSplineRing ring = new AuthoredSplineRing(SurfaceGeodesics.over(SurfaceMetric.of(tube)));
        assertTrue(ring.trace(new int[] { vertexAt(TUBE_RINGS / 2, CLICK_SIDE) }, 1, AXIS,
                SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), ring.failure);
        assertFalse(ring.refitGeodesic(AXIS, SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH));
        assertEquals(RingSegmentMode.GEODESIC, ring.mode);
    }

    /**
     * In the tool: T on a crease draft fits it as geodesic in one undoable edit, T back re-traces
     * those anchors as crease paths, and a confirmed crease ring clicked open converts the same way.
     */
    @Test
    void tOnACreaseDraftFitsTheGeodesicRingAsOneUndoableEdit() {
        Platform suitePlatform = Platforms.get();
        GL suiteGl = Platforms.gl();
        Platforms.init(suitePlatform, GlStandIn.create());
        try {
            MeshTopology tube = tube(NOTCH_DEPTH);
            RingTool tool = toolOver(tube, vertexAt(TUBE_RINGS / 2 + CLICK_RING_OFFSET,
                    CLICK_SIDE));
            List<ControlHint> controls = new ArrayList<>();
            tool.addControls(controls);
            press(controls, Keys.T);
            tool.perFrame();
            tool.requestClick();
            tool.perFrame();
            assertTrue(tool.draft != null, "the click drafted no ring: " + tool.lastError);
            assertEquals(RingSegmentMode.CREASE, tool.draftMode);
            SurfaceSpline crease = tool.draft;
            int[] creaseAnchors = tool.draftAuthoredVertexId.clone();

            controls.clear();
            tool.addControls(controls);
            assertTrue(labelOf(controls, Keys.T).contains("fit to geodesic"),
                    labelOf(controls, Keys.T));
            press(controls, Keys.T);
            assertEquals("", tool.lastError);
            assertEquals(RingSegmentMode.GEODESIC, tool.draftMode);
            assertTrue(tool.draftAuthoredVertexId.length > creaseAnchors.length,
                    "T added no anchor: " + tool.lastRow);
            assertTrue(tool.lastRow.contains("anchor(s) added"), tool.lastRow);
            assertTrue(meanOffNotch(tool.draft) < IN_NOTCH,
                    "the fitted geodesic draft left the notch: " + tool.lastRow);
            SurfaceSpline fitted = tool.draft;
            int[] fittedAnchors = tool.draftAuthoredVertexId.clone();

            assertEquals(GEODESIC_FIT_EDIT, tool.history.nextUndoName());
            assertTrue(tool.undo(), tool.lastError);
            assertEquals(RingSegmentMode.CREASE, tool.draftMode, "undo kept the geodesic mode");
            assertArrayEquals(creaseAnchors, tool.draftAuthoredVertexId, "undo lost the anchors");
            assertArrayEquals(crease.marks.markedByEdgeId, tool.draft.marks.markedByEdgeId,
                    "undo did not restore the crease ring");
            assertTrue(tool.redo(), tool.lastError);
            assertEquals(RingSegmentMode.GEODESIC, tool.draftMode);
            assertArrayEquals(fittedAnchors, tool.draftAuthoredVertexId, "redo lost the fit");
            assertArrayEquals(fitted.marks.markedByEdgeId, tool.draft.marks.markedByEdgeId);

            controls.clear();
            tool.addControls(controls);
            press(controls, Keys.T);
            assertEquals(RingSegmentMode.CREASE, tool.draftMode, tool.lastError);
            assertArrayEquals(fittedAnchors, tool.draftAuthoredVertexId,
                    "T to crease changed the anchors");
            assertTrue(tool.undo(), tool.lastError);

            assertTrue(tool.undo(), tool.lastError);
            assertTrue(tool.confirmDraft(), tool.lastError);
            assertEquals(RingSegmentMode.CREASE, tool.confirmedRings.get(0).mode);
            assertTrue(tool.reopenRing(0), tool.lastError);
            controls.clear();
            tool.addControls(controls);
            press(controls, Keys.T);
            assertEquals(RingSegmentMode.GEODESIC, tool.draftMode, tool.lastError);
            assertArrayEquals(fittedAnchors, tool.draftAuthoredVertexId,
                    "the reopened ring fitted other anchors than its draft did");
            assertTrue(tool.confirmDraft(), tool.lastError);
            assertEquals(RingSegmentMode.GEODESIC, tool.confirmedRings.get(0).mode);
            assertArrayEquals(fitted.marks.markedByEdgeId,
                    tool.confirmedRings.get(0).spline.marks.markedByEdgeId);
        } finally {
            Platforms.init(suitePlatform, suiteGl);
        }
    }

    /** A crease ring through anchors on the surface, under the tube's axis. */
    private static AuthoredSplineRing creaseRingOn(MeshTopology tube, int[] anchors) {
        AuthoredSplineRing ring =
                new AuthoredSplineRing(SurfaceGeodesics.over(SurfaceMetric.of(tube)));
        ring.mode = RingSegmentMode.CREASE;
        ring.creases = SurfaceCreases.of(tube);
        assertTrue(ring.trace(anchors, anchors.length, AXIS,
                SurfaceSplineTracer.DEFAULT_MAXIMUM_DEPTH), ring.failure);
        return ring;
    }

    /** The vertex on one side of the tube nearest the waved notch's centre line. */
    private static int waveClick(MeshTopology tube, int side) {
        double x = notchX(2.0 * Math.PI * side / TUBE_SIDES, NOTCH_WAVE);
        int ring = (int) Math.round((x + TUBE_HALF_LENGTH) * (TUBE_RINGS - 1)
                / (2.0 * TUBE_HALF_LENGTH));
        return vertexAt(ring, side);
    }

    private static String labelOf(List<ControlHint> controls, Keys key) {
        for (ControlHint hint : controls) {
            if (hint.key == key && !hint.controlHeld) {
                return hint.description;
            }
        }
        throw new AssertionError("no control on key " + key);
    }
}
