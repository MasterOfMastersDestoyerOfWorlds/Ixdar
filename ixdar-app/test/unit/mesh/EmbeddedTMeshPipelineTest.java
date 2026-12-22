package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.nodes.data.SceneModelNode;
import ixdar.nodegraph.nodes.quadlayout.QuadLayoutNode;
import ixdar.geometry.mesh.quadlayout.embedding.ArcNetwork;
import ixdar.geometry.mesh.quadlayout.embedding.NetworkContraction;
import ixdar.geometry.mesh.quadlayout.embedding.OrderedCrossings;
import ixdar.geometry.mesh.quadlayout.embedding.SnappingCarve;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedNode;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;
import ixdar.geometry.mesh.quadlayout.seamless.SeamlessUv;

/**
 * Drives the real pipeline into the embedded T-mesh by pulling {@link QuadLayoutNode} through the
 * carve, whose build validates the cell decomposition against the surface's Euler characteristic.
 *
 * <p>It stops before contraction. The default mesh is small; point it at a paper benchmark with
 * {@code -DtmeshPipeline.off=test/resources/quadlayout/figure_8/fertility_in_tri.off}.
 */
class EmbeddedTMeshPipelineTest {

    private static final String OFF_PROPERTY = "tmeshPipeline.off";
    private static final String DEFAULT_OFF =
            "test/resources/quadlayout/figure_7/sphere_base_in_tri.off";
    private static final double ALPHA_RADIANS = Math.toRadians(15.0);

    private static final double DEGENERATE_UV_AREA_FRACTION = 1.0e-6;

    private static final double VARIABLES_PER_TRACE_BOUND = 1.5;

    /** Exercise ordered contraction even on a mesh small enough for the ordinary carve. */
    @Test
    void orderedContractionKeepsCriticalVerticesAndPatchCoverage() throws Exception {
        HalfEdgeMesh mesh = loadMesh(DEFAULT_OFF);
        NodeGraphRuntime layout = layoutOver(mesh);
        ArcNetwork skeleton = (ArcNetwork) layout.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.SKELETON));
        SeamlessUv uv = (SeamlessUv) layout.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.SEAMLESS));
        int zeros = countZeroArcs(skeleton);
        assertTrue(zeros > 0);
        SnappingCarve carve = new SnappingCarve(skeleton.copyArrangement(), uv).placeNodes().sliceArcs();
        ArcNetwork reduced = new OrderedCrossings().embed(carve);
        assertEquals(zeros, countZeroArcs(skeleton));
        assertEquals(0, countZeroArcs(reduced));
        assertTrue(reduced.arcs.size() <= skeleton.arcs.size() - zeros);
        assertEquals(skeleton.nodes.stream().filter(node -> node.critical).count(),
                reduced.nodes.stream().filter(node -> node.critical).count());
        for (EmbeddedNode node : reduced.nodes) {
            if (node.critical) {
                assertEquals(carve.vertexIdByNode[node.sourceNodeId], node.copyVertex);
            }
        }
        ArcNetwork contracted = new NetworkContraction(reduced).contract();
        contracted.requireArrangementMatchesPatches("ordered contraction regression");
        assertEquals(2, contracted.nodes.size() - contracted.arcs.size() + contracted.patches.size());
    }

    @Test
    void pipelineAssemblesAValidatedTMesh() throws Exception {
        String offPath = System.getProperty(OFF_PROPERTY, DEFAULT_OFF);
        HalfEdgeMesh mesh = loadMesh(offPath);

        NodeGraphRuntime layout = layoutOver(mesh);
        ArcNetwork tmesh = (ArcNetwork) layout.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.EMBEDDED));
        ArcNetwork arrangement = (ArcNetwork) layout.pull(
                QuadLayoutNode.sceneOutput(QuadLayoutNode.MOTORCYCLE));

        System.out.printf(
                "[tmesh-pipeline] %s | nodes=%d arcs=%d (zero=%d) patches=%d | euler=%d%n",
                offPath, tmesh.nodes.size(), tmesh.arcs.size(), countZeroArcs(tmesh),
                tmesh.patches.size(), tmesh.expectedEulerCharacteristic);

        assertEquals(0, countZeroArcs(tmesh));
        assertTrue(tmesh.patches.size() <= arrangement.patches.size());
        tmesh.requireArrangementMatchesPatches("production embedding");
        assertTrue(tmesh.arcs.size() > 0, "the layout should have arcs");
        assertTrue(tmesh.nodes.size() > 0, "the layout should have nodes");
    }

    /**
     * The mesh-agnostic structural invariants of LCK21a's Table-1 parity harness: a rectangular
     * cell complex, no truncated trace, no separation cut, no degenerate UV triangle, bounded
     * variables.
     *
     * @throws Exception propagated from mesh loading or the pipeline
     */
    @Test
    void pipelineHoldsTheLyonInvariants() throws Exception {
        String offPath = System.getProperty(OFF_PROPERTY, DEFAULT_OFF);
        HalfEdgeMesh mesh = loadMesh(offPath);
        int meshEuler = mesh.vertexCount() - mesh.edgeCount() + mesh.faceCount();

        NodeGraphRuntime layout = layoutOver(mesh);
        layout.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.EMBEDDED));
        ArcNetwork graph = (ArcNetwork) layout.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.MOTORCYCLE));

        int arrangementEuler = graph.nodes.size() - graph.arcs.size() + graph.patches.size();
        assertEquals(meshEuler, arrangementEuler, "the arrangement is a cell complex");

        for (EmbeddedPatch patch : graph.patches) {
            assertTrue(patch.validRectangle, "patch " + patch.patchId + " is a valid rectangle");
        }
        for (EmbeddedNode node : graph.nodes) {
            assertFalse(node.truncated,
                    "node " + node.nodeId + " is a truncated trace");
        }
        assertEquals(0, layout.pull("layout/motorcycle.orphaned_traces"),
                "no motorcycle left alive at the queue end");
        assertEquals(0, layout.pull("layout/motorcycle.repeated_chain_nodes"),
                "no arc chain repeats a node");

        assertEquals(0, layout.pull("layout/quantize.separation_cuts"),
                "Lemma 1 suffices: the quantization needs no separation cuts");
        assertEquals(false, layout.pull("layout/quantize.separation_violated"),
                "no singularity separation is violated");
        int variables = (Integer) layout.pull("layout/quantize.variables");
        assertTrue(variables <= VARIABLES_PER_TRACE_BOUND * graph.traces.size(),
                "variables=" + variables + " stays within 1.5x traces");

        SeamlessUv seamless = (SeamlessUv) layout.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.SEAMLESS));
        HalfEdgeMesh paramMesh = graph.sourceMesh;
        double meanAbsArea = 0.0;
        for (int activeFace = 0; activeFace < paramMesh.faceCount(); activeFace++) {
            meanAbsArea += Math.abs(seamless.uvSignedArea(paramMesh.faceIdAt(activeFace)));
        }
        meanAbsArea /= paramMesh.faceCount();
        int degenerate = 0;
        for (int activeFace = 0; activeFace < paramMesh.faceCount(); activeFace++) {
            if (Math.abs(seamless.uvSignedArea(paramMesh.faceIdAt(activeFace)))
                    < DEGENERATE_UV_AREA_FRACTION * meanAbsArea) {
                degenerate++;
            }
        }
        assertEquals(0, degenerate, "no degenerate UV triangle");
    }

    /**
     * The quad-layout graph over a mesh at the test's alpha, nothing evaluated yet.
     *
     * @param mesh the input mesh
     * @return the runtime to pull stage outputs from
     */
    private static NodeGraphRuntime layoutOver(HalfEdgeMesh mesh) {
        NodeGraphRuntime layout = new NodeGraphRuntime(QuadLayoutNode.overSceneModel());
        layout.graphInputs.put(SceneModelNode.BINDING, GeometryBundle.ofMesh(mesh));
        layout.setOverride(QuadLayoutNode.ALPHA_DEGREES_OVERRIDE, (float) Math.toDegrees(ALPHA_RADIANS));
        return layout;
    }

    /**
     * Loads a mesh from an OFF/OBJ file into a half-edge mesh.
     *
     * @param offPath path to the mesh file
     * @return the loaded half-edge mesh
     * @throws Exception propagated from the loader
     */
    private HalfEdgeMesh loadMesh(String offPath) throws Exception {
        HalfEdgeMesh mesh = (HalfEdgeMesh) MeshLoader.load(offPath);
        mesh.computeNormals();
        return mesh;
    }

    /**
     * The number of live zero-length arcs in a T-mesh.
     *
     * @param tmesh T-mesh to scan
     * @return count of live arcs whose quantized length is zero
     */
    private int countZeroArcs(ArcNetwork tmesh) {
        int zero = 0;
        for (int arcId = 0; arcId < tmesh.arcs.size(); arcId++) {
            if (tmesh.arcs.get(arcId).alive && tmesh.arcs.get(arcId).quantizedLength == 0) {
                zero++;
            }
        }
        return zero;
    }
}
