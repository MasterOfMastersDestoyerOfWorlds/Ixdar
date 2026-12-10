package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.BiRailLoftNode;

/**
 * Times {@code bi_rail_loft} sweeping a closed diamond between two rails that meet at both ends,
 * the leaf shape of the fleur-de-lis. Run it explicitly:
 *
 * <pre>
 * mvn test -Dtest=BiRailLoftBenchmark
 * </pre>
 */
public final class BiRailLoftBenchmark {

    private static final int STATIONS = 400;

    private static final int ROWS = 64;

    private static final int REPEATS = 20;

    private static final float LENGTH = 4f;

    private static final float HALF_WIDTH = 0.5f;

    private static final float DIAMOND_HEIGHT = 0.3f;

    private static final int DIAMOND_POINTS = 5;

    /**
     * Lofts the diamond several times; every run must pinch to one apex at each tip.
     */
    @Test
    public void loftLeafBetweenMeetingRails() {
        PackedPoints railA = new PackedPoints(STATIONS);
        PackedPoints railB = new PackedPoints(STATIONS);
        for (int station = 0; station < STATIONS; station++) {
            float along = (float) station / (STATIONS - 1);
            float width = station == 0 || station == STATIONS - 1 ? 0f : (float) Math.sin(Math.PI * along) * HALF_WIDTH;
            railA.set(station, along * LENGTH, width, 0f);
            railB.set(station, along * LENGTH, -width, 0f);
        }
        PackedPoints diamond = new PackedPoints(DIAMOND_POINTS);
        diamond.set(0, HALF_WIDTH, 0f, 0f);
        diamond.set(1, 0f, DIAMOND_HEIGHT, 0f);
        diamond.set(2, -HALF_WIDTH, 0f, 0f);
        diamond.set(3, 0f, -DIAMOND_HEIGHT, 0f);
        diamond.set(4, HALF_WIDTH, 0f, 0f);
        MapNodeContext context = new MapNodeContext(new BiRailLoftNode())
                .with(BiRailLoftNode.RAIL_A, curve(railA))
                .with(BiRailLoftNode.RAIL_B, curve(railB))
                .with(BiRailLoftNode.PROFILE, curve(diamond))
                .with(BiRailLoftNode.X_RESOLUTION, STATIONS)
                .with(BiRailLoftNode.Y_RESOLUTION, ROWS)
                .with(BiRailLoftNode.THICKNESS, 0f);
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            GeometryBundle lofted = context.eval().output(BiRailLoftNode.GEOMETRY, GeometryBundle.class);
            assertEquals(2 + (STATIONS - 2) * (ROWS - 1), lofted.mesh().vertexCount(),
                    "two apexes and a seam-welded ring at every other station");
        }
    }

    private static GeometryBundle curve(PackedPoints points) {
        return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.singlePolyline(points, false));
    }
}
