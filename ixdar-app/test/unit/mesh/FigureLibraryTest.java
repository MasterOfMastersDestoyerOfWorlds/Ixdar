package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.modifier.TriangulateMeshNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

class FigureLibraryTest {
    private static final String PORT = "mesh";
    private static final float TIP = 0.128f;
    private static final float EXTENSION = 0.006f;
    private static final float RETRACTION = 0.003f;
    private static final float EPSILON = 1e-6f;
    private static final int QUADS = 4;
    private static final int SAMPLES = 9;

    @Test
    void keepsTheTriangleAndTakesTheShorterDiagonal() {
        var input = new HalfEdgeMesh();
        int a = input.addVertex(0, 0, 0);
        int b = input.addVertex(2, 0, 0);
        int c = input.addVertex(3, 1, 0);
        int d = input.addVertex(0, 1, 0);
        int e = input.addVertex(1, -1, 0);
        input.addFace(a, b, c, d);
        input.addFace(b, a, e);
        var result = new MapNodeContext(new TriangulateMeshNode())
                .with(TriangulateMeshNode.GEOMETRY, GeometryBundle.ofMesh(input))
                .eval().output(TriangulateMeshNode.RESULT, GeometryBundle.class).mesh();
        assertEquals(input.vertexCount(), result.vertexCount());
        assertEquals(3, result.faceCount());
        assertTrue(result.edgeBetween(b, d) >= 0);
        assertTrue(result.edgeBetween(a, c) < 0);
        for (int index = 0; index < result.faceCount(); index++) {
            assertTrue(result.faceNormal(result.faceIdAt(index)).z > 0);
        }
        assertEquals(0, new MapNodeContext(new TriangulateMeshNode())
                .with(TriangulateMeshNode.GEOMETRY, GeometryBundle.empty())
                .eval().output(TriangulateMeshNode.RESULT, GeometryBundle.class).mesh().faceCount());
    }

    @Test
    void changesBothSidesOfTheWaistEquallyAndKeepsNeutralAtRest() throws Exception {
        var graph = NodeGraphRuntime.fromSource("""
                from lib.figure import *
                grid = mesh_grid(u_tiles=2, v_tiles=2, u_tile_size=0.1, v_tile_size=0.1)
                rest = transform_geometry(geometry=grid.mesh, translation=<0,1.085,0>)
                neutral = torso_shape(source=rest.geometry)
                lean = torso_shape(source=rest.geometry, waist=-0.1)
                broad = torso_shape(source=rest.geometry, waist=0.1)
                """, Path.of("src/main/resources/dsl/torso_test.dsl").toAbsolutePath());
        var results = new ArrayList<Vector3f>();
        for (String name : new String[] {"rest", "neutral", "lean", "broad"}) {
            var bundle = (GeometryBundle) graph.executeGraphResult(name, name.equals("rest") ? "geometry" : PORT);
            var low = bundle.mesh().boundsMin(new Vector3f());
            var high = bundle.mesh().boundsMax(new Vector3f());
            assertEquals(-low.x, high.x, EPSILON);
            results.add(high);
        }
        assertEquals(results.get(0), results.get(1));
        assertTrue(results.get(2).x < results.get(0).x);
        assertTrue(results.get(3).x > results.get(0).x);
    }

    @Test
    void swapsFacesOnTheSameTriangulatedRestSurface() throws Exception {
        var graph = NodeGraphRuntime.fromSource("""
                from lib.figure import *
                from lib.face import *
                grid = mesh_grid(u_tiles=2, v_tiles=2, u_tile_size=0.1, v_tile_size=0.1)
                rest = transform_geometry(geometry=grid.mesh, translation=<0,1.643,0.128>)
                split = triangulate_mesh(geometry=rest.geometry)
                torso = torso_shape(source=split.geometry, waist=0.1, chest=0.1)
                first = angular_face(source=torso.mesh)
                second = broad_face(source=torso.mesh)
                """, Path.of("src/main/resources/dsl/figure_probe.dsl").toAbsolutePath());
        var first = ((GeometryBundle) graph.executeGraphResult("first", PORT)).mesh();
        var second = ((GeometryBundle) graph.executeGraphResult("second", PORT)).mesh();
        assertEquals(SAMPLES, first.vertexCount());
        assertEquals(2 * QUADS, first.faceCount());
        assertEquals(first.faceCount(), second.faceCount());
        int tips = 0;
        for (int index = 0; index < first.vertexCount(); index++) {
            var angular = first.vertexPosition(first.vertexIdAt(index));
            var broad = second.vertexPosition(second.vertexIdAt(index));
            if (angular.x == 0 && Math.abs(angular.z - TIP) < EXTENSION * 2) {
                assertEquals(TIP + EXTENSION, angular.z, EPSILON);
                assertEquals(TIP - RETRACTION, broad.z, EPSILON);
                tips++;
            } else {
                assertEquals(angular, broad);
            }
        }
        assertEquals(1, tips);
    }
}
