package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.RingBundle;
import ixdar.geometry.mesh.data.io.GltfMeshParser;
import ixdar.geometry.mesh.data.io.GltfMeshWriter;
import ixdar.geometry.mesh.data.io.LabelExport;
import ixdar.geometry.mesh.data.io.MeshExport;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.data.LabelRegionNode;

/**
 * Labels in a GLB on {@link RingRegionsTest#cappedCylinder} cut by three rings: each label is a
 * 0/1 {@code _LABEL_<name>} vertex attribute and a plain material of its own on its own primitive,
 * the names ride in the mesh extras, and the bytes do not depend on the order labels were given.
 */
class GltfLabelExportTest {

    private static final int[] RING_ROWS = { 2, 4, 6 };

    private static final String LOWER = "lower";

    private static final String TOP = "top";

    private static final String[] LABEL_NAMES = { TOP, LOWER };

    private static final String[] LABEL_POINTS = { "0.000000,0.000000,4.000000",
            "1.000000,0.000000,1.500000" };

    private static final String FOOT = "foot";

    private static final String SHORT_MASK = "short";

    private static final String ALPHA = "alpha";

    private static final String BETA = "beta";

    private static final String ATTRIBUTE_PREFIX = "_LABEL_";

    private static final String ATTRIBUTES = "attributes";

    private static final String MATERIALS = "materials";

    private static final String MESHES = "meshes";

    private static final String PRIMITIVES = "primitives";

    private static final String NAME = "name";

    private static final String EXTRAS = "extras";

    private static final String IXDAR = "ixdar";

    private static final String SPARSE = "sparse";

    private static final int GLB_JSON_LENGTH_OFFSET = 12;

    private static final int GLB_JSON_OFFSET = 20;

    private static final int BYTES_PER_WORD = 4;

    private static final int SEGMENTS = RingRegionsTest.SEGMENTS_AROUND;

    private static final int LOWER_BAND_ROWS = RING_ROWS[1] - RING_ROWS[0];

    @Test
    void everyLabelIsAnAttributeAndAMaterialOnItsOwnPrimitive(@TempDir Path directory)
            throws IOException {
        Path file = directory.resolve("labelled.glb");

        GltfMeshWriter.write(labelledCylinder(), file);
        byte[] bytes = Files.readAllBytes(file);
        JsonObject document = json(bytes);

        JsonObject mesh = document.getAsJsonArray(MESHES).get(0).getAsJsonObject();
        JsonArray primitives = mesh.getAsJsonArray(PRIMITIVES);
        assertEquals(3, primitives.size(), "lower, top and the unlabelled rest");
        assertEquals(LOWER, materialName(document, 0));
        assertEquals(TOP, materialName(document, 1));
        assertEquals(LabelExport.UNLABELLED_MATERIAL_NAME, materialName(document, 2));
        for (int primitive = 0; primitive < primitives.size(); primitive++) {
            assertEquals(primitive, primitives.get(primitive).getAsJsonObject()
                    .get("material").getAsInt(), "one material per primitive");
        }
        JsonObject attributes = primitives.get(0).getAsJsonObject().getAsJsonObject(ATTRIBUTES);
        float[] lower = floats(document, bytes, attributes.get(ATTRIBUTE_PREFIX + LOWER).getAsInt());
        float[] top = floats(document, bytes, attributes.get(ATTRIBUTE_PREFIX + TOP).getAsInt());
        assertEquals(SEGMENTS * (LOWER_BAND_ROWS + 1), sum(lower),
                "the lower band's faces touch its three vertex rows");
        assertEquals(SEGMENTS * (RingRegionsTest.SIDE_ROWS - RING_ROWS[2] + 1) + 1, sum(top),
                "the top region's rows and its cap centre");

        JsonObject extras = mesh.getAsJsonObject(EXTRAS).getAsJsonObject(IXDAR);
        JsonObject counts = extras.getAsJsonObject("triangles_by_label");
        assertEquals(2 * SEGMENTS * LOWER_BAND_ROWS, counts.get(LOWER).getAsInt());
        assertEquals(2 * SEGMENTS * (RingRegionsTest.SIDE_ROWS - RING_ROWS[2]) + SEGMENTS,
                counts.get(TOP).getAsInt());
        assertEquals("[\"" + LOWER + "\",\"" + TOP + "\"]", extras.getAsJsonArray("labels").toString());
        assertEquals(RingRegionsTest.cappedCylinder().faceCount(),
                MeshLoader.load(file.toString()).faceCount(),
                "the split primitives reload as the same faces");
    }

    @Test
    void aTagBecomesAnAttributeAndAMaterialAndLoadsBackAsTheSameFaces(@TempDir Path directory)
            throws IOException {
        MeshTopology cylinder = RingRegionsTest.cappedCylinder();
        boolean[] foot = new boolean[cylinder.faceCount()];
        for (int face = 0; face < 2 * SEGMENTS; face++) {
            foot[face] = true;
        }
        MeshLabels tags = new MeshLabels(cylinder.faceIdBound());
        tags.putActiveFaces(FOOT, cylinder, foot);
        Path file = directory.resolve("tagged.glb");

        GltfMeshWriter.write(GeometryBundle.ofMesh(cylinder).withSlot(MeshLabels.SLOT, tags), file);
        byte[] bytes = Files.readAllBytes(file);
        JsonObject document = json(bytes);

        JsonObject mesh = document.getAsJsonArray(MESHES).get(0).getAsJsonObject();
        JsonObject attributes = mesh.getAsJsonArray(PRIMITIVES).get(0).getAsJsonObject()
                .getAsJsonObject(ATTRIBUTES);
        assertEquals(FOOT, materialName(document, 0));
        assertEquals(2 * SEGMENTS, sum(floats(document, bytes,
                attributes.get(ATTRIBUTE_PREFIX + FOOT).getAsInt())),
                "the bottom row of faces touches the two bottom vertex rows");
        GeometryBundle loaded = MeshLoader.loadBundle(file.toString());
        MeshLabels loadedTags = MeshLabels.of(loaded);
        assertEquals(List.of(FOOT), loadedTags.names);
        int loadedFoot = 0;
        for (boolean tagged : loadedTags.activeFaceMask(0, loaded.mesh())) {
            loadedFoot += tagged ? 1 : 0;
        }
        assertEquals(2 * SEGMENTS, loadedFoot, "load_mesh reads the material back as the faces' tag");
    }

    @Test
    void tagsMadeForAnotherMeshAreSkipped(@TempDir Path directory) throws IOException {
        MeshTopology cylinder = RingRegionsTest.cappedCylinder();
        MeshLabels stale = new MeshLabels(3);
        stale.putEveryFace(SHORT_MASK);

        MeshExport export = GltfMeshWriter.write(GeometryBundle.ofMesh(cylinder).withSlot(MeshLabels.SLOT, stale),
                directory.resolve("stale.glb"));

        assertNull(export.labels, "tags of another mesh are not written, so the export carries no labels");
    }

    @Test
    void labelOrderDoesNotChangeTheBytes(@TempDir Path directory) throws IOException {
        MeshTopology cylinder = RingRegionsTest.cappedCylinder();
        boolean[] first = new boolean[cylinder.faceCount()];
        boolean[] second = new boolean[cylinder.faceCount()];
        first[0] = true;
        second[1] = true;
        MeshLabels forward = new MeshLabels(cylinder.faceIdBound());
        forward.putActiveFaces(ALPHA, cylinder, first);
        forward.putActiveFaces(BETA, cylinder, second);
        MeshLabels backward = new MeshLabels(cylinder.faceIdBound());
        backward.putActiveFaces(BETA, cylinder, second);
        backward.putActiveFaces(ALPHA, cylinder, first);
        Path one = directory.resolve("one.glb");
        Path other = directory.resolve("other.glb");
        Path again = directory.resolve("again.glb");
        Path againOther = directory.resolve("again_other.glb");

        GltfMeshWriter.write(GeometryBundle.ofMesh(cylinder).withSlot(MeshLabels.SLOT, forward), one);
        GltfMeshWriter.write(GeometryBundle.ofMesh(cylinder).withSlot(MeshLabels.SLOT, backward), other);
        GltfMeshWriter.write(labelledCylinder(), again);
        GltfMeshWriter.write(labelledCylinder(), againOther);

        assertArrayEquals(Files.readAllBytes(one), Files.readAllBytes(other));
        assertArrayEquals(Files.readAllBytes(again), Files.readAllBytes(againOther));
    }

    @Test
    void aBundleWithoutLabelsKeepsOneMateriallessPrimitive(@TempDir Path directory)
            throws IOException {
        Path file = directory.resolve("plain.glb");

        GltfMeshWriter.write(GeometryBundle.ofMesh(RingRegionsTest.cappedCylinder()), file);
        JsonObject document = json(Files.readAllBytes(file));

        assertEquals(0, document.getAsJsonArray(MATERIALS).size());
        assertEquals(1, document.getAsJsonArray(MESHES).get(0).getAsJsonObject()
                .getAsJsonArray(PRIMITIVES).size());
    }

    /**
     * The cylinder with three ring marks and the {@code lower} and {@code top} labels as the DSL
     * statements build them.
     *
     * @return the labelled bundle
     */
    private static GeometryBundle labelledCylinder() {
        MeshTopology cylinder = RingRegionsTest.cappedCylinder();
        GeometryBundle bundle = GeometryBundle.ofMesh(cylinder);
        for (int ring = 0; ring < RING_ROWS.length; ring++) {
            boolean[] marks = new boolean[RingBundle.edgeIdCeiling(cylinder)];
            for (int segment = 0; segment < SEGMENTS; segment++) {
                marks[cylinder.edgeBetween(
                        cylinder.vertexIdAt(RING_ROWS[ring] * SEGMENTS + segment),
                        cylinder.vertexIdAt(RING_ROWS[ring] * SEGMENTS
                                + (segment + 1) % SEGMENTS))] = true;
            }
            bundle = EdgeMarks.with(bundle, "ring_" + ring, marks);
        }
        for (int label = 0; label < LABEL_NAMES.length; label++) {
            bundle = new MapNodeContext(new LabelRegionNode())
                    .with(LabelRegionNode.GEOMETRY, bundle)
                    .with(LabelRegionNode.LABEL, LABEL_NAMES[label])
                    .with(LabelRegionNode.POINTS, LABEL_POINTS[label])
                    .eval().output(LabelRegionNode.GEOMETRY_OUT, GeometryBundle.class);
        }
        return bundle;
    }

    private static String materialName(JsonObject document, int material) {
        return document.getAsJsonArray(MATERIALS).get(material).getAsJsonObject().get(NAME)
                .getAsString();
    }

    private static JsonObject json(byte[] glb) {
        int length = ByteBuffer.wrap(glb, GLB_JSON_LENGTH_OFFSET, BYTES_PER_WORD)
                .order(ByteOrder.LITTLE_ENDIAN).getInt();
        return JsonParser.parseString(new String(glb, GLB_JSON_OFFSET, length,
                StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static float[] floats(JsonObject document, byte[] glb, int accessor) {
        JsonObject described = document.getAsJsonArray("accessors").get(accessor)
                .getAsJsonObject();
        int jsonLength = ByteBuffer.wrap(glb, GLB_JSON_LENGTH_OFFSET, BYTES_PER_WORD)
                .order(ByteOrder.LITTLE_ENDIAN).getInt();
        int binaryStart = GLB_JSON_OFFSET + jsonLength + 2 * BYTES_PER_WORD;
        float[] values = new float[described.get(GltfMeshParser.COUNT).getAsInt()];
        JsonObject sparse = described.getAsJsonObject(SPARSE);
        int viewIndex = sparse == null ? described.get(GltfMeshParser.BUFFER_VIEW).getAsInt()
                : sparse.getAsJsonObject("indices").get(GltfMeshParser.BUFFER_VIEW).getAsInt();
        int start = binaryStart + document.getAsJsonArray("bufferViews").get(viewIndex)
                .getAsJsonObject().get(GltfMeshParser.BYTE_OFFSET).getAsInt();
        if (sparse == null) {
            ByteBuffer.wrap(glb, start, values.length * BYTES_PER_WORD)
                    .order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(values);
            return values;
        }
        ByteBuffer indices = ByteBuffer.wrap(glb, start,
                sparse.get(GltfMeshParser.COUNT).getAsInt() * BYTES_PER_WORD)
                .order(ByteOrder.LITTLE_ENDIAN);
        while (indices.hasRemaining()) {
            values[indices.getInt()] = 1f;
        }
        return values;
    }

    private static int sum(float[] flags) {
        int total = 0;
        for (float flag : flags) {
            total += (int) flag;
        }
        return total;
    }
}
