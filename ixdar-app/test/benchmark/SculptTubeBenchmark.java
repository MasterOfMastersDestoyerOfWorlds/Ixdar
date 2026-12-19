package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

public final class SculptTubeBenchmark {
    @Test
    void varyingSectionPreservesTheGuideAndProducesCompleteFibers() throws Exception {
        Path path = Path.of("src/main/resources/dsl/fixtures/sculpted_lock.dsl");
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource(Files.readString(path), path);
        graph.keepIntermediates = true;
        graph.executeGraphResult(graph.lastId(), NodeGraphRuntime.RESULT, Map.of());
        var shaped = ((GeometryBundle) graph.node("lock").getOutputsSnapshot().get("geometry")).mesh();
        var round = ((GeometryBundle) graph.node("round_lock").getOutputsSnapshot().get("geometry")).mesh();
        assertEquals(108 * 20, shaped.vertexCount());
        assertEquals(107 * 20, shaped.faceCount());
        for (int i = 0; i < 108; i++) {
            int v = 20 * i;
            var center = round.vertexPosition(v).lerp(round.vertexPosition(v + 10), 0.5f);
            assertEquals(0, shaped.vertexPosition(v).lerp(shaped.vertexPosition(v + 10), 0.5f).distance(center), 1e-5);
        }
        float diameter = round.vertexPosition(0).distance(round.vertexPosition(10));
        var width = shaped.vertexPosition(0).sub(shaped.vertexPosition(10));
        var depth = shaped.vertexPosition(5).sub(shaped.vertexPosition(15));
        assertEquals(diameter, width.length(), 1e-5);
        assertEquals(0.53, width.cross(depth, new Vector3f()).length() / (diameter * diameter), 1e-4);
        assertEquals(0.28 * 0.53, Math.abs(width.dot(depth)) / (diameter * diameter), 1e-4);
        assertEquals(Math.cos(0.2), Math.abs(width.dot(round.vertexPosition(0).sub(round.vertexPosition(10))))
                / (diameter * diameter), 1e-4);
        var strands = CurveGeometry.of((GeometryBundle) graph.node("fibers").getOutputsSnapshot().get("curves"));
        assertEquals(320 * 108, strands.pointCount());
        for (float coordinate : strands.positions.array()) {
            assertTrue(Float.isFinite(coordinate));
        }
    }
}
