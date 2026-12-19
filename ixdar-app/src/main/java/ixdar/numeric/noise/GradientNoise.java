package ixdar.numeric.noise;

import java.util.Random;

/**
 * Smooth 3D gradient noise in [-1, 1]: Perlin's improved noise (Perlin, "Improving Noise",
 * SIGGRAPH 2002), written from the paper with a seeded permutation, so no third-party licence applies.
 */
public final class GradientNoise {
    public static final int TABLE_SIZE = 256;
    public static final int TABLE_MASK = TABLE_SIZE - 1;
    public static final int GRADIENT_COUNT = 12;
    public static final float FADE_QUADRATIC = 6f;
    public static final float FADE_LINEAR = 15f;
    public static final float FADE_CONSTANT = 10f;
    public static final int[][] GRADIENTS = {
            { 1, 1, 0 }, { -1, 1, 0 }, { 1, -1, 0 }, { -1, -1, 0 },
            { 1, 0, 1 }, { -1, 0, 1 }, { 1, 0, -1 }, { -1, 0, -1 },
            { 0, 1, 1 }, { 0, -1, 1 }, { 0, 1, -1 }, { 0, -1, -1 } };

    /** The seed's shuffled permutation of 0 to 255, repeated once so lookups need no wrapping. */
    public final int[] permutation = new int[2 * TABLE_SIZE];

    /**
     * Shuffles the permutation table from the seed.
     *
     * @param seed any integer; the same seed gives the same noise
     */
    public GradientNoise(long seed) {
        int[] shuffled = new int[TABLE_SIZE];
        for (int entry = 0; entry < TABLE_SIZE; entry++) {
            shuffled[entry] = entry;
        }
        Random random = new Random(seed);
        for (int entry = TABLE_SIZE - 1; entry > 0; entry--) {
            int other = random.nextInt(entry + 1);
            int swap = shuffled[entry];
            shuffled[entry] = shuffled[other];
            shuffled[other] = swap;
        }
        for (int entry = 0; entry < permutation.length; entry++) {
            permutation[entry] = shuffled[entry & TABLE_MASK];
        }
    }

    /**
     * The noise at a point.
     *
     * @param x x coordinate
     * @param y y coordinate
     * @param z z coordinate
     * @return the value, in [-1, 1]
     */
    public float value(float x, float y, float z) {
        return periodic(x, y, z, TABLE_SIZE);
    }

    /**
     * The noise at a point, repeating every {@code period} lattice cells along each axis, so an
     * image sampled over exactly one period tiles without a seam.
     *
     * @param x x coordinate
     * @param y y coordinate
     * @param z z coordinate
     * @param period cells after which the noise repeats, 1 to {@link #TABLE_SIZE}
     * @return the value, in [-1, 1]
     */
    public float periodic(float x, float y, float z, int period) {
        int cellX = (int) Math.floor(x);
        int cellY = (int) Math.floor(y);
        int cellZ = (int) Math.floor(z);
        float fractionX = x - cellX;
        float fractionY = y - cellY;
        float fractionZ = z - cellZ;
        float fadeX = fade(fractionX);
        float fadeY = fade(fractionY);
        float fadeZ = fade(fractionZ);
        int x0 = Math.floorMod(cellX, period);
        int y0 = Math.floorMod(cellY, period);
        int z0 = Math.floorMod(cellZ, period);
        int x1 = (x0 + 1) % period;
        int y1 = (y0 + 1) % period;
        int z1 = (z0 + 1) % period;
        float lowFace = lerp(fadeY,
                lerp(fadeX, corner(x0, y0, z0, fractionX, fractionY, fractionZ),
                        corner(x1, y0, z0, fractionX - 1, fractionY, fractionZ)),
                lerp(fadeX, corner(x0, y1, z0, fractionX, fractionY - 1, fractionZ),
                        corner(x1, y1, z0, fractionX - 1, fractionY - 1, fractionZ)));
        float highFace = lerp(fadeY,
                lerp(fadeX, corner(x0, y0, z1, fractionX, fractionY, fractionZ - 1),
                        corner(x1, y0, z1, fractionX - 1, fractionY, fractionZ - 1)),
                lerp(fadeX, corner(x0, y1, z1, fractionX, fractionY - 1, fractionZ - 1),
                        corner(x1, y1, z1, fractionX - 1, fractionY - 1, fractionZ - 1)));
        return Math.max(-1f, Math.min(1f, lerp(fadeZ, lowFace, highFace)));
    }

    /**
     * A square image of fractal noise that tiles: {@code octaves} layers of {@link #periodic}
     * noise, each twice the frequency and half the amplitude of the last, the first spanning
     * {@code cells} lattice cells across the image.
     *
     * @param size image width and height in pixels
     * @param cells lattice cells across the image in the first layer; each later layer doubles it
     * @param octaves layers summed, at least one
     * @return {@code size * size} heights, row by row, in [-1, 1]
     */
    public float[] tileableHeights(int size, int cells, int octaves) {
        float[] heights = new float[size * size];
        float total = 0f;
        float amplitude = 1f;
        int period = cells;
        for (int octave = 0; octave < octaves; octave++) {
            float step = (float) period / size;
            for (int row = 0; row < size; row++) {
                for (int column = 0; column < size; column++) {
                    heights[row * size + column] += amplitude
                            * periodic(column * step, row * step, octave + 0.5f, period);
                }
            }
            total += amplitude;
            amplitude *= 0.5f;
            period *= 2;
        }
        for (int pixel = 0; pixel < heights.length; pixel++) {
            heights[pixel] /= total;
        }
        return heights;
    }

    private float corner(int cellX, int cellY, int cellZ, float offsetX, float offsetY, float offsetZ) {
        int[] gradient = GRADIENTS[permutation[permutation[permutation[cellX] + cellY] + cellZ] % GRADIENT_COUNT];
        return gradient[0] * offsetX + gradient[1] * offsetY + gradient[2] * offsetZ;
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * FADE_QUADRATIC - FADE_LINEAR) + FADE_CONSTANT);
    }

    private static float lerp(float t, float from, float to) {
        return from + t * (to - from);
    }
}
