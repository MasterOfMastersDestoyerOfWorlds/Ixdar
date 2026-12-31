package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.io.GltfMeshWriter;
import ixdar.geometry.mesh.data.labels.FaceLabels;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.data.SetMaterialNode;
import ixdar.nodegraph.nodes.data.TagGeometryNode;

/** {@code set_material}'s {@code glsl} input, and its colour-noise image's encoding. */
class GlslMaterialTest {

    private static final String SOURCE =
            "Surface surface(vec3 position, vec3 normal, int label, Surface s) { s.metallic = 1.0; return s; }";

    private static final String STEEL = "steel";

    private static final String STEEL_FILE = "steel.glsl";

    private static final String RUST_FILE = "rust.glsl";

    private static final String RUST_LIBRARY = "lib/rust.glsl";

    private static final String TONE_FILE = "tone.glsl";

    private static final String BLACKENED = "steel_blackened";

    private static final String BODY = "body";

    private static final String PATCH = "patch";

    private static final String MISSING_FILE = "nowhere.glsl";

    private static final float ALBEDO = 0.2f;

    private static final float NOISE = 0.5f;

    private static final float MEAN_TOLERANCE = 0.01f;

    private static MapNodeContext shading() {
        return new MapNodeContext(new SetMaterialNode())
                .with(SetMaterialNode.GEOMETRY, GeometryBundle.ofMesh(RingRegionsTest.cappedCylinder()))
                .with(SetMaterialNode.NAME, STEEL)
                .with(SetMaterialNode.BASE_COLOR, new Vector3Value(ALBEDO, ALBEDO, ALBEDO));
    }

    private static MaterialData material(MapNodeContext shading) {
        return MaterialSet.materialsOf(
                shading.eval().output(SetMaterialNode.GEOMETRY_OUT, GeometryBundle.class))[0];
    }

    @Test
    void aFileIsFoundInAFolderAboveTheDslAndKeepsItsPath(@TempDir Path root) throws IOException {
        Path scenes = Files.createDirectories(root.resolve("scenes"));
        Path file = Files.createDirectories(root.resolve("shaders")).resolve(STEEL_FILE);
        Files.write(file, SOURCE.getBytes(StandardCharsets.UTF_8));
        MaterialData material = material(shading().in(scenes).with(SetMaterialNode.GLSL, "shaders/steel.glsl"));
        assertEquals(SOURCE, material.surface.file.text);
        assertEquals(file.toRealPath(), Path.of(material.surface.file.path).toRealPath());
        assertArrayEquals(new float[] { ALBEDO, ALBEDO, ALBEDO }, material.surface.baseColor);
    }

    @Test
    void includesAreJoinedOnceEachAfterWhatTheyNeed(@TempDir Path film) throws IOException {
        write(film.resolve(RUST_LIBRARY),"#include \"lib/glsl/noise.glsl\"\n#include \"tone.glsl\"\n");
        write(film.resolve("lib/tone.glsl"), "float tone() { return 1.0; }\n");
        write(film.resolve(STEEL_FILE), "#include \"lib/rust.glsl\"\n#include \"lib/glsl/fractal.glsl\"\n"
                + "#include \"lib/tone.glsl\"\n" + SOURCE);
        MaterialData material = material(shading().in(film).with(SetMaterialNode.GLSL, STEEL_FILE));
        assertEquals(List.of("lib/glsl/shuffle.glsl", "lib/glsl/noise.glsl", TONE_FILE, RUST_LIBRARY,
                "lib/glsl/fractal.glsl"), material.surface.libraries.stream().map(library -> library.name).toList());
    }

    @Test
    void onlyBlackenedSteelIncludesTheHammerDents() {
        for (String name : List.of(BLACKENED, "brass", "wood", "skin", "hair", "stone", "water", "grass")) {
            MaterialData material = material(shading().with(SetMaterialNode.GLSL, "lib/glsl/" + name + ".glsl"));
            assertEquals(name.equals(BLACKENED), material.surface.libraries.stream()
                    .anyMatch(library -> library.name.equals("lib/glsl/hammer.glsl")), name);
        }
    }

    @Test
    void aMissingOrCircularIncludeNamesTheFileAndLine(@TempDir Path film) throws IOException {
        write(film.resolve(STEEL_FILE), "\n#include \"rust.glsl\"\n" + SOURCE);
        assertRefused(film, "steel.glsl:2: no GLSL file 'rust.glsl'");
        write(film.resolve(RUST_FILE), "#include \"tone.glsl\"\n");
        write(film.resolve(TONE_FILE), "// tone\n\n#include \"rust.glsl\"\n");
        assertRefused(film, "tone.glsl:3: includes itself: rust.glsl -> tone.glsl -> rust.glsl");
        write(film.resolve(RUST_FILE), "float rust() {\n    return iTime;\n}\n");
        assertRefused(film, "rust.glsl:2: 'iTime' reads the time");
        write(film.resolve(RUST_FILE), "#include <tone.glsl>\n");
        assertRefused(film, "rust.glsl:1: write an include as");
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertRefused(Path film, String start) {
        String message = assertThrows(RuntimeException.class,
                () -> material(shading().in(film).with(SetMaterialNode.GLSL, STEEL_FILE))).getMessage();
        assertTrue(message.contains(start), message);
    }

    @Test
    void textWithABraceIsTheFunctionItself() {
        MaterialData material = material(shading().with(SetMaterialNode.GLSL, SOURCE));
        assertEquals(SOURCE, material.surface.file.text);
        assertNull(material.surface.file.path);
    }

    @Test
    void aMissingFileIsNamed() {
        String message = assertThrows(RuntimeException.class,
                () -> material(shading().with(SetMaterialNode.GLSL, MISSING_FILE))).getMessage();
        assertTrue(message.contains(MISSING_FILE), message);
    }

    @Test
    void theColourNoiseImageAveragesToTheAuthoredColourAsTheViewerDecodesIt() {
        MaterialData material = material(shading().with(SetMaterialNode.COLOR_NOISE, NOISE));
        double sum = 0.0;
        int pixels = material.baseColorRgba.length / MaterialData.RGBA_BYTES;
        for (int pixel = 0; pixel < pixels; pixel++) {
            double stored = (material.baseColorRgba[pixel * MaterialData.RGBA_BYTES] & MaterialData.CHANNEL_MAX)
                    / (double) MaterialData.CHANNEL_MAX;
            sum += Math.pow(stored, HalfEdgeMeshRuntime.DISPLAY_GAMMA);
        }
        assertEquals(ALBEDO, material.baseColorFactor[0] * sum / pixels, MEAN_TOLERANCE);
    }

    @Test
    void anExportMarksTheMaterialWhoseGlslItLeavesOut(@TempDir Path directory) throws IOException {
        GeometryBundle shaded = shading().with(SetMaterialNode.GLSL, SOURCE).eval()
                .output(SetMaterialNode.GEOMETRY_OUT, GeometryBundle.class);
        Path file = directory.resolve("steel.glb");
        assertEquals(Map.of(STEEL, "steel glsl"), GltfMeshWriter.write(shaded, file).labels.unbakedFunctions);
        assertTrue(new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1)
                .contains("\"ixdar_glsl_not_baked\":\"steel glsl\""));
    }

    @Test
    void theSmallestOfTheNamesOverAFaceIsItsLabel() {
        MeshTopology cylinder = RingRegionsTest.cappedCylinder();
        boolean[] all = new boolean[cylinder.vertexCount()];
        Arrays.fill(all, true);
        boolean[] oneFace = new boolean[cylinder.vertexCount()];
        int face = cylinder.faceIdAt(0);
        for (int corner = 0; corner < cylinder.faceVertexCount(face); corner++) {
            for (int vertex = 0; vertex < cylinder.vertexCount(); vertex++) {
                oneFace[vertex] |= cylinder.vertexIdAt(vertex) == cylinder.faceVertexAt(face, corner);
            }
        }
        FaceLabels labels = new FaceLabels(GeometryBundle.ofMesh(cylinder)
                .withSlot(TagGeometryNode.TAGS_SLOT, Map.of(BODY, all, PATCH, oneFace)));
        assertEquals(List.of(BODY, PATCH), labels.names());
        int[] labelOfFace = labels.mostSpecific();
        assertEquals(1, labelOfFace[0]);
        assertEquals(0, labelOfFace[cylinder.faceCount() - 1]);
    }
}
