package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.DoubleSummaryStatistics;
import java.util.Random;
import java.util.stream.Stream;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.numeric.noise.GradientNoise;

/**
 * Gradient noise and the {@code noise_field} node: deterministic per seed, smooth, zero on the
 * lattice and within [-1, 1].
 */
class NoiseFieldTest {

    private static final int SAMPLES = 20000;

    private static final float EXTENT = 20f;

    private static final float STEP = 1e-3f;

    private static final float MAX_SLOPE = 4f;

    private static final float EPSILON = 1e-6f;

    private static Stream<Vector3f> samples(long seed) {
        Random random = new Random(seed);
        return Stream.generate(() -> new Vector3f(random.nextFloat(), random.nextFloat(), random.nextFloat())
                .mul(EXTENT)).limit(SAMPLES);
    }

    private static float at(GradientNoise noise, Vector3f point) {
        return noise.value(point.x, point.y, point.z);
    }

    @Test
    void sameSeedGivesTheSameNoiseAndAnotherSeedAnotherOne() {
        GradientNoise first = new GradientNoise(5);
        GradientNoise again = new GradientNoise(5);
        GradientNoise other = new GradientNoise(6);
        assertTrue(samples(1).allMatch(point -> at(first, point) == at(again, point)), "deterministic");
        long differing = samples(1).filter(point -> at(first, point) != at(other, point)).count();
        assertTrue(differing > SAMPLES * 9 / 10, "another seed is another field, differing at " + differing);
    }

    @Test
    void valuesStayInRangeAndUseMostOfIt() {
        GradientNoise noise = new GradientNoise(2);
        DoubleSummaryStatistics values = samples(3).mapToDouble(point -> at(noise, point)).summaryStatistics();
        assertTrue(values.getMin() >= -1d && values.getMax() <= 1d, "in [-1, 1]");
        assertTrue(values.getMin() < -0.5d && values.getMax() > 0.5d,
                "spans both signs, from " + values.getMin() + " to " + values.getMax());
    }

    @Test
    void noiseIsSmoothAndZeroOnTheLattice() {
        GradientNoise noise = new GradientNoise(9);
        assertTrue(samples(4).allMatch(point -> Math.abs(at(noise, new Vector3f(point).add(STEP, 0f, 0f))
                - at(noise, point)) < MAX_SLOPE * STEP
                && Math.abs(at(noise, new Vector3f(point).add(0f, STEP, 0f)) - at(noise, point)) < MAX_SLOPE * STEP
                && Math.abs(at(noise, new Vector3f(point).add(0f, 0f, STEP)) - at(noise, point)) < MAX_SLOPE * STEP),
                "continuous along every axis");
        assertEquals(0f, noise.value(3f, 4f, 5f), EPSILON, "gradient noise vanishes at lattice points");
    }

    @Test
    void nodeSamplesEveryPointAtItsScaledPositionWithTheSeed() throws Exception {
        float[] values = samples(1f, 2.5f, 11);
        assertEquals(50, values.length, "one value per point");
        assertArrayEquals(values, samples(2f, 5f, 11), EPSILON);
        assertNotEquals(values[7], samples(1f, 2.5f, 12)[7], "another seed, another value");
    }

    private static float[] samples(float factor, float scale, int seed) throws Exception {
        String points = "0,0,0; " + (49 * 0.37f * factor) + ","
                + (49 * 0.11f * factor) + "," + (-49 * 0.23f * factor);
        NodeGraphRuntime graph = GeometryFixtures.graph("noise_line.dsl");
        return ((FloatField) graph.executeGraphResult("noise", "result", Map.of(
                "line.points", points, "noise.scale", scale, "noise.seed", seed))).data();
    }
}
