package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.syntax.DslStatementForms;
import ixdar.nodegraph.syntax.PythonLexer;
import ixdar.nodegraph.syntax.PythonParser;
import ixdar.nodegraph.syntax.PythonParser.NodeReference;
import ixdar.nodegraph.syntax.PythonParser.ParsedNode;

/**
 * Infix arithmetic: precedence, parentheses, unary minus, the minus rule, folding of constants,
 * lowering to the same nodes a hand-written call makes, and refusal of operands that cannot combine.
 */
class ArithmeticTest {

    private static final String FLOAT_MATH = "float_math";

    private static final String VECTOR_MATH = "vector_math";

    private static final String OPERATION = "operation";

    private static final String ADD = "ADD";

    private static final String SCALE = "SCALE";

    private static final String SCALE_PORT = "scale";

    private static final String VECTOR_PORT = "vector";

    private static final String OUT = "out";

    private static final String HIDDEN_PREFIX = "__";

    private static final String RESULT_ID = "r";

    private static final String RESULT_PORT = "result";

    private static final String LEFT = "a";

    private static final String RIGHT = "b";

    private static final String SOURCE_NODE = "s = float_math(a=5.0, b=0.0)\n";

    private static final String FIELD_SOURCE = "p = input_position()\nsep = separate_xyz(vector=p.position)\n";

    private static final String UNIT_VECTOR = "<1.0, 2.0, 3.0>";

    private static final String TWO_SOURCES = "a = float_math(a=2.0, b=0.0)\nb = float_math(a=3.0, b=0.0)\n";

    private static final String COLUMN = ", column ";

    private static final String CANNOT_MULTIPLY = "cannot multiply";

    private static float evaluate(String source) throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(source);
        return ((Number) runtime.executeGraphResult(RESULT_ID, RESULT_PORT)).floatValue();
    }

    private static float evaluateExpression(String expression) throws Exception {
        return evaluate("r = float_math(a=" + expression + ", b=0.0)\n");
    }

    private static float evaluateGroup(String source) throws Exception {
        return ((Number) NodeGraphRuntime.fromSource(source).executeGraphResult(RESULT_ID, OUT)).floatValue();
    }

    private static ParsedNode statement(List<ParsedNode> nodes, String id) {
        return nodes.stream().filter(node -> node.id.equals(id)).findFirst().orElseThrow();
    }

    private static List<ParsedNode> hidden(List<ParsedNode> nodes) {
        return nodes.stream().filter(node -> node.id.startsWith(HIDDEN_PREFIX)).toList();
    }

    private static String refusal(String expression) {
        return assertThrows(RuntimeException.class,
                () -> PythonParser.parse("r = float_math(a=" + expression + ", b=0.0)\n")).getMessage();
    }

    private static void assertSameArguments(ParsedNode written, ParsedNode generated) {
        assertEquals(written.arguments.keySet(), generated.arguments.keySet());
        for (Map.Entry<String, Object> argument : written.arguments.entrySet()) {
            assertEquals(shape(argument.getValue()), shape(generated.arguments.get(argument.getKey())));
        }
    }

    private static Object shape(Object argument) {
        if (argument instanceof NodeReference reference) {
            return (reference.nodeId.startsWith(HIDDEN_PREFIX) ? HIDDEN_PREFIX : reference.nodeId) + "."
                    + reference.portName;
        }
        return argument;
    }

    @Test
    void multiplicationBindsTighterThanAddition() throws Exception {
        assertEquals(7.0f, evaluateExpression("1 + 2 * 3"));
        assertEquals(5.0f, evaluateExpression("2 * 3 - 1"));
        assertEquals(1.0f, evaluateExpression("8 / 4 / 2"));
        assertEquals(-4.0f, evaluateExpression("1 - 2 - 3"));
    }

    @Test
    void parenthesesOverridePrecedence() throws Exception {
        assertEquals(9.0f, evaluateExpression("(1 + 2) * 3"));
        assertEquals(-9.0f, evaluateExpression("-(1 + 2) * 3"));
        assertEquals(4.0f, evaluateExpression("((2)) * (1 + 1)"));
    }

    @Test
    void constantExpressionsFoldAtParseTime() {
        List<ParsedNode> nodes = PythonParser.parse("r = float_math(a=1 + 2 * 3, b=<1, 2, 3> * 2)\n");

        assertEquals(1, nodes.size());
        assertEquals(7.0f, statement(nodes, RESULT_ID).arguments.get(LEFT));
        assertEquals(new Vector3Value(2f, 4f, 6f), statement(nodes, RESULT_ID).arguments.get(RIGHT));
    }

    @Test
    void aVectorFoldsWithVectorsAndNumbers() {
        ParsedNode node = statement(PythonParser.parse("r = x(a=<1, 2, 3> + <1, 1, 1> - <0, 0, 1>, b=<2, 4, 6> / 2,"
                + " c=-<1, 2, 3>, d=2 * <1, 0, 0>)\n"), RESULT_ID);

        assertEquals(new Vector3Value(2f, 3f, 3f), node.arguments.get(LEFT));
        assertEquals(new Vector3Value(1f, 2f, 3f), node.arguments.get(RIGHT));
        assertEquals(new Vector3Value(-1f, -2f, -3f), node.arguments.get("c"));
        assertEquals(new Vector3Value(2f, 0f, 0f), node.arguments.get("d"));
    }

    @Test
    void vectorComponentsMayBeExpressions() {
        ParsedNode node = statement(PythonParser.parse("r = x(a=<1 + 1, 2 * 2, -3>)\n"), RESULT_ID);

        assertEquals(new Vector3Value(2f, 4f, -3f), node.arguments.get(LEFT));
    }

    @Test
    void everySpellingOfMinusMeansSubtractionAfterAValue() throws Exception {
        for (String spelling : new String[] {" - 1", "-1", " -1", "- 1"}) {
            assertEquals(4.0f, evaluate(SOURCE_NODE + "r = float_math(a=s.result" + spelling + ", b=0.0)\n"), spelling);
        }
        assertEquals(2.0f, evaluate(SOURCE_NODE + "r = float_math(a=s.result - 1 -1 - 1, b=0.0)\n"));
        assertEquals(6.0f, evaluate(SOURCE_NODE + "r = float_math(a=s.result - -1, b=0.0)\n"));
        assertEquals(4.0f, evaluateExpression("5 - 1"));
        assertEquals(4.0f, evaluateExpression("5-1"));
        assertEquals(4.0f, evaluateExpression("5 -1"));
    }

    @Test
    void aMinusWithNoValueBeforeItIsANegativeLiteral() {
        List<ParsedNode> nodes = PythonParser.parse("r = float_math(a=-1, b=-3.5)\nq = float_math(a=1e-3, b=2.5E-2)\n"
                + "t = x(v=<-1, -2, 3>)\n");

        assertEquals(-1.0f, statement(nodes, RESULT_ID).arguments.get(LEFT));
        assertEquals(-3.5f, statement(nodes, RESULT_ID).arguments.get(RIGHT));
        ParsedNode exponents = statement(nodes, "q");
        assertEquals(0.001f, exponents.arguments.get(LEFT));
        assertEquals(0.025f, exponents.arguments.get(RIGHT));
        assertEquals(new Vector3Value(-1f, -2f, 3f), statement(nodes, "t").arguments.get("v"));
        assertEquals(3, nodes.size());
    }

    @Test
    void unaryMinusNegatesNamesCallsAndParentheses() throws Exception {
        assertEquals(-5.0f, evaluate(SOURCE_NODE + "r = float_math(a=-s.result, b=0.0)\n"));
        assertEquals(-3.0f, evaluateExpression("-(1 + 2)"));
        assertEquals(-5.0f, evaluate("r = float_math(a=-float_math(a=2.0, b=3.0).result, b=0.0)\n"));
        assertEquals(5.0f, evaluateExpression("- -5"));
    }

    @Test
    void sumOfPortReferencesIsTheExplicitFloatMathAdd() throws Exception {
        String infixSource = TWO_SOURCES + "r = float_math(a=a.result + b.result, b=0.0)\n";
        String explicitSource = TWO_SOURCES
                + "r = float_math(a=float_math(operation=\"ADD\", a=a.result, b=b.result).result, b=0.0)\n";
        List<ParsedNode> infix = PythonParser.parse(infixSource);
        List<ParsedNode> explicit = PythonParser.parse(explicitSource);

        assertEquals(explicit.size(), infix.size());
        ParsedNode generated = hidden(infix).get(0);
        ParsedNode written = hidden(explicit).get(0);
        assertEquals(FLOAT_MATH, generated.type);
        assertEquals(ADD, generated.arguments.get(OPERATION));
        assertSameArguments(written, generated);
        assertEquals(5.0f, evaluate(infixSource));
        assertEquals(evaluate(explicitSource), evaluate(infixSource));
    }

    @Test
    void aFieldOperandLowersToTheSameGraphAsHandWrittenFloatMath() {
        List<ParsedNode> infix = PythonParser.parse(FIELD_SOURCE + "r = float_math(a=sep.x + 1.0, b=0.0)\n");
        List<ParsedNode> explicit = PythonParser.parse(FIELD_SOURCE
                + "r = float_math(a=float_math(operation=\"ADD\", a=sep.x, b=1.0).result, b=0.0)\n");

        ParsedNode generated = hidden(infix).get(0);
        ParsedNode written = hidden(explicit).get(0);
        assertEquals(written.type, generated.type);
        assertSameArguments(written, generated);
        assertEquals("sep.x", shape(generated.arguments.get(LEFT)));
        assertEquals(1.0f, generated.arguments.get(RIGHT));
        assertEquals(explicit.size(), infix.size());
    }

    @Test
    void vectorTimesNumberScalesAndVectorSumsUseVectorMath() {
        List<ParsedNode> nodes = PythonParser.parse("a = vector_math(a=" + UNIT_VECTOR + ", b=" + UNIT_VECTOR + ")\n"
                + "r = x(s=a.vector * 2, t=a.vector + a.vector, u=0.5 * a.vector, w=a.vector / 4, y=a.vector - "
                + UNIT_VECTOR + ")\n");

        List<ParsedNode> generated = hidden(nodes);
        assertEquals(5, generated.size());
        for (ParsedNode node : generated) assertEquals(VECTOR_MATH, node.type);
        List<String> operations = generated.stream().map(node -> (String) node.arguments.get(OPERATION)).toList();
        List<Object> factors = generated.stream().map(node -> node.arguments.get(SCALE_PORT)).toList();
        assertEquals(List.of(SCALE, ADD, SCALE, SCALE, "SUBTRACT"), operations);
        assertEquals(Arrays.asList(2.0f, null, 0.5f, 0.25f, null), factors);
        NodeReference scaled = (NodeReference) statement(nodes, RESULT_ID).arguments.get("s");
        assertEquals(VECTOR_PORT, scaled.portName);
    }

    @Test
    void aVectorScaledByARuntimeNumberEvaluates() throws Exception {
        NodeGraphRuntime runtime = NodeGraphRuntime.fromSource("s = float_math(a=2.0, b=0.0)\n"
                + "v = vector_math(a=<1.0, 2.0, 3.0>, b=<0.0, 0.0, 0.0>)\nr = vector_math(a=v.vector * s.result"
                + " + <1.0, 1.0, 1.0>, b=<0.0, 0.0, 0.0>)\n");

        assertEquals(new Vector3Value(3f, 5f, 7f), runtime.executeGraphResult(RESULT_ID, VECTOR_PORT));
    }

    @Test
    void groupParametersTakePartInArithmetic() throws Exception {
        String group = "def affine(x: FLOAT, k: FLOAT = 2 * 3) -> FLOAT:\n    y = float_math(a=x * k - 1, b=0.0)\n    "
                + "return(out=y.result)\nend\n";

        assertEquals(11.0f, evaluateGroup(group + "r = affine(x=2.0)\n"));
        assertEquals(5.0f, evaluateGroup(group + "r = affine(x=2.0, k=3.0)\n"));
        PythonParser parser = new PythonParser(new PythonLexer(group));
        parser.parseGraph();
        assertEquals(6.0f, parser.functionDefs().get("affine").params.get(1).defaultValue);
    }

    @Test
    void aNodeOfTheEnclosingGroupMayBeNamedBareInArithmetic() throws Exception {
        String group = "def twice(x: FLOAT) -> FLOAT:\n    y = float_math(a=x, b=0.0)\n"
                + "    z = float_math(a=y + y, b=0.0)\n    return(out=z.result)\nend\n";

        assertEquals(8.0f, evaluateGroup(group + "r = twice(x=4.0)\n"));
    }

    @Test
    void operandsThatCannotCombineAreRefusedWithLineAndColumn() {
        assertRefusedAt("", "r = float_math(a=" + UNIT_VECTOR + " + 1, b=0.0)\n", '+', "cannot add");

        assertTrue(refusal(UNIT_VECTOR + " * " + UNIT_VECTOR).contains(CANNOT_MULTIPLY));
        assertTrue(refusal("2 / " + UNIT_VECTOR).contains("cannot divide"));
        assertTrue(refusal("1 / 0").contains("division by zero"));
        assertTrue(refusal("\"abc\" + 1").contains("the string \"abc\""));
        assertTrue(refusal("true * 2").contains("a boolean"));
        assertTrue(refusal("SUBDIVIDE + 1").contains("the name 'SUBDIVIDE'"));
        assertTrue(refusal("-\"abc\"").contains("cannot use"));
        assertTrue(refusal("<<1, 2, 3>, 2, 3>").contains("a vector component must be a number"));
    }

    @Test
    void aSecondLineReportsItsOwnLineAndColumn() {
        assertRefusedAt("a = float_math(a=1.0, b=2.0)\n",
                "  r = float_math(a=" + UNIT_VECTOR + " * a.result * " + UNIT_VECTOR + ", b=0.0)\n", '*',
                CANNOT_MULTIPLY);
    }

    private static void assertRefusedAt(String before, String last, char operator, String text) {
        String message = assertThrows(RuntimeException.class, () -> PythonParser.parse(before + last)).getMessage();
        int line = before.isEmpty() ? 1 : 2;
        assertTrue(message.startsWith("Line " + line + COLUMN + (last.lastIndexOf(operator) + 1) + ": " + text),
                message);
    }

    @Test
    void aPortThatIsNotNumericIsRefusedNamingItsType() {
        String message = assertThrows(RuntimeException.class, () -> PythonParser.parse(
                "m = mesh_grid(u_tiles=2, v_tiles=2)\nr = float_math(a=m.mesh * 2, b=0.0)\n")).getMessage();

        assertTrue(message.startsWith("Line 2, column "), message);
        assertTrue(message.contains("'m.mesh' (a GEOMETRY_BUNDLE)"), message);
    }

    @Test
    void aBareNodeNameAtTheTopLevelIsRefusedWithTheFix() {
        String message = assertThrows(RuntimeException.class,
                () -> PythonParser.parse(SOURCE_NODE + "r = float_math(a=s + 1, b=0.0)\n")).getMessage();

        assertTrue(message.contains("write s.result"), message);
    }

    @Test
    void percentStillFailsAtTheLexer() {
        String message = assertThrows(RuntimeException.class, () -> PythonParser.parse("r = x(a=5 % 2)\n")).getMessage();

        assertTrue(message.startsWith("Line 1, column 11: unknown character '%'"), message);
    }

    @Test
    void anUnclosedParenthesisIsRefused() {
        String message = assertThrows(RuntimeException.class, () -> PythonParser.parse("r = x(a=(1 + 2\n")).getMessage();

        assertTrue(message.contains("Expected ')'"), message);
    }

    @Test
    void theStatementFormsDescribeArithmeticAndTheMinusRule() {
        List<Map<String, String>> forms = DslStatementForms.describe();
        Map<String, String> arithmetic = forms.stream()
                .filter(form -> "arithmetic".equals(form.get(DslStatementForms.FORM))).findFirst().orElseThrow();

        assertTrue(arithmetic.get(DslStatementForms.MEANING).contains("a-1"));
        assertTrue(forms.stream().noneMatch(form -> form.get(DslStatementForms.SYNTAX).contains("+ - /")));
    }
}
