package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/** Winding invariants for surface construction on small synthetic inputs. */
class SurfaceWindingTest {
    private static final String MESH = "mesh";
    private static final String GEOMETRY = "geometry";

    private static MeshTopology mesh(String port, String source) throws Exception {
        var graph = NodeGraphRuntime.fromSource(source);
        var result = (GeometryBundle) graph.executeGraphResult(graph.lastId(), port);
        return result.mesh();
    }

    @Test
    void eachCreasedEdgeProducesTwoChildrenPerLevel() throws Exception {
        var graph = NodeGraphRuntime.fromSource("""
                base = cube()
                marked = mark_edges(geometry=base.mesh, label="crease", type="FLOAT", value_float=2.5)
                split = subdivision_surface(geometry=marked.geometry, levels=2)
                """);
        var result = (GeometryBundle) graph.executeGraphResult("split", GEOMETRY);
        float[] weights = EdgeMarks.floats(result, "crease");
        int creased = 0;
        for (float weight : weights) {
            if (weight == 0f) continue;
            assertEquals(0.5f, weight);
            creased++;
        }
        assertEquals(12 * 2 * 2, creased);
    }

    @Test
    void linearSplitKeepsConcaveChildrenInsideTheOutline() throws Exception {
        var sheet = mesh(GEOMETRY, """
                path = curve_through_points(points="0,0,0; 3,0,0; 0.4,0.4,0; 0,3,0", closed=true, resolution=1)
                sheet = fill_curve(curves=path.curve)
                split = subdivision_surface(geometry=sheet.mesh, smooth=false, levels=2)
                """);
        double area = 0;
        for (int i = 0; i < sheet.faceCount(); i++) {
            int face = sheet.faceIdAt(i);
            var origin = sheet.vertexPosition(sheet.faceVertexAt(face, 0));
            for (int k = 2; k < sheet.faceVertexCount(face); k++) {
                var b = sheet.vertexPosition(sheet.faceVertexAt(face, k - 1)).sub(origin);
                var c = sheet.vertexPosition(sheet.faceVertexAt(face, k)).sub(origin);
                double signed = b.cross(c).z / 2;
                assertTrue(signed > 0);
                area += signed;
            }
        }
        assertEquals(1.2, area, 16 * Math.ulp(1.2f));
    }

    @Test
    void impossibleOffsetsAndCapCrossingsFailExplicitly() {
        var offset = assertThrows(RuntimeException.class, () -> mesh(GEOMETRY, """
                axis = curve_bezier(resolution=1, start=<0,0,0>, end=<0,1,0>)
                tube = curve_to_mesh(curve=axis.curve, radius=0.1, resolution=8, fill_caps=false)
                result = solidify_mesh(geometry=tube.mesh, thickness=0.15)
                """));
        assertTrue(offset.toString().contains("collapses"), offset::toString);
        var cap = assertThrows(RuntimeException.class, () -> mesh(MESH, """
                path = curve_through_points(points="0,0,0; 1,0,0; 1,0.1,0", resolution=1)
                result = curve_to_mesh(curve=path.curve, radius=0.2, resolution=16, fill_caps=true)
                """));
        assertTrue(cap.toString().contains("crosses"), cap::toString);
    }

    @Test
    void thickeningANarrowRidgeKeepsTheBackFacingOut() throws Exception {
        var shell = mesh(GEOMETRY, """
                grid = mesh_grid(u_tiles=4, v_tiles=1, u_total_size=0.08, v_total_size=1)
                p = input_position(geometry=grid.mesh)
                xyz = separate_xyz(vector=p.position)
                dist = float_math(operation=ABSOLUTE, a=xyz.x)
                move = combine_xyz(x=0, y=0 - dist.result, z=0)
                ridge = set_position(geometry=grid.mesh, offset=move.vector)
                shell = solidify_mesh(geometry=ridge.geometry, thickness=0.05)
                """);
        var audit = new MeshTopologyAnalysis();
        audit.analyze(shell);
        assertEquals(0, shell.boundaryEdgeCount());
        assertEquals(0, audit.foldedFaceCount(), audit::toText);
        for (int i = 0; i < shell.vertexCount() / 2; i++) {
            assertEquals(0.05f, shell.vertexPosition(i).distance(shell.vertexPosition(i + shell.vertexCount() / 2)),
                    Math.ulp(1f));
        }
    }

    @Test
    void endCapDoesNotCutThroughAdjacentRing() throws Exception {
        var tube = mesh(MESH, """
                path = curve_bezier(resolution=16, start=<0,0,0>, handle_start=<1,-1,0>, handle_end=<2,-0.5,0>, end=<2,0,0>)
                tube = curve_to_mesh(curve=path.curve, resolution=16, radius=0.43, fill_caps=true)
                """);
        var audit = new MeshTopologyAnalysis();
        audit.analyze(tube);
        assertEquals(0, tube.boundaryEdgeCount());
        assertEquals(0, audit.foldedFaceCount(), audit::toText);
        int end = tube.vertexCount() - 2 - 16;
        var center = tube.vertexPosition(tube.vertexCount() - 1);
        var normal = tube.vertexPosition(end).sub(center).cross(tube.vertexPosition(end + 1).sub(center));
        for (int i = end - 16; i < end; i++) {
            assertTrue(tube.vertexPosition(i).sub(center).dot(normal) < 0);
        }
    }
}
