package ixdar.geometry.mesh.data.bundle;

import ixdar.glsl.SurfaceFunction;

/**
 * One PBR material for a whole {@link GeometryBundle}: decoded RGBA8 images plus the glTF metallic
 * roughness factors. Whole-bundle data, not per-element, so it is a plain value class rather than a
 * field type.
 */
public final class MaterialData {

    public static final String SLOT = "_material";

    public static final int FACTOR_COMPONENTS = 4;

    public static final float DEFAULT_IOR = 1.5f;

    public static final int RGBA_BYTES = 4;

    public static final int CHANNEL_MAX = 255;

    /**
     * Base-color (albedo) pixels, RGBA8, four bytes per pixel, rows bottom-up so the data can go
     * straight to GL. Null when the material has no base-color texture.
     */
    public final byte[] baseColorRgba;

    public final int baseColorWidth;

    public final int baseColorHeight;

    /**
     * Metallic-roughness pixels in the glTF packing (occlusion in R, roughness in G, metalness in
     * B), same layout as {@link #baseColorRgba}. Stored only; nothing samples it yet.
     */
    public final byte[] metallicRoughnessRgba;

    public final int metallicRoughnessWidth;

    public final int metallicRoughnessHeight;

    /** Base-color multiplier, {@code [r, g, b, a]}, defaulting to opaque white. */
    public final float[] baseColorFactor;

    public final float metallicFactor;

    public final float roughnessFactor;

    /** The name a file gives the material, such as {@code steel_blackened}; null when unnamed. */
    public String name;

    /**
     * Tangent-space normal-map pixels, RGBA8 in the same layout as {@link #baseColorRgba}, the
     * normal's x, y and z in red, green and blue; null when the surface carries no relief.
     */
    public byte[] normalRgba;

    public int normalWidth;

    public int normalHeight;

    /**
     * World size one repeat of this material's images covers when the mesh has no UVs of its own,
     * so an export projects them onto each triangle's dominant plane at that scale; 0 uses the
     * mesh's UVs.
     */
    public float projectionSize;

    /** {@code KHR_materials_anisotropy} strength: 0 is round highlights, 1 fully brushed. */
    public float anisotropy;

    /** Share of light scattered under the surface and out again, as skin and wax do; 0 for none. */
    public float subsurface;

    /** {@code KHR_materials_transmission} factor: 0 opaque, 1 clear as glass or water. */
    public float transmission;

    /** {@code KHR_materials_ior} index of refraction. */
    public float ior = DEFAULT_IOR;

    /**
     * The GLSL the mesh viewer draws this material with, in place of the images and factors, which
     * a file export still writes; null for a material of numbers.
     */
    public SurfaceFunction surface;

    /**
     * Build a material from already-decoded images and factors; arrays are taken as given.
     *
     * @param baseColorRgba base-color RGBA8 pixels, or null when the material has no such texture
     * @param baseColorWidth base-color width in pixels, 0 when there is no texture
     * @param baseColorHeight base-color height in pixels, 0 when there is no texture
     * @param metallicRoughnessRgba metallic-roughness RGBA8 pixels, or null when absent
     * @param metallicRoughnessWidth metallic-roughness width in pixels, 0 when absent
     * @param metallicRoughnessHeight metallic-roughness height in pixels, 0 when absent
     * @param baseColorFactor four-component base-color multiplier
     * @param metallicFactor glTF {@code metallicFactor}
     * @param roughnessFactor glTF {@code roughnessFactor}
     * @throws IllegalArgumentException if {@code baseColorFactor} is not four components long
     */
    public MaterialData(
            byte[] baseColorRgba,
            int baseColorWidth,
            int baseColorHeight,
            byte[] metallicRoughnessRgba,
            int metallicRoughnessWidth,
            int metallicRoughnessHeight,
            float[] baseColorFactor,
            float metallicFactor,
            float roughnessFactor) {
        if (baseColorFactor == null || baseColorFactor.length != FACTOR_COMPONENTS) {
            throw new IllegalArgumentException("baseColorFactor must hold four components");
        }
        this.baseColorRgba = baseColorRgba;
        this.baseColorWidth = baseColorWidth;
        this.baseColorHeight = baseColorHeight;
        this.metallicRoughnessRgba = metallicRoughnessRgba;
        this.metallicRoughnessWidth = metallicRoughnessWidth;
        this.metallicRoughnessHeight = metallicRoughnessHeight;
        this.baseColorFactor = baseColorFactor;
        this.metallicFactor = metallicFactor;
        this.roughnessFactor = roughnessFactor;
    }

    /**
     * Whether this material can be sampled as a base-color texture.
     *
     * @return true when base-color pixels and non-zero dimensions are all present
     */
    public boolean hasBaseColorTexture() {
        return baseColorRgba != null && baseColorWidth > 0 && baseColorHeight > 0;
    }

    /**
     * One colour component as an RGBA8 byte of a material image.
     *
     * @param value component in {@code [0, 1]}, clamped
     * @return the byte to store
     */
    public static byte channel(float value) {
        return (byte) Math.round(Math.max(0f, Math.min(1f, value)) * CHANNEL_MAX);
    }

    /**
     * A tangent-space normal map of a square, tiling height image: each pixel's normal tilted by
     * the height's central-difference slope, wrapping at the edges so the map tiles too.
     *
     * @param heights {@code size * size} heights, rows bottom-up as the images here are stored
     * @param size width and height in pixels
     * @param heightPerPixel world height one unit of {@code heights} stands for, divided by the
     *     world width of one pixel, so the slope comes out in world terms
     * @return RGBA8 normal pixels, x right in red, y up in green, z out in blue
     */
    public static byte[] normalMap(float[] heights, int size, float heightPerPixel) {
        byte[] pixels = new byte[size * size * RGBA_BYTES];
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                float slopeX = 0.5f * heightPerPixel * (heights[row * size + (column + 1) % size]
                        - heights[row * size + (column + size - 1) % size]);
                float slopeY = 0.5f * heightPerPixel * (heights[(row + 1) % size * size + column]
                        - heights[(row + size - 1) % size * size + column]);
                float length = (float) Math.sqrt(slopeX * slopeX + slopeY * slopeY + 1f);
                putPixel(pixels, row * size + column, 0.5f - 0.5f * slopeX / length,
                        0.5f - 0.5f * slopeY / length, 0.5f + 0.5f / length);
            }
        }
        return pixels;
    }

    /**
     * Write one opaque pixel of an RGBA8 material image.
     *
     * @param pixels the image's bytes
     * @param pixel pixel index, row by row
     * @param red red in {@code [0, 1]}, clamped
     * @param green green in {@code [0, 1]}, clamped
     * @param blue blue in {@code [0, 1]}, clamped
     */
    public static void putPixel(byte[] pixels, int pixel, float red, float green, float blue) {
        int at = pixel * RGBA_BYTES;
        pixels[at] = channel(red);
        pixels[at + 1] = channel(green);
        pixels[at + 2] = channel(blue);
        pixels[at + 3] = (byte) CHANNEL_MAX;
    }

    /**
     * Whether this material carries any image a file must write: base colour,
     * metallic-roughness or normal map.
     *
     * @return true when at least one of the three images has pixels
     */
    public boolean hasImages() {
        return baseColorRgba != null || metallicRoughnessRgba != null || normalRgba != null;
    }

    /**
     * The material a bundle carries.
     *
     * @param bundle bundle to read, may be null
     * @return the material in {@link #SLOT}, or null when the bundle has none
     */
    public static MaterialData of(GeometryBundle bundle) {
        if (bundle == null) {
            return null;
        }
        return bundle.slots().get(SLOT) instanceof MaterialData material ? material : null;
    }
}
