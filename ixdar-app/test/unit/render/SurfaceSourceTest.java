package unit.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.glsl.SurfaceFile;
import ixdar.glsl.SurfaceFunction;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.glsl.SurfaceSource;

/**
 * A material's surface function and its library files joined into the shared mesh shader: where
 * their text lands, which line each file's errors are read back on, and which files are refused.
 */
class SurfaceSourceTest {

    private static final String NAME = "steel.glsl";

    private static final String HAMMER = "hammer.glsl";

    private static final String VALUE = "1.0";

    private static final String FOOT = "foot";

    private static final String BRACE = "}";

    private static final String TIME = "time";

    private static final String RETURN = "    return s;\n";

    private static final String PLAIN = "Surface surface(vec3 position, vec3 normal, int label, Surface s) {\n"
            + "    s.metallic = " + VALUE + ";\n" + RETURN + "}\n";

    private static final String LIBRARY = "float noise(vec3 p) {\n    return 0.0;\n}\n";

    private static final String SEEDED = "int first() { return PERMUTATION[0]; }\n";

    private static final String SHARED = "#version 300 es\nstruct Surface { float metallic; };\n"
            + SurfaceSource.MARKER + "\nuniform mat4 view;\nvoid main() {}\n";

    private static final int LINE_OF_VIEW = 4;

    private static SurfaceFunction function(int seed, String text, String... libraries) {
        List<SurfaceFile> included = new ArrayList<>();
        for (String library : libraries) {
            included.add(new SurfaceFile(HAMMER, null, library));
        }
        return new SurfaceFunction(new SurfaceFile(NAME, null, text), included, null, seed,
                new float[] { 1f, 1f, 1f }, 0f, 1f);
    }

    private static SurfaceSource source(String text, String library, String... labels) {
        return new SurfaceSource(function(1, text, library), List.of(labels));
    }

    @Test
    void studioLightingIsOptionalAndCanComeFromAnInclude() {
        String flag = "#define HAS_STUDIO_LIGHTING";
        String callback = "vec3 studioLighting(\nSurface s, StudioLight light) { return s.baseColor * light.key; }";
        assertFalse(source(PLAIN, LIBRARY).joined(SHARED).contains(flag));
        assertFalse(source(PLAIN + "/* " + callback + " */", LIBRARY).joined(SHARED).contains(flag));
        assertFalse(source(PLAIN + "vec3 studioLighting(Surface s, StudioLight light);", LIBRARY).joined(SHARED).contains(flag));
        assertTrue(source(PLAIN + callback, LIBRARY).joined(SHARED).contains(flag));
        assertTrue(source(PLAIN, callback).joined(SHARED).contains(flag));
    }

    @Test
    void functionAndLibraryStandAfterTheStructAndBeforeEveryInput() {
        String text = source(PLAIN, LIBRARY).joined(SHARED);
        int struct = text.indexOf("struct Surface");
        int library = text.indexOf(LIBRARY);
        int surface = text.indexOf(PLAIN);
        int view = text.indexOf("uniform mat4 view;");
        assertTrue(text.startsWith("#version 300 es\n"), "the version must stay the first line");
        assertTrue(struct < library && library < surface && surface < view,
                struct + " " + library + " " + surface + " " + view);
        assertTrue(text.indexOf("#define SURFACE_FUNCTION") < library);
    }

    @Test
    void lineDirectivesKeepEachFilesOwnNumbers() {
        String text = new SurfaceSource(function(1, "#include \"hammer.glsl\" // dents\n" + PLAIN, LIBRARY, SEEDED),
                List.of()).joined(SHARED);
        assertTrue(text.contains("#line 1 1\n\n" + PLAIN), "the include line stays, blank: " + text);
        assertTrue(text.contains("#line 1 2\n" + LIBRARY), text);
        assertTrue(text.contains("#line 1 3\n" + SEEDED), text);
        assertTrue(text.contains("#line " + LINE_OF_VIEW + " 0\nuniform mat4 view;"), text);
    }

    @Test
    void theNoiseTableIsWrittenOnlyForAFileThatReadsIt() {
        String table = "const int PERMUTATION[256]";
        assertFalse(source(PLAIN, "// PERMUTATION is not read here\n" + LIBRARY).joined(SHARED).contains(table));
        assertTrue(source(PLAIN, SEEDED).joined(SHARED).contains(table));
    }

    @Test
    void aShaderWithoutTheMarkerIsLeftAlone() {
        assertEquals(LIBRARY, source(PLAIN, LIBRARY).joined(LIBRARY));
    }

    @Test
    void labelConstantsNumberTheMeshsLabels() {
        String text = source(PLAIN.replace(VALUE, "label == LABEL_rim || label == LABEL_gone ? 1.0 : 0.0"),
                "bool onFoot(int label) { return label == LABEL_foot; }\n", "body", "rim", FOOT).joined(SHARED);
        assertTrue(text.contains("const int LABEL_rim = 1;\n"), text);
        assertTrue(text.contains("const int LABEL_gone = -2;\n"), "a label the mesh lacks matches no face: " + text);
        assertFalse(text.contains("LABEL_body"), "a label no file names is not declared");
        int foot = text.indexOf("const int LABEL_foot = 2;\n");
        assertTrue(foot >= 0 && foot < text.indexOf("onFoot"), "a library may name labels too: " + text);
    }

    @Test
    void theLabelOfAFaceWithSeveralNamesIsTheSmallestTheFunctionMentions() {
        SurfaceSource source = source(PLAIN.replace(VALUE, "label == LABEL_foot || label == LABEL_pot ? 1.0 : 0.0"),
                LIBRARY, "ball", FOOT, "pot");
        BitSet carried = new BitSet();
        carried.set(0);
        assertEquals(MeshLabels.UNLABELLED, source.labelOf(carried), "ball is not a name the function mentions");
        carried.set(2);
        assertEquals(2, source.labelOf(carried));
        carried.set(1);
        assertEquals(1, source.labelOf(carried));
    }

    @Test
    void everyDriversErrorIsReadBackAsTheLineOfItsFile() {
        SurfaceSource source = source(PLAIN, LIBRARY);
        String expected = NAME + ":2: undeclared identifier";
        assertEquals(expected, source.located("ERROR: 1:2: undeclared identifier\nERROR: 1:3: follows\n"));
        assertEquals(expected, source.located("1(2) : warning C7011: cast\n1(2) : undeclared identifier\n"));
        assertEquals(expected, source.located("1:2(14): undeclared identifier\n"));
        assertEquals("hammer.glsl:3: bad", source.located("ERROR: 2:3: bad"));
        assertEquals("", source.located(""));
    }

    @Test
    void anUnfinishedFileIsNamedInPlaceOfTheOneTheDriverNoticedItIn() {
        String log = "ERROR: 0:40: syntax error";
        assertEquals("hammer.glsl:1: '{' is never closed",
                source(PLAIN, LIBRARY.replace(BRACE, "")).located("ERROR: 1:1: syntax error"));
        assertEquals("steel.glsl:1: '{' is never closed", source(PLAIN.replace(BRACE, ""), LIBRARY).located(log));
        assertEquals("steel.glsl:5: '}' closes nothing", source(PLAIN + "}\n", LIBRARY).located(log));
        assertEquals("hammer.glsl:2: ; is missing at the end",
                source(PLAIN, "\nconst float SIZE = 2.0\n// metres\n").located(log));
    }

    @Test
    void readingTheCameraOrTheTimeIsRefusedWithFileAndLineInEveryFile() {
        for (String read : List.of(TIME, "iTime", "view[0][0]", "ViewPosition.x", "cameraPosition.x",
                "gl_FragCoord.x", "dFdx(position.x)")) {
            String message = assertThrows(IllegalArgumentException.class,
                    () -> function(1, "// time\n" + PLAIN.replace(VALUE, read)), read).getMessage();
            assertTrue(message.startsWith(NAME + ":3: '"), message);
            assertTrue(message.contains("sees only position, normal and label"), message);
        }
        String message = assertThrows(IllegalArgumentException.class,
                () -> function(1, PLAIN, LIBRARY.replace("0.0", TIME))).getMessage();
        assertTrue(message.startsWith("hammer.glsl:2: 'time' reads the time"), message);
        assertThrows(IllegalArgumentException.class, () -> function(1, "uniform float heat;\n" + PLAIN));
        assertThrows(IllegalArgumentException.class, () -> function(1, "in vec3 Normal;\n" + PLAIN));
    }

    @Test
    void aCommentOrAVariableOfItsOwnMayUseTheName() {
        function(1, "/* the time\n of day */\n" + PLAIN.replace("s.metallic", "float time = 2.0; s.metallic"));
    }

    @Test
    void textWithoutASurfaceFunctionIsRefused() {
        String message = assertThrows(IllegalArgumentException.class,
                () -> function(1, "void shade() {}")).getMessage();
        assertTrue(message.contains(SurfaceFunction.SIGNATURE), message);
    }

    @Test
    void aSurfaceFunctionThatDoesNotReturnTheMaterialIsRefusedOnItsLine() {
        String old = PLAIN.replace("Surface surface", "void surface").replace("Surface s)", "inout Surface s)");
        for (String text : List.of(old, old.replace(RETURN, ""), PLAIN.replace(RETURN, ""))) {
            String message = assertThrows(IllegalArgumentException.class, () -> function(1, "\n" + text)).getMessage();
            assertEquals("steel.glsl:2: surface does not return the material; write "
                    + "Surface surface(vec3 position, vec3 normal, int label, Surface s) { ... return s; }", message);
        }
    }

    @Test
    void materialsCompileAlikeUnlessTheirTextOrANoiseTheyReadDiffers() {
        assertTrue(function(1, PLAIN, LIBRARY).compilesLike(function(2, PLAIN, LIBRARY)), "no file reads the seed");
        assertTrue(function(1, PLAIN, SEEDED).compilesLike(function(1, PLAIN, SEEDED)));
        assertFalse(function(1, PLAIN, SEEDED).compilesLike(function(2, PLAIN, SEEDED)));
        assertFalse(function(1, PLAIN, LIBRARY).compilesLike(function(1, PLAIN, SEEDED)));
        assertFalse(function(1, PLAIN).compilesLike(function(1, PLAIN.replace(VALUE, "0.5"))));
    }
}
