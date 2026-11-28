package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.nodes.data.SceneModelNode;
import ixdar.nodegraph.nodes.quadlayout.QuadLayoutNode;
import ixdar.geometry.mesh.quadlayout.embedding.ArcNetwork;
import ixdar.geometry.mesh.quadlayout.embedding.NetworkContraction;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedArc;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;
import ixdar.geometry.mesh.quadlayout.gridmap.GlobalGridMap;
import ixdar.geometry.mesh.quadlayout.gridmap.GridMapAssembly;
import ixdar.geometry.mesh.quadlayout.gridmap.GridMapDofSystem;
import ixdar.geometry.mesh.quadlayout.gridmap.GridMapOptimizer;
import ixdar.geometry.mesh.quadlayout.gridmap.GridMapVerification;
import ixdar.geometry.mesh.quadlayout.gridmap.IntegerGridMap;
import ixdar.geometry.mesh.quadlayout.gridmap.LayoutPatchMaps;
import ixdar.geometry.mesh.quadlayout.gridmap.LayoutResolution;
import ixdar.geometry.mesh.quadlayout.gridmap.PatchRectangleMap;
import ixdar.geometry.mesh.quadlayout.seamless.SeamlessUv;

/**
 * The Newton relaxation on the torus layout must stay flip-free and land on the
 * same energy whether its per-triangle assembly runs on one worker or many.
 */
class GridMapOptimizerParallelTest {

    private static final int QUADS_ON_SHORTEST_ARC = 3;

    private static final double ENERGY_RELATIVE_TOLERANCE = 1.0e-8;

    private static final int ITERATION_SLACK = 3;

    private static final int LARGE_GRID_OFFSET = 1024;

    private static final double SUB_ULP_AT_OFFSET = 1.0e-15;

    @Test
    void multiThreadedRelaxationMatchesSingleThreaded() throws Exception {
        GridMapOptimizer single = relaxTorus(1);
        GridMapOptimizer multi = relaxTorus(0);
        assertEquals(0, single.flippedTriangleCount, "single-threaded run folded triangles");
        assertEquals(0, multi.flippedTriangleCount, "multi-threaded run folded triangles");
        assertTrue(single.energyAfter <= single.energyBefore,
                "the relaxation raised the energy");
        assertEquals(single.energyAfter, multi.energyAfter,
                ENERGY_RELATIVE_TOLERANCE * Math.abs(single.energyAfter),
                "single- and multi-threaded runs disagree on the relaxed energy");
        assertTrue(Math.abs(single.iterationCount - multi.iterationCount) <= ITERATION_SLACK,
                "iteration counts diverged: " + single.iterationCount + " vs "
                        + multi.iterationCount);
    }

    @Test
    void assemblyRecoversPatchCollapsedByGlobalOffsetRounding() throws Exception {
        GridMapDofSystem dofs = buildTorusDofs(true);
        GridMapOptimizer optimizer = new GridMapOptimizer(dofs, dofs.gridMap.seamless);
        optimizer.workerThreads = 1;
        optimizer.build();
        dofs.writeBack();
        GridMapVerification verification = new GridMapVerification(dofs.gridMap).build();
        assertEquals(0, optimizer.flippedTriangleCount,
                "boundary-damped recovery keeps every triangle flip-free");
        assertTrue(optimizer.energyAfter <= optimizer.energyBefore,
                "relaxation lowers energy after boundary-damped recovery");
        assertTrue(verification.verifiedTriangleCount > 0,
                "every patch triangle passes exact orientation verification");
    }

    @Test
    void stillThrowsOnGenuineFoldBeyondRounding() throws Exception {
        GridMapDofSystem dofs = buildTorusDofs(false);
        int freeA = -1;
        int freeB = -1;
        for (EmbeddedPatch patch : dofs.tmesh.patches) {
            if (!patch.alive || freeA >= 0) {
                continue;
            }
            PatchRectangleMap map = dofs.gridMap.patchMaps.mapByPatchId[patch.patchId];
            int[] slots = dofs.slotByPatchDense[patch.patchId];
            for (int[] triangle : map.triangles) {
                int s0 = slots[triangle[0]];
                int s1 = slots[triangle[1]];
                if (!dofs.system.frozen[s0 * GridMapOptimizer.SLOT_COORDINATES]
                        && !dofs.system.frozen[s1 * GridMapOptimizer.SLOT_COORDINATES]) {
                    freeA = s0;
                    freeB = s1;
                    break;
                }
            }
        }
        assertTrue(freeA >= 0 && freeB >= 0, "fixture has an edge between two free slots");
        int offsetA = freeA * GridMapOptimizer.SLOT_COORDINATES;
        int offsetB = freeB * GridMapOptimizer.SLOT_COORDINATES;
        double swapU = dofs.system.solution[offsetA];
        double swapV = dofs.system.solution[offsetA + 1];
        dofs.system.solution[offsetA] = dofs.system.solution[offsetB];
        dofs.system.solution[offsetA + 1] = dofs.system.solution[offsetB + 1];
        dofs.system.solution[offsetB] = swapU;
        dofs.system.solution[offsetB + 1] = swapV;

        GridMapOptimizer optimizer = new GridMapOptimizer(dofs, dofs.gridMap.seamless);
        optimizer.workerThreads = 1;
        IllegalStateException failure = assertThrows(IllegalStateException.class, optimizer::build);
        assertTrue(failure.getMessage().contains("folded triangles"),
                "genuine negative-area fold still fails the starting postcondition");
    }

    /**
     * Builds the torus layout up to the grid map and relaxes it. The full
     * {@link GlobalGridMap#build()} also runs the extraction stages, which fail on
     * this fixture before the optimizer's results can be read, so only the grid
     * coordinates the optimizer needs are filled in.
     *
     * @param workerThreads worker threads for the Newton assembly, {@code 0} for
     *                      the optimizer's default
     * @return the solved optimizer, for its result fields
     * @throws Exception when the seamless stage fails
     */
    private GridMapOptimizer relaxTorus(int workerThreads) throws Exception {
        GridMapDofSystem dofs = buildTorusDofs(false);
        GridMapOptimizer optimizer = new GridMapOptimizer(dofs, dofs.gridMap.seamless);
        if (workerThreads > 0) {
            optimizer.workerThreads = workerThreads;
        }
        return optimizer.build();
    }

    /**
     * Builds the torus grid-map DOF system, optionally squeezing one interior vertex near a
     * boundary edge and offsetting global coordinates so its boundary-adjacent triangle stays
     * positive locally while collapsing to zero area in float64 slot coordinates.
     *
     * @param collapseOneBoundaryTriangle whether to inject a global-offset ULP collapse
     * @return the built DOF system
     * @throws Exception when the seamless stage fails
     */
    private GridMapDofSystem buildTorusDofs(boolean collapseOneBoundaryTriangle) throws Exception {
        NodeGraphRuntime fixture = NodeGraphRuntime.executeResource("dsl/fixtures/torus_layout.dsl", Map.of());
        ArcNetwork fixtureNet = (ArcNetwork) fixture.lastOutput("net");
        NetworkContraction contraction = new NetworkContraction(fixtureNet);
        contraction.contract();
        contraction.conform();
        NodeGraphRuntime layout = new NodeGraphRuntime(QuadLayoutNode.overSceneModel());
        layout.graphInputs.put(SceneModelNode.BINDING, GeometryBundle.ofMesh(fixtureNet.topology.sourceMesh));
        SeamlessUv seamless = (SeamlessUv) layout.pull(QuadLayoutNode.sceneOutput(QuadLayoutNode.SEAMLESS));
        double targetEdgeLength = shortestArcLength(fixtureNet, seamless)
                / QUADS_ON_SHORTEST_ARC;
        LayoutPatchMaps patchMaps = new LayoutPatchMaps(fixtureNet, seamless,
                targetEdgeLength).build();
        IntegerGridMap frames = new IntegerGridMap(fixtureNet).build();
        if (collapseOneBoundaryTriangle) {
            for (int patchId = 0; patchId < frames.originUByPatchId.length; patchId++) {
                frames.originUByPatchId[patchId] += LARGE_GRID_OFFSET;
                frames.originVByPatchId[patchId] += LARGE_GRID_OFFSET;
            }
            boolean squeezed = false;
            for (EmbeddedPatch patch : fixtureNet.patches) {
                if (!patch.alive || squeezed) {
                    continue;
                }
                PatchRectangleMap map = patchMaps.mapByPatchId[patch.patchId];
                for (int[] triangle : map.triangles) {
                    for (int corner = 0; corner < triangle.length && !squeezed; corner++) {
                        int interior = triangle[corner];
                        int edgeA = triangle[(corner + 1) % triangle.length];
                        int edgeB = triangle[(corner + 2) % triangle.length];
                        if (!map.onBoundary[interior] && map.onBoundary[edgeA] && map.onBoundary[edgeB]
                                && map.rectangleU[edgeA] == 0.0 && map.rectangleU[edgeB] == 0.0) {
                            map.rectangleU[interior] = SUB_ULP_AT_OFFSET;
                            map.rectangleV[interior] = 0.5 * (map.rectangleV[edgeA] + map.rectangleV[edgeB]);
                            squeezed = true;
                        }
                    }
                }
            }
            assertTrue(squeezed, "torus has an interior vertex adjacent to the u=0 patch boundary");
            return new GridMapAssembly().assemble(patchMaps, frames, seamless).gridDofs;
        }
        GlobalGridMap gridMap = new GlobalGridMap(patchMaps, frames, seamless);
        gridMap.uvByPatchId = new double[fixtureNet.patches.size()][];
        double[] grid = new double[GlobalGridMap.GRID_COORDINATES];
        for (EmbeddedPatch patch : fixtureNet.patches) {
            if (!patch.alive) {
                continue;
            }
            PatchRectangleMap map = patchMaps.mapByPatchId[patch.patchId];
            double[] uv = new double[map.positions.length * GlobalGridMap.GRID_COORDINATES];
            for (int dense = 0; dense < map.positions.length; dense++) {
                frames.toGrid(patch.patchId, map.rectangleU[dense], map.rectangleV[dense], grid);
                uv[dense * GlobalGridMap.GRID_COORDINATES] = grid[0];
                uv[dense * GlobalGridMap.GRID_COORDINATES + 1] = grid[1];
            }
            gridMap.uvByPatchId[patch.patchId] = uv;
        }
        GridMapDofSystem dofs = new GridMapDofSystem(gridMap);
        dofs.seamCouplingPinned = false;
        dofs.nodeFreedomPinned = false;
        dofs.build();
        return dofs;
    }

    /**
     * The shortest live arc's parametric length, which sets a target edge length
     * no arc can round below one quad.
     *
     * @param tmesh    the conformed T-mesh
     * @param seamless the parametrization to measure in
     * @return the shortest arc's parametric length
     */
    private double shortestArcLength(ArcNetwork tmesh, SeamlessUv seamless) {
        LayoutResolution measured = new LayoutResolution(tmesh, seamless, 1.0).build();
        double shortest = Double.MAX_VALUE;
        for (EmbeddedArc arc : tmesh.arcs) {
            if (arc.alive) {
                shortest = Math.min(shortest, measured.parametricLengthByArc[arc.arcId]);
            }
        }
        return shortest;
    }
}
