package unit.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;

import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;

/**
 * Inspect source so imports, casts and instanceof patterns are covered even when bytecode
 * dependency checks miss them. Only readers are protected in mixed reader/editor packages.
 */
class MeshReadRulesTest {

    private static final Path MESH = Path.of("src", "main", "java", "ixdar", "geometry", "mesh");
    private static final Set<String> BACKENDS = Set.of("ArrayMesh", "HalfEdgeMesh");
    private static final String ACTIVE_ID = "vertexIdAt";
    private static final String COUNT = "vertexCount";
    private static final String COPY = "position copy";
    private static final URI FIXTURE = URI.create("string:///Reader.java");

    @Test
    void readersUseMeshTopology() throws IOException {
        try (Stream<Path> sources = Files.walk(MESH)) {
            List<Path> readers = sources.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> path.startsWith(MESH.resolve("data/analysis"))
                            || path.startsWith(MESH.resolve("data/paths"))
                            || path.startsWith(MESH.resolve("scatter"))
                            || path.equals(MESH.resolve("data/rings/RingRegions.java"))
                            || path.equals(MESH.resolve("data/ops/MeshProjection.java")))
                    .toList();
            assertTrue(readers.size() > 0);
            List<JavaFileObject> candidates = new ArrayList<>();
            for (Path path : readers) {
                String text = Files.readString(path);
                if (needsInspection(text)) {
                    candidates.add(SimpleJavaFileObject.forSource(path.toUri(), text));
                }
            }
            if (!candidates.isEmpty()) {
                assertEquals(Set.of(), violations(candidates));
            }
        }
    }

    /** Javac decodes escapes and strips ignorable identifier characters before matching names. */
    private static boolean needsInspection(String text) {
        return BACKENDS.stream().anyMatch(text::contains)
                || text.contains(ACTIVE_ID) && text.contains(COUNT) && text.contains("vertexPosition")
                || text.contains("\\u") || text.codePoints().anyMatch(Character::isIdentifierIgnorable);
    }

    @Test
    void detectsConcreteTypesAndCopiedExtractionLoops() throws IOException {
        String source = """
                import ixdar.geometry.mesh.data.representation.ArrayMesh;
                class Reader {
                    void extract(MeshTopology mesh, PackedPoints points) {
                        if (mesh instanceof ixdar.geometry.mesh.data.representation.HalfEdgeMesh packed) return;
                        for (int i = 0; i < mesh.vertexCount(); i++) {
                            int id = mesh.vertexIdAt(i);
                            points.set(id, mesh.vertexPosition(id));
                        }
                    }
                }
                """;
        assertTrue(needsInspection(source));
        assertTrue(needsInspection("class Reader { HalfEdge" + "\\u004desh mesh; }"));
        assertTrue(needsInspection("class Reader { Array" + (char) 0 + "Mesh mesh; }"));
        assertEquals(Set.of("/Reader.java uses ArrayMesh", "/Reader.java uses HalfEdgeMesh",
                "/Reader.java#extract duplicates packedPositions or copyPositionsById"),
                violations(List.of(SimpleJavaFileObject.forSource(FIXTURE, source))));
    }

    @Test
    void allowsBulkOperationsAndScopedReads() throws IOException {
        String source = """
                class Reader {
                    String label = "HalfEdgeMesh";
                    void read(MeshTopology mesh, int[] face) {
                        mesh.copyPositionsById();
                        mesh.packedPositions(null);
                        mesh.readTriangles(null);
                        mesh.vertexCount();
                        mesh.vertexIdAt(0);
                        PackedPoints corners = new PackedPoints(face.length);
                        for (int i = 0; i < face.length; i++) {
                            corners.set(i, mesh.vertexPosition(face[i]));
                        }
                    }
                    void sample(MeshTopology mesh, PackedPoints points, int id) {
                        points.set(id, mesh.vertexPosition(id));
                    }
                }
                """;
        assertEquals(Set.of(), violations(List.of(SimpleJavaFileObject.forSource(FIXTURE, source))));
    }

    private static Set<String> violations(Iterable<? extends JavaFileObject> sources) throws IOException {
        var compiler = ToolProvider.getSystemJavaCompiler();
        Set<String> failures = new TreeSet<>();
        try (var files = compiler.getStandardFileManager(null, null, null)) {
            var task = (JavacTask) compiler.getTask(null, files, null, null, null, sources);
            for (var unit : task.parse()) {
                String file = unit.getSourceFile().getName();
                new TreeScanner<Void, Set<String>>() {
                    @Override
                    public Void visitIdentifier(IdentifierTree node, Set<String> reads) {
                        if (BACKENDS.contains(node.getName().toString())) {
                            failures.add(file + " uses " + node.getName());
                        }
                        return super.visitIdentifier(node, reads);
                    }

                    @Override
                    public Void visitMemberSelect(MemberSelectTree node, Set<String> reads) {
                        String name = node.getIdentifier().toString();
                        if (BACKENDS.contains(name)) {
                            failures.add(file + " uses " + name);
                        }
                        if (ACTIVE_ID.equals(name) || COUNT.equals(name)) {
                            reads.add(name);
                        }
                        return super.visitMemberSelect(node, reads);
                    }

                    @Override
                    public Void visitMemberReference(MemberReferenceTree node, Set<String> reads) {
                        if (node.getName().contentEquals(ACTIVE_ID)) {
                            reads.add(ACTIVE_ID);
                        }
                        return super.visitMemberReference(node, reads);
                    }

                    @Override
                    public Void visitMethodInvocation(MethodInvocationTree node, Set<String> reads) {
                        if (node.getMethodSelect() instanceof MemberSelectTree call
                                && call.getIdentifier().contentEquals("set")
                                && node.getArguments().size() == 2
                                && node.getArguments().get(1) instanceof MethodInvocationTree value
                                && value.getMethodSelect() instanceof MemberSelectTree getter
                                && getter.getIdentifier().contentEquals("vertexPosition")
                                && !value.getArguments().isEmpty()
                                && (value.getArguments().getFirst() instanceof IdentifierTree
                                        || value.getArguments().getFirst() instanceof MethodInvocationTree lookup
                                        && lookup.getMethodSelect() instanceof MemberSelectTree id
                                        && id.getIdentifier().contentEquals(ACTIVE_ID))) {
                            reads.add(COPY);
                        }
                        return super.visitMethodInvocation(node, reads);
                    }

                    @Override
                    public Void visitMethod(MethodTree node, Set<String> outer) {
                        Set<String> reads = new HashSet<>();
                        super.visitMethod(node, reads);
                        if (reads.contains(COUNT) && reads.contains(ACTIVE_ID) && reads.contains(COPY)) {
                            failures.add(file + "#" + node.getName() + " duplicates packedPositions or copyPositionsById");
                        }
                        return null;
                    }
                }.scan(unit, new HashSet<>());
            }
        }
        return failures;
    }
}
