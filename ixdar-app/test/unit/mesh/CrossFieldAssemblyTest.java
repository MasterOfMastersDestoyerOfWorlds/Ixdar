package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.geometry.mesh.data.fields.crossfield.NDirectionField;
import ixdar.numeric.sparse.matrix.NormalMatrix;

/** Cross-field matrices on a closed torus and a disk with boundary. */
class CrossFieldAssemblyTest {

    private static final double CURVATURE_BIAS = -1.0;

    @Test
    void torusAssemblyHasSymmetricFiniteMatrices() throws Exception {
        assertAssemblyInvariants("cross_field_torus.dsl");
    }

    @Test
    void diskAssemblyHasSymmetricFiniteMatrices() throws Exception {
        assertAssemblyInvariants("cross_field_disk.dsl");
        assertAssemblyInvariants("cross_field_small_disk.dsl");
    }

    private static void assertAssemblyInvariants(String source) throws Exception {
        NodeGraphRuntime runtime = GeometryFixtures.graph(source);
        GeometryBundle bundle = (GeometryBundle) runtime.executeGraphResult("carrier",
                "geometry");
        HalfEdgeMesh mesh = (HalfEdgeMesh) bundle.mesh();
        NDirectionField field = new NDirectionField();
        field.curvatureBias = CURVATURE_BIAS;
        field.build(mesh, SurfaceMetric.of(mesh));
        assertSymmetric(field.hopfMassMatrix, mesh.vertexCount());
        assertSymmetric(field.energyMatrix, mesh.vertexCount());
        assertSymmetric(field.massSystemMatrix, mesh.vertexCount());
        double area = 0;
        for (int face = 0; face < mesh.faceCount(); face++) {
            area += mesh.faceArea(mesh.faceIdAt(face));
        }
        double trace = 0;
        for (int row = 0; row < field.massSystemMatrix.size(); row += 2) {
            double mass = field.massSystemMatrix.diag(row);
            assertTrue(mass > 0);
            assertEquals(mass, field.massSystemMatrix.diag(row + 1));
            assertEquals(field.energyMatrix.diag(row), field.energyMatrix.diag(row + 1));
            trace += 2 * mass;
        }
        assertEquals(area, trace, area * 1e-6, "two real components together integrate the surface area");
    }

    private static void assertSymmetric(NormalMatrix matrix, int vertices) {
        assertEquals(2 * vertices, matrix.size());
        int offDiagonal = 0;
        for (int row = 0; row < matrix.size(); row++) {
            assertTrue(Double.isFinite(matrix.diag(row)));
            for (int entry = matrix.rowStart(row); entry < matrix.rowEnd(row); entry++) {
                int column = matrix.column(entry);
                double value = matrix.value(entry);
                assertTrue(Double.isFinite(value));
                if (column != row && value != 0.0) {
                    offDiagonal++;
                    int reverse = matrix.rowStart(column);
                    while (reverse < matrix.rowEnd(column) && matrix.column(reverse) != row) {
                        reverse++;
                    }
                    assertTrue(reverse < matrix.rowEnd(column));
                    assertEquals(value, matrix.value(reverse), Math.ulp(value));
                }
            }
        }
        assertTrue(offDiagonal > vertices);
    }
}
