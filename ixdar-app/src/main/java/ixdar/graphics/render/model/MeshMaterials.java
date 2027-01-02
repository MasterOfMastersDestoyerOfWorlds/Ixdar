package ixdar.graphics.render.model;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Vector3f;
import org.joml.Vector4f;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.glsl.SurfaceFunction;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.paths.query.SurfacePicker;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.graphics.render.Texture;
import ixdar.glsl.GlslAssignment;
import ixdar.graphics.render.shaders.ShaderProgram;
import ixdar.graphics.render.shaders.SurfaceShader;
import ixdar.glsl.SurfaceSource;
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

    private static final String UNREADABLE_SHADER = "cannot read the mesh shader";

    private static final String METALLIC_FACTOR = "metallicFactor";

    private static final String ROUGHNESS_FACTOR = "roughnessFactor";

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

    /**
     * Each draw group's material: first every material in order, then {@link MaterialSet#NO_MATERIAL}
     * for the faces without one, then a GLSL material again for each set of labels its faces carry.
     */
    public final List<Integer> materialOfGroup = new ArrayList<>();

    /** The draw group of each active face; empty without a bundle. */
    public int[] groupOfActiveFace = new int[0];

    /**
     * The program drawing each material written in GLSL, one for several that compile alike;
     * {@code null} for a material of numbers.
     */
    public final SurfaceShader[] shaders;

    /**
     * The program drawing one clicked value on {@link #valueMaterial}'s faces in any look, that
     * material's own program kept as it was; {@code null} when every material draws as itself.
     */
    public SurfaceShader valueShader;

    /** The material whose faces {@link #valueShader} draws. */
    public int valueMaterial = MaterialSet.NO_MATERIAL;

    private final CornerUvField uv;
    private final IntField materialOfFaceId;
    private final List<BitSet> labelsOfGroup = new ArrayList<>();

    /**
     * Upload every map a bundle's materials carry and compile the ones written in GLSL.
     *
     * @param bundle bundle to read, or {@code null} for no materials
     * @param uv     the UVs the maps are sampled at, or {@code null} to box-project them as the
     *               file export does
     * @throws IllegalStateException when the mesh shader cannot be read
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
            materialOfGroup.add(index);
            labelsOfGroup.add(new BitSet());
        }
        materialOfGroup.add(MaterialSet.NO_MATERIAL);
        labelsOfGroup.add(new BitSet());
        shaders = new SurfaceShader[materials.length];
        if (bundle == null || bundle.mesh() == null) {
            return;
        }
        groupOfActiveFace = MaterialSet.materialOfActiveFace(bundle);
        boolean written = false;
        for (MaterialData material : materials) {
            written |= material.surface != null;
        }
        List<String> labels = new ArrayList<>();
        MeshLabels membership = written ? MeshLabels.of(bundle) : null;
        List<Integer> facesOfLabel = membership != null && membership.fits(bundle.mesh())
                ? membership.bySize(bundle.mesh()) : List.of();
        for (int tag : facesOfLabel) {
            labels.add(membership.names.get(tag).replaceAll("\\W", "_"));
        }
        Map<BitSet, Integer> groupOfLabelsAndMaterial = new HashMap<>();
        for (int face = 0; face < groupOfActiveFace.length; face++) {
            int material = groupOfActiveFace[face];
            if (material < 0) {
                groupOfActiveFace[face] = materials.length;
            } else if (materials[material].surface != null) {
                BitSet carried = new BitSet();
                for (int label = 0; label < facesOfLabel.size(); label++) {
                    carried.set(label, membership.contains(facesOfLabel.get(label), bundle.mesh().faceIdAt(face)));
                }
                carried.set(labels.size() + material);
                Integer group = groupOfLabelsAndMaterial.get(carried);
                if (group == null) {
                    group = materialOfGroup.size();
                    groupOfLabelsAndMaterial.put(carried, group);
                    materialOfGroup.add(material);
                    labelsOfGroup.add(carried);
                }
                groupOfActiveFace[face] = group;
            }
        }
        for (int index = 0; index < materials.length; index++) {
            MaterialData material = materials[index];
            if (material.surface == null) {
                continue;
            }
            for (int earlier = 0; earlier < index && shaders[index] == null; earlier++) {
                if (shaders[earlier] != null && material.surface.compilesLike(materials[earlier].surface)) {
                    shaders[index] = shaders[earlier];
                }
            }
            if (shaders[index] == null) {
                try {
                    shaders[index] = new SurfaceShader(new SurfaceSource(material.surface, labels));
                } catch (IOException unreadable) {
                    throw new IllegalStateException(UNREADABLE_SHADER, unreadable);
                }
            }
        }
    }

    /**
     * A material's base colour as a display colour, the form the solid-colour uniform takes.
     *
     * @param linear linear red, green, blue and, when present, alpha
     * @return the colour, gamma-encoded and opaque unless given an alpha
     */
    public static Vector4f displayColour(float[] linear) {
        Vector4f colour = new Vector4f(linear[0], linear[1], linear[2],
                linear.length > PackedPoints.XYZ ? linear[PackedPoints.XYZ] : 1f);
        for (int channel = 0; channel < PackedPoints.XYZ; channel++) {
            colour.setComponent(channel,
                    (float) Math.pow(colour.get(channel), 1 / HalfEdgeMeshRuntime.DISPLAY_GAMMA));
        }
        return colour;
    }

    /**
     * Draw the value a statement of a GLSL material sets on that material's faces, in place of the
     * material and of any value shown before.
     *
     * @param material  index of the material, drawn by one of {@link #shaders}
     * @param statement the statement, or {@code null} to draw every material as itself again
     * @throws IllegalStateException when the mesh shader cannot be read
     */
    public void showValue(int material, GlslAssignment statement) {
        if (valueShader != null) {
            valueShader.delete();
            valueShader = null;
        }
        valueMaterial = statement == null ? MaterialSet.NO_MATERIAL : material;
        if (statement == null) {
            return;
        }
        SurfaceSource source = new SurfaceSource(shaders[material].source.function, shaders[material].source.labels);
        source.shown = statement;
        try {
            valueShader = new SurfaceShader(source);
        } catch (IOException unreadable) {
            throw new IllegalStateException(UNREADABLE_SHADER, unreadable);
        }
    }

    /**
     * Whether a draw group's faces show a value in place of their material.
     *
     * @param group index into {@link #materialOfGroup}, or a negative one for none
     * @return true for the groups of {@link #valueMaterial} once its value's program has compiled
     *         and while the statement is in the file
     */
    public boolean drawsValue(int group) {
        return group >= 0 && valueShader != null && valueShader.linked && valueShader.source.shown != null
                && materialOfGroup.get(group) == valueMaterial;
    }

    /**
     * The programs a look draws with, so each gets the frame's uniforms.
     *
     * @param shared        the mesh shader, which draws the materials of numbers
     * @param readsMaterial whether the look reads the whole material
     * @return the mesh shader, {@link #valueShader}, and for a look that reads the material every
     *         GLSL material's program that has compiled
     */
    public List<ShaderProgram> programs(ShaderProgram shared, boolean readsMaterial) {
        List<ShaderProgram> programs = new ArrayList<>(List.of(shared));
        if (valueShader != null && valueShader.linked) {
            programs.add(valueShader);
        }
        for (SurfaceShader shader : shaders) {
            if (readsMaterial && shader != null && shader.linked && !programs.contains(shader)) {
                programs.add(shader);
            }
        }
        return programs;
    }

    /**
     * Put the program that draws one group in use and set it up for the group's material. A GLSL
     * material that has never compiled draws its numbers and noise maps.
     *
     * @param shared        the mesh shader, which draws the materials of numbers
     * @param readsMaterial whether the look reads the whole material; one that shows only the
     *                      base-colour image draws every material with {@code shared}
     * @param group         index into {@link #materialOfGroup}; a group without a material, or a
     *                      negative one, draws a plain matte surface
     * @param plain         display colour of that plain surface
     * @return the program in use
     */
    public ShaderProgram bind(ShaderProgram shared, boolean readsMaterial, int group, Vector4f plain) {
        int index = group < 0 ? MaterialSet.NO_MATERIAL : materialOfGroup.get(group);
        boolean covered = index >= 0;
        boolean value = drawsValue(group);
        if (value || readsMaterial && covered && shaders[index] != null && shaders[index].linked) {
            SurfaceShader written = value ? valueShader : shaders[index];
            SurfaceFunction function = materials[index].surface;
            written.use();
            written.setVec4(HalfEdgeMeshRuntime.SOLIDCOLOR, displayColour(function.baseColor));
            written.setFloat(METALLIC_FACTOR, function.metallic);
            written.setFloat(ROUGHNESS_FACTOR, function.roughness);
            written.setInt("surfaceLabel", written.source.labelOf(labelsOfGroup.get(group)));
            return written;
        }
        shared.use();
        shared.setVec4(HalfEdgeMeshRuntime.SOLIDCOLOR,
                covered ? displayColour(materials[index].baseColorFactor) : plain);
        shared.setFloat(METALLIC_FACTOR, covered ? materials[index].metallicFactor : 0f);
        shared.setFloat(ROUGHNESS_FACTOR,
                covered ? materials[index].roughnessFactor : ROUGHNESS_WITHOUT_MATERIAL);
        shared.setFloat("projectionSize", covered ? repeatSize[index] : 0f);
        for (int unit = MAP_SAMPLERS.length - 1; unit >= 0; unit--) {
            boolean mapped = covered && maps[index][unit] != null;
            shared.setBool(MAP_FLAGS[unit], mapped);
            if (mapped) {
                shared.setTexture(MAP_SAMPLERS[unit], maps[index][unit],
                        Platforms.gl().TEXTURE0() + unit, unit);
            }
        }
        Platforms.gl().activeTexture(Platforms.gl().TEXTURE0());
        return shared;
    }

    /**
     * The material covering a face.
     *
     * @param face sparse face id
     * @return index into {@link #materials}, or {@link MaterialSet#NO_MATERIAL} when none covers it
     */
    public int materialAt(int face) {
        int index = materialOfFaceId == null ? 0
                : face < materialOfFaceId.length() ? materialOfFaceId.get(face) : MaterialSet.NO_MATERIAL;
        return index < materials.length ? index : MaterialSet.NO_MATERIAL;
    }

    /**
     * The material at a picked point: its name, and its metallic and roughness there, read from
     * the texel nearest the one the surface pass samples.
     *
     * @param mesh   the surface picked
     * @param picker the hit: face, corner weights and point
     * @return {@code "steel: metallic 1.0, roughness 0.41"}, {@code "steel: lib/glsl/steel.glsl"}
     *         for a material drawn by GLSL, whose values only the graphics card knows, or empty
     *         where no material covers the face
     */
    public String readout(MeshTopology mesh, SurfacePicker picker) {
        int face = picker.faceId;
        int index = materialAt(face);
        if (index < 0) {
            return "";
        }
        MaterialData material = materials[index];
        if (shaders[index] != null && shaders[index].linked) {
            return material.name + ": " + material.surface.file.name;
        }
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

    /** Release every map's texture and every GLSL material's program. */
    public void delete() {
        Set<SurfaceShader> own = new HashSet<>(Arrays.asList(shaders));
        own.add(valueShader);
        own.remove(null);
        own.forEach(SurfaceShader::delete);
        for (Texture[] materialMaps : maps) {
            for (Texture texture : materialMaps) {
                if (texture != null) {
                    texture.delete();
                }
            }
        }
    }
}
