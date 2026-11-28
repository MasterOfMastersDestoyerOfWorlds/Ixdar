package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.fields.crossfield.CrossField;
import ixdar.geometry.mesh.data.fields.crossfield.NDirectionField;
import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * The PL Hopf differential {@code q} is a 2-vector field (KCP13 Section 6.1.2, Appendix D.5), so
 * solving {@code M q = q_tilde} must use the degree-2 mass matrix rather than the degree-4
 * cross-field mass matrix: rotating vertex tangent frames must leave {@code q} and the resulting
 * cross field gauge-invariant, and {@code q} must align with a torus's principal directions.
 */
class HopfMassMatrixTest {

    private static final String TORUS_SOURCE =
            "carrier = torus(major_radius=1.0, minor_radius=0.35, major_segments=12,"
                    + " minor_segments=8, triangulate=true)";

    private static final String FINE_TORUS_SOURCE =
            "carrier = torus(major_radius=1.0, minor_radius=0.35, major_segments=24,"
                    + " minor_segments=16, triangulate=true)";

    private static final double CURVATURE_BIAS = -1.0;

    private static final double RELATIVE_MAGNITUDE_TOLERANCE = 1.0e-5;

    private static final double ANGLE_TOLERANCE = 1.0e-5;

    private static final double FACE_THETA_TOLERANCE = 1.0e-4;

    private static final double PRINCIPAL_DIRECTION_TOLERANCE = 0.05;

    private static final int HOPF_DEGREE = 2;

    private static final int SHIFT_PRIME = 7;

    private static final int SHIFT_OFFSET = 3;

    private static final int SHIFT_BUCKETS = 11;

    @Test
    void hopfFieldAndCrossFieldAreInvariantUnderVertexFrameRotation() throws Exception {
        HalfEdgeMesh mesh = carrier(TORUS_SOURCE);

        NDirectionField baseline = new NDirectionField();
        baseline.curvatureBias = CURVATURE_BIAS;
        CrossField baselineField = baseline.build(mesh, SurfaceMetric.of(mesh));

        SurfaceMetric rotatedMetric = SurfaceMetric.of(mesh);
        for (int halfEdge = 0; halfEdge < rotatedMetric.signpostAngle.length; halfEdge++) {
            int tail = rotatedMetric.halfEdgeTail[halfEdge];
            double angleSum = rotatedMetric.vertexAngleSum[tail];
            int bucket = (tail * SHIFT_PRIME + SHIFT_OFFSET) % SHIFT_BUCKETS;
            double shift = bucket * (angleSum / SHIFT_BUCKETS);
            double angle = (rotatedMetric.signpostAngle[halfEdge] - shift) % angleSum;
            if (angle < 0.0) {
                angle += angleSum;
            }
            rotatedMetric.signpostAngle[halfEdge] = angle;
        }

        NDirectionField rotated = new NDirectionField();
        rotated.curvatureBias = CURVATURE_BIAS;
        CrossField rotatedField = rotated.build(mesh, rotatedMetric);

        double maxMagnitudeDiff = 0.0;
        double maxHopfAngleDiff = 0.0;
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            int vertexId = mesh.vertexIdAt(activeVertex);
            int spoke = mesh.vertexOutgoingHalfEdgeAt(vertexId, 0);

            double baseRe = baseline.hopfField[2 * activeVertex];
            double baseIm = baseline.hopfField[2 * activeVertex + 1];
            double rotRe = rotated.hopfField[2 * activeVertex];
            double rotIm = rotated.hopfField[2 * activeVertex + 1];

            double baseMag = Math.hypot(baseRe, baseIm);
            double rotMag = Math.hypot(rotRe, rotIm);
            double relDiff = Math.abs(baseMag - rotMag) / Math.max(baseMag, 1.0);
            maxMagnitudeDiff = Math.max(maxMagnitudeDiff, relDiff);

            double baseWorldAngle = Math.atan2(baseIm, baseRe) / HOPF_DEGREE
                    - baseline.angleInFrame[spoke];
            double rotWorldAngle = Math.atan2(rotIm, rotRe) / HOPF_DEGREE
                    - rotated.angleInFrame[spoke];
            double angleDiff = Math.abs(Math.IEEEremainder(baseWorldAngle - rotWorldAngle,
                    Math.PI));
            maxHopfAngleDiff = Math.max(maxHopfAngleDiff, angleDiff);
        }

        assertTrue(maxMagnitudeDiff < RELATIVE_MAGNITUDE_TOLERANCE,
                "Hopf magnitude changed under tangent-frame rotation: max rel diff="
                        + maxMagnitudeDiff);
        assertTrue(maxHopfAngleDiff < ANGLE_TOLERANCE,
                "Hopf 2-direction changed under tangent-frame rotation: max angle diff="
                        + maxHopfAngleDiff);

        assertArrayEquals(baselineField.singularityIndex4.data(),
                rotatedField.singularityIndex4.data(),
                "singularities must be gauge-invariant");
        for (int face = 0; face < mesh.faceCount(); face++) {
            double thetaDiff = Math.abs(Math.IEEEremainder(
                    baselineField.theta[face] - rotatedField.theta[face], Math.PI / 2.0));
            assertEquals(0.0, thetaDiff, FACE_THETA_TOLERANCE,
                    "cross-field theta at face " + face + " must be gauge-invariant");
        }
    }

    @Test
    void hopfFieldAlignsWithTorusPrincipalCurvatureDirections() throws Exception {
        HalfEdgeMesh mesh = carrier(FINE_TORUS_SOURCE);

        NDirectionField solve = new NDirectionField();
        solve.curvatureBias = CURVATURE_BIAS;
        CrossField field = solve.build(mesh, SurfaceMetric.of(mesh));
        assertEquals(0, field.singularityCount(), "smooth torus should have zero singularities");

        Vector3f symmetryAxis = smallestExtentAxis(mesh);
        double maxError = 0.0;
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            Vector3f centroid = new Vector3f();
            for (int corner = 0; corner < 3; corner++) {
                centroid.add(mesh.vertexPosition(mesh.faceVertexAt(faceId, corner)));
            }
            centroid.div(3f);
            Vector3f normal = mesh.faceNormal(faceId);
            Vector3f longitudinal = new Vector3f(symmetryAxis).cross(centroid);
            longitudinal.fma(-longitudinal.dot(normal), normal).normalize();

            double longAngle = Math.atan2(longitudinal.dot(field.faceY[activeFace]),
                    longitudinal.dot(field.faceX[activeFace]));
            double error = Math.abs(Math.IEEEremainder(field.theta[activeFace] - longAngle,
                    Math.PI / 2.0));
            maxError = Math.max(maxError, error);
        }
        assertTrue(maxError < PRINCIPAL_DIRECTION_TOLERANCE,
                "torus cross field must align with principal directions: max error=" + maxError);
    }

    private static HalfEdgeMesh carrier(String source) throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(source);
        GeometryBundle bundle = (GeometryBundle) runtime.executeGraphResult("carrier", "geometry");
        return (HalfEdgeMesh) bundle.mesh();
    }

    private static Vector3f smallestExtentAxis(HalfEdgeMesh mesh) {
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f position = new Vector3f();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            mesh.vertexPosition(mesh.vertexIdAt(activeVertex), position);
            min.min(position);
            max.max(position);
        }
        Vector3f span = max.sub(min);
        if (span.x <= span.y && span.x <= span.z) {
            return new Vector3f(1f, 0f, 0f);
        }
        if (span.y <= span.x && span.y <= span.z) {
            return new Vector3f(0f, 1f, 0f);
        }
        return new Vector3f(0f, 0f, 1f);
    }
}
