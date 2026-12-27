package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/** Vary each flight dimension and check the repeated treads and paired railing bays. */
class PenroseStairsTest {
    private static final float EPSILON = 0.00002f;

    @Test
    void flightDimensions() throws Exception {
        for (String variation : new String[] {"", "rise=0.4", "run=0.6", "width=7"}) {
            float rise = variation.startsWith("rise") ? 0.4f : 0.300618f;
            float run = variation.startsWith("run") ? 0.6f : 0.476f;
            float width = variation.startsWith("width") ? 7 : 5.77f;
            String source = "from _stairs import descent\nflight = descent(" + variation + ")\n";
            NodeGraphRuntime graph = NodeGraphRuntime.fromSource(source, Path.of("src/main/resources/dsl/penrose/penrose_castle.dsl"));
            GeometryBundle result = (GeometryBundle) graph.executeGraphResult(graph.lastId(), "geometry");
            var mesh = result.mesh();
            var materials = MaterialSet.materialsOf(result);
            var faces = MaterialSet.faceMaterialOf(result);
            String[] rail = {"wall", "ink", "slate", "sand"};
            for (int side = 0; side < 8; side++) {
                for (int face = 0; face < 48; face++) {
                    int id = 12 * 12 + side * 60 + face;
                    assertEquals(rail[face / 12], materials[faces.get(id)].name, "rail face " + id);
                }
            }
            int ends = 12 * 16;
            int baySize = (mesh.vertexCount() - ends) / 4;
            for (int step = 0; step < 12; step++) {
                var block = mesh.vertexPosition(step * 16);
                var slab = mesh.vertexPosition(step * 16 + 8);
                assertEquals(step * run, block.x, EPSILON);
                assertEquals(-width / 2, block.z, EPSILON);
                assertEquals(-step * rise - 0.11075f, slab.y, EPSILON);
            }
            for (int bay = 0; bay < 4; bay++) {
                var left = mesh.vertexPosition(ends + bay * baySize);
                var right = mesh.vertexPosition(ends + bay * baySize + baySize / 2);
                assertEquals(width - 0.13f, right.z - left.z, EPSILON);
                assertEquals(3 * bay * run, left.x - mesh.vertexPosition(ends).x, EPSILON);
                assertEquals(-3 * bay * rise, left.y - mesh.vertexPosition(ends).y, EPSILON);
            }
        }
    }
}
