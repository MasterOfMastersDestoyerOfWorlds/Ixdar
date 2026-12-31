package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.csg.OperandShellOverlap;
import ixdar.geometry.mesh.csg.QuadTriangulation;
import ixdar.nodegraph.field.Vector3Value;

/**
 * Operands of axis-aligned cubes, joined without welding: only shells that pass through each other are
 * grouped; one shell, apart, flush or nested shells are not.
 */
public final class OperandShellOverlapTest {

    private static final float[] UNIT_AT_ORIGIN = {0f, 0f, 0f, 1f};

    /**
     * Cubes in one operand, each given as its low corner and edge length.
     *
     * @param cubes low x, y, z and edge of each cube, four values per cube
     * @return the triangulated operand
     */
    private static QuadTriangulation operand(float[]... cubes) {
        var joined = GeometryFixtures.joined(cubes.length, index -> {
            float[] cube = cubes[index];
            float half = cube[3] / 2;
            return GeometryFixtures.geometry("translated_cube.dsl", Map.of("unit.size", cube[3],
                    "block.translation", new Vector3Value(cube[0] + half, cube[1] + half, cube[2] + half)));
        });
        return new QuadTriangulation(joined.mesh()).build();
    }

    /** One cube, and two cubes a gap apart, have no crossing shells. */
    @Test
    void oneShellAndShellsApartDoNotCross() {
        assertEquals(0, new OperandShellOverlap(operand(UNIT_AT_ORIGIN)).crossingPairs().length);
        assertEquals(0, new OperandShellOverlap(operand(UNIT_AT_ORIGIN, new float[] {2f, 0f, 0f, 1f}))
                .crossingPairs().length);
    }

    /** Cubes sharing a face, and a cube inside another, touch or nest but do not cross. */
    @Test
    void flushAndNestedShellsDoNotCross() {
        assertEquals(0, new OperandShellOverlap(operand(UNIT_AT_ORIGIN, new float[] {1f, 0f, 0f, 1f}))
                .crossingPairs().length, "cubes flush on the x = 1 face");
        assertEquals(0, new OperandShellOverlap(operand(new float[] {-1f, -1f, -1f, 3f}, UNIT_AT_ORIGIN))
                .crossingPairs().length, "a cube nested inside a larger one");
    }

    /**
     * A chain of cubes each overlapping the next by half its edge forms one group in which the middle
     * cube, which crosses both others, has a layer of its own; a cube apart stays alone.
     */
    @Test
    void crossingShellsAreGroupedThroughChainsAndLayered() {
        OperandShellOverlap overlap = new OperandShellOverlap(operand(UNIT_AT_ORIGIN,
                new float[] {0.5f, 0.5f, 0.5f, 1f}, new float[] {1f, 1f, 1f, 1f}, new float[] {5f, 0f, 0f, 1f}));
        int[] pairs = overlap.crossingPairs();
        assertEquals(4, pairs.length, "two crossing pairs: first with middle, middle with last");
        assertEquals(1, overlap.group(pairs), "one group of crossing cubes");
        int[] group = overlap.groupOfShell;
        int[] layer = overlap.layerOfShell;
        assertTrue(group[0] == group[1] && group[1] == group[2], "the chained cubes share a group");
        assertNotEquals(group[0], group[3], "the cube apart keeps its own group");
        assertTrue(layer[1] != layer[0] && layer[0] == layer[2], "the ends share a layer, the middle has its own");
    }
}
