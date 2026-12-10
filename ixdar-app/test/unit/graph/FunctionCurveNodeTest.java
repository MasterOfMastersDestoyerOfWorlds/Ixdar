package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.FloatCurveKernel;
import ixdar.nodegraph.nodes.curve.FunctionCurveNode;

/** The function_curve node samples a unary-minus bell curve the same as its pow spelling. */
class FunctionCurveNodeTest {

    private static final int RESOLUTION = 33;

    @Test
    void unaryMinusAndPowSpellingsGiveTheSamePoints() {
        FloatCurveKernel unary = new MapNodeContext(new FunctionCurveNode())
                .with(FunctionCurveNode.EXPRESSION, "exp(-(x-0.5)^2)")
                .with(FunctionCurveNode.RESOLUTION, RESOLUTION)
                .eval()
                .output(FunctionCurveNode.CLOSURE, FloatCurveKernel.class);
        FloatCurveKernel binary = new MapNodeContext(new FunctionCurveNode())
                .with(FunctionCurveNode.EXPRESSION, "exp(0-pow(x-0.5,2))")
                .with(FunctionCurveNode.RESOLUTION, RESOLUTION)
                .eval()
                .output(FunctionCurveNode.CLOSURE, FloatCurveKernel.class);
        for (int i = 0; i < RESOLUTION; i++) {
            float x = (float) i / (RESOLUTION - 1);
            float y = unary.evaluate(x);
            assertFalse(Float.isNaN(y));
            assertEquals(binary.evaluate(x), y, 1e-6f);
            assertEquals((float) Math.exp(-(x - 0.5) * (x - 0.5)), y, 1e-6f);
        }
    }
}
