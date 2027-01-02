package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.io.GltfMeshWriter;
import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.data.SetMaterialNode;
import ixdar.geometry.mesh.data.labels.MeshLabels;

/**
 * set_material on a two-label cylinder ({@link RingRegionsTest#cappedCylinder}, tagged below and
 * above half height), exported and read back: two PBR materials on the right faces, labels intact.
 */
class GltfMaterialExportTest {

    private static final String LOWER = "lower";

    private static final String UPPER = "upper";

    private static final String STEEL = "steel_blackened";

    private static final String BRASS = "brass";

    private static final float HALF_HEIGHT = 2f;

    private static final float STEEL_ROUGHNESS = 0.35f;

    private static final float BRASS_ROUGHNESS = 0.3f;

    private static final float BUMP_DEPTH = 0.0003f;

    private static final float ANISOTROPY = 0.4f;

    private static final int GLB_JSON_LENGTH_OFFSET = 12;

    private static final int GLB_JSON_OFFSET = 20;

    private static final int BYTES_PER_WORD = 4;

    private static final String ATTRIBUTE_PREFIX = "_LABEL_";

    private static final float TOLERANCE = 1e-6f;

    @Test
    void eachLabelsMaterialComesBackOnItsOwnFacesWithTheLabelsIntact(@TempDir Path directory)
            throws IOException {
        MeshTopology cylinder = RingRegionsTest.cappedCylinder();
        boolean[] lower = new boolean[cylinder.vertexCount()];
        boolean[] upper = new boolean[cylinder.vertexCount()];
        for (int activeVertex = 0; activeVertex < cylinder.vertexCount(); activeVertex++) {
            float height = cylinder.vertexPosition(cylinder.vertexIdAt(activeVertex)).z;
            lower[activeVertex] = height <= HALF_HEIGHT;
            upper[activeVertex] = height >= HALF_HEIGHT;
        }
        MeshLabels tags = new MeshLabels(cylinder.faceIdBound());
        tags.putActiveFaces(LOWER, cylinder, cylinder.facesCoveredBy(lower));
        tags.putActiveFaces(UPPER, cylinder, cylinder.facesCoveredBy(upper));
        GeometryBundle tagged = GeometryBundle.ofMesh(cylinder).withSlot(MeshLabels.SLOT, tags);
        GeometryBundle steelOnLower = new MapNodeContext(new SetMaterialNode())
                .with(SetMaterialNode.GEOMETRY, tagged)
                .with(SetMaterialNode.LABEL, LOWER)
                .with(SetMaterialNode.NAME, STEEL)
                .with(SetMaterialNode.BASE_COLOR, new Vector3Value(0.05f, 0.05f, 0.055f))
                .with(SetMaterialNode.METALLIC, 1f)
                .with(SetMaterialNode.ROUGHNESS, STEEL_ROUGHNESS)
                .with(SetMaterialNode.BUMP, BUMP_DEPTH)
                .with(SetMaterialNode.ROUGHNESS_NOISE, 0.5f)
                .with(SetMaterialNode.ANISOTROPY, ANISOTROPY)
                .eval().output(SetMaterialNode.GEOMETRY_OUT, GeometryBundle.class);
        GeometryBundle shaded = new MapNodeContext(new SetMaterialNode())
                .with(SetMaterialNode.GEOMETRY, steelOnLower)
                .with(SetMaterialNode.LABEL, UPPER)
                .with(SetMaterialNode.NAME, BRASS)
                .with(SetMaterialNode.BASE_COLOR, new Vector3Value(0.8f, 0.55f, 0.2f))
                .with(SetMaterialNode.METALLIC, 1f)
                .with(SetMaterialNode.ROUGHNESS, BRASS_ROUGHNESS)
                .eval().output(SetMaterialNode.GEOMETRY_OUT, GeometryBundle.class);
        Path file = directory.resolve("shaded.glb");

        GltfMeshWriter.write(shaded, file);
        GeometryBundle reread = MeshLoader.loadBundle(file.toString());

        MaterialSet set = MaterialSet.of(reread);
        assertNotNull(set, "the assigned materials come back as a material set");
        assertEquals(2, set.materials.length);
        MeshTopology mesh = reread.mesh();
        int[] materialOfFace = MaterialSet.materialOfActiveFace(reread);
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            Vector3f centroid = mesh.faceCentroid(mesh.faceIdAt(activeFace));
            MaterialData material = set.get(materialOfFace[activeFace]);
            assertNotNull(material, "face " + activeFace + " lost its material");
            assertEquals(centroid.z < HALF_HEIGHT ? STEEL : BRASS, material.name,
                    "face " + activeFace + " at height " + centroid.z);
        }
        MaterialData steel = set.materials[STEEL.equals(set.materials[0].name) ? 0 : 1];
        assertEquals(1f, steel.metallicFactor, TOLERANCE);
        assertEquals(ANISOTROPY, steel.anisotropy, TOLERANCE);
        assertNotNull(steel.normalRgba, "the steel's normal map decodes back");
        assertNotNull(steel.metallicRoughnessRgba, "the steel's roughness map decodes back");

        byte[] bytes = Files.readAllBytes(file);
        int jsonLength = ByteBuffer.wrap(bytes, GLB_JSON_LENGTH_OFFSET, BYTES_PER_WORD)
                .order(ByteOrder.LITTLE_ENDIAN).getInt();
        JsonObject document = JsonParser.parseString(new String(bytes, GLB_JSON_OFFSET, jsonLength,
                StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray materials = document.getAsJsonArray("materials");
        assertEquals(2, materials.size(), "one material per label");
        Map<String, JsonObject> byName = new HashMap<>();
        for (int index = 0; index < materials.size(); index++) {
            JsonObject material = materials.get(index).getAsJsonObject();
            byName.put(material.get("name").getAsString(), material);
        }
        JsonObject steelJson = byName.get(STEEL);
        assertTrue(steelJson.has("normalTexture"), "the bump is a normal map");
        assertTrue(steelJson.getAsJsonObject("pbrMetallicRoughness").has("metallicRoughnessTexture"),
                "the roughness noise is a metallic-roughness map");
        assertTrue(steelJson.getAsJsonObject("extensions").has("KHR_materials_anisotropy"));
        assertTrue(byName.containsKey(BRASS));
        JsonArray images = document.getAsJsonArray("images");
        assertEquals(2, images.size());
        int views = document.getAsJsonArray("bufferViews").size();
        for (int image = 0; image < images.size(); image++) {
            assertTrue(images.get(image).getAsJsonObject().get("bufferView").getAsInt() < views,
                    "image " + image + " names a buffer view the file declares");
        }
        JsonObject attributes = document.getAsJsonArray("meshes").get(0).getAsJsonObject()
                .getAsJsonArray("primitives").get(0).getAsJsonObject().getAsJsonObject("attributes");
        assertTrue(attributes.has(ATTRIBUTE_PREFIX + LOWER) && attributes.has(ATTRIBUTE_PREFIX + UPPER),
                "both labels stay vertex attributes: " + attributes.keySet());
        assertTrue(attributes.has("TEXCOORD_0"), "the maps get box-projected UVs");
    }
}
