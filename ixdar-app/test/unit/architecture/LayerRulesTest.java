package unit.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaFieldAccess;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.scenes.Scene;
import ixdar.tools.Tool;

/**
 * ARCHITECTURE.md's package boundaries as ArchUnit rules, failing the unit run on a wrong-layer
 * dependency. The listed tree walkers are TOOL-63 debt; the list only shrinks.
 */
class LayerRulesTest {

    private static final JavaClasses MAIN = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("ixdar");

    private static final Set<String> RUNTIME_INTERNALS = Set.of("declared", "inputSources", "children");

    private static final String SCENES = "ixdar.scenes..";

    private static final String TOOLS = "ixdar.tools..";

    private static final String LAMBDA_PREFIX = "lambda$";

    private static final String SUBPACKAGES = "..";

    private static final Path MAIN_SOURCES = Path.of("src", "main", "java");

    private static final Set<String> TREE_WALKERS_TO_MOVE_ONTO_RUNTIME_QUERIES = Set.of(
            "ixdar.scenes.QuadLayoutScene.loadGraph",
            "ixdar.scenes.dungeon.DungeonViewerScene.loadGraph",
            "ixdar.tools.graph.DslGraphLayout.<init>",
            "ixdar.tools.ring.RingTool.readyCreases",
            "ixdar.tools.ring.RingTool.adoptGraphRings",
            "ixdar.tools.ring.RingTool.readyGeodesics");

    @Test
    void toolsLiveInToolsPackages() {
        classes().that().areAssignableTo(Tool.class).should().resideInAPackage(TOOLS).check(MAIN);
    }

    @Test
    void inputDispatchDoesNotDependOnMeshReview() {
        noClasses().that().resideInAnyPackage("ixdar.input..", "ixdar.automation.endpoints.input..",
                "ixdar.platform..", "ixdar.scenes.model..", "ixdar.canvas..")
                .should().dependOnClassesThat().resideInAPackage("ixdar.tools.review..").check(MAIN);
    }

    @Test
    void concreteSceneDependenciesStayInsideScenes() throws IOException {
        int prefixLength = "ixdar.".length();
        Set<String> dependencies = new TreeSet<>();
        for (JavaClass owner : MAIN) {
            if (JavaClass.Predicates.resideInAPackage(SCENES).test(owner)
                    || owner.getName().equals("ixdar.annotations.scene.SceneRegistry_Scenes")) {
                continue;
            }
            for (var dependency : owner.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass();
                if (target.isAssignableTo(Scene.class) && !target.getModifiers().contains(JavaModifier.ABSTRACT)) {
                    String caller = owner.getName().split("\\$")[0];
                    dependencies.add(caller.substring(prefixLength) + " -> " + target.getName().substring(prefixLength));
                }
            }
        }
        Path baseline = Path.of("test", "unit", "architecture", "concrete-scene-dependencies.txt");
        assertEquals(new TreeSet<>(Files.readAllLines(baseline)), dependencies,
                "Keep concrete scenes inside ixdar.scenes. Remove migrated dependencies from the baseline.");
    }

    @Test
    void scenesLiveInScenesPackages() {
        classes().that().areAssignableTo(Scene.class).should().resideInAPackage(SCENES).check(MAIN);
    }

    @Test
    void bundleLayerDoesNotDependOnFileFormats() throws IOException {
        assertNoDependency("ixdar.geometry.mesh.data.bundle", "ixdar.geometry.mesh.data.io");
    }

    @Test
    void meshCodeDoesNotDependOnTsp() throws IOException {
        assertNoDependency("ixdar.geometry.mesh", "ixdar.geometry.tsp");
    }

    @Test
    void dungeonAlgorithmsDoNotDependOnScenesOrRendering() throws IOException {
        assertNoDependency("ixdar.procgen.dungeon.algo", "ixdar.scenes", "ixdar.graphics");
    }

    @Test
    void scenesAndToolsReadTheGraphThroughRuntimeQueries() {
        classes().that().resideInAnyPackage(SCENES, TOOLS)
                .should(new ArchCondition<JavaClass>("read GraphNodeContext's declared, inputSources and children "
                        + "only through GraphNodeContext and NodeGraphRuntime queries") {
                    @Override
                    public void check(JavaClass item, ConditionEvents events) {
                        for (JavaFieldAccess access : item.getFieldAccessesFromSelf()) {
                            if (readsRuntimeInternals(access)
                                    && !TREE_WALKERS_TO_MOVE_ONTO_RUNTIME_QUERIES.contains(readingMethod(access))) {
                                events.add(SimpleConditionEvent.violated(access, access.getDescription()));
                            }
                        }
                    }
                })
                .check(MAIN);
    }

    @Test
    void runtimeInternalAllowanceNamesOnlyCurrentReaders() {
        Set<String> readers = new TreeSet<>();
        for (JavaClass item : MAIN.that(JavaClass.Predicates.resideInAnyPackage(SCENES, TOOLS))) {
            for (JavaFieldAccess access : item.getFieldAccessesFromSelf()) {
                if (readsRuntimeInternals(access)) {
                    readers.add(readingMethod(access));
                }
            }
        }
        assertEquals(new TreeSet<>(TREE_WALKERS_TO_MOVE_ONTO_RUNTIME_QUERIES), readers,
                "the list names exactly the methods still walking the tree: drop an entry once its method "
                        + "uses runtime queries, and never add one");
    }

    /**
     * Fails when a package's classes reach another, in bytecode or in source imports: javac inlines
     * constants, so SlotCarry reading a PlyMeshParser slot name left no bytecode trace.
     *
     * @param from      the package whose classes are checked, subpackages included
     * @param forbidden the packages they must not reach, subpackages included
     * @throws IOException when a source file cannot be read
     */
    private static void assertNoDependency(String from, String... forbidden) throws IOException {
        String[] patterns = new String[forbidden.length];
        for (int index = 0; index < forbidden.length; index++) {
            patterns[index] = forbidden[index] + SUBPACKAGES;
        }
        noClasses().that().resideInAPackage(from + SUBPACKAGES)
                .should().dependOnClassesThat().resideInAnyPackage(patterns)
                .check(MAIN);
        List<String> imports = new ArrayList<>();
        Path sources = MAIN_SOURCES.resolve(from.replace('.', '/'));
        try (Stream<Path> files = Files.walk(sources)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    for (String target : forbidden) {
                        if (line.matches("import\\s+(static\\s+)?" + Pattern.quote(target) + "\\..*")) {
                            imports.add(MAIN_SOURCES.relativize(file) + ": " + line.trim());
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), imports, from + " imports from " + String.join(", ", forbidden));
    }

    /**
     * Whether a field access reads one of GraphNodeContext's statement-tree fields.
     *
     * @param access the access
     * @return true for {@code declared}, {@code inputSources} or {@code children} on GraphNodeContext
     */
    private static boolean readsRuntimeInternals(JavaFieldAccess access) {
        return access.getTarget().getOwner().isEquivalentTo(GraphNodeContext.class)
                && RUNTIME_INTERNALS.contains(access.getTarget().getName());
    }

    /**
     * The source-level method an access sits in: nested and anonymous classes fold into their
     * top-level class, and a lambda into the method that wrote it.
     *
     * @param access the access
     * @return {@code package.TopLevelClass.method}, {@code <init>} for a constructor
     */
    private static String readingMethod(JavaFieldAccess access) {
        String owner = access.getOrigin().getOwner().getName();
        int nested = owner.indexOf('$');
        String method = access.getOrigin().getName();
        if (method.startsWith(LAMBDA_PREFIX)) {
            method = method.substring(LAMBDA_PREFIX.length(), method.indexOf('$', LAMBDA_PREFIX.length()));
            method = "new".equals(method) ? "<init>" : method;
        }
        return (nested < 0 ? owner : owner.substring(0, nested)) + "." + method;
    }
}
