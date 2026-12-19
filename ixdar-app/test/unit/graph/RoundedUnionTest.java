package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

class RoundedUnionTest {
    private static final String GEOMETRY = "geometry";
    private static final String WIDTH = "rounded.width";
    private static final String ROUNDED = "rounded";
    private static final String FUSED = "fused";
    private static final String FIXTURE = "dsl/fixtures/rounded_union.dsl";

    @Test
    void raisedLeafBlendsOnlyAtItsFoot() throws Exception {
        var runtime = NodeGraphRuntime.fromResource(FIXTURE);
        var exact = mesh(runtime, FUSED);
        var rounded = mesh(runtime, ROUNDED);
        assertTrue(rounded.vertexCount() > exact.vertexCount());
        assertEquals(0, rounded.boundaryEdgeCount());
        assertEquals(2, rounded.vertexCount() - rounded.edgeCount() + rounded.faceCount());
        var before = exact.packedPositions(null);
        var after = rounded.packedPositions(null);
        for (int vertex = 0; vertex < exact.vertexCount(); vertex++) {
            var position = before.at(vertex);
            if (position.z == 1f && Math.abs(position.x) < 1f) {
                continue;
            }
            boolean preserved = false;
            for (int index = 0; index < after.size(); index++) {
                preserved |= position.equals(after.at(index));
            }
            assertTrue(preserved, position.toString());
        }
    }

    @Test
    void zeroWidthAndEmptyMaskKeepExactUnion() throws Exception {
        var runtime = NodeGraphRuntime.fromResource(FIXTURE);
        var exact = mesh(runtime, FUSED);
        for (var setting : Map.<String, Object>of(WIDTH, 0f, "rounded.selection", false).entrySet()) {
            var result = ((GeometryBundle) runtime.executeGraphResult(ROUNDED, GEOMETRY,
                    Map.of(setting.getKey(), setting.getValue()))).mesh();
            assertEquals(exact.faceCount(), result.faceCount());
            assertEquals(exact.vertexCount(), result.vertexCount());
            var before = exact.packedPositions(null);
            var after = result.packedPositions(null);
            for (int vertex = 0; vertex < before.size(); vertex++) {
                assertEquals(before.at(vertex), after.at(vertex));
            }
        }
    }

    /**
     * Reads a mesh from the evaluated DSL graph.
     *
     * @param runtime fixture graph
     * @param node output to inspect
     * @return geometry topology
     * @throws Exception if evaluation fails
     */
    private static MeshTopology mesh(NodeGraphRuntime runtime, String node) throws Exception {
        return ((GeometryBundle) runtime.executeGraphResult(node, GEOMETRY)).mesh();
    }

    @Test
    void distantCornerStaysSharp() throws Exception {
        String source = """
                base = cube(size=2.0)
                other = transform_geometry(geometry=base.mesh, translation=<1.0, 1.0, 1.0>)
                fused = mesh_boolean(mesh_a=base.mesh, mesh_b=other.geometry, operation=UNION)
                rounded = bevel(geometry=fused.geometry, width=0.1, segments=4, angle=0, boolean_seam=true)
                """;
        var runtime = NodeGraphRuntime.fromSource(source);
        var result = mesh(runtime, ROUNDED);
        var narrow = ((GeometryBundle) runtime.executeGraphResult(ROUNDED, GEOMETRY,
                Map.of(WIDTH, 0.05f))).mesh().packedPositions(null);
        var original = mesh(runtime, FUSED).packedPositions(null);
        var positions = result.packedPositions(null);
        boolean wider = false;
        boolean found = false;
        for (int vertex = 0; vertex < result.vertexCount(); vertex++) {
            found |= positions.at(vertex).equals(-1f, -1f, -1f);
            float near = Float.POSITIVE_INFINITY;
            float far = Float.POSITIVE_INFINITY;
            for (int index = 0; index < original.size(); index++) {
                near = Math.min(near, original.at(index).distance(narrow.at(vertex)));
                far = Math.min(far, original.at(index).distance(positions.at(vertex)));
            }
            wider |= far > near;
        }
        assertTrue(found, "Distant base corner removed");
        assertTrue(wider, "Increasing width expands the blend");
        assertEquals(0, result.boundaryEdgeCount());
        assertEquals(2, result.vertexCount() - result.edgeCount() + result.faceCount());
    }
}
