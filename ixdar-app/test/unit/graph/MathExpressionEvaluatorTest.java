package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.nodegraph.syntax.expr.MathExpressionEvaluator;

/**
 * Operator precedence of the function_curve expression grammar: unary minus against parentheses and
 * powers.
 */
class MathExpressionEvaluatorTest {

    private static final double TOLERANCE = 1e-12;

    private static final double THREE = 3.0;

    private static final String NEGATED_PAREN_POWER = "-(x)^2";

    private static final String NEGATED_PAREN = "-(x)";

    private static final String NEGATED_POWER = "-x^2";

    private static final String BELL = "exp(-(x-0.5)^2)";

    private static double evaluate(String expression, double x) {
        return new MathExpressionEvaluator(expression).evaluate(x);
    }

    @Test
    void negatedParenthesisedPowerIsNegativeSquare() {
        assertEquals(-9.0, evaluate(NEGATED_PAREN_POWER, THREE), TOLERANCE);
        assertEquals(-9.0, evaluate(NEGATED_PAREN_POWER, -THREE), TOLERANCE);
    }

    @Test
    void negatedParenthesis() {
        assertEquals(-THREE, evaluate(NEGATED_PAREN, THREE), TOLERANCE);
        assertEquals(THREE, evaluate(NEGATED_PAREN, -THREE), TOLERANCE);
    }

    @Test
    void negatedPowerBindsLooserThanPower() {
        assertEquals(-9.0, evaluate(NEGATED_POWER, THREE), TOLERANCE);
        assertEquals(-9.0, evaluate(NEGATED_POWER, -THREE), TOLERANCE);
    }

    @Test
    void negatedOperandAfterMultiplication() {
        assertEquals(-6.0, evaluate("2*-(x)", THREE), TOLERANCE);
        assertEquals(-6.0, evaluate("2*-x", THREE), TOLERANCE);
    }

    @Test
    void negatedExponent() {
        assertEquals(0.125, evaluate("2^-x", THREE), TOLERANCE);
    }

    @Test
    void powerIsRightAssociative() {
        assertEquals(512.0, evaluate("2^x^2", THREE), TOLERANCE);
    }

    @Test
    void bellCurveWithUnaryMinus() {
        assertEquals(1.0, evaluate(BELL, 0.5), TOLERANCE);
        assertEquals(Math.exp(-0.09), evaluate(BELL, 0.8), TOLERANCE);
        assertEquals(Math.exp(-0.25), evaluate(BELL, 1.0), TOLERANCE);
        assertEquals(Math.exp(-0.16), evaluate(BELL, 0.1), TOLERANCE);
    }
}
