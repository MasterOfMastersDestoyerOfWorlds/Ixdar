package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.TubeToCurvesNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/** Runs the Figure 3 reconstruction through the packaged DSL, then redistributes 4000 strands. */
public final class TubeToCurvesBenchmark {
    private static final int COUNT = 4000;
    private static final int SAMPLES = 72;

    @Test
    void followsTheCrescentFromBroadRootToHookedTip() throws Exception {
        Path fixture = Path.of("src/main/resources/dsl/fixtures/hair_tubes_figure3.dsl");
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(Files.readString(fixture), fixture);
        runtime.keepIntermediates = true;
        runtime.executeGraphResult(runtime.lastId(), NodeGraphRuntime.RESULT, Map.of());
        GeometryBundle lock = (GeometryBundle) runtime.node("lock").getOutputsSnapshot().get("geometry");
        CurveGeometry preview = CurveGeometry.of((GeometryBundle) runtime.node("fibers").getOutputsSnapshot().get("curves"));
        assertEquals(200, preview.curveCount());
        MapNodeContext context = new MapNodeContext(new TubeToCurvesNode())
                .with(TubeToCurvesNode.GEOMETRY, lock)
                .with(TubeToCurvesNode.COUNT, COUNT)
                .with(TubeToCurvesNode.SECTIONS, SAMPLES);
        for (int seed = 0; seed < 2; seed++) {
            long start = System.nanoTime();
            GeometryBundle result = context.with(TubeToCurvesNode.SEED, seed).eval()
                    .output(TubeToCurvesNode.CURVES, GeometryBundle.class);
            long nanos = System.nanoTime() - start;
            CurveGeometry curves = CurveGeometry.of(result);
            assertEquals(COUNT * SAMPLES, curves.pointCount());
            System.out.printf("Figure 3 %s %d ns, %d position bytes%n", seed == 0 ? "cold" : "warm",
                    nanos, curves.positions.array().length * Float.BYTES);
            for (int strand = 0; strand < COUNT; strand++) {
                int first = curves.firstPoint(strand);
                assertTrue(curves.positions.at(first).distance(-0.66f, 1.5f, 0) <= 0.291f);
                assertTrue(curves.positions.at(first + SAMPLES - 1).distance(-0.30f, -1.67f, 0) <= 0.066f);
                float right = Float.NEGATIVE_INFINITY;
                for (int i = 0; i < SAMPLES; i++) {
                    right = Math.max(right, curves.positions.get(first + i, 0));
                }
                assertTrue(right > 0, "Each strand must turn around the right side of the crescent.");
            }
        }
    }
}
