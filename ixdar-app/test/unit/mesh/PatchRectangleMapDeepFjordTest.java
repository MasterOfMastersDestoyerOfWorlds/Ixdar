package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.quadlayout.gridmap.PatchRectangleMap;

/**
 * Reproduces patch 48393 on IMG_4109: a 3-connected disk patch with a deep
 * single-side fjord whose uniform Tutte embedding decays exponentially onto
 * {@code u = 1.0} and underflows float64, while boundary-damped positive Tutte
 * keeps every triangle well-conditioned and fold-free.
 */
class PatchRectangleMapDeepFjordTest {

    private static final int FJORD_LAYERS = 35;

    private static final double LARGE_GRID_ORIGIN = 4096.0;

    @Test
    void boundaryDampedTutteUnfoldsDeepSingleSideFjord() {
        PatchRectangleMap map = deepRightSideFjord();
        map.build();
        map.solveUniform();
        assertTrue(map.flippedTriangleCount() > 0,
                "uniform Tutte should exponentially underflow float64 in a "
                        + FJORD_LAYERS + "-layer single-side fjord");

        map.solveBoundaryDamped();
        assertEquals(0, map.flippedTriangleCount(),
                "boundary-damped Tutte must produce zero folded or degenerate triangles");
        assertDoesNotThrow(map::assertFoldFree);

        boolean counterClockwise = map.isCounterClockwise();
        for (int[] triangle : map.triangles) {
            double firstU = map.rectangleU[triangle[0]] + LARGE_GRID_ORIGIN;
            double firstV = map.rectangleV[triangle[0]] + LARGE_GRID_ORIGIN;
            double secondU = map.rectangleU[triangle[1]] + LARGE_GRID_ORIGIN;
            double secondV = map.rectangleV[triangle[1]] + LARGE_GRID_ORIGIN;
            double thirdU = map.rectangleU[triangle[2]] + LARGE_GRID_ORIGIN;
            double thirdV = map.rectangleV[triangle[2]] + LARGE_GRID_ORIGIN;
            double area = (secondU - firstU) * (thirdV - firstV)
                    - (thirdU - firstU) * (secondV - firstV);
            assertTrue(counterClockwise ? area > 0.0 : area < 0.0,
                    "every triangle must survive global grid offset without float64 collapse");
        }
    }

    /**
     * Builds a 3-connected disk triangulation mapped onto a 1x1 rectangle whose
     * right side ({@code u = 1}) forms a narrow {@link #FJORD_LAYERS}-layer
     * peninsula of interior vertices flanked on both banks by right-side boundary
     * vertices.
     *
     * @return the unsolved patch rectangle map
     */
    private PatchRectangleMap deepRightSideFjord() {
        List<float[]> positions = new ArrayList<>();
        int bottomLeft = addVertex(positions, 0f, 0f);
        int bottomRight = addVertex(positions, 1f, 0f);
        int topRight = addVertex(positions, 1f, 1f);
        int topLeft = addVertex(positions, 0f, 1f);
        int[] lowerBank = new int[FJORD_LAYERS];
        int[] upperBank = new int[FJORD_LAYERS];
        int[] spine = new int[FJORD_LAYERS];
        for (int layer = 0; layer < FJORD_LAYERS; layer++) {
            float along = 1f + (layer + 1f);
            lowerBank[layer] = addVertex(positions, along, 0f);
            spine[layer] = addVertex(positions, along, 0.5f);
            upperBank[layer] = addVertex(positions, along, 1f);
        }
        int tip = addVertex(positions, 2f + FJORD_LAYERS, 0.5f);
        int mouth = addVertex(positions, 0.5f, 0.5f);

        List<int[]> triangles = new ArrayList<>();
        triangles.add(new int[] { bottomLeft, bottomRight, mouth });
        triangles.add(new int[] { bottomRight, lowerBank[0], mouth });
        triangles.add(new int[] { lowerBank[0], spine[0], mouth });
        triangles.add(new int[] { spine[0], upperBank[0], mouth });
        triangles.add(new int[] { upperBank[0], topRight, mouth });
        triangles.add(new int[] { topRight, topLeft, mouth });
        triangles.add(new int[] { topLeft, bottomLeft, mouth });

        for (int layer = 0; layer < FJORD_LAYERS - 1; layer++) {
            triangles.add(new int[] { lowerBank[layer], lowerBank[layer + 1], spine[layer] });
            triangles.add(new int[] { lowerBank[layer + 1], spine[layer + 1], spine[layer] });
            triangles.add(new int[] { spine[layer], spine[layer + 1], upperBank[layer + 1] });
            triangles.add(new int[] { spine[layer], upperBank[layer + 1], upperBank[layer] });
        }
        int last = FJORD_LAYERS - 1;
        triangles.add(new int[] { lowerBank[last], tip, spine[last] });
        triangles.add(new int[] { tip, upperBank[last], spine[last] });

        List<Integer> loop = new ArrayList<>();
        int side0Start = loop.size();
        loop.add(bottomLeft);
        int side1Start = loop.size();
        loop.add(bottomRight);
        for (int layer = 0; layer < FJORD_LAYERS; layer++) {
            loop.add(lowerBank[layer]);
        }
        loop.add(tip);
        for (int layer = FJORD_LAYERS - 1; layer >= 0; layer--) {
            loop.add(upperBank[layer]);
        }
        int side2Start = loop.size();
        loop.add(topRight);
        int side3Start = loop.size();
        loop.add(topLeft);

        int[] boundaryLoop = loop.stream().mapToInt(Integer::intValue).toArray();
        int[][] sideBreakLoopIndex = {
            { side0Start, side1Start },
            { side1Start, side2Start },
            { side2Start, side3Start },
            { side3Start, side0Start }
        };
        int[][] sideBreakOffset = { { 0, 1 }, { 0, 1 }, { 0, 1 }, { 0, 1 } };
        var points = GeometryFixtures.planarPoints(positions.toArray(float[][]::new));
        Vector3f[] vertices = new Vector3f[points.size()];
        for (int index = 0; index < vertices.length; index++) {
            vertices[index] = points.at(index);
        }
        return new PatchRectangleMap(vertices,
                triangles.toArray(new int[0][]), boundaryLoop, sideBreakLoopIndex,
                sideBreakOffset, 1.0, 1.0, null);
    }

    /**
     * Appends one 2D vertex on the z=0 plane and returns its dense index.
     *
     * @param positions vertex list to append to
     * @param x         x coordinate
     * @param y         y coordinate
     * @return the new vertex's dense index
     */
    private int addVertex(List<float[]> positions, float x, float y) {
        int index = positions.size();
        positions.add(new float[] {x, y});
        return index;
    }
}
