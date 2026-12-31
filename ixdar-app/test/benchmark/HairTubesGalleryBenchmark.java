package benchmark;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import ixdar.automation.AutomationRuntime;
import ixdar.automation.endpoints.mesh.dsl.CurveIntersections;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.nodes.curve.ClumpCurvesNode;
import ixdar.nodegraph.nodes.curve.CollideCurvesNode;
import ixdar.nodegraph.nodes.curve.TubeToCurvesNode;
import ixdar.nodegraph.nodes.geometry.ConvexHullNode;
import ixdar.nodegraph.nodes.primitives.CubeMeshNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.scenes.mesh.MeshNodeViewerScene;
import unit.mesh.GeometryFixtures;

/** Figure-level checks exercise the packaged programs, including the complete curly groom. */
public final class HairTubesGalleryBenchmark {
    private static final int DENSITY = 4000;
    private static final int STATIONS = 54;
    private static final float[] TRIM_POINTS = {
            0, 0, 0, 0, 1, 0,
            1, 0, 0, 1, 0.2f, 0, 1, 1, 0
    };
    private static final int[] CLOSING_EDGE_INDICES = {0, 1, 2, 2, 3, 3, 4, 3, 0, 2};
    private static final float[] BOX_CONTACT_POINTS = {
            0, 2, 0, 0, 0.7f, 0, 0, 0.8f, 0,
            0, 2, 0, 0, -6, 0,
            2, 2, 0, 3, 1, 0, 4, 1, 0
    };

    private static NodeGraphRuntime fixture(String name) throws Exception {
        Path path = Path.of("src/main/resources/dsl/fixtures/" + name + ".dsl");
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource(Files.readString(path), path);
        graph.keepIntermediates = true;
        graph.executeGraphResult(graph.lastId(), NodeGraphRuntime.RESULT, Map.of());
        return graph;
    }

    private static GeometryBundle output(NodeGraphRuntime graph, String name, String port) {
        return (GeometryBundle) graph.node(name).getOutputsSnapshot().get(port);
    }

    private static CurveGeometry curves(NodeGraphRuntime graph, String name, String port) {
        return CurveGeometry.of(output(graph, name, port));
    }

    private static CurveGeometry curves(NodeGraphRuntime graph, String name) {
        return curves(graph, name, "curves");
    }

    private static void assertFiniteCurves(CurveGeometry locks, int count) {
        assertEquals(count, locks.curveCount());
        for (int i = 0; i < locks.pointCount(); i++) {
            assertTrue(locks.positions.at(i).isFinite());
        }
    }

    private static CurveGeometry sampleStrands(int[] offsets, boolean[] closed, float[] xyz) {
        return sampleStrands(offsets, closed, GeometryFixtures.points(xyz));
    }

    private static CurveGeometry sampleStrands(int[] offsets, boolean[] closed, PackedPoints points) {
        float[] height = new float[points.size()];
        float[] group = new float[closed.length];
        for (int i = 0; i < height.length; i++) {
            height[i] = points.get(i, 1);
        }
        for (int i = 0; i < group.length; i++) {
            group[i] = i + 1;
        }
        return new CurveGeometry(points, offsets, closed, Map.of("height", height), Map.of("group", group));
    }

    @Test
    void clumpTrimStaggersEndsAndInterpolatesPointData() {
        CurveGeometry fibers = sampleStrands(new int[] {0, 2, 5}, new boolean[2], TRIM_POINTS);
        GeometryBundle bundle = GeometryBundle.empty().withSlot(CurveGeometry.SLOT, fibers);
        MapNodeContext context = new MapNodeContext(new ClumpCurvesNode())
                .with(ClumpCurvesNode.CURVES, bundle)
                .with(ClumpCurvesNode.GUIDES, bundle)
                .with(ClumpCurvesNode.SEED, 17);
        CurveGeometry full = CurveGeometry.of(context.eval().output(ClumpCurvesNode.GEOMETRY, GeometryBundle.class));
        assertArrayEquals(fibers.pointAttributes.get("height"), full.pointAttributes.get("height"));
        context.with(ClumpCurvesNode.TRIM, 0.3f);
        CurveGeometry cut = CurveGeometry.of(context.eval().output(ClumpCurvesNode.GEOMETRY, GeometryBundle.class));
        assertArrayEquals(fibers.curveOffsets, cut.curveOffsets);
        assertTrue(cut.positions.get(1, 1) != cut.positions.get(4, 1));
        for (int i = 0; i < cut.curveCount(); i++) {
            assertEquals(fibers.positions.at(fibers.firstPoint(i)), cut.positions.at(cut.firstPoint(i)));
            float tip = cut.positions.get(cut.curveOffsets[i + 1] - 1, 1);
            assertTrue(tip >= 0.7f && tip < 1);
        }
        for (int i = 0; i < cut.pointCount(); i++) {
            assertEquals(cut.positions.get(i, 1), cut.pointAttributes.get("height")[i], 1e-6);
        }
    }

    private static JsonObject contacts(NodeGraphRuntime graph, String curves, String surface, int skip) {
        var scene = new MeshNodeViewerScene();
        scene.graph = graph;
        var route = new CurveIntersections();
        route.runtime = new AutomationRuntime();
        route.runtime.canvas = scene;
        route.runtime.renderThreadId = Thread.currentThread().threadId();
        var body = new JsonObject();
        body.addProperty("curves", curves);
        body.addProperty("surface", surface);
        body.addProperty("skip", skip);
        body.addProperty("limit", 1);
        var result = route.endpointHandler(body);
        assertTrue(result.get("ok").getAsBoolean(), result.toString());
        return result;
    }

    @Test
    void curveContactsRespectSegmentBoundsAndClosingEdges() throws Exception {
        var surface = MeshLoader.indexedMesh(GeometryFixtures.points(-2, -2, 0, 2, -2, 0, 0, 2, 0), null, new int[] { 0, 1, 2 }, 3);
        var axis = GeometryFixtures.points(0, 0, 0, 0, 0, 2, 0, 0, 1, 0, 0, -1, 0, 0, -2);
        var curves = sampleStrands(new int[] {0, 3, 7, 10}, new boolean[] {false, true, false},
                axis.gather(CLOSING_EDGE_INDICES));
        var graph = NodeGraphRuntime.fromSource("base = cube(size=1.0)", Path.of("base.dsl"));
        graph.executeGraphResult("base", NodeGraphRuntime.RESULT);
        graph.node("base").setOutput("geometry", GeometryBundle.ofMesh(surface).withSlot(CurveGeometry.SLOT, curves));
        var result = contacts(graph, "base.geometry", "base", 0);
        assertEquals(2, result.get("affectedCurves").getAsInt());
        assertEquals(3, result.get("hitSegments").getAsInt());
        assertTrue(result.get("truncated").getAsBoolean());
        var hits = result.getAsJsonArray("hits");
        assertEquals(1, hits.size());
        var hit = hits.get(0).getAsJsonObject();
        assertEquals(1, hit.get("curve").getAsInt());
        assertEquals(0, hit.get("segment").getAsInt());
        assertEquals(0, hit.get("face").getAsInt());
        assertEquals(0.5, hit.get("t").getAsDouble(), 1e-6);
        assertEquals(0, hit.get("z").getAsDouble(), 1e-6);
        var afterRoot = contacts(graph, "base.geometry", "base", 1);
        assertEquals(1, afterRoot.get("hitSegments").getAsInt());
        assertEquals(3, afterRoot.getAsJsonArray("hits").get(0).getAsJsonObject().get("segment").getAsInt());
    }

    @Test
    void collisionPinsRootsAndHandlesBuriedPointsAndThroughSegments() {
        var strands = sampleStrands(new int[] {0, 3, 5, 8}, new boolean[3], BOX_CONTACT_POINTS);
        var box = new MapNodeContext(new CubeMeshNode()).with(CubeMeshNode.SIZE, 2f)
                .eval().output(CubeMeshNode.MESH, GeometryBundle.class);
        var result = new MapNodeContext(new CollideCurvesNode())
                .with(CollideCurvesNode.CURVES, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, strands))
                .with(CollideCurvesNode.TARGET, box)
                .with(CollideCurvesNode.CLEARANCE, 0.1f)
                .eval().output(CollideCurvesNode.GEOMETRY, GeometryBundle.class);
        var moved = CurveGeometry.of(result);
        assertFiniteCurves(moved, 3);
        assertArrayEquals(strands.curveOffsets, moved.curveOffsets);
        assertArrayEquals(strands.pointAttributes.get("height"), moved.pointAttributes.get("height"));
        assertArrayEquals(strands.curveAttributes.get("group"), moved.curveAttributes.get("group"));
        for (int i : new int[] {0, 3, 5, 6, 7}) {
            assertEquals(strands.positions.at(i), moved.positions.at(i));
        }
        for (int i : new int[] {1, 2, 4}) {
            assertTrue(moved.positions.get(i, 1) >= 1.0999f);
        }
        assertEquals(0.7f, strands.positions.get(1, 1));
    }

    @Test
    void convexHullClosesSeparatedTrianglesAndRejectsPlanarInput() {
        var points = GeometryFixtures.points(0, 0, 0, 2, 0, 0, 0, 2, 0, 0, 0, 3, 2, 0, 3, 0, 2, 3);
        var mesh = MeshLoader.indexedMesh(points, null, new int[] {0, 2, 1, 3, 4, 5}, 3);
        var context = new MapNodeContext(new ConvexHullNode());
        context.with(ConvexHullNode.GEOMETRY, GeometryBundle.ofMesh(mesh));
        var hull = context.eval().output(ConvexHullNode.MESH, GeometryBundle.class).mesh();
        assertEquals(6, hull.vertexCount());
        assertEquals(6.0, hull.signedVolume(), 1e-6);
        for (int i = 0; i < hull.edgeCount(); i++) {
            assertFalse(hull.isBoundaryEdge(hull.edgeIdAt(i)));
        }
        points.set(3, 1, -1, 0);
        var flat = MeshLoader.indexedMesh(points.slice(0, 4), null, new int[] {0, 1, 2, 0, 3, 1}, 3);
        context.with(ConvexHullNode.GEOMETRY, GeometryBundle.ofMesh(flat));
        assertThrows(IllegalArgumentException.class, context::eval);
    }

    @Test
    void charlesCollisionKeepsTheRootsPartAndLength() throws Exception {
        NodeGraphRuntime graph = fixture("groom_ellipsoid");
        assertTrue(output(graph, "groom/preview", "geometry").mesh().faceCount() > 0);
        CurveGeometry locks = curves(graph, "groom/locks", "curve");
        CurveGeometry rooted = curves(graph, "groom/rooted", "geometry");
        assertFiniteCurves(rooted, 5910);
        CurveGeometry cleared = curves(graph, "groom/cleared", "geometry");
        assertFiniteCurves(cleared, 5910);
        assertTrue(contacts(graph, "groom/rooted", "groom/body.mesh", 1).get("hitSegments").getAsInt() > 0);
        var report = contacts(graph, "groom/cleared", "groom/body.mesh", 1);
        assertEquals(0, report.get("hitSegments").getAsInt(), report.toString());
        assertArrayEquals(rooted.curveOffsets, cleared.curveOffsets);
        double lengthChange = 0;
        double originalLength = 0;
        int crossings = 0;
        assertArrayEquals(locks.curveOffsets, rooted.curveOffsets);
        CurveGeometry follicles = curves(graph, "groom/follicles", "points");
        var available = new HashSet<Vector3f>();
        for (int i = 0; i < follicles.pointCount(); i++) {
            available.add(follicles.positions.at(i));
        }
        int part = 0;
        int shortEnds = 0;
        int longEnds = 0;
        for (int i = 0; i < rooted.curveCount(); i++) {
            Vector3f follicle = rooted.positions.at(rooted.firstPoint(i));
            assertTrue(available.remove(follicle));
            assertEquals(follicle, cleared.positions.at(cleared.firstPoint(i)));
            double length = rooted.curvePositions(i).arcLength();
            originalLength += length;
            lengthChange += Math.abs(cleared.curvePositions(i).arcLength() - length);
            for (int j = 1; j < 18; j++) {
                assertTrue(follicle.x * rooted.positions.get(rooted.firstPoint(i) + j, 0) >= 0);
                if (follicle.x * cleared.positions.get(cleared.firstPoint(i) + j, 0) < 0) {
                    crossings++;
                }
            }
            if (Math.abs(follicle.x) < 0.04f && follicle.z > 0.22f) {
                part++;
            }
            int tipIndex = rooted.curveOffsets[i + 1] - 1;
            assertEquals(locks.positions.at(tipIndex), rooted.positions.at(tipIndex));
            float height = rooted.positions.get(tipIndex, 1);
            if (height > -0.38f) {
                shortEnds++;
            } else if (height < -0.88f) {
                longEnds++;
            }
        }
        assertTrue(lengthChange < originalLength * 0.03, "Relative length error " + lengthChange / originalLength);
        assertEquals(0, crossings);
        assertTrue(part > 45);
        assertTrue(shortEnds > rooted.curveCount() / 5);
        assertTrue(longEnds > 0 && longEnds < rooted.curveCount() / 8);
        var lock = output(graph, "groom/right_front", "tube").mesh();
        var root = new Vector3f();
        var tip = new Vector3f();
        for (int corner = 0; corner < 12; corner++) {
            root.add(lock.vertexPosition(corner));
            tip.add(lock.vertexPosition(lock.vertexCount() - 12 + corner));
        }
        assertEquals(0, root.div(12).distance(-0.047f, 0.613f, 0.481f), 0.0001);
        double angle = 2.45 * 2 * Math.PI;
        assertEquals(0, tip.div(12).distance(-0.52f + 0.125f * (float) Math.cos(angle), -0.56f,
                0.14f + 0.125f * (float) Math.sin(angle)), 0.0001);
        assertFiniteCurves(curves(graph, "groom/lovelock"), 320);
    }

    @Test
    void charlesFacialHairLiftsWhiskersAndLayersTheGoatee() throws Exception {
        NodeGraphRuntime graph = fixture("groom_ellipsoid");
        for (String side : new String[] {"left_whisker", "right_whisker"}) {
            var hairs = output(graph, "groom/" + side, "geometry").mesh();
            boolean innerWhiskers = false;
            int innerSamples = 0;
            int raisedInner = 0;
            int outerSamples = 0;
            int raisedOuter = 0;
            boolean lowerWing = false;
            boolean besideMouth = false;
            for (int i = 0; i < hairs.vertexCount(); i++) {
                var point = hairs.vertexPosition(i);
                float outward = side.equals("left_whisker") ? point.x : -point.x;
                innerWhiskers |= outward < 0.08f && point.y < -0.19f && point.z > 0.735f;
                if (outward < 0.12f) {
                    float upperLipY = -0.22f - 0.45f * outward;
                    assertTrue(point.y > upperLipY, "whisker over upper lip");
                }
                boolean raised = point.y > -0.18f;
                if (outward > 0.30f) {
                    outerSamples++;
                    raisedOuter += raised ? 1 : 0;
                } else if (outward > 0.18f && outward < 0.22f) {
                    innerSamples++;
                    raisedInner += raised ? 1 : 0;
                }
                besideMouth |= outward > 0.125f && outward < 0.17f && point.y < -0.26f && point.z < 0.65f;
                lowerWing |= outward > 0.24f && point.y < -0.25f;
            }
            assertTrue(innerWhiskers && besideMouth && lowerWing && raisedInner > 0, side);
            assertTrue((double) raisedInner / innerSamples < (double) raisedOuter / outerSamples, side);
        }
        CurveGeometry patch = curves(graph, "groom/patch");
        CurveGeometry beard = curves(graph, "groom/point");
        assertFiniteCurves(patch, 620);
        assertFiniteCurves(beard, 780);
        assertFiniteCurves(curves(graph, "groom/under"), 670);
        float left = 0;
        float right = 0;
        float chinRoot = beard.positions.get(beard.firstPoint(0), 1);
        for (int i = 0; i < patch.curveCount(); i++) {
            int first = patch.firstPoint(i);
            left = Math.min(left, patch.positions.get(first, 0));
            right = Math.max(right, patch.positions.get(first, 0));
            float end = patch.positions.get(first + patch.pointCount(i) - 1, 1);
            assertTrue(patch.positions.get(first, 1) > chinRoot && end < chinRoot && end > -0.58f);
        }
        assertTrue(right - left > 0.26f);
        var upper = output(graph, "groom/patch", "geometry").mesh();
        float middleTop = Float.NEGATIVE_INFINITY;
        float leftTop = Float.NEGATIVE_INFINITY;
        float rightTop = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < upper.vertexCount(); i++) {
            var vertex = upper.vertexPosition(i);
            if (Math.abs(vertex.x) < 0.03f) {
                middleTop = Math.max(middleTop, vertex.y);
            } else if (vertex.x < -0.11f) {
                leftTop = Math.max(leftTop, vertex.y);
            } else if (vertex.x > 0.11f) {
                rightTop = Math.max(rightTop, vertex.y);
            }
        }
        assertTrue(Float.isFinite(middleTop) && Math.min(leftTop, rightTop) > middleTop + 0.012f);
        var underside = output(graph, "groom/under", "geometry").mesh();
        boolean belowJaw = false;
        boolean meetsPoint = false;
        for (int i = 0; i < underside.vertexCount(); i++) {
            var vertex = underside.vertexPosition(i);
            belowJaw |= vertex.y < -0.60f && vertex.z < 0.58f;
            meetsPoint |= vertex.y < -0.83f && vertex.z > 0.65f;
        }
        assertTrue(belowJaw && meetsPoint);
        var straight = output(graph, "groom/chin_hair", "geometry").mesh();
        var curled = output(graph, "groom/curled", "geometry").mesh();
        double setback = 0;
        int tips = 0;
        for (int i = 0; i < straight.vertexCount(); i++) {
            var before = straight.vertexPosition(i);
            var after = curled.vertexPosition(i);
            if (before.y < -0.875f) {
                setback += before.z - after.z;
                tips++;
            } else if (before.y > -0.72f) {
                assertEquals(before, after);
            }
        }
        assertTrue(tips > 0 && setback / tips > 0.06);
        double chinWidth = 0;
        double tipWidth = 0;
        for (int i = 0; i < beard.curveCount(); i++) {
            int first = beard.firstPoint(i);
            int last = first + beard.pointCount(i) - 1;
            assertTrue(beard.positions.get(last, 1) < -0.80f);
            chinWidth += Math.abs(beard.positions.get((first + last) / 2, 0));
            tipWidth += Math.abs(beard.positions.get(last, 0));
        }
        assertTrue(chinWidth > 3 * tipWidth);
    }

    @Test
    void corkscrewKeepsItsTurnsAndRepairsOnlyIncompleteLevels() throws Exception {
        NodeGraphRuntime coil = fixture("hair_tubes_figure2");
        assertFiniteCurves(curves(coil, "inside"), 240);
        CurveGeometry rings = curves(coil, "clean");
        int turns = 0;
        float previous = 0;
        for (int i = 0; i < rings.curveCount(); i++) {
            assertTrue(rings.closed[i]);
            double x = 0;
            double y = 0;
            for (int k = 0; k < rings.pointCount(i); k++) {
                x += rings.positions.get(rings.firstPoint(i) + k, 0);
                y += rings.positions.get(rings.firstPoint(i) + k, 1);
            }
            if (y < 0) {
                if (x * previous < 0) {
                    turns++;
                }
                previous = (float) x;
            }
        }
        assertTrue(turns >= 4);
        NodeGraphRuntime end = fixture("hair_tubes_figure4");
        CurveGeometry full = curves(end, "repaired");
        CurveGeometry raw = curves(end, "raw");
        int closed = 0;
        for (boolean loop : raw.closed) {
            if (loop) {
                closed++;
            }
        }
        assertTrue(closed > 0 && closed < raw.curveCount());
        assertEquals(closed, curves(end, "retained").curveCount());
        assertFiniteCurves(full, 16);
        for (boolean loop : full.closed) {
            assertTrue(loop);
        }
        assertEquals(0, full.positions.at(0).distance(output(end, "lock", "geometry").mesh().vertexPosition(0)), 0.0001);
    }

    @Test
    void radialHistogramMatchesTheRequestedDiskDistribution() throws Exception {
        NodeGraphRuntime disk = fixture("hair_tubes_figure5");
        for (var pair : Map.of("rim", 0.7, "core", 1.55, "full", 1.0).entrySet()) {
            CurveGeometry sample = curves(disk, pair.getKey());
            int inner = 0;
            for (int i = 0; i < sample.curveCount(); i++) {
                if (sample.positions.at(sample.firstPoint(i)).length() < 0.5) {
                    inner++;
                }
            }
            double expected = Math.pow(0.5, 2 / pair.getValue());
            double error = Math.sqrt(expected * (1 - expected) / sample.curveCount());
            assertEquals(expected, (double) inner / sample.curveCount(), 4 * error);
        }
    }

    @Test
    void cellMembershipSurvivesTaperAndRootsStayAnchored() throws Exception {
        NodeGraphRuntime strip = fixture("hair_tubes_figure6");
        CurveGeometry sampled = curves(strip, "styled");
        assertEquals(1800, sampled.curveCount());
        int[] perTube = new int[10];
        for (int c = 0; c < sampled.curveCount(); c++) {
            int tube = (int) sampled.curveAttributes.get("tube_id")[c];
            perTube[tube]++;
            for (int j = 0; j < sampled.pointCount(c); j++) {
                assertTrue(sampled.positions.at(sampled.firstPoint(c) + j).isFinite());
            }
        }
        for (int count : perTube) {
            assertEquals(180, count);
        }
        CurveGeometry original = curves(strip, "cells");
        CurveGeometry tapered = curves(strip, "taper");
        assertTrue(output(strip, "cells", "bundles").mesh().faceCount() > 0);
        float[] cells = original.curveAttributes.get("cell");
        assertArrayEquals(cells, tapered.curveAttributes.get("cell"));
        Map<Integer, Integer> tips = new java.util.HashMap<>();
        for (int i = 0; i < original.curveCount(); i++) {
            int first = original.firstPoint(i);
            assertEquals(original.positions.at(first), tapered.positions.at(first));
            int tip = first + original.pointCount(i) - 1;
            int prior = tips.getOrDefault((int) cells[i], tip);
            assertEquals(0, tapered.positions.at(tip).distance(tapered.positions.at(prior)), 0.00001);
            tips.put((int) cells[i], tip);
        }
        assertEquals(10, tips.size());
        CurveGeometry base = curves(fixture("hair_tubes_figure7_base"), "lock_1");
        CurveGeometry styled = curves(fixture("hair_tubes_figure7"), "lock_1");
        for (int i = 0; i < styled.curveCount(); i++) {
            int root = styled.firstPoint(i);
            assertEquals(base.positions.at(root), styled.positions.at(root));
        }
        assertFalse(Arrays.equals(base.positions.array(), styled.positions.array()));
    }

    @Test
    void fullDensityCurlyGroom() throws Exception {
        NodeGraphRuntime groom = fixture("hair_tubes_figure1a");
        long cold = 0;
        long warm = 0;
        long bytes = 0;
        int locks = 0;
        for (var record : groom.treeRecords()) {
            if (!record.path.endsWith("/shape")) {
                continue;
            }
            GeometryBundle mesh = (GeometryBundle) record.getOutputsSnapshot().get("mesh");
            MapNodeContext ctx = new MapNodeContext(new TubeToCurvesNode())
                    .with(TubeToCurvesNode.GEOMETRY, mesh)
                    .with(TubeToCurvesNode.SECTIONS, STATIONS)
                    .with(TubeToCurvesNode.COUNT, DENSITY)
                    .with(TubeToCurvesNode.SEED, ++locks);
            long start = System.nanoTime();
            ctx.eval();
            long redistribute = System.nanoTime();
            GeometryBundle next = ctx.with(TubeToCurvesNode.RIPPLE, 0.1f).with(TubeToCurvesNode.STRAYS, 0.05f)
                    .eval().output(TubeToCurvesNode.CURVES, GeometryBundle.class);
            warm += System.nanoTime() - redistribute;
            cold += redistribute - start;
            CurveGeometry fibers = CurveGeometry.of(next);
            assertEquals(DENSITY, fibers.curveCount());
            bytes += (long) fibers.pointCount() * 3 * Float.BYTES;
        }
        assertEquals(49, locks);
        System.out.printf("Curly groom %d strands, %d cold ns, %d warm ns, %d position bytes%n",
                locks * DENSITY, cold, warm, bytes);
    }

    @Test
    void twoSplitsRetainEveryFiberAndKeepGuideAssignmentsWithinTheirOwnTube() throws Exception {
        NodeGraphRuntime stages = fixture("hair_tubes_figure7_layers");
        CurveGeometry roots = curves(stages, "styled", "roots");
        CurveGeometry grouped = curves(stages, "styled", "grouped");
        CurveGeometry guides = curves(stages, "styled", "guides");
        CurveGeometry styled = curves(stages, "styled");
        assertFiniteCurves(styled, 240);
        assertFiniteCurves(guides, 18);
        assertEquals(roots.pointCount(), styled.pointCount());
        float[] groups = grouped.curveAttributes.get("clump_id");
        float[] tubes = styled.curveAttributes.get("tube_id");
        assertArrayEquals(groups, styled.curveAttributes.get("clump_id"));
        assertArrayEquals(roots.curveAttributes.get("strand_id"), styled.curveAttributes.get("strand_id"));
        for (int curve = 0; curve < styled.curveCount(); curve++) {
            int guide = (int) groups[curve];
            assertEquals(curve / 40, (int) tubes[curve]);
            assertEquals(tubes[curve], guides.curveAttributes.get("tube_id")[guide]);
            int root = styled.firstPoint(curve);
            int tip = root + styled.pointCount(curve) - 1;
            assertEquals(roots.positions.at(root), styled.positions.at(root));
            assertEquals(0f, styled.pointAttributes.get("strand_factor")[root]);
            assertEquals(1f, styled.pointAttributes.get("strand_factor")[tip]);
            int end = guides.firstPoint(guide) + guides.pointCount(guide) - 1;
            assertEquals(roots.positions.at(tip).lerp(guides.positions.at(end), 0.62f), grouped.positions.at(tip));
        }
        assertFalse(Arrays.equals(grouped.positions.array(), styled.positions.array()));
        assertArrayEquals(styled.positions.array(), curves(fixture("hair_tubes_figure7_layers"), "styled").positions.array());
    }

    private static CurveGeometry sample(MapNodeContext context) {
        return CurveGeometry.of(context.eval().output(TubeToCurvesNode.CURVES, GeometryBundle.class));
    }

    @Test
    void rampsRespectTheSelectedRadialBandAndPreserveRoots() throws Exception {
        GeometryBundle disk = output(fixture("hair_tubes_figure5"), "lock", "geometry");
        FloatCurveKernel band = new FloatCurveKernel(new float[] { 0, 1 }, new float[] { 0.25f, 0.75f });
        FloatCurveKernel edge = new FloatCurveKernel(new float[] { 0, 0.6f, 1 }, new float[] { 0, 0, 1 });
        MapNodeContext context = new MapNodeContext(new TubeToCurvesNode())
                .with(TubeToCurvesNode.GEOMETRY, disk)
                .with(TubeToCurvesNode.COUNT, 400)
                .with(TubeToCurvesNode.SECTIONS, 12)
                .with(TubeToCurvesNode.RADIUS_MAP, band)
                .with(TubeToCurvesNode.STRAY_WEIGHT, edge);
        CurveGeometry plain = sample(context);
        CurveGeometry styled = sample(context.with(TubeToCurvesNode.STRAYS, 0.1f));
        int loose = 0;
        for (int c = 0; c < styled.curveCount(); c++) {
            int root = styled.firstPoint(c);
            assertEquals(plain.positions.at(root), styled.positions.at(root));
            float radius = styled.curveAttributes.get("radial")[c];
            assertTrue(radius >= 0.25f && radius <= 0.75f);
            assertEquals(radius, styled.pointAttributes.get("axis_distance")[root], 0.01f);
            if (styled.curveAttributes.get("stray")[c] > 0) {
                assertTrue(radius > 0.6f);
                loose++;
            }
        }
        assertEquals(40, loose);
    }

    @Test
    void projectedColumnsCarryTheirOwnSurfaceCoordinatesAcrossIslands() throws Exception {
        GeometryBundle cells = output(fixture("hair_tubes_figure7_layers"), "primary", "geometry");
        Vector3Field positions = new Vector3Field(cells.mesh().packedPositions(new int[cells.mesh().vertexIdBound()]));
        MapNodeContext context = new MapNodeContext(new TubeToCurvesNode())
                .with(TubeToCurvesNode.GEOMETRY, cells)
                .with(TubeToCurvesNode.COUNT, 12)
                .with(TubeToCurvesNode.SECTIONS, 24)
                .with(TubeToCurvesNode.PER_ISLAND, true)
                .with(TubeToCurvesNode.VIEW, TubeToCurvesNode.OUTER)
                .with(TubeToCurvesNode.SURFACE, positions);
        CurveGeometry raw = sample(context);
        CurveGeometry smooth = sample(context.with(TubeToCurvesNode.SMOOTH, 2));
        assertEquals(36, smooth.curveCount());
        assertFalse(Arrays.equals(raw.positions.array(), smooth.positions.array()));
        for (int c = 0; c < smooth.curveCount(); c++) {
            int first = smooth.firstPoint(c);
            int last = first + smooth.pointCount(c) - 1;
            assertEquals(raw.positions.at(first), smooth.positions.at(first));
            assertEquals(raw.positions.at(last), smooth.positions.at(last));
            for (int j = first + 1; j < last; j++) {
                assertEquals(smooth.positions.get(j, 0), smooth.pointAttributes.get("surface_x")[j], 0.0001f);
                assertEquals(smooth.positions.get(j, 1), smooth.pointAttributes.get("surface_y")[j], 0.0001f);
                assertEquals(smooth.positions.get(j, 2), smooth.pointAttributes.get("surface_z")[j], 0.0001f);
            }
        }
    }
}
