package benchmark;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.nodes.curve.TubeToCurvesNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/** Figure-level checks exercise the packaged programs, including the complete curly groom. */
public final class HairTubesGalleryBenchmark {
    private static final int DENSITY = 4000;
    private static final int STATIONS = 54;

    private static NodeGraphRuntime figure(String suffix) throws Exception {
        Path path = Path.of("src/main/resources/dsl/fixtures/hair_tubes_figure" + suffix + ".dsl");
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource(Files.readString(path), path);
        graph.keepIntermediates = true;
        graph.executeGraphResult(graph.lastId(), NodeGraphRuntime.RESULT, Map.of());
        return graph;
    }

    private static GeometryBundle output(NodeGraphRuntime graph, String name, String port) {
        return (GeometryBundle) graph.node(name).getOutputsSnapshot().get(port);
    }

    private static CurveGeometry curves(NodeGraphRuntime graph, String name) {
        return CurveGeometry.of(output(graph, name, "curves"));
    }

    @Test
    void corkscrewKeepsItsTurnsAndRepairsOnlyIncompleteLevels() throws Exception {
        NodeGraphRuntime coil = figure("2");
        CurveGeometry locks = curves(coil, "inside");
        assertEquals(240, locks.curveCount());
        for (int i = 0; i < locks.pointCount(); i++) {
            assertTrue(locks.positions.at(i).isFinite());
        }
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
        NodeGraphRuntime end = figure("4");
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
        assertEquals(16, full.curveCount());
        for (boolean loop : full.closed) {
            assertTrue(loop);
        }
        assertEquals(0, full.positions.at(0).distance(output(end, "lock", "geometry").mesh().vertexPosition(0)), 0.0001);
    }

    @Test
    void radialHistogramMatchesTheRequestedDiskDistribution() throws Exception {
        NodeGraphRuntime disk = figure("5");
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
        NodeGraphRuntime strip = figure("6");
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
        CurveGeometry base = curves(figure("7_base"), "lock_1");
        CurveGeometry styled = curves(figure("7"), "lock_1");
        for (int i = 0; i < styled.curveCount(); i++) {
            int root = styled.firstPoint(i);
            assertEquals(base.positions.at(root), styled.positions.at(root));
        }
        assertFalse(Arrays.equals(base.positions.array(), styled.positions.array()));
    }

    @Test
    void fullDensityCurlyGroom() throws Exception {
        NodeGraphRuntime groom = figure("1a");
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
        NodeGraphRuntime stages = figure("7_layers");
        CurveGeometry roots = CurveGeometry.of(output(stages, "styled", "roots"));
        CurveGeometry grouped = CurveGeometry.of(output(stages, "styled", "grouped"));
        CurveGeometry guides = CurveGeometry.of(output(stages, "styled", "guides"));
        CurveGeometry styled = curves(stages, "styled");
        assertEquals(240, styled.curveCount());
        assertEquals(18, guides.curveCount());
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
        assertArrayEquals(styled.positions.array(), curves(figure("7_layers"), "styled").positions.array());
    }

    private static CurveGeometry sample(MapNodeContext context) {
        return CurveGeometry.of(context.eval().output(TubeToCurvesNode.CURVES, GeometryBundle.class));
    }

    @Test
    void rampsRespectTheSelectedRadialBandAndPreserveRoots() throws Exception {
        GeometryBundle disk = output(figure("5"), "lock", "geometry");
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
        GeometryBundle cells = output(figure("7_layers"), "primary", "geometry");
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
