package ixdar.geometry.mesh.data.io;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.joml.Vector4f;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.rings.RingRegions;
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

    /** Per primitive, its linear RGB base colour, {@link #RGB_COMPONENTS} floats. */
    public float[][] primitiveColour = new float[0][];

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
     * Whether any label reached the export.
     *
     * @return true when {@link #names} is not empty
     */
    public boolean hasLabels() {
        return names.length > 0;
    }

    /**
     * Resolve every label onto a built export: sorted names, vertex membership, and the triangles
     * grouped by the most specific label covering their face (the one covering the fewest faces,
     * the first by name on a tie). Leaves everything empty when the bundle carries no label.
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

        MeshLabels labels = MeshLabels.inBundle(bundle);
        if (!labels.names.isEmpty()) {
            RingRegions regions = bundle.slots().get(RingRegions.SLOT) instanceof RingRegions held
                    && held.mesh == mesh ? held : RingRegions.ofBundle(bundle, "");
            MeshLabels resolved = new MeshLabels(labels);
            resolved.resolve(regions, Palettes.DARK.categories);
            for (int label = 0; label < resolved.names.size(); label++) {
                boolean[] faces = new boolean[faceCount];
                boolean[] vertices = new boolean[vertexCount];
                for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                    if (resolved.labelByRegion[regions.regionByActiveFace[activeFace]] != label) {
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
            boolean[] faces = new boolean[faceCount];
            for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                int faceId = mesh.faceIdAt(activeFace);
                boolean covered = true;
                for (int corner = 0; corner < mesh.faceVertexCount(faceId) && covered; corner++) {
                    covered = vertices[export.denseOfVertexId[mesh.faceVertexAt(faceId, corner)]];
                }
                faces[activeFace] = covered;
            }
            faceMaskByName.merge(tag.getKey(), faces, LabelExport::union);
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
        if (names.length == 0) {
            return;
        }
        boolean[][] faceMasks = faceMaskByName.values().toArray(new boolean[0][]);
        int[] facesOfLabel = new int[names.length];
        for (int label = 0; label < names.length; label++) {
            for (boolean covered : faceMasks[label]) {
                facesOfLabel[label] += covered ? 1 : 0;
            }
        }
        int unlabelledGroup = names.length;
        int[] groupOfFace = new int[faceCount];
        Arrays.fill(groupOfFace, unlabelledGroup);
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            for (int label = 0; label < names.length; label++) {
                if (faceMasks[label][activeFace] && (groupOfFace[activeFace] == unlabelledGroup
                        || facesOfLabel[label] < facesOfLabel[groupOfFace[activeFace]])) {
                    groupOfFace[activeFace] = label;
                }
            }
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

        int groups = names.length + 1;
        int[] cornersOfGroup = new int[groups];
        for (int triangle = 0; triangle < export.triangleCount(); triangle++) {
            cornersOfGroup[groupOfFace[export.triangleFace[triangle]]]
                    += MeshExport.CORNERS_PER_TRIANGLE;
        }
        int[][] indicesOfGroup = new int[groups][];
        for (int group = 0; group < groups; group++) {
            indicesOfGroup[group] = new int[cornersOfGroup[group]];
        }
        int[] filled = new int[groups];
        for (int triangle = 0; triangle < export.triangleCount(); triangle++) {
            int group = groupOfFace[export.triangleFace[triangle]];
            System.arraycopy(export.triangleIndices, triangle * MeshExport.CORNERS_PER_TRIANGLE,
                    indicesOfGroup[group], filled[group], MeshExport.CORNERS_PER_TRIANGLE);
            filled[group] += MeshExport.CORNERS_PER_TRIANGLE;
        }
        int primitives = (int) Arrays.stream(indicesOfGroup).filter(indices -> indices.length > 0)
                .count();
        primitiveIndices = new int[primitives][];
        primitiveLabel = new int[primitives];
        primitiveColour = new float[primitives][];
        int primitive = 0;
        for (int group = 0; group < groups; group++) {
            if (indicesOfGroup[group].length == 0) {
                continue;
            }
            primitiveIndices[primitive] = indicesOfGroup[group];
            primitiveLabel[primitive] = group == names.length ? NO_LABEL : group;
            Vector4f colour = group == names.length ? Palettes.DARK.mutedText.toVector4f()
                    : Palette.shadedEntry(Palettes.DARK.categories, colourByName.get(names[group]))
                            .toVector4f();
            primitiveColour[primitive] = new float[] { linear(colour.x), linear(colour.y),
                    linear(colour.z) };
            primitive++;
        }
    }

    /**
     * The glTF material of one primitive: a plain metallic-roughness colour named after its label.
     *
     * @param primitive index into {@link #primitiveIndices}
     * @return the material's JSON
     */
    public String materialJson(int primitive) {
        int label = primitiveLabel[primitive];
        float[] colour = primitiveColour[primitive];
        return GltfJson.object(
                "name", GltfJson.text(label == NO_LABEL ? UNLABELLED_MATERIAL_NAME : names[label]),
                "pbrMetallicRoughness", GltfJson.object(
                        "baseColorFactor", GltfJson.floats(colour[0], colour[1], colour[2], 1f),
                        "metallicFactor", GltfJson.decimal(0f),
                        "roughnessFactor", GltfJson.decimal(1f)));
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
