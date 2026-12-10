package benchmark;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.nodegraph.syntax.expr.MathExpressionEvaluator;

/**
 * Times repeated evaluation of a unary-minus bell expression, the grammar path the precedence fix
 * touches. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=MathExpressionEvaluatorBenchmark
 * </pre>
 */
public final class MathExpressionEvaluatorBenchmark {

    private static final int EVALUATIONS = 2_000_000;

    /**
     * Evaluates the expression across [0, 1]; every value must lie in (0, 1].
     */
    @Test
    public void bellExpression() {
        MathExpressionEvaluator evaluator = new MathExpressionEvaluator("exp(-(x-0.5)^2*24)*2^-x/2^-x");
        double sum = 0.0;
        for (int i = 0; i < EVALUATIONS; i++) {
            double value = evaluator.evaluate((double) i / EVALUATIONS);
            assertTrue(value > 0.0 && value <= 1.0);
            sum += value;
        }
        assertTrue(sum > 0.0);
    }
}
