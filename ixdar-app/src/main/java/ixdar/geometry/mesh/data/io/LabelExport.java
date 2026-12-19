package ixdar.geometry.mesh.data.io;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.joml.Vector4f;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.graphics.image.PixelImage;
import ixdar.graphics.image.PngWriter;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.color.Palettes;
import ixdar.nodegraph.nodes.data.TagGeometryNode;

/**
 * A bundle's labels and tags resolved onto an exported mesh: vertex membership per label, and the
 * triangles grouped by dominant label. Names are sorted, so output depends on the geometry alone.
 */
public final class LabelExport {

    public static final String UNLABELLED_MATERIAL_NAME = "unlabelled";

    public static final String ATTRIBUTE_PREFIX = "_LABEL_";

    public static final int NO_LABEL = -1;

    public static final int RGB_COMPONENTS = 3;

    public static final String MATERIAL_MARK = "ixdar_material";

    public static final int SAMPLER_REPEAT = 10497;

    public static final String PNG_MIME_TYPE = "image/png";

    public static final String PBR = "pbrMetallicRoughness";

    public static final String BASE_COLOR_FACTOR = "baseColorFactor";

    public static final String METALLIC_FACTOR = "metallicFactor";

    public static final String ROUGHNESS_FACTOR = "roughnessFactor";

    public static final String ANISOTROPY = "KHR_materials_anisotropy";

    public static final String DIFFUSE_TRANSMISSION = "KHR_materials_diffuse_transmission";

    public static final String TRANSMISSION = "KHR_materials_transmission";

    public static final String IOR = "KHR_materials_ior";

    private static final double DISPLAY_GAMMA = 2.2;

    /** Label names, sorted; {@link #memberOfVertex} is parallel to it. */
    public String[] names = new String[0];

    /** Per label, whether each exported vertex belongs to it. */
    public boolean[][] memberOfVertex = new boolean[0][];

    /**
     * Per label, the ascending exported vertices it holds when fewer than half the vertices
     * belong, so a file writes them as a sparse accessor; {@code null} for a label written dense.
     */
    public int[][] sparseVertices = new int[0][];

    /** Per primitive, the exported triangle corners of the faces whose dominant label it is. */
    public int[][] primitiveIndices = new int[0][];

    /** Per primitive, the index into {@link #names} of its label, or {@link #NO_LABEL}. */
    public int[] primitiveLabel = new int[0];

    /**
     * Per primitive, the index into {@link #materials} of the material its faces were given, or
     * {@link MaterialSet#NO_MATERIAL} for a primitive grouped by label.
     */
    public int[] primitiveMaterial = new int[0];

    /** Per primitive, its linear RGB base colour, {@link #RGB_COMPONENTS} floats. */
    public float[][] primitiveColour = new float[0][];

    /** The materials the export's faces were given, as {@link MeshExport#materials}. */
    public MaterialData[] materials = new MaterialData[0];

    /**
     * PNG files the written materials sample, in the order {@link #materialJson} first used them;
     * texture {@code n} samples image {@code n}.
     */
    public final List<byte[]> images = new ArrayList<>();

    /** The glTF extensions the written materials use, sorted. */
    public final TreeSet<String> extensionsUsed = new TreeSet<>();

    /** Whether the export carries UVs, without which no material image is referenced. */
    public boolean texturesWritten;

    /** Tags whose mask did not match the vertex count, as an upstream vertex-changing node leaves. */
    public final List<String> skippedTags = new ArrayList<>();

    /** Labels that mark no vertex, as a label whose point lies in a region a later label took. */
    public final List<String> emptyLabels = new ArrayList<>();

    private final GeometryBundle bundle;

    /**
     * Prepare the labels of one bundle; {@link #build} resolves them.
     *
     * @param bundle geometry whose {@link MeshLabels#SLOT} and tag slots are read, or {@code null}
     */
    public LabelExport(GeometryBundle bundle) {
        this.bundle = bundle;
    }

    /**
     * Resolve every label onto a built export: sorted names, vertex membership, and triangles
     * grouped by their face's material, else by the most specific label (fewest faces, then name).
     *
     * @param export a built export that keeps {@link MeshExport#denseOfVertexId},
     *               {@link MeshExport#sourceVertex} and {@link MeshExport#triangleFace}
     */
    public void build(MeshExport export) {
        MeshTopology mesh = bundle == null ? null : bundle.mesh();
        if (mesh == null || export.triangleCount() == 0) {
            return;
        }
        int faceCount = mesh.faceCount();
        int vertexCount = mesh.vertexCount();
        TreeMap<String, boolean[]> faceMaskByName = new TreeMap<>();
        TreeMap<String, boolean[]> vertexMaskByName = new TreeMap<>();
        TreeMap<String, Integer> colourByName = new TreeMap<>();

        MeshLabels resolved = MeshLabels.resolvedIn(bundle);
        if (!resolved.names.isEmpty()) {
            int[] labelOfFace = resolved.faceLabels;
            for (int label = 0; label < resolved.names.size(); label++) {
                boolean[] faces = new boolean[faceCount];
                boolean[] vertices = new boolean[vertexCount];
                for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                    if (labelOfFace[activeFace] != label) {
                        continue;
                    }
                    faces[activeFace] = true;
                    int faceId = mesh.faceIdAt(activeFace);
                    for (int corner = 0; corner < mesh.faceVertexCount(faceId); corner++) {
                        vertices[export.denseOfVertexId[mesh.faceVertexAt(faceId, corner)]] = true;
                    }
                }
                String name = resolved.names.get(label);
                faceMaskByName.merge(name, faces, LabelExport::union);
                vertexMaskByName.merge(name, vertices, LabelExport::union);
                colourByName.put(name, resolved.colouring.colourByNode[label]);
            }
        }

        Map<String, boolean[]> tags = TagGeometryNode.getTags(bundle);
        int nextEntry = colourByName.size() + Palettes.DARK.categories.length;
        for (Map.Entry<String, boolean[]> tag : new TreeMap<>(tags == null ? Map.<String, boolean[]>of() : tags).entrySet()) {
            boolean[] vertices = tag.getValue();
            if (vertices.length != vertexCount) {
                skippedTags.add(tag.getKey());
                continue;
            }
            faceMaskByName.merge(tag.getKey(), mesh.facesCoveredBy(vertices), LabelExport::union);
            vertexMaskByName.merge(tag.getKey(), vertices, LabelExport::union);
            if (!colourByName.containsKey(tag.getKey())) {
                colourByName.put(tag.getKey(), nextEntry++);
            }
        }

        for (Map.Entry<String, boolean[]> entry : new TreeMap<>(vertexMaskByName).entrySet()) {
            boolean any = false;
            for (boolean member : entry.getValue()) {
                any |= member;
            }
            if (!any) {
                emptyLabels.add(entry.getKey());
                faceMaskByName.remove(entry.getKey());
                vertexMaskByName.remove(entry.getKey());
            }
        }
        names = faceMaskByName.keySet().toArray(new String[0]);
        materials = export.materials;
        texturesWritten = export.vertexUv != null;
        if (names.length == 0 && materials.length == 0) {
            return;
        }
        boolean[][] faceMasks = faceMaskByName.values().toArray(new boolean[0][]);
        int[] facesOfLabel = new int[names.length];
        for (int label = 0; label < names.length; label++) {
            for (boolean covered : faceMasks[label]) {
                facesOfLabel[label] += covered ? 1 : 0;
            }
        }
        int firstLabelGroup = materials.length;
        int unlabelledGroup = firstLabelGroup + names.length;
        int[] groupOfFace = new int[faceCount];
        Arrays.fill(groupOfFace, unlabelledGroup);
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int material = export.materialOfFace[activeFace];
            for (int label = 0; material < 0 && label < names.length; label++) {
                if (faceMasks[label][activeFace] && (groupOfFace[activeFace] == unlabelledGroup
                        || facesOfLabel[label] < facesOfLabel[groupOfFace[activeFace] - firstLabelGroup])) {
                    groupOfFace[activeFace] = firstLabelGroup + label;
                }
            }
            groupOfFace[activeFace] = material >= 0 ? material : groupOfFace[activeFace];
        }

        memberOfVertex = new boolean[names.length][export.vertexCount()];
        sparseVertices = new int[names.length][];
        boolean[][] vertexMasks = vertexMaskByName.values().toArray(new boolean[0][]);
        for (int label = 0; label < names.length; label++) {
            int[] members = new int[export.vertexCount()];
            int memberCount = 0;
            for (int vertex = 0; vertex < export.vertexCount(); vertex++) {
                memberOfVertex[label][vertex] = vertexMasks[label][export.sourceVertex[vertex]];
                if (memberOfVertex[label][vertex]) {
                    members[memberCount++] = vertex;
                }
            }
            if (memberCount * 2 < export.vertexCount()) {
                sparseVertices[label] = Arrays.copyOf(members, memberCount);
            }
        }

        int[][] indicesOfGroup = export.trianglesByGroup(groupOfFace, unlabelledGroup + 1);
        int primitives = (int) Arrays.stream(indicesOfGroup).filter(indices -> indices.length > 0)
                .count();
        primitiveIndices = new int[primitives][];
        primitiveLabel = new int[primitives];
        primitiveMaterial = new int[primitives];
        primitiveColour = new float[primitives][];
        int primitive = 0;
        for (int group = 0; group <= unlabelledGroup; group++) {
            if (indicesOfGroup[group].length == 0) {
                continue;
            }
            int label = group - firstLabelGroup;
            primitiveIndices[primitive] = indicesOfGroup[group];
            primitiveMaterial[primitive] = group < firstLabelGroup ? group : MaterialSet.NO_MATERIAL;
            primitiveLabel[primitive] = label >= 0 && label < names.length ? label : NO_LABEL;
            Vector4f colour = label < 0 ? new Vector4f(materials[group].baseColorFactor)
                    : label == names.length ? Palettes.DARK.mutedText.toVector4f()
                    : Palette.shadedEntry(Palettes.DARK.categories, colourByName.get(names[label]))
                            .toVector4f();
            primitiveColour[primitive] = label < 0 ? new float[] { colour.x, colour.y, colour.z }
                    : new float[] { linear(colour.x), linear(colour.y), linear(colour.z) };
            primitive++;
        }
    }

    /**
     * The glTF material of each primitive: the PBR material its faces were given, with its images,
     * KHR extensions and {@link #MATERIAL_MARK} in its extras, else a plain colour named after its
     * label. Fills {@link #images} and {@link #extensionsUsed} as it goes.
     *
     * @return one material's JSON per primitive, in primitive order
     * @throws IOException if an image cannot be encoded
     */
    public List<String> materialsJson() throws IOException {
        List<String> written = new ArrayList<>();
        for (int primitive = 0; primitive < primitiveIndices.length; primitive++) {
            int label = primitiveLabel[primitive];
            float[] colour = primitiveColour[primitive];
            if (primitiveMaterial[primitive] == MaterialSet.NO_MATERIAL) {
                written.add(GltfJson.object(GltfMeshParser.NAME,
                        GltfJson.text(label == NO_LABEL ? UNLABELLED_MATERIAL_NAME : names[label]),
                        PBR, GltfJson.object(
                                BASE_COLOR_FACTOR, GltfJson.floats(colour[0], colour[1], colour[2], 1f),
                                METALLIC_FACTOR, GltfJson.decimal(0f),
                                ROUGHNESS_FACTOR, GltfJson.decimal(1f))));
                continue;
            }
            MaterialData material = materials[primitiveMaterial[primitive]];
            List<String> pbr = new ArrayList<>(List.of(
                    BASE_COLOR_FACTOR, GltfJson.floats(material.baseColorFactor),
                    METALLIC_FACTOR, GltfJson.decimal(material.metallicFactor),
                    ROUGHNESS_FACTOR, GltfJson.decimal(material.roughnessFactor)));
            List<String> members = new ArrayList<>(List.of(GltfMeshParser.NAME,
                    GltfJson.text(material.name == null ? MATERIAL_MARK : material.name),
                    "extras", GltfJson.object(MATERIAL_MARK, "true")));
            if (texturesWritten && material.baseColorRgba != null) {
                pbr.addAll(List.of("baseColorTexture", textureJson(material.baseColorRgba,
                        material.baseColorWidth, material.baseColorHeight)));
            }
            if (texturesWritten && material.metallicRoughnessRgba != null) {
                pbr.addAll(List.of("metallicRoughnessTexture", textureJson(
                        material.metallicRoughnessRgba, material.metallicRoughnessWidth,
                        material.metallicRoughnessHeight)));
            }
            if (texturesWritten && material.normalRgba != null) {
                members.addAll(List.of("normalTexture", textureJson(material.normalRgba,
                        material.normalWidth, material.normalHeight)));
            }
            List<String> extensions = new ArrayList<>();
            if (material.anisotropy > 0f) {
                extensions.addAll(List.of(ANISOTROPY, GltfJson.object("anisotropyStrength",
                        GltfJson.decimal(material.anisotropy))));
            }
            if (material.subsurface > 0f) {
                extensions.addAll(List.of(DIFFUSE_TRANSMISSION, GltfJson.object(
                        "diffuseTransmissionFactor", GltfJson.decimal(material.subsurface),
                        "diffuseTransmissionColorFactor", GltfJson.floats(material.baseColorFactor[0],
                                material.baseColorFactor[1], material.baseColorFactor[2]))));
            }
            if (material.transmission > 0f) {
                extensions.addAll(List.of(TRANSMISSION, GltfJson.object("transmissionFactor",
                        GltfJson.decimal(material.transmission))));
            }
            if (material.transmission > 0f || material.ior != MaterialData.DEFAULT_IOR) {
                extensions.addAll(List.of(IOR, GltfJson.object("ior", GltfJson.decimal(material.ior))));
            }
            for (int member = 0; member < extensions.size(); member += 2) {
                extensionsUsed.add(extensions.get(member));
            }
            if (!extensions.isEmpty()) {
                members.addAll(List.of("extensions",
                        GltfJson.object(extensions.toArray(new String[0]))));
            }
            members.addAll(List.of(PBR, GltfJson.object(pbr.toArray(new String[0]))));
            written.add(GltfJson.object(members.toArray(new String[0])));
        }
        return written;
    }

    /**
     * The bytes {@link #putImages} writes: every image padded to whole words.
     *
     * @return the byte count
     */
    public int imageBytes() {
        int bytes = 0;
        for (byte[] png : images) {
            bytes += GltfLayout.paddedLength(png.length);
        }
        return bytes;
    }

    /**
     * Write every image into a binary buffer, each padded to whole words, as
     * {@link #imageMembers} lays their views out.
     *
     * @param buffer the binary chunk, positioned after everything before the images
     */
    public void putImages(ByteBuffer buffer) {
        for (byte[] png : images) {
            buffer.put(png);
            buffer.position(buffer.position() + GltfLayout.paddedLength(png.length) - png.length);
        }
    }

    /**
     * The document members the written materials need: images, textures and a repeating sampler
     * when any image was written, and extensionsUsed when any extension was.
     *
     * @param layout the document's layout, every accessor already added; gains one view per image
     * @return alternating member name and rendered value
     */
    public List<String> imageMembers(GltfLayout layout) {
        List<String> members = new ArrayList<>();
        List<String> imageJson = new ArrayList<>();
        List<String> textureJson = new ArrayList<>();
        for (int image = 0; image < images.size(); image++) {
            imageJson.add(GltfJson.object(GltfMeshParser.BUFFER_VIEW,
                    GltfJson.number(layout.addRawView(images.get(image).length)),
                    "mimeType", GltfJson.text(PNG_MIME_TYPE)));
            textureJson.add(GltfJson.object("sampler", GltfJson.number(0),
                    "source", GltfJson.number(image)));
        }
        if (!images.isEmpty()) {
            members.addAll(List.of("images", GltfJson.array(imageJson),
                    "textures", GltfJson.array(textureJson),
                    "samplers", GltfJson.array(List.of(GltfJson.object(
                            "wrapS", GltfJson.number(SAMPLER_REPEAT),
                            "wrapT", GltfJson.number(SAMPLER_REPEAT))))));
        }
        List<String> used = new ArrayList<>();
        for (String extension : extensionsUsed) {
            used.add(GltfJson.text(extension));
        }
        if (!used.isEmpty()) {
            members.addAll(List.of("extensionsUsed", GltfJson.array(used)));
        }
        return members;
    }

    /**
     * A texture reference to a material image, encoding it as the next PNG in {@link #images}.
     *
     * @param rgba RGBA8 pixels, rows bottom-up as {@link MaterialData} stores them
     * @param width width in pixels
     * @param height height in pixels
     * @return the reference's JSON, its index the image's
     * @throws IOException if the PNG cannot be encoded
     */
    private String textureJson(byte[] rgba, int width, int height) throws IOException {
        PixelImage image = new PixelImage(width, height);
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                int at = (row * width + column) * MaterialData.RGBA_BYTES;
                image.set(column, height - 1 - row, PixelImage.OPAQUE
                        | (rgba[at] & MaterialData.CHANNEL_MAX) << PixelImage.RED_SHIFT
                        | (rgba[at + 1] & MaterialData.CHANNEL_MAX) << PixelImage.CHANNEL_BITS
                        | rgba[at + 2] & MaterialData.CHANNEL_MAX);
            }
        }
        images.add(PngWriter.toBytes(image));
        return GltfJson.object(GltfMeshParser.INDEX, GltfJson.number(images.size() - 1));
    }

    /**
     * The mesh {@code extras} naming every label, the vertex attribute prefix, the triangle count
     * each label's material covers and any tag that was skipped.
     *
     * @return the extras' JSON
     */
    public String extrasJson() {
        List<String> labelNames = new ArrayList<>();
        for (String name : names) {
            labelNames.add(GltfJson.text(name));
        }
        List<String> trianglesByLabel = new ArrayList<>();
        for (int primitive = 0; primitive < primitiveIndices.length; primitive++) {
            if (primitiveLabel[primitive] != NO_LABEL) {
                trianglesByLabel.add(names[primitiveLabel[primitive]]);
                trianglesByLabel.add(GltfJson.number(
                        primitiveIndices[primitive].length / MeshExport.CORNERS_PER_TRIANGLE));
            }
        }
        List<String> skipped = new ArrayList<>();
        for (String tag : skippedTags) {
            skipped.add(GltfJson.text(tag));
        }
        List<String> empty = new ArrayList<>();
        for (String label : emptyLabels) {
            empty.add(GltfJson.text(label));
        }
        return GltfJson.object("ixdar", GltfJson.object(
                "empty_labels", GltfJson.array(empty),
                "label_attribute_prefix", GltfJson.text(ATTRIBUTE_PREFIX),
                "labels", GltfJson.array(labelNames),
                "skipped_tags", GltfJson.array(skipped),
                "triangles_by_label", GltfJson.object(trianglesByLabel.toArray(new String[0])),
                "unlabelled_material", GltfJson.text(UNLABELLED_MATERIAL_NAME)));
    }

    /**
     * Two masks merged, as one name given by both a label and a tag.
     *
     * @param first one mask
     * @param second another of the same length
     * @return a mask set wherever either is
     */
    private static boolean[] union(boolean[] first, boolean[] second) {
        boolean[] merged = first.clone();
        for (int slot = 0; slot < merged.length; slot++) {
            merged[slot] |= second[slot];
        }
        return merged;
    }

    /**
     * One display colour channel as the linear value glTF base colours use.
     *
     * @param channel red, green or blue in 0 to 1 as a palette holds it
     * @return the channel in linear light
     */
    private static float linear(float channel) {
        return (float) Math.pow(channel, DISPLAY_GAMMA);
    }
}
