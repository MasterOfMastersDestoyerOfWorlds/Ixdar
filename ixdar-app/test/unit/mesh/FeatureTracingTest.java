package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.fields.crossfield.CrossField;
import ixdar.geometry.mesh.data.fields.crossfield.NDirectionField;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.ChartAtlas;
import ixdar.geometry.mesh.quadlayout.embedding.ArcNetwork;
import ixdar.geometry.mesh.quadlayout.embedding.LayoutEmbedding;
import ixdar.geometry.mesh.quadlayout.quantization.QuantizedMeshGrid;
import ixdar.geometry.mesh.quadlayout.motorcycle.FeatureSeedPlacement;
import ixdar.geometry.mesh.quadlayout.motorcycle.MotorcycleGraph;
import ixdar.geometry.mesh.quadlayout.seamless.SeamlessDofSystem;
import ixdar.geometry.mesh.quadlayout.seamless.SeamlessParameterization;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.field.IntField;

/**
 * PATCH-129: creases become lines of the motorcycle graph (LCK21a §4.4). Cones sit on crease
 * corners, every crease edge is pinned to an iso-line (BZK09 §5.2), and traces start at the feature
 * points (LCKB19 Definition 4.2) so they run along every crease.
 */
class FeatureTracingTest {

    private static final int CELLS = 4;

    private static final int CUBE_EDGES = 12;

    private static final int CUBE_CORNERS = 8;

    private static final double CURVATURE_BIAS = -1.0;

    private static final float ALPHA_RADIANS = (float) Math.toRadians(MotorcycleGraph.DEFAULT_ALPHA_DEGREES);

    /**
     * A cube with its twelve edges as creases gets its eight cones on the corners, every crease edge
     * pinned whether or not the cut runs along it, and one trace along each cube edge.
     */
    @Test
    void everyEdgeOfACubeIsPinnedAndTraced() {
        Map<List<Integer>, Integer> vertexByCell = new LinkedHashMap<>();
        List<Integer> corners = new ArrayList<>();
        for (int axis = 0; axis < 3; axis++) {
            for (int side = 0; side <= CELLS; side += CELLS) {
                for (int cell = 0; cell < CELLS * CELLS; cell++) {
                    int[] quad = new int[4];
                    for (int corner = 0; corner < 4; corner++) {
                        Integer[] at = new Integer[3];
                        at[axis] = side;
                        at[(axis + 1) % 3] = cell % CELLS + (corner == 1 || corner == 2 ? 1 : 0);
                        at[(axis + 2) % 3] = cell / CELLS + (corner >= 2 ? 1 : 0);
                        quad[side == 0 ? 3 - corner : corner] = vertexByCell.computeIfAbsent(List.of(at),
                                key -> vertexByCell.size());
                    }
                    corners.addAll(List.of(quad[0], quad[1], quad[2], quad[0], quad[2], quad[3]));
                }
            }
        }
        PackedPoints positions = new PackedPoints(vertexByCell.size());
        vertexByCell.forEach((at, vertex) -> positions.set(vertex, at.get(0), at.get(1), at.get(2)));
        HalfEdgeMesh cube = HalfEdgeMeshOps.buildFromIndexedMesh(positions,
                corners.stream().mapToInt(Integer::intValue).toArray());
        cube.computeNormals();
        NDirectionField solve = new NDirectionField();
        solve.curvatureBias = CURVATURE_BIAS;
        solve.alignmentByEdgeId = new boolean[cube.edgeIdBound()];
        for (int edge = 0; edge < cube.edgeCount(); edge++) {
            int halfEdge = cube.edgeHalfEdge(cube.edgeIdAt(edge));
            Vector3f middle = cube.vertexPosition(cube.halfEdgeVertex(halfEdge))
                    .add(cube.vertexPosition(cube.halfEdgeEndVertex(halfEdge))).mul(0.5f);
            int rims = 0;
            for (int axis = 0; axis < 3; axis++) {
                rims += middle.get(axis) % CELLS == 0f ? 1 : 0;
            }
            solve.alignmentByEdgeId[cube.edgeIdAt(edge)] = rims == 2;
        }

        CrossField field = solve.build(cube, SurfaceMetric.of(cube));
        HalfEdgeMesh mesh = field.mesh;
        int cones = 0;
        for (int vertex = 0; vertex < field.singularityIndex4.length(); vertex++) {
            if (field.singularityIndex4.get(vertex) != 0) {
                int vertexId = mesh.vertexIdAt(vertex);
                cones++;
                assertEquals(1, field.singularityIndex4.get(vertex), "index of the cone at " + vertexId);
                Vector3f at = mesh.vertexPosition(vertexId);
                assertEquals(0f, at.x % CELLS + at.y % CELLS + at.z % CELLS, "the cone sits on a corner");
            }
        }
        assertEquals(CUBE_CORNERS, cones, "one cone per corner");

        SeamlessParameterization seamless = new SeamlessParameterization();
        seamless.build(field);
        int onCut = 0;
        for (int edge = 0; edge < field.edgeCount; edge++) {
            if (field.alignmentEdges.get(edge)) {
                assertNotEquals(SeamlessDofSystem.NOT_ALIGNMENT, seamless.dofSystem.alignmentEdgeIsoAxis[edge],
                        "crease edge " + edge + " is pinned");
                onCut += seamless.uv.cutGraph.isCutEdge[edge] ? 1 : 0;
            }
        }
        assertTrue(onCut > 0, "the cut joining the corners runs along some creases");

        MotorcycleGraph graph = new MotorcycleGraph(mesh, seamless.uv, seamless.uv.cutGraph.atlas,
                field.singularityIndex4, field.alignmentEdges, ALPHA_RADIANS).build();
        assertEquals(CUBE_EDGES, graph.traces.stream().filter(trace -> trace.featureTrace).count(),
                "one trace per cube edge");

        new QuantizedMeshGrid(graph.network, (float) ALPHA_RADIANS).build();
        ArcNetwork embedded = new LayoutEmbedding().build(graph.network, seamless.uv);
        assertEquals(CUBE_EDGES, embedded.arcs.stream().filter(arc -> arc.feature).count());
        assertEquals(CUBE_CORNERS, embedded.nodes.stream().filter(node -> node.critical).count());
        embedded.requireArrangementMatchesPatches("ordered cube creases");
    }

    /**
     * An L-shaped crease on a flat grid seeds its two ends and its bend, not the vertex it passes
     * straight through, and one trace runs along each leg.
     */
    @Test
    void anOpenCreaseSeedsItsEndsAndItsBend() {
        int stride = CELLS + 1;
        PackedPoints positions = new PackedPoints(stride * stride);
        for (int vertex = 0; vertex < stride * stride; vertex++) {
            positions.set(vertex, vertex % stride, vertex / stride, 0f);
        }
        int[] corners = new int[CELLS * CELLS * 6];
        int cursor = 0;
        for (int cell = 0; cell < CELLS * CELLS; cell++) {
            int low = cell % CELLS + cell / CELLS * stride;
            for (int vertex : new int[] {low, low + 1, low + stride + 1, low, low + stride + 1, low + stride}) {
                corners[cursor++] = vertex;
            }
        }
        HalfEdgeMesh grid = HalfEdgeMeshOps.buildFromIndexedMesh(positions, corners);
        double[] cornerU = new double[corners.length];
        double[] cornerV = new double[corners.length];
        for (int face = 0; face < grid.faceCount(); face++) {
            for (int corner = 0; corner < 3; corner++) {
                Vector3f at = grid.vertexPosition(grid.faceVertexAt(grid.faceIdAt(face), corner));
                cornerU[grid.faceIdAt(face) * 3 + corner] = at.x;
                cornerV[grid.faceIdAt(face) * 3 + corner] = at.y;
            }
        }
        int start = 1 + stride;
        int bend = start + 2;
        int end = bend + stride;
        boolean[] crease = new boolean[grid.edgeCount()];
        for (int[] edge : new int[][] {{start, start + 1}, {start + 1, bend}, {bend, end}}) {
            crease[grid.activeEdgeIndexOf(grid.edgeBetween(edge[0], edge[1]))] = true;
        }
        ChartAtlas atlas = new ChartAtlas(grid.faceCount(), grid.faceCount(), grid.edgeCount(), false);
        for (int edge = 0; edge < grid.edgeCount(); edge++) {
            HalfEdgeMesh.EdgeFaceIds sides = grid.edgeFaceIds(edge);
            atlas.chartA[edge] = sides.faceA < 0 ? ChartAtlas.NONE : grid.activeFaceIndexOf(sides.faceA);
            atlas.chartB[edge] = sides.faceB < 0 ? ChartAtlas.NONE : grid.activeFaceIndexOf(sides.faceB);
            atlas.quarterTurns[edge] = 0;
        }
        MotorcycleGraph graph = new MotorcycleGraph(grid, new CornerUvField(cornerU, cornerV), atlas,
                IntField.constant(0, grid.vertexCount()), new BoolField(crease), ALPHA_RADIANS);

        assertEquals(Set.of(start, bend, end), new FeatureSeedPlacement(graph).build(), "the feature points");
        graph.build();
        assertEquals(2, graph.traces.stream().filter(trace -> trace.featureTrace).count(), "one trace per leg");
    }
}
