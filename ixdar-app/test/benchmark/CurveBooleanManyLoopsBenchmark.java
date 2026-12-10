package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.polygon2d.Polygons;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.CurveBooleanNode;
import unit.mesh.PlanarFixtures;

/**
 * Times {@code curve_boolean} clipping a patch of cells against 10, 100 and 1000 tool shapes, every third with a hole, the way a city
 * of block polygons clips a grid of cells. Each result must keep exactly the area of the tools. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=CurveBooleanManyLoopsBenchmark
 * </pre>
 */
public final class CurveBooleanManyLoopsBenchmark {

    private static final double TOOL_SIZE = 0.8;

    private static final double HOLE_SIZE = 0.2;

    private static final double HOLE_OFFSET = 0.3;

    private static final double CELL_SIZE = 3.5;

    private static final int HOLE_EVERY = 3;

    private static final double AREA_TOLERANCE = 1e-6;

    /** Clips against 10 tool shapes. */
    @Test
    public void tenToolShapes() {
        clip(10);
    }

    /** Clips against 100 tool shapes. */
    @Test
    public void hundredToolShapes() {
        clip(100);
    }

    /** Clips against 1000 tool shapes. */
    @Test
    public void thousandToolShapes() {
        clip(1000);
    }

    private static void clip(int toolCount) {
        int side = (int) Math.ceil(Math.sqrt(toolCount));
        List<double[]> tools = new ArrayList<>();
        double expected = 0;
        for (int tool = 0; tool < toolCount; tool++) {
            double x = tool % side;
            double y = tool / side;
            tools.add(PlanarFixtures.rectangle(x + 0.1, y + 0.1, x + 0.1 + TOOL_SIZE, y + 0.1 + TOOL_SIZE));
            expected += TOOL_SIZE * TOOL_SIZE;
            if (tool % HOLE_EVERY == 0) {
                double corner = x + 0.1 + HOLE_OFFSET;
                double[] hole = Polygons.reversed(PlanarFixtures.rectangle(corner, y + 0.1 + HOLE_OFFSET, corner + HOLE_SIZE,
                        y + 0.1 + HOLE_OFFSET + HOLE_SIZE));
                tools.add(hole);
                expected -= HOLE_SIZE * HOLE_SIZE;
            }
        }
        List<double[]> cells = new ArrayList<>();
        for (double x = 0; x < side; x += CELL_SIZE) {
            for (double y = 0; y < side; y += CELL_SIZE) {
                cells.add(PlanarFixtures.rectangle(x, y, x + CELL_SIZE, y + CELL_SIZE));
            }
        }
        GeometryBundle clipped = new MapNodeContext(new CurveBooleanNode())
                .with(CurveBooleanNode.A, PlanarFixtures.curves(cells))
                .with(CurveBooleanNode.B, PlanarFixtures.curves(tools))
                .with(CurveBooleanNode.OPERATION, CurveBooleanNode.INTERSECTION)
                .eval()
                .output(CurveBooleanNode.GEOMETRY, GeometryBundle.class);
        double kept = PlanarFixtures.loops(clipped).stream().mapToDouble(Polygons::area).sum();
        assertEquals(expected, kept, AREA_TOLERANCE * toolCount);
    }
}
