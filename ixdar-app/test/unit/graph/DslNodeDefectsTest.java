package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.nodegraph.nodes.math.CompareNode;
import ixdar.nodegraph.nodes.math.FloatMathNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * DSL-67: float_math and compare implement every operation they document and refuse an unknown
 * one, a group ending in realize_instances returns its mesh, and {@code name = expression} is a
 * statement whose name later arguments read.
 */
class DslNodeDefectsTest {

    private static final String RESULT_ID = "r";

    private static final String RESULT = FloatMathNode.RESULT.name;

    private static final float TOLERANCE = 1e-4f;

    private static final float ANGLE_OF_3_4 = 0.6435f;

    private static final float TANGENT_OF_1 = 1.5574f;

    private static final String ZERO_B = ", b=0.0)\n";

    private static Object run(String source, String id, String port) throws Exception {
        return NodeGraphRuntime.fromSource(source).executeGraphResult(id, port);
    }

    private static void assertOperation(String operation, float a, float b, float expected) throws Exception {
        String source = "r = float_math(operation=" + operation + ", a=" + a + ", b=" + b + ")\n";

        assertEquals(expected, ((Number) run(source, RESULT_ID, RESULT)).floatValue(), TOLERANCE, operation);
    }

    private static void assertComparison(String mode, float a, float b, boolean expected) throws Exception {
        String source = "r = compare(mode=" + mode + ", a=" + a + ", b=" + b + ", epsilon=0.01)\n";

        assertEquals(expected, run(source, RESULT_ID, CompareNode.VALUE.name), mode + " " + a + " " + b);
    }

    @Test
    void floatMathComputesAtan2ModuloAndTangent() throws Exception {
        assertOperation(FloatMathNode.ATAN2, 3f, 4f, ANGLE_OF_3_4);
        assertOperation(FloatMathNode.MODULO, 7f, 3f, 1f);
        assertOperation(FloatMathNode.MODULO, 7f, 0f, 0f);
        assertOperation(FloatMathNode.TANGENT, 1f, 0f, TANGENT_OF_1);
        assertOperation("TAN", 1f, 0f, TANGENT_OF_1);
    }

    @Test
    void floatMathKeepsTheOperationsItAlreadyHad() throws Exception {
        assertOperation(FloatMathNode.ADD, 3f, 4f, 7f);
        assertOperation(FloatMathNode.MULTIPLY, 3f, 4f, 12f);
        assertOperation("MIN", 3f, 4f, 3f);
        assertOperation("SIN", 0f, 0f, 0f);
    }

    @Test
    void anUnknownFloatMathOperationFailsAtLoadNamingTheValidOnes() {
        RuntimeException refusal = assertThrows(RuntimeException.class,
                () -> run("r = float_math(operation=ATAN3, a=1.0, b=2.0)\n", RESULT_ID, RESULT));

        String message = refusal.getMessage();
        assertTrue(message.contains("ATAN3"), message);
        assertTrue(message.contains(FloatMathNode.ATAN2) && message.contains(FloatMathNode.MODULO)
                && message.contains(FloatMathNode.TANGENT), message);
    }

    @Test
    void compareImplementsEveryDocumentedMode() throws Exception {
        assertComparison(CompareNode.EQUAL, 1f, 1f, true);
        assertComparison(CompareNode.EQUAL, 1f, 2f, false);
        assertComparison(CompareNode.LESS, 1f, 2f, true);
        assertComparison(CompareNode.LESS, 2f, 2f, false);
        assertComparison(CompareNode.LESS_EQUAL, 2f, 2f, true);
        assertComparison(CompareNode.LESS_EQUAL, 1f, 2f, true);
        assertComparison(CompareNode.LESS_EQUAL, 3f, 2f, false);
        assertComparison(CompareNode.GREATER, 3f, 2f, true);
        assertComparison(CompareNode.GREATER, 2f, 2f, false);
        assertComparison(CompareNode.GREATER_EQUAL, 2f, 2f, true);
        assertComparison(CompareNode.GREATER_EQUAL, 1f, 2f, false);
        assertComparison(CompareNode.NOT_EQUAL, 1f, 2f, true);
        assertComparison(CompareNode.NOT_EQUAL, 2f, 2f, false);
    }

    @Test
    void anUnknownCompareModeStillFailsAtLoad() {
        assertThrows(RuntimeException.class,
                () -> run("r = compare(mode=BETWEEN, a=1.0, b=2.0)\n", RESULT_ID, CompareNode.VALUE.name));
    }

    @Test
    void aGroupEndingInRealizeInstancesReturnsTheRealizedMesh() throws Exception {
        String source = "def shell(radius: FLOAT) -> GEOMETRY_BUNDLE:\n"
                + "    s = icosphere(radius=radius, subdivisions=1)\n"
                + "    realized = realize_instances(geometry=s.mesh)\n"
                + "end\n"
                + "g = shell(radius=1.0)\n";

        GeometryBundle bundle = (GeometryBundle) run(source, "g", "geometry");

        assertNotNull(bundle);
        assertTrue(bundle.mesh().faceCount() > 0, "the group's mesh has faces");
    }

    @Test
    void aNameAssignedAnExpressionIsReadByLaterArguments() throws Exception {
        String source = "a = float_math(a=3.0" + ZERO_B
                + "x = a.result * 2.4\n"
                + "r = float_math(a=x, b=1.0)\n";

        assertEquals(3.0f * 2.4f + 1f, ((Number) run(source, RESULT_ID, RESULT)).floatValue(), TOLERANCE);
    }

    @Test
    void aConstantExpressionAssignmentFoldsAndAnAssignmentCanReadAnother() throws Exception {
        String source = "k = 2 * 3\n"
                + "m = k - 1\n"
                + "r = float_math(a=m" + ZERO_B;

        assertEquals(5f, ((Number) run(source, RESULT_ID, RESULT)).floatValue(), TOLERANCE);
    }

    @Test
    void anAssignmentInsideAGroupReadsItsParameters() throws Exception {
        String source = "def scaled(v: FLOAT) -> FLOAT:\n"
                + "    w = v * 2.4\n"
                + "    out = float_math(a=w" + ZERO_B
                + "end\n"
                + "r = scaled(v=5.0)\n";

        assertEquals(12f, ((Number) run(source, RESULT_ID, RESULT)).floatValue(), TOLERANCE);
    }

    @Test
    void anAssignmentMayNotReuseTheNameOfANode() {
        RuntimeException refusal = assertThrows(RuntimeException.class,
                () -> NodeGraphRuntime.fromSource("a = float_math(a=1.0" + ZERO_B + "a = 2 * 3\n"));

        assertTrue(refusal.getMessage().contains("'a'"), refusal.getMessage());
    }
}
