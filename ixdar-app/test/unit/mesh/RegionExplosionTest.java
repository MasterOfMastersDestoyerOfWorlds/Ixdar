package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.rings.RegionExplosion;

/**
 * Exploded view on three squares in a row, each its own region, the last twice as wide: centroids
 * are area-weighted, every region moves by the amount times its centroid's distance from the model
 * centroid, and stepping advances, holds and eases the amount it writes under each region's tag.
 */
class RegionExplosionTest {

    private static final float TOLERANCE = 1e-5f;

    private static final float QUARTER = 0.25f;

    @Test
    void centroidsAreAreaWeighted() {
        RegionExplosion explosion = measuredSquares();

        assertEquals(1.0, explosion.regionArea[0], TOLERANCE);
        assertEquals(4.0, explosion.regionArea[2], TOLERANCE);
        assertEquals(5f, explosion.regionCentroids.get(2, 0), TOLERANCE);
        assertEquals(1f, explosion.regionCentroids.get(2, 1), TOLERANCE);
        assertEquals(23f / 6f, explosion.modelCentroid.x, TOLERANCE);
        assertEquals(5f / 6f, explosion.modelCentroid.y, TOLERANCE);
        assertEquals(0f, explosion.modelCentroid.z, TOLERANCE);
    }

    @Test
    void offsetsScaleCentroidsAboutTheModelCentroid() {
        RegionExplosion explosion = measuredSquares();
        Map<String, Vector3f> offsets = new HashMap<>();

        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        assertTrue(offsets.isEmpty());

        explosion.toggle();
        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        float spread = RegionExplosion.FULL_SPREAD;
        assertEquals(spread * (0.5f - 23f / 6f), offsets.get(tag(0)).x, TOLERANCE);
        assertEquals(spread * (0.5f - 5f / 6f), offsets.get(tag(0)).y, TOLERANCE);
        assertEquals(spread * (5f - 23f / 6f), offsets.get(tag(2)).x, TOLERANCE);
        assertEquals(spread * (1f - 5f / 6f), offsets.get(tag(2)).y, TOLERANCE);
        assertEquals(0f, offsets.get(tag(2)).z, TOLERANCE);
    }

    @Test
    void everyPairSeparatesAlongItsCentroidLine() {
        RegionExplosion explosion = measuredSquares();
        Map<String, Vector3f> offsets = new HashMap<>();

        explosion.toggle();
        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        for (int region = 0; region < 3; region++) {
            for (int other = region + 1; other < 3; other++) {
                for (int axis = 0; axis < 3; axis++) {
                    float centroidGap = explosion.regionCentroids.get(region, axis)
                            - explosion.regionCentroids.get(other, axis);
                    assertEquals(RegionExplosion.FULL_SPREAD * centroidGap,
                            offsets.get(tag(region)).get(axis) - offsets.get(tag(other)).get(axis),
                            TOLERANCE);
                }
            }
        }
    }

    @Test
    void steppingAdvancesByTheSweepAndWritesEasedOffsets() {
        RegionExplosion explosion = measuredSquares();
        Map<String, Vector3f> offsets = new HashMap<>();

        explosion.toggle();
        explosion.step(QUARTER * RegionExplosion.SWEEP_SECONDS, offsets);

        assertEquals(QUARTER, explosion.progress, TOLERANCE);
        float eased = QUARTER * QUARTER * (3 - 2 * QUARTER);
        assertEquals(eased, explosion.appliedAmount, TOLERANCE);
        assertTrue(explosion.exploded());
        assertEquals(3, offsets.size());
        float spread = eased * RegionExplosion.FULL_SPREAD;
        assertEquals(spread * (5f - 23f / 6f), offsets.get(tag(2)).x, TOLERANCE);
        assertEquals(spread * (1f - 5f / 6f), offsets.get(tag(2)).y, TOLERANCE);

        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        assertEquals(1f, explosion.progress, TOLERANCE);
        assertEquals(1f, explosion.appliedAmount, TOLERANCE);
    }

    @Test
    void eachNudgeMovesTheTargetOneStepAndTheViewAnimatesThereAndHolds() {
        RegionExplosion explosion = measuredSquares();
        Map<String, Vector3f> offsets = new HashMap<>();

        explosion.nudge(1);
        explosion.nudge(1);
        assertEquals(2 * RegionExplosion.NUDGE, explosion.target, TOLERANCE);
        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        assertEquals(2 * RegionExplosion.NUDGE, explosion.progress, TOLERANCE);

        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        assertEquals(2 * RegionExplosion.NUDGE, explosion.progress, TOLERANCE);
        assertTrue(explosion.exploded());

        explosion.nudge(-1);
        explosion.nudge(-1);
        explosion.nudge(-1);
        assertEquals(0f, explosion.target, TOLERANCE);
        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        assertEquals(0f, explosion.progress, TOLERANCE);
        assertFalse(explosion.exploded());
        assertTrue(offsets.isEmpty());
    }

    @Test
    void collapseAndAnimateToClampAndClear() {
        RegionExplosion explosion = measuredSquares();
        Map<String, Vector3f> offsets = new HashMap<>();

        explosion.animateTo(2f);
        assertEquals(1f, explosion.target, TOLERANCE);
        explosion.step(RegionExplosion.SWEEP_SECONDS, offsets);
        assertTrue(explosion.exploded());

        explosion.collapse(offsets);
        assertFalse(explosion.exploded());
        assertEquals(0f, explosion.target, TOLERANCE);
        assertTrue(offsets.isEmpty());
    }

    @Test
    void aMismatchedRegionAssignmentIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new RegionExplosion(RegionExplosionTest::tag).measure(threeSquares(),
                        new int[] { 0, 1, 2 }, 3));
    }

    /** The three squares measured as regions 0, 1 and 2, assembled. */
    private static RegionExplosion measuredSquares() {
        RegionExplosion explosion = new RegionExplosion(RegionExplosionTest::tag);
        explosion.measure(threeSquares(), new int[] { 0, 0, 1, 1, 2, 2 }, 3);
        return explosion;
    }

    /** The draw tag a region's offset is written under in these tests. */
    private static String tag(int region) {
        return "region_" + region;
    }

    /** Three disjoint squares in the z = 0 plane, two triangles each, in region order. */
    private static MeshTopology threeSquares() {
        return GeometryFixtures.geometry("three_squares.dsl").mesh();
    }
}
