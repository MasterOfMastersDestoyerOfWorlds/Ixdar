package ixdar.nodegraph.nodes.data;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.glsl.SurfaceFile;
import ixdar.glsl.SurfaceFunction;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.graphics.render.color.Color;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.ModeConstraint;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.field.FieldBroadcast;
import ixdar.nodegraph.field.IntField;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.glsl.GlslImports;
import ixdar.numeric.noise.GradientNoise;
import ixdar.platform.Platforms;

/**
 * Gives the faces a label or selection picks one named physically based material (base colour,
 * metallic, roughness, noise relief, anisotropy, subsurface, transmission), which export_mesh
 * writes as a glTF material. A later call naming the same material replaces it everywhere.
 */
@MeshNodeAnnotation(id = "set_material", category = NodeCategory.FIELD_DATA)
public class SetMaterialNode implements MeshNode {

    public static final String POINT = "POINT";

    public static final String FACE = "FACE";

    public static final ModeConstraint DOMAIN_MODES =
            new ModeConstraint(FACE, List.of(FACE, POINT), Map.of());

    public static final int TEXTURE_SIZE = 256;

    public static final int TEXTURE_CELLS = 8;

    public static final int NOISE_OCTAVES = 3;

    public static final float DEFAULT_FEATURE_SIZE = 0.01f;

    public static final InputPort GEOMETRY =
            new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort MATERIAL = new InputPort("material", PortType.MATERIAL, null);
    public static final OutputPort MATERIAL_OUT = new OutputPort(MATERIAL.name, PortType.MATERIAL);
    public static final InputPort LABEL = new InputPort("label", PortType.STRING, "");
    public static final InputPort SELECTION = new InputPort("selection", PortType.BOOLEAN, true);
    public static final InputPort DOMAIN = new InputPort("domain", PortType.STRING, FACE, DOMAIN_MODES);
    public static final InputPort NAME = new InputPort("name", PortType.STRING, MATERIAL.name);
    public static final InputPort BASE_COLOR =
            new InputPort("base_color", PortType.VECTOR3, new Vector3Value(0.8f, 0.8f, 0.8f));
    public static final InputPort METALLIC = new InputPort("metallic", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort ROUGHNESS = new InputPort("roughness", PortType.FLOAT, 0.5f, 0f, 1f);
    public static final InputPort FEATURE_SIZE = new InputPort("feature_size", PortType.FLOAT,
            DEFAULT_FEATURE_SIZE, 0.0001f, 100f);
    public static final InputPort BUMP = new InputPort("bump", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort ROUGHNESS_NOISE =
            new InputPort("roughness_noise", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort COLOR_NOISE = new InputPort("color_noise", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort ANISOTROPY = new InputPort("anisotropy", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort SUBSURFACE = new InputPort("subsurface", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort TRANSMISSION =
            new InputPort("transmission", PortType.FLOAT, 0f, 0f, 1f);
    public static final InputPort IOR =
            new InputPort("ior", PortType.FLOAT, MaterialData.DEFAULT_IOR, 1f, 3f);
    public static final InputPort SEED = new InputPort("seed", PortType.INT, 0, 0f, 1000000f);
    public static final InputPort GLSL = new InputPort("glsl", PortType.STRING, "");
    public static final OutputPort GEOMETRY_OUT =
            new OutputPort(GEOMETRY.name, PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, LABEL, SELECTION, DOMAIN, NAME, BASE_COLOR, METALLIC, ROUGHNESS,
                FEATURE_SIZE, BUMP, ROUGHNESS_NOISE, COLOR_NOISE, ANISOTROPY, SUBSURFACE,
                TRANSMISSION, IOR, SEED, GLSL, MATERIAL);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY_OUT, MATERIAL_OUT);
    }

    @Override
    public String description() {
        return "Shades the faces of any geometry picked by a label or a selection with one named"
                + " physically based material (a shader: base colour, metallic, roughness, a bump"
                + " or normal map from noise, anisotropy, subsurface, transmission) that export_mesh"
                + " writes as a glTF PBR material, so many parts can share one steel, skin or wood.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.ofEntries(
                Map.entry(GEOMETRY.name, "Input/output: the same mesh, its picked faces now"
                        + " carrying the material; labels and every other slot pass through."),
                Map.entry(MATERIAL.name, "Omit geometry to define a reusable material. Pass its .material output"
                        + " here to reuse the entire finish in place of the appearance inputs. Label and selection"
                        + " still choose the faces to paint."),
                Map.entry(LABEL.name, "Label or tag whose faces take the material (add_label,"
                        + " ring_regions tag, tag_geometry); empty picks by selection alone."),
                Map.entry(SELECTION.name, "BOOLEAN field narrowing the pick, per face or per"
                        + " point as `domain` says; true everywhere by default."),
                Map.entry(DOMAIN.name, "FACE: the selection holds one value per face. POINT: one"
                        + " per vertex, as input_tag gives, and a face is picked when all its"
                        + " corners are."),
                Map.entry(NAME.name, "The material's name in the file, such as steel_blackened;"
                        + " a second material of the same name replaces the first."),
                Map.entry(BASE_COLOR.name, "Linear RGB albedo, 0 to 1, as glTF and Blender's"
                        + " Principled BSDF take it."),
                Map.entry(METALLIC.name, "0 for a dielectric (wood, skin, stone), 1 for a bare"
                        + " metal."),
                Map.entry(ROUGHNESS.name, "0 mirror-smooth to 1 fully matte."),
                Map.entry(FEATURE_SIZE.name, "World size of one noise feature, in the mesh's"
                        + " units, for the bump and both noises; the noise images repeat every "
                        + TEXTURE_CELLS + " features."),
                Map.entry(BUMP.name, "Depth of the noise relief in world units, written as a"
                        + " tangent-space normal map; 0 for a smooth surface."),
                Map.entry(ROUGHNESS_NOISE.name, "How far roughness wanders with the noise, as a"
                        + " fraction of `roughness`, written as a metallic-roughness map."),
                Map.entry(COLOR_NOISE.name, "How far the base colour wanders with the noise, as a"
                        + " fraction of it, written as a base-colour map."),
                Map.entry(ANISOTROPY.name, "KHR_materials_anisotropy strength: 0 round highlights,"
                        + " 1 fully brushed or stranded, as hair and brushed metal."),
                Map.entry(SUBSURFACE.name, "Share of light scattered under the surface, as in skin"
                        + " or wax, written as KHR_materials_diffuse_transmission."),
                Map.entry(TRANSMISSION.name, "KHR_materials_transmission: 0 opaque, 1 clear as"
                        + " glass or water."),
                Map.entry(IOR.name, "KHR_materials_ior index of refraction: 1.33 water, 1.5 glass."),
                Map.entry(SEED.name, "Which noise: the same seed gives the same relief."),
                Map.entry(GLSL.name, "A GLSL file the mesh viewer draws the material with, such as"
                        + " lib/glsl/stone.glsl, found like an import: beside the DSL file, in a folder"
                        + " above, or in Ixdar's bundled dsl/. The GLSL itself also works, as a string."
                        + " It defines `" + SurfaceFunction.SIGNATURE + "`, which changes s.baseColor,"
                        + " s.metallic, s.roughness and s.normal from what the number inputs say and ends"
                        + " in `return s;`;"
                        + " `label == LABEL_rim` is true on faces labelled or tagged rim: label is the"
                        + " smallest of the names the function mentions that covers the face, else -1."
                        + " Helpers come from library files it includes, found the same way:"
                        + " `#include \"lib/glsl/fractal.glsl\"` (fractal, fractalRelief), noise.glsl (noise,"
                        + " noiseRelief), hammer.glsl (dentRelief, round hammer blows) and raised.glsl (raised,"
                        + " a relief's slope as a normal); a film can keep its own beside its .dsl."
                        + " Saving the file or one it includes updates a running viewer."
                        + " Optionally define vec3 studioLighting(Surface s, StudioLight light) for Studio display RGB."
                        + " light.key and light.sky include cast shadows. light.position and light.normal are in model"
                        + " space. light.pixel and light.background supply framebuffer coordinates and palette color."
                        + " A GLB still holds the number inputs' look, not the GLSL's.")
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        Object supplied = ctx.getInput(MATERIAL.name, Object.class);
        PortType.MATERIAL.validate(MATERIAL.name, supplied);
        MaterialData material = (MaterialData) supplied;
        if (material == null) {
            Vector3Value color = FieldBroadcast.vector3ValueOrDefault(
                    ctx.getInput(BASE_COLOR.name, Object.class), (Vector3Value) BASE_COLOR.defaultValue);
            float roughness = number(ctx, ROUGHNESS);
            float featureSize = number(ctx, FEATURE_SIZE);
            float bump = number(ctx, BUMP);
            float roughnessNoise = number(ctx, ROUGHNESS_NOISE);
            float colorNoise = number(ctx, COLOR_NOISE);
            float colorScale = 1f + colorNoise;
            float roughnessFactor = Math.min(1f, roughness * (1f + roughnessNoise));
            boolean textured = bump > 0f || roughnessNoise > 0f || colorNoise > 0f;
            int seed = FieldBroadcast.intScalarOrDefault(ctx.getInput(SEED.name, Object.class), 0);
            float[] heights = new float[0];
            if (textured) {
                heights = new GradientNoise(seed).tileableHeights(TEXTURE_SIZE, TEXTURE_CELLS,
                        NOISE_OCTAVES);
            }
            int pixels = TEXTURE_SIZE * TEXTURE_SIZE;
            byte[] colorPixels = colorNoise > 0f ? new byte[pixels * MaterialData.RGBA_BYTES] : null;
            boolean roughnessMap = roughnessNoise > 0f && roughnessFactor > 0f;
            byte[] roughnessPixels = roughnessMap ? new byte[pixels * MaterialData.RGBA_BYTES] : null;
            for (int pixel = 0; textured && pixel < pixels; pixel++) {
                float shade = (1f + colorNoise * heights[pixel]) / colorScale;
                float rough = roughness * (1f + roughnessNoise * heights[pixel]) / roughnessFactor;
                if (colorPixels != null) {
                    float encoded = Color.srgb(shade);
                    MaterialData.putPixel(colorPixels, pixel, encoded, encoded, encoded);
                }
                if (roughnessPixels != null) {
                    MaterialData.putPixel(roughnessPixels, pixel, 1f, rough, 1f);
                }
            }
            int colorSize = colorPixels == null ? 0 : TEXTURE_SIZE;
            int roughnessSize = roughnessPixels == null ? 0 : TEXTURE_SIZE;
            float[] factor = { Math.min(1f, color.x() * colorScale), Math.min(1f, color.y() * colorScale),
                    Math.min(1f, color.z() * colorScale), 1f };
            material = new MaterialData(colorPixels, colorSize, colorSize,
                    roughnessPixels, roughnessSize, roughnessSize, factor, number(ctx, METALLIC),
                    roughnessMap ? roughnessFactor : roughness);
            Object nameInput = ctx.getInput(NAME.name, Object.class);
            material.name = nameInput instanceof String text && !text.isEmpty() ? text
                    : (String) NAME.defaultValue;
            if (bump > 0f) {
                material.normalRgba = MaterialData.normalMap(heights, TEXTURE_SIZE,
                        bump * TEXTURE_SIZE / (featureSize * TEXTURE_CELLS));
                material.normalWidth = TEXTURE_SIZE;
                material.normalHeight = TEXTURE_SIZE;
            }
            material.projectionSize = textured ? featureSize * TEXTURE_CELLS : 0f;
            material.anisotropy = number(ctx, ANISOTROPY);
            material.subsurface = number(ctx, SUBSURFACE);
            material.transmission = number(ctx, TRANSMISSION);
            material.ior = number(ctx, IOR);
            String glsl = ctx.getInput(GLSL.name, Object.class) instanceof String text ? text.trim() : "";
            if (!glsl.isEmpty()) {
                boolean written = glsl.indexOf('{') >= 0;
                Path path = written ? null : MeshLoader.resolve(ctx, glsl);
                SurfaceFile file;
                if (written) {
                    file = new SurfaceFile(material.name + " glsl", null, glsl);
                } else if (Platforms.files().isRegularFile(path)) {
                    file = GlslImports.read(glsl, path, new HashMap<>());
                } else {
                    file = GlslImports.find(ctx.sourceFolder(), null, glsl, new HashMap<>());
                }
                if (file == null) {
                    throw new IllegalArgumentException("set_material '" + material.name + "': no GLSL file '" + glsl
                            + "' beside the DSL file, in a folder above it, or in Ixdar's bundled dsl/");
                }
                material.surface = GlslImports.load(file, ctx.sourceFolder(), seed,
                        new float[] { color.x(), color.y(), color.z() }, number(ctx, METALLIC), roughness,
                        new HashMap<>());
            }
        }
        ctx.setOutput(MATERIAL_OUT.name, material);
        GeometryBundle base = ctx.getInput(GEOMETRY.name, GeometryBundle.class);
        MeshTopology mesh = base == null ? null : base.mesh();
        if (mesh == null || mesh.faceCount() == 0) {
            ctx.setOutput(GEOMETRY.name, base == null ? GeometryBundle.empty() : base);
            return;
        }
        int faceCount = mesh.faceCount();
        Object selection = FieldBroadcast.getInputOrDefault(ctx, SELECTION.name, true);
        boolean byPoint = POINT.equals(DOMAIN_MODES.normalize(ctx.getInput(DOMAIN.name, String.class)));
        boolean[] pointPicked = new boolean[byPoint ? mesh.vertexCount() : 0];
        for (int activeVertex = 0; activeVertex < pointPicked.length; activeVertex++) {
            pointPicked[activeVertex] = FieldBroadcast.boolAt(selection, activeVertex, true);
        }
        boolean[] picked = byPoint ? mesh.facesCoveredBy(pointPicked) : new boolean[faceCount];
        for (int activeFace = 0; !byPoint && activeFace < faceCount; activeFace++) {
            picked[activeFace] = FieldBroadcast.boolAt(selection, activeFace, true);
        }
        Object labelInput = ctx.getInput(LABEL.name, Object.class);
        String label = labelInput instanceof String text ? text : "";
        if (!label.isEmpty()) {
            Map<String, boolean[]> tags = TagGeometryNode.getTags(base);
            boolean[] tag = tags == null ? null : tags.get(label);
            boolean[] labelled = tag != null && tag.length == mesh.vertexCount()
                    ? mesh.facesCoveredBy(tag) : new boolean[faceCount];
            MeshLabels resolved = MeshLabels.resolvedIn(base);
            int labelIndex = resolved.names.indexOf(label);
            for (int activeFace = 0; labelIndex >= 0 && activeFace < faceCount; activeFace++) {
                labelled[activeFace] |= resolved.faceLabels[activeFace] == labelIndex;
            }
            for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                picked[activeFace] &= labelled[activeFace];
            }
        }

        List<MaterialData> materials = new ArrayList<>(List.of(MaterialSet.materialsOf(base)));
        int[] faceMaterial = new int[mesh.faceIdBound()];
        IntField previous = MaterialSet.faceMaterialOf(base);
        Arrays.fill(faceMaterial, previous == null && materials.size() == 1 ? 0 : MaterialSet.NO_MATERIAL);
        for (int faceId = 0; previous != null && faceId < Math.min(faceMaterial.length,
                previous.length()); faceId++) {
            faceMaterial[faceId] = previous.get(faceId);
        }
        int index = materials.size();
        for (int existing = 0; existing < materials.size(); existing++) {
            if (material.name.equals(materials.get(existing).name)) {
                index = existing;
            }
        }
        if (index == materials.size()) {
            materials.add(material);
        } else {
            materials.set(index, material);
        }
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            if (picked[activeFace]) {
                faceMaterial[mesh.faceIdAt(activeFace)] = index;
            }
        }
        ctx.setOutput(GEOMETRY.name, base.withoutSlot(MaterialData.SLOT)
                .withSlot(MaterialSet.SLOT, new MaterialSet(materials.toArray(new MaterialData[0])))
                .withSlot(MaterialSet.FACE_MATERIAL_SLOT, new IntField(faceMaterial)));
    }

    /**
     * A float port's value, its default when unconnected.
     *
     * @param ctx the node's inputs
     * @param port a FLOAT port of this node
     * @return the value
     */
    private static float number(NodeContext ctx, InputPort port) {
        return FieldBroadcast.floatScalarOrDefault(ctx.getInput(port.name, Object.class),
                ((Number) port.defaultValue).floatValue());
    }
}
