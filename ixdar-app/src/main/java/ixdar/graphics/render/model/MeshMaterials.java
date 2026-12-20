package ixdar.graphics.render.model;

import org.joml.Vector3f;
import org.joml.Vector4f;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.paths.query.SurfacePicker;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.graphics.render.Texture;
import ixdar.graphics.render.shaders.ShaderProgram;
import ixdar.nodegraph.field.IntField;
import ixdar.platform.Platforms;
import ixdar.platform.gl.DecodedImage;

/**
 * One uploaded bundle's materials on the GPU: each material's base-colour, metallic-roughness and
 * normal maps, the uniforms {@code mesh.fs} lights them with, and the same values read back at a
 * picked point.
 */
public final class MeshMaterials {

    public static final int ROUGHNESS_CHANNEL = 1;

    public static final int METALLIC_CHANNEL = 2;

    public static final float ROUGHNESS_WITHOUT_MATERIAL = 0.6f;

    public static final float READOUT_STEPS = 100f;

    public static final String[] MAP_SAMPLERS = {"albedoTex", "metallicRoughnessTex", "normalTex"};

    public static final String[] MAP_FLAGS =
            {"hasBaseColorMap", "hasMetallicRoughnessMap", "hasNormalMap"};

    /** The materials, in the order a face's material index names them. */
    public final MaterialData[] materials;

    /**
     * Each material's maps by texture unit, in {@link #MAP_SAMPLERS} order; {@code null} where it
     * has none.
     */
    public final Texture[][] maps;

    /** World size of one repeat of each material's maps; 0 places them by the mesh's own UVs. */
    public final float[] repeatSize;

    /**
     * Whether the bundle assigns materials face by face; an imported file's single material leaves
     * the default look the plain surface colour.
     */
    public final boolean authored;

    private final CornerUvField uv;
    private final IntField materialOfFaceId;

    /**
     * Upload every map a bundle's materials carry.
     *
     * @param bundle bundle to read, or {@code null} for no materials
     * @param uv     the UVs the maps are sampled at, or {@code null} to box-project them as the
     *               file export does
     */
    public MeshMaterials(GeometryBundle bundle, CornerUvField uv) {
        this.uv = uv;
        materials = MaterialSet.materialsOf(bundle);
        authored = MaterialSet.of(bundle) != null;
        materialOfFaceId = MaterialSet.faceMaterialOf(bundle);
        maps = new Texture[materials.length][];
        repeatSize = new float[materials.length];
        for (int index = 0; index < materials.length; index++) {
            MaterialData material = materials[index];
            repeatSize[index] = uv != null ? 0f : material.projectionSize > 0f ? material.projectionSize : 1f;
            byte[][] pixels = {material.baseColorRgba, material.metallicRoughnessRgba, material.normalRgba};
            int[] widths = {material.baseColorWidth, material.metallicRoughnessWidth, material.normalWidth};
            int[] heights = {material.baseColorHeight, material.metallicRoughnessHeight, material.normalHeight};
            maps[index] = new Texture[pixels.length];
            for (int unit = 0; unit < pixels.length; unit++) {
                if (pixels[unit] == null || widths[unit] <= 0 || heights[unit] <= 0) {
                    continue;
                }
                maps[index][unit] = new Texture(MAP_SAMPLERS[unit],
                        new DecodedImage(pixels[unit], widths[unit], heights[unit]));
                maps[index][unit].initGL();
            }
        }
    }

    /**
     * A material's base colour as a display colour, the form the solid-colour uniform takes.
     *
     * @param index index into {@link #materials}
     * @return the base-colour factor, gamma-encoded
     */
    public Vector4f displayColour(int index) {
        Vector4f colour = new Vector4f(materials[index].baseColorFactor);
        for (int channel = 0; channel < PackedPoints.XYZ; channel++) {
            colour.setComponent(channel,
                    (float) Math.pow(colour.get(channel), 1 / HalfEdgeMeshRuntime.DISPLAY_GAMMA));
        }
        return colour;
    }

    /**
     * Set the surface shader up for one material's faces.
     *
     * @param shader the mesh shader, in use
     * @param index  index into {@link #materials}; any other value draws a plain matte surface
     * @param plain  display colour of that plain surface
     */
    public void bind(ShaderProgram shader, int index, Vector4f plain) {
        boolean covered = index >= 0 && index < materials.length;
        shader.setVec4(HalfEdgeMeshRuntime.SOLIDCOLOR, covered ? displayColour(index) : plain);
        shader.setFloat("metallicFactor", covered ? materials[index].metallicFactor : 0f);
        shader.setFloat("roughnessFactor",
                covered ? materials[index].roughnessFactor : ROUGHNESS_WITHOUT_MATERIAL);
        shader.setFloat("projectionSize", covered ? repeatSize[index] : 0f);
        for (int unit = MAP_SAMPLERS.length - 1; unit >= 0; unit--) {
            boolean mapped = covered && maps[index][unit] != null;
            shader.setBool(MAP_FLAGS[unit], mapped);
            if (mapped) {
                shader.setTexture(MAP_SAMPLERS[unit], maps[index][unit],
                        Platforms.gl().TEXTURE0() + unit, unit);
            }
        }
        Platforms.gl().activeTexture(Platforms.gl().TEXTURE0());
    }

    /**
     * The material at a picked point: its name, and its metallic and roughness there, read from
     * the texel nearest the one the surface pass samples.
     *
     * @param mesh   the surface picked
     * @param picker the hit: face, corner weights and point
     * @return {@code "steel: metallic 1.0, roughness 0.41"}, or empty where no material covers the
     *         face
     */
    public String readout(MeshTopology mesh, SurfacePicker picker) {
        int face = picker.faceId;
        int index = materialOfFaceId == null ? 0
                : face < materialOfFaceId.length() ? materialOfFaceId.get(face) : MaterialSet.NO_MATERIAL;
        if (index < 0 || index >= materials.length) {
            return "";
        }
        MaterialData material = materials[index];
        float metallic = material.metallicFactor;
        float roughness = material.roughnessFactor;
        if (material.metallicRoughnessRgba != null) {
            double u;
            double v;
            if (uv == null) {
                int axis = mesh.faceNormal(face, new Vector3f()).maxComponent();
                u = picker.point.get((axis + 1) % PackedPoints.XYZ) / repeatSize[index];
                v = picker.point.get((axis + 2) % PackedPoints.XYZ) / repeatSize[index];
            } else {
                int second = picker.fanCorner;
                u = picker.weightAtFirstCorner * uv.u(face, 0) + picker.weightAtSecondCorner * uv.u(face, second)
                        + picker.weightAtThirdCorner * uv.u(face, second + 1);
                v = picker.weightAtFirstCorner * uv.v(face, 0) + picker.weightAtSecondCorner * uv.v(face, second)
                        + picker.weightAtThirdCorner * uv.v(face, second + 1);
            }
            int width = material.metallicRoughnessWidth;
            int height = material.metallicRoughnessHeight;
            int column = Math.min(width - 1, (int) ((u - Math.floor(u)) * width));
            int row = Math.min(height - 1, (int) ((v - Math.floor(v)) * height));
            int texel = (row * width + column) * MaterialData.RGBA_BYTES;
            roughness *= (material.metallicRoughnessRgba[texel + ROUGHNESS_CHANNEL] & MaterialData.CHANNEL_MAX)
                    / (float) MaterialData.CHANNEL_MAX;
            metallic *= (material.metallicRoughnessRgba[texel + METALLIC_CHANNEL] & MaterialData.CHANNEL_MAX)
                    / (float) MaterialData.CHANNEL_MAX;
        }
        String name = material.name == null || material.name.isEmpty() ? "unnamed material" : material.name;
        return name + ": metallic " + Math.round(metallic * READOUT_STEPS) / READOUT_STEPS
                + ", roughness " + Math.round(roughness * READOUT_STEPS) / READOUT_STEPS;
    }

    /** Release every map's texture. */
    public void delete() {
        for (Texture[] materialMaps : maps) {
            for (Texture texture : materialMaps) {
                if (texture != null) {
                    texture.delete();
                }
            }
        }
    }
}
