package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.fields.crossfield.CrossField;
import ixdar.geometry.mesh.data.fields.crossfield.NDirectionField;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.seamless.SeamlessDofSystem;
import ixdar.geometry.mesh.quadlayout.seamless.SeamlessParameterization;

/**
 * PATCH-129: the II.140 breastplate's rim crease turns back on itself, leaving a 17 degree wedge of
 * two triangles between two creases. The field runs along both and turns a quarter between them
 * (BZK09 §5.2, MPZ14 supplement §3), so the wedge has a seamless map.
 */
class FeatureFieldAlignmentTest {

    private static final double[] SPOKE_DEGREES = {0.0, 8.0, 17.0, 60.0, 105.0, 150.0, 195.0, 240.0, 285.0, 330.0};

    private static final int SPOKES = SPOKE_DEGREES.length;

    private static final int FIRST_CREASE = 1;

    private static final int SECOND_CREASE = 3;

    private static final double CURVATURE_BIAS = -1.0;

    private static final double ALONG_TOLERANCE = 1e-3;

    /**
     * On a flat disc of two rings round vertex 0 whose only creases are the spokes at 0 and 17
     * degrees, the field runs along each in both its faces, and each is pinned to its own axis.
     */
    @Test
    void aNarrowWedgeBetweenTwoCreasesIsAlignedAndMapped() {
        PackedPoints positions = new PackedPoints(1 + 2 * SPOKES);
        int[] corners = new int[SPOKES * 9];
        int cursor = 0;
        for (int spoke = 0; spoke < SPOKES; spoke++) {
            double angle = Math.toRadians(SPOKE_DEGREES[spoke]);
            int inner = 1 + spoke;
            int nextInner = 1 + (spoke + 1) % SPOKES;
            positions.set(inner, (float) Math.cos(angle), (float) Math.sin(angle), 0f);
            positions.set(inner + SPOKES, 2f * (float) Math.cos(angle), 2f * (float) Math.sin(angle), 0f);
            for (int vertex : new int[] {0, inner, nextInner, inner, inner + SPOKES, nextInner + SPOKES,
                    inner, nextInner + SPOKES, nextInner}) {
                corners[cursor++] = vertex;
            }
        }
        HalfEdgeMesh disc = HalfEdgeMeshOps.buildFromIndexedMesh(positions, corners);
        disc.computeNormals();
        NDirectionField solve = new NDirectionField();
        solve.curvatureBias = CURVATURE_BIAS;
        solve.alignmentByEdgeId = new boolean[disc.edgeIdBound()];
        solve.alignmentByEdgeId[disc.edgeBetween(0, FIRST_CREASE)] = true;
        solve.alignmentByEdgeId[disc.edgeBetween(0, SECOND_CREASE)] = true;

        CrossField field = solve.build(disc, SurfaceMetric.of(disc));
        HalfEdgeMesh mesh = field.mesh;
        for (int rim : new int[] {FIRST_CREASE, SECOND_CREASE}) {
            int canonical = mesh.edgeHalfEdge(mesh.edgeBetween(0, rim));
            Vector3f along = mesh.vertexPosition(rim, new Vector3f());
            for (int halfEdge : new int[] {canonical, mesh.halfEdgeTwin(canonical)}) {
                int activeFace = field.faceIdToActive[mesh.halfEdgeFace(halfEdge)];
                double angle = Math.atan2(along.dot(field.faceY[activeFace]), along.dot(field.faceX[activeFace]));
                assertEquals(0.0, Math.IEEEremainder(angle - field.theta[activeFace], Math.PI / 2.0),
                        ALONG_TOLERANCE, "field along the crease to vertex " + rim + " in face " + activeFace);
            }
        }

        SeamlessParameterization seamless = new SeamlessParameterization();
        seamless.build(field);
        int[] isoAxis = seamless.dofSystem.alignmentEdgeIsoAxis;
        int first = isoAxis[field.edgeIdToActive[mesh.edgeBetween(0, FIRST_CREASE)]];
        int second = isoAxis[field.edgeIdToActive[mesh.edgeBetween(0, SECOND_CREASE)]];
        assertNotEquals(SeamlessDofSystem.NOT_ALIGNMENT, first, "the first crease is pinned");
        assertNotEquals(SeamlessDofSystem.NOT_ALIGNMENT, second, "the second crease is pinned");
        assertNotEquals(first, second, "creases on one axis would leave the wedge no area");
        assertTrue(seamless.uv.injective, "no triangle is flipped or flat");
    }
}
