package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.fields.crossfield.CrossField;
import ixdar.geometry.mesh.data.fields.crossfield.NDirectionField;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Verifies KCP13 §6.1.3 barycentric 1-to-3 splitting of singular triangles: each singular
 * triangle receives its own centroid vertex with {@code |index4| == 1}, original vertices carry
 * zero index (no stacked cones and no phantom singularities), alignment edges survive on outer
 * edges only, and zero-singularity meshes are left unsplit.
 */
class BarycentricSingularitySplitTest {

    private static final String ICOSAHEDRON_SOURCE =
            "carrier = icosphere(radius=1.0, subdivisions=0)";

    private static final String SPHERE_SOURCE =
            "carrier = icosphere(radius=1.0, subdivisions=2)";

    private static final String TORUS_SOURCE =
            "carrier = torus(major_radius=1.0, minor_radius=0.35, major_segments=12,"
                    + " minor_segments=8, triangulate=true)";

    private static final double CURVATURE_BIAS = -1.0;

    private static final int SPHERE_FOUR_CHI = 8;

    private static final int DEGREE = 4;

    @Test
    void sharedVertexSingularTrianglesEachOwnAUnitCentroidCone() throws Exception {
        HalfEdgeMesh mesh = carrier(ICOSAHEDRON_SOURCE);
        NDirectionField solve = new NDirectionField();
        solve.curvatureBias = CURVATURE_BIAS;
        CrossField field = solve.build(mesh, SurfaceMetric.of(mesh));

        int singularFaces = countNonzero(solve.triangleIndex);
        assertTrue(singularFaces >= SPHERE_FOUR_CHI,
                "icosahedron has at least eight singular triangles");
        assertTrue(hasSharedSingularVertex(mesh, solve.triangleIndex),
                "icosahedron singular triangles share vertices before splitting");
        assertNotSame(mesh, field.mesh, "singular triangles trigger a barycentric split");
        assertEquals(mesh.vertexCount() + singularFaces, field.mesh.vertexCount(),
                "one centroid vertex per singular triangle");
        assertEquals(mesh.faceCount() + 2 * singularFaces, field.mesh.faceCount(),
                "two extra faces per 1-to-3 split");
        assertEquals(mesh.edgeCount() + 3 * singularFaces, field.mesh.edgeCount(),
                "three spoke edges per 1-to-3 split");

        int indexSum = 0;
        int coneCount = 0;
        for (int activeVertex = 0; activeVertex < field.mesh.vertexCount(); activeVertex++) {
            int index4 = field.singularityIndex4.get(activeVertex);
            indexSum += index4;
            if (activeVertex < mesh.vertexCount()) {
                assertEquals(0, index4,
                        "original vertex " + activeVertex + " carries no stacked or phantom cone");
            } else {
                assertEquals(1, Math.abs(index4),
                        "centroid vertex " + activeVertex + " has unit cone index");
                coneCount++;
            }
        }
        assertEquals(singularFaces, coneCount, "one-to-one with KCP13 singular triangles");
        assertEquals(SPHERE_FOUR_CHI, indexSum, "Poincare-Hopf sum equals 4*chi");
    }

    @Test
    void zeroSingularTrianglesLeavesInputMeshUntouched() throws Exception {
        HalfEdgeMesh mesh = carrier(TORUS_SOURCE);
        NDirectionField solve = new NDirectionField();
        solve.curvatureBias = CURVATURE_BIAS;
        CrossField field = solve.build(mesh, SurfaceMetric.of(mesh));

        assertEquals(0, countNonzero(solve.triangleIndex), "torus field has no singular triangle");
        assertSame(mesh, field.mesh, "no copy when nothing needs splitting");
        assertEquals(0, field.singularityCount(), "torus has zero vertex singularities");
    }

    @Test
    void alignmentEdgesSurviveOnOuterEdgesAndStayOffInteriorSpokes() throws Exception {
        HalfEdgeMesh mesh = carrier(SPHERE_SOURCE);
        boolean[] allAligned = new boolean[mesh.edgeIdBound()];
        for (int activeEdge = 0; activeEdge < mesh.edgeCount(); activeEdge++) {
            allAligned[mesh.edgeIdAt(activeEdge)] = true;
        }
        NDirectionField solve = new NDirectionField();
        solve.curvatureBias = CURVATURE_BIAS;
        solve.alignmentByEdgeId = allAligned;
        CrossField field = solve.build(mesh, SurfaceMetric.of(mesh));

        int singularFaces = countNonzero(solve.triangleIndex);
        assertTrue(singularFaces > 0, "sphere has singular triangles");
        int alignedCount = 0;
        int unalignedCount = 0;
        for (int activeEdge = 0; activeEdge < field.edgeCount; activeEdge++) {
            int edgeId = field.mesh.edgeIdAt(activeEdge);
            int halfEdge = field.mesh.edgeHalfEdge(edgeId);
            boolean touchesCentroid = field.mesh.halfEdgeVertex(halfEdge) >= mesh.vertexCount()
                    || field.mesh.halfEdgeEndVertex(halfEdge) >= mesh.vertexCount();
            boolean aligned = field.alignmentEdges.get(activeEdge);
            if (touchesCentroid) {
                assertFalse(aligned, "interior spoke edge " + edgeId + " is not an alignment edge");
                unalignedCount++;
            } else {
                assertTrue(aligned, "original outer edge " + edgeId + " keeps its alignment mark");
                alignedCount++;
            }
            assertEquals(aligned, solve.outputAlignmentByEdgeId[edgeId],
                    "outputAlignmentByEdgeId matches alignmentEdges");
        }
        assertEquals(mesh.edgeCount(), alignedCount, "every original edge kept alignment");
        assertEquals(3 * singularFaces, unalignedCount, "every new spoke is unaligned");
        assertEquals(DEGREE * (field.mesh.vertexCount() - field.mesh.edgeCount()
                + field.mesh.faceCount()), SPHERE_FOUR_CHI, "split preserves Euler characteristic");
    }

    private static int countNonzero(int[] indices) {
        int count = 0;
        for (int value : indices) {
            if (value != 0) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasSharedSingularVertex(HalfEdgeMesh mesh, int[] triangleIndex) {
        int[] touches = new int[mesh.vertexIdBound()];
        for (int activeFace = 0; activeFace < triangleIndex.length; activeFace++) {
            if (triangleIndex[activeFace] == 0) {
                continue;
            }
            int faceId = mesh.faceIdAt(activeFace);
            for (int corner = 0; corner < HalfEdgeMesh.TRIANGLE_CORNERS; corner++) {
                if (++touches[mesh.faceVertexAt(faceId, corner)] >= 2) {
                    return true;
                }
            }
        }
        return false;
    }

    private static HalfEdgeMesh carrier(String source) throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(source);
        GeometryBundle bundle = (GeometryBundle) runtime.executeGraphResult("carrier", "geometry");
        return (HalfEdgeMesh) bundle.mesh();
    }
}
