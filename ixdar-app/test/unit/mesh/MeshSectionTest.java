package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.nodes.curve.MeshToCurveNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

class MeshSectionTest {
    private static final String CUBE = "cube(size=2)";

    @Test
    void cutClosedCube() throws Exception {
        CurveGeometry curves = cut(CUBE, "SECTION");
        assertEquals(1, curves.curveCount());
        assertTrue(curves.closed[0]);
    }

    @Test
    void stackAndMiss() throws Exception {
        CurveGeometry stack = cut(CUBE, "SECTION, origin=<0,-1,0>, count=3, spacing=1");
        assertEquals(3, stack.curveCount());
        assertEquals(4, stack.pointCount(0));
        assertEquals(4, stack.pointCount(2));
        assertNull(cut(CUBE, "SECTION, origin=<0,2,0>"));
    }

    @Test
    void obliqueThroughEdges() throws Exception {
        CurveGeometry diagonal = cut(CUBE, "SECTION, normal=<1,1,0>");
        assertEquals(1, diagonal.curveCount());
        assertTrue(diagonal.closed[0]);
        for (int index = 0; index < diagonal.pointCount(); index++) {
            assertEquals(0f, diagonal.positions.get(index, 0) + diagonal.positions.get(index, 1));
        }
    }

    @Test
    void sheet() throws Exception {
        CurveGeometry line = cut("mesh_grid(u_tiles=2,v_tiles=2)", "SECTION, normal=<1,0,0>");
        assertEquals(1, line.curveCount());
        assertEquals(false, line.closed[0]);
    }

    @Test
    void eachPlaneCutsBothSolids() throws Exception {
        Path fixture = Path.of("src/main/resources/dsl/fixtures/mesh_sections.dsl");
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(Files.readString(fixture), fixture);
        runtime.keepIntermediates = true;
        runtime.executeGraphResult(runtime.lastId(), NodeGraphRuntime.RESULT, Map.of());
        CurveGeometry sections = CurveGeometry.of((GeometryBundle) runtime.node("sections").getOutputsSnapshot().get(MeshToCurveNode.GEOMETRY_OUT.name));
        assertEquals(18, sections.curveCount());
        for (int curve = 0; curve < sections.curveCount(); curve++) {
            assertTrue(sections.closed[curve]);
            assertEquals((curve / 2) * 0.25f, sections.curveAttributes.get("level")[curve]);
        }
    }

    private static CurveGeometry cut(String shape, String options) throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource("body = " + shape
                + "\nlines = mesh_to_curve(geometry=body.mesh, source=" + options + ")\n");
        return CurveGeometry.of((GeometryBundle) runtime.executeGraphResult("lines", "geometry"));
    }
}
