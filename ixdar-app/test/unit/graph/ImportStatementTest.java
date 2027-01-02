package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.glsl.SurfaceFunction;
import ixdar.nodegraph.runtime.DslImports;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.syntax.DslStatementForms;
import ixdar.nodegraph.syntax.PythonLexer;
import ixdar.nodegraph.syntax.PythonParser;

/**
 * The Python-style {@code import} and {@code from ... import} statements: each form binds the
 * groups of a module under the name Python would, qualified calls work wherever a call does, and
 * every refusal names the files involved.
 */
class ImportStatementTest {

    private static final String ADD_ONE = """
            def add_one(x: FLOAT) -> FLOAT:
                sum = float_math(a=x, b=1.0)
            end
            def times_ten(x: FLOAT) -> FLOAT:
                product = float_math(operation="MULTIPLY", a=x, b=10.0)
            end
            """;

    private static final String ADD_TWO = """
            from add_one import add_one
            def add_two(x: FLOAT) -> FLOAT:
                first = add_one(x=x)
                second = add_one(x=first.result)
            end
            """;

    private static final String RESULT = "r";
    private static final String REPOSITORY = "repo/.git";

    private static final String RESULT_PORT = "result";

    private static final String MAIN_FILE = "main.dsl";

    private static final String ADD_ONE_FILE = "lib/add_one.dsl";

    private static final String ADD_TWO_FILE = "lib/add_two.dsl";

    private static final String ADD_ONE_NAME = "add_one";

    private static final String ONE_FILE = "one.dsl";

    private static final String TWO_FILE = "two.dsl";

    private static final String OTHER = "other";

    private static final String IMPORT_A = "import a\n";

    private static final String CALL_ADD_ONE = "r = add_one(x=1.0)\n";

    private static final String IMPORT_ADD_ONE = "from lib.add_one import *\n";

    private static Path write(Path folder, String name, String text) throws IOException {
        Path file = folder.resolve(name);
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static NodeGraphRuntime load(Path file) throws IOException {
        return NodeGraphRuntime.fromSource(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), file);
    }

    private static float result(NodeGraphRuntime runtime) throws Exception {
        return ((Number) runtime.executeGraphResult(RESULT, RESULT_PORT)).floatValue();
    }

    private static float run(Path folder, String body) throws Exception {
        return result(load(write(folder, MAIN_FILE, body)));
    }

    private static String refusal(Path folder, String body) throws IOException {
        Path file = write(folder, MAIN_FILE, body);
        return assertThrows(RuntimeException.class, () -> load(file)).getMessage();
    }

    @Test
    void importedMaterialLoadsShaderBesideItsDefinition(@TempDir Path folder) throws Exception {
        write(folder, "lib/tone.glsl", SurfaceFunction.SIGNATURE + " { return s; }");
        write(folder, "lib/paint.dsl", """
                def finish() -> MATERIAL:
                    coat = set_material(name="tone", glsl="tone.glsl")
                    return(material=coat.material)
                end
                """);
        var graph = load(write(folder, MAIN_FILE, "from lib.paint import finish\ncoat = finish()\n"));
        assertTrue(graph.executeGraphResult("coat", "material") != null);
    }

    @Test
    void fromModuleImportStarBindsEveryGroupAndNamesItsFile(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);
        NodeGraphRuntime runtime = load(write(folder, MAIN_FILE, IMPORT_ADD_ONE + CALL_ADD_ONE
                + "q = times_ten(x=1.0)\n"));

        assertEquals(2.0f, result(runtime));
        assertEquals(ADD_ONE_FILE, runtime.node(RESULT).includedFrom());
    }

    /** DSL-152: a DSL kept beside its mesh deep in a repo finds a library module in a folder above it. */
    @Test
    void aModuleInAFolderAboveTheFileIsFound(@TempDir Path folder) throws Exception {
        Files.createDirectories(folder.resolve(".git"));
        write(folder, ADD_ONE_FILE, ADD_ONE);
        Path main = write(folder, "assets/parts/boots/" + MAIN_FILE, IMPORT_ADD_ONE + CALL_ADD_ONE);

        assertEquals(2.0f, result(load(main)));
    }

    /** DSL-152: the search stops at the repository root, so a module outside the repo is never found. */
    @Test
    void theSearchStopsAtTheRepositoryRoot(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);
        Files.createDirectories(folder.resolve(REPOSITORY));
        Path main = write(folder, "repo/parts/" + MAIN_FILE, IMPORT_ADD_ONE + CALL_ADD_ONE);

        String refused = assertThrows(RuntimeException.class, () -> load(main)).getMessage();
        assertTrue(refused.contains("no module 'lib.add_one'"), refused);
    }

    /** DSL-152: past the repository root, a module is looked for in Ixdar's bundled dsl/ folder. */
    @Test
    void aModuleFoundNowhereElseIsIxdarsBundledLibrary(@TempDir Path folder) throws Exception {
        Files.createDirectories(folder.resolve(REPOSITORY));
        Path parts = Files.createDirectories(folder.resolve("repo/assets/crown"));

        Path gems = DslImports.locate(parts, "lib.gems");
        assertTrue(Files.isRegularFile(gems.resolveSibling("gems.dsl")), gems.toString());
        assertTrue(gems.toString().replace('\\', '/').endsWith("resources/dsl/lib/gems"), gems.toString());
    }

    @Test
    void fromModuleImportNamesBindsOnlyThoseGroups(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);

        assertEquals(2.0f, run(folder, "from lib.add_one import add_one\n" + CALL_ADD_ONE));
        String refused = assertThrows(RuntimeException.class,
                () -> run(folder, "from lib.add_one import add_one\nr = times_ten(x=1.0)\n")).getMessage();
        assertTrue(refused.contains("Unknown node type: times_ten"), refused);
    }

    @Test
    void importModuleBindsQualifiedNamesOnly(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);

        assertEquals(2.0f, run(folder, "import lib.add_one\nr = lib.add_one.add_one(x=1.0)\n"));
        assertThrows(RuntimeException.class, () -> run(folder, "import lib.add_one\n" + CALL_ADD_ONE));
    }

    @Test
    void importModuleAsBindsTheAlias(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);

        assertEquals(2.0f, run(folder, "import lib.add_one as stone\nr = stone.add_one(x=1.0)\n"));
    }

    @Test
    void aQualifiedCallWorksInlineAndNested(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);

        assertEquals(23.0f, run(folder, "import lib.add_one as m\n"
                + "r = float_math(a=m.times_ten(x=m.add_one(x=1.0).result).result, b=3.0)\n"));
    }

    @Test
    void fromPackageImportStarBindsEveryModuleOfTheFolder(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);
        write(folder, ADD_TWO_FILE, ADD_TWO);

        assertEquals(3.0f, run(folder, "from lib import *\nr = add_two(x=1.0)\n"));
    }

    @Test
    void aLeadingDotIsRelativeToTheImportingFolder(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);

        assertEquals(2.0f, run(folder, "from .lib.add_one import *\n" + CALL_ADD_ONE));
    }

    @Test
    void aModuleImportsRelativeToItselfAndCallsItsOwnHelpersUnqualified(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);
        write(folder, ADD_TWO_FILE, ADD_TWO);

        assertEquals(3.0f, run(folder, "import lib.add_two as m\nr = m.add_two(x=1.0)\n"));
    }

    @Test
    void sameNamedGroupsOfTwoModulesStayApartWhenImportedQualified(@TempDir Path folder) throws Exception {
        write(folder, ONE_FILE, ADD_ONE);
        write(folder, TWO_FILE, ADD_ONE.replace("b=1.0", "b=5.0"));

        assertEquals(8.0f, run(folder, "import one\nimport two\n"
                + "r = float_math(a=one.add_one(x=1.0).result, b=two.add_one(x=1.0).result)\n"));
    }

    @Test
    void aModuleReachedByTwoRoutesIsReadOnce(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);
        write(folder, ADD_TWO_FILE, ADD_TWO);

        assertEquals(3.0f, run(folder, "from lib import *\nfrom lib.add_one import *\nr = add_two(x=1.0)\n"));
    }

    @Test
    void anOwnGroupHasNoSourceFile(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);
        NodeGraphRuntime runtime = load(write(folder, MAIN_FILE, IMPORT_ADD_ONE
                + ADD_ONE.replace(ADD_ONE_NAME, "own").replace("times_ten", OTHER) + "r = own(x=1.0)\n"));

        result(runtime);
        assertNull(runtime.node(RESULT).includedFrom());
    }

    @Test
    void parsesEveryFormIntoAnImportStatement() {
        PythonParser parser = new PythonParser(new PythonLexer(
                "import a.b\nimport a.b as c\nfrom .a.b import x, y\nfrom a import *\n"));
        parser.parseGraph();

        assertEquals(4, parser.imports.size());
        assertEquals("c", parser.imports.get(1).alias);
        assertEquals(1, parser.imports.get(2).leadingDots);
        assertEquals(List.of("x", "y"), parser.imports.get(2).names);
        assertTrue(parser.imports.get(3).star);
    }

    @Test
    void aCycleIsRefusedNamingEveryFileOnIt(@TempDir Path folder) throws Exception {
        write(folder, "a.dsl", "import b\n" + ADD_ONE);
        write(folder, "b.dsl", IMPORT_A + ADD_ONE.replace(ADD_ONE_NAME, OTHER));

        assertTrue(refusal(folder, IMPORT_A).contains("import cycle main.dsl -> a.dsl -> b.dsl -> a.dsl"));
    }

    @Test
    void aModuleImportingItselfIsACycle(@TempDir Path folder) throws Exception {
        assertTrue(refusal(folder, "import main\n").contains("import cycle main.dsl -> main.dsl"));
    }

    @Test
    void twoGroupsImportedUnderOneNameAreRefusedNamingBothFiles(@TempDir Path folder) throws Exception {
        write(folder, ONE_FILE, ADD_ONE);
        write(folder, TWO_FILE, ADD_ONE);

        String message = refusal(folder, "from one import *\nfrom two import *\n" + CALL_ADD_ONE);

        assertTrue(message.contains("duplicate group 'add_one': defined in one.dsl and in two.dsl"), message);
    }

    @Test
    void anImportedGroupClashingWithAnOwnGroupIsRefused(@TempDir Path folder) throws Exception {
        write(folder, ONE_FILE, ADD_ONE);

        String message = refusal(folder, "from one import add_one\n" + ADD_ONE + CALL_ADD_ONE);

        assertTrue(message.contains("duplicate group 'add_one': defined in main.dsl and in one.dsl"), message);
    }

    @Test
    void aMissingModuleIsRefusedWithItsLine(@TempDir Path folder) throws Exception {
        String message = refusal(folder, "\nfrom lib.none import *\n");

        assertTrue(message.contains("Line 2 of main.dsl") && message.contains("no module 'lib.none'"), message);
    }

    @Test
    void anUnknownNameIsRefused(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);

        String message = refusal(folder, "from lib.add_one import nothing\n");

        assertTrue(message.contains("cannot import name 'nothing' from lib.add_one"), message);
    }

    @Test
    void importingAFolderAsAModuleIsRefused(@TempDir Path folder) throws Exception {
        write(folder, ADD_ONE_FILE, ADD_ONE);

        assertTrue(refusal(folder, "import lib\n").contains("no module 'lib'"));
    }

    @Test
    void textWithNoFileCannotImport() {
        String message = assertThrows(RuntimeException.class,
                () -> NodeGraphRuntime.fromSource("import x\n")).getMessage();

        assertTrue(message.contains("plain text"), message);
    }

    @Test
    void anImportInsideAGroupIsRefused() {
        String message = assertThrows(RuntimeException.class, () -> PythonParser.parse(
                "def f(x: FLOAT) -> FLOAT:\n    import x\nend\n")).getMessage();

        assertTrue(message.contains("only at the top level"), message);
    }

    @Test
    void aModuleThatDoesNotParseNamesItself(@TempDir Path folder) throws Exception {
        write(folder, "broken.dsl", "def (\n");

        assertTrue(refusal(folder, "import broken\n").startsWith("broken.dsl, imported from main.dsl:"));
    }

    @Test
    void importAndFromAreKeywords() {
        assertThrows(RuntimeException.class, () -> PythonParser.parse("import = float_math(a=1.0, b=2.0)\n"));
        assertThrows(RuntimeException.class, () -> PythonParser.parse("from = float_math(a=1.0, b=2.0)\n"));
    }

    @Test
    void theStatementFormsAreDescribedAsData() {
        List<Map<String, String>> forms = DslStatementForms.describe();

        assertTrue(forms.size() >= 9);
        for (Map<String, String> form : forms) {
            assertTrue(!form.get(DslStatementForms.SYNTAX).isEmpty() && !form.get(DslStatementForms.EXAMPLE).isEmpty());
        }
    }
}
