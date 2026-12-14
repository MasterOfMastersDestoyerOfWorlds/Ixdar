package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.csg.OperandShellOverlap;
import ixdar.geometry.mesh.csg.QuadTriangulation;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh;

/**
 * Operands of axis-aligned cubes, built from arrays: only shells that pass through each other are
 * grouped; one shell, apart, flush or nested shells are not.
 */
public final class OperandShellOverlapTest {

    private static final int CUBE_CORNERS = 8;

    private static final int QUAD = ExtractedQuadMesh.QUAD_CORNERS;

    private static final int[] CUBE_QUADS = {4, 5, 7, 6, 0, 2, 3, 1, 1, 3, 7, 5, 0, 4, 6, 2, 2, 6, 7, 3, 0, 1, 5, 4};

    private static final float[] UNIT_AT_ORIGIN = {0f, 0f, 0f, 1f};

    /**
     * Cubes in one operand, each given as its low corner and edge length; corner {@code c} of a cube
     * sits at its low corner plus the edge on every axis whose bit is set in {@code c}.
     *
     * @param cubes low x, y, z and edge of each cube, four values per cube
     * @return the triangulated operand
     */
    private static QuadTriangulation operand(float[]... cubes) {
        PackedPoints positions = new PackedPoints(cubes.length * CUBE_CORNERS);
        int[] quads = new int[cubes.length * CUBE_QUADS.length];
        for (int cube = 0; cube < cubes.length; cube++) {
            float edge = cubes[cube][QUAD - 1];
            for (int corner = 0; corner < CUBE_CORNERS; corner++) {
                positions.set(cube * CUBE_CORNERS + corner, cubes[cube][0] + (corner & 1) * edge,
                        cubes[cube][1] + (corner >> 1 & 1) * edge, cubes[cube][2] + (corner >> 2) * edge);
            }
            for (int slot = 0; slot < CUBE_QUADS.length; slot++) {
                quads[cube * CUBE_QUADS.length + slot] = cube * CUBE_CORNERS + CUBE_QUADS[slot];
            }
        }
        return new QuadTriangulation(HalfEdgeMeshOps.bulkAllocate(positions, quads, QUAD)).build();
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
