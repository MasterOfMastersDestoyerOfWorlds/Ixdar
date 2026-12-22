package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshAppend;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.quadlayout.QuadLayout;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.data.SceneModelNode;
import ixdar.nodegraph.nodes.primitives.IcosphereMeshNode;
import ixdar.nodegraph.nodes.primitives.TorusMeshNode;
import ixdar.nodegraph.nodes.quadlayout.QuadLayoutNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/** A regular torus needs a closed grid even when the motorcycle graph has no nodes. */
class PeriodicLayoutTest {

    /** Check the standalone torus and its contribution alongside a traced sphere. */
    @Test
    void periodicComponentWrapsAloneAndInMixedBundle() throws Exception {
        GeometryBundle torus = new MapNodeContext(new TorusMeshNode())
                .with(TorusMeshNode.MAJOR_SEGMENTS, 32)
                .with(TorusMeshNode.MINOR_SEGMENTS, 12)
                .with(TorusMeshNode.TRIANGULATE, true).eval()
                .output(TorusMeshNode.MESH, GeometryBundle.class);
        GeometryBundle sphere = new MapNodeContext(new IcosphereMeshNode())
                .with(IcosphereMeshNode.SUBDIVISIONS, 3).eval()
                .output(IcosphereMeshNode.MESH, GeometryBundle.class);
        GeometryBundle joined = GeometryBundle.ofMesh(MeshAppend.join(sphere.mesh(), torus.mesh()));
        for (GeometryBundle input : new GeometryBundle[] { torus, joined }) {
            NodeGraphRuntime graph = new NodeGraphRuntime(QuadLayoutNode.overSceneModel());
            graph.graphInputs.put(SceneModelNode.BINDING, input);
            QuadLayout result = (QuadLayout) graph.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.LAYOUT));
            assertEquals(input == torus, result.motorcycle.nodes.isEmpty());
            assertEquals(1, result.globalGrid.patchMaps.periodicGrids.size());
            HalfEdgeMesh mesh = (HalfEdgeMesh) result.quads.mesh();
            assertTrue(mesh.faceCount() > 0);
            assertEquals(input == torus ? 0 : 2, mesh.vertexCount() - mesh.edgeCount() + mesh.faceCount());
            assertEquals(mesh.faceCount(), result.patchSurfaces.mesh().faceCount());
            assertEquals(mesh.faceCount(), result.patchCoons.mesh().faceCount());
            if (input == torus) {
                for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
                    assertEquals(4, mesh.vertexFaceCount(vertex));
                }
            }
            for (int edge = 0; edge < mesh.edgeCount(); edge++) {
                assertTrue(!mesh.isBoundaryEdge(mesh.edgeIdAt(edge)));
            }
        }
    }
}
