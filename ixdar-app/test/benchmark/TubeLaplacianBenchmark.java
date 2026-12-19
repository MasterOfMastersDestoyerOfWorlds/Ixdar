package benchmark;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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

/** Both samplers see the exact same Figure 3 quad faces, seed and field levels. */
public final class TubeLaplacianBenchmark {
    @Test
    void changingOperatorOnTheSameNodeInvalidatesItsCachedContours() throws Exception {
        Path scene = Path.of("src/main/resources/dsl/fixtures/tube_laplacian.dsl");
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource(Files.readString(scene), scene);
        graph.keepIntermediates = true;
        graph.executeGraphResult(graph.lastId(), NodeGraphRuntime.RESULT, Map.of());
        var input = graph.node("lock").getOutputsSnapshot().get("geometry");
        var original = CurveGeometry.of((GeometryBundle) graph.node("reference").getOutputsSnapshot().get("curves"));
        var expected = CurveGeometry.of((GeometryBundle) graph.node("polygon").getOutputsSnapshot().get("curves"));
        MapNodeContext node = new MapNodeContext(new TubeToCurvesNode())
                .with(TubeToCurvesNode.GEOMETRY, input)
                .with(TubeToCurvesNode.COUNT, 160)
                .with(TubeToCurvesNode.SECTIONS, 72)
                .with(TubeToCurvesNode.SEED, 3)
                .with(TubeToCurvesNode.UNIFORM, true);
        assertArrayEquals(original.positions.array(), evaluate(node).positions.array(), 1e-5f);
        node.with(TubeToCurvesNode.POLYGONAL, true);
        long start = System.nanoTime();
        CurveGeometry result = evaluate(node);
        long cached = System.nanoTime();
        CurveGeometry repeat = evaluate(node);
        long finish = System.nanoTime();
        assertEquals(160 * 72, result.pointCount());
        assertArrayEquals(expected.positions.array(), result.positions.array(), 1e-5f);
        assertArrayEquals(result.positions.array(), repeat.positions.array());
        node.with(TubeToCurvesNode.UNIFORM, false);
        CurveGeometry compensated = evaluate(node);
        assertTrue(compensated.positions.at(1).distance(result.positions.at(1)) > 1e-5f);
        node.with(TubeToCurvesNode.UNIFORM, true);
        assertArrayEquals(result.positions.array(), evaluate(node).positions.array(), 1e-5f);
        node.with(TubeToCurvesNode.POLYGONAL, false);
        assertArrayEquals(original.positions.array(), evaluate(node).positions.array(), 1e-5f);
        double squared = 0;
        for (int p = 0; p < result.pointCount(); p++) {
            squared += original.positions.at(p).distanceSquared(result.positions.at(p));
        }
        double rms = Math.sqrt(squared / result.pointCount());
        assertTrue(rms > 0 && rms < 0.05);
        System.out.printf("Figure 3 polygonal cold %d ns, cached %d ns, paired RMS %.6f%n",
                cached - start, finish - cached, rms);
    }

    private static CurveGeometry evaluate(MapNodeContext node) {
        return CurveGeometry.of(node.eval().output(TubeToCurvesNode.CURVES, GeometryBundle.class));
    }
}
