package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

class CurveReliefTest {
    static final String GEOMETRY = "geometry";
    static final String GUIDE = """
            stock = mesh_grid(u_tiles=16, v_tiles=16, u_tile_size=0.125, v_tile_size=0.125)
            guide = curve_through_points(points="-0.5,0,0; 0,0,0; 0.5,0,0")
            width = float_curve(points="0,0.5, 1,0.25")
            depth = float_curve(points="0,0.125, 1,-0.125")
            section = float_curve(points="0,0, 0.5,1, 1,0")
            """;

    @Test
    void previewIncludesBothStocks() throws Exception {
        var graph = NodeGraphRuntime.fromResource("dsl/fixtures/curve_relief.dsl");
        var left = (GeometryBundle) graph.executeGraphResult("left", GEOMETRY);
        var right = (GeometryBundle) graph.executeGraphResult("right", GEOMETRY);
        var preview = (GeometryBundle) graph.executeGraphResult("preview", GEOMETRY);
        assertTrue(left.mesh().faceCount() > 0 && right.mesh().faceCount() > 0);
        assertEquals(left.mesh().faceCount() + right.mesh().faceCount(), preview.mesh().faceCount());
    }

    @Test
    void independentHalfWidthsOnFlatAndCurvedStock() throws Exception {
        var graph = NodeGraphRuntime.fromSource(GUIDE + """
                result = stroke_sculpt(geometry=stock.mesh, curve=guide.geometry, width=width.closure, depth=depth.closure, profile=section.closure)
                ball = sphere(size=2.0, resolution=48)
                arc = curve_through_points(points="-0.6,0,0.8; 0,0,1; 0.6,0,0.8")
                carved = stroke_sculpt(geometry=ball.mesh, curve=arc.geometry, width=width.closure, depth=depth.closure, profile=section.closure)
                """);
        boolean bead = false;
        boolean gouge = false;
        boolean raised = false;
        boolean recessed = false;
        for (boolean plane : new boolean[] {true, false}) {
            var base = ((GeometryBundle) graph.executeGraphResult(plane ? "stock" : "ball", "mesh")).mesh();
            var result = ((GeometryBundle) graph.executeGraphResult(plane ? "result" : "carved", GEOMETRY)).mesh();
            assertEquals(base.vertexCount(), result.vertexCount());
            for (int vertex = 0; vertex < base.vertexCount(); vertex++) {
                Vector3f source = base.vertexPosition(base.vertexIdAt(vertex));
                Vector3f moved = result.vertexPosition(result.vertexIdAt(vertex));
                if (plane ? Math.abs(source.z) >= 0.5f : source.z < 0) {
                    assertEquals(0f, source.distance(moved));
                }
                if (!plane) {
                    bead |= source.x < 0 && moved.length() > source.length();
                    gouge |= source.x > 0 && moved.length() < source.length();
                } else if (Math.abs(source.x) == 0.5f) {
                    float radius = source.x < 0 ? 0.5f : 0.25f;
                    float expected = -source.x * 0.25f * Math.max(0, 1 - Math.abs(source.z) / radius);
                    assertEquals(expected, moved.y, 1e-6f);
                    raised |= moved.y > 0;
                    recessed |= moved.y < 0;
                }
            }
        }
        assertTrue(raised && recessed);
        assertTrue(bead && gouge);
    }
}
