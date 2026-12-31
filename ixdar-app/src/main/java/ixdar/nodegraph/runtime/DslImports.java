package ixdar.nodegraph.runtime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import ixdar.geometry.mesh.data.io.MeshLoader;
import ixdar.nodegraph.syntax.PythonLexer;
import ixdar.nodegraph.syntax.PythonParser;
import ixdar.platform.Platforms;

/**
 * Resolves a file's {@code import} statements into the {@code def} groups of the {@code .dsl}
 * modules they name (see {@link #locate}). Only groups come across, never a module's statements.
 */
public final class DslImports {

    private static final String LINE = "Line ";

    private static final String OF = " of ";

    private static final String EXTENSION = ".dsl";

    private static final String REPOSITORY_MARKER = ".git";

    private static final String BUNDLED = "dsl/";

    private DslImports() {
    }

    /**
     * Where a dotted module lives, seen from a folder: there or the nearest folder above it, up to
     * the repository root, else in Ixdar's bundled {@code dsl/} folder.
     *
     * @param folder the importing file's folder
     * @param module the dotted module name, such as {@code lib.gems}
     * @return the module's path without its extension: a folder, or a {@code .dsl} file once
     *         {@code .dsl} is added; it need not exist
     */
    public static Path locate(Path folder, String module) {
        String dotted = module.replace('.', '/');
        Path found = nearest(folder, dotted + EXTENSION, dotted);
        return found == null ? MeshLoader.resolve(BUNDLED + dotted).toAbsolutePath().normalize()
                : found.resolveSibling(dotted.substring(dotted.lastIndexOf('/') + 1));
    }

    /**
     * A file a DSL file or a module it imports names: in the DSL file's folder or the nearest
     * folder above it, up to the repository root, else in Ixdar's bundled {@code dsl/} folder.
     *
     * @param folder the DSL file's folder, or {@code null} for a graph built from text
     * @param names  the file's relative path, and others to take in its place in the same folder
     * @return the first that exists, absolute, or {@code null} when none does
     */
    public static Path nearest(Path folder, String... names) {
        for (Path at = folder; at != null; at = at.getParent()) {
            for (String name : names) {
                if (Platforms.files().exists(at.resolve(name))) {
                    return at.resolve(name).normalize();
                }
            }
            if (Platforms.files().exists(at.resolve(REPOSITORY_MARKER))) {
                break;
            }
        }
        for (String name : names) {
            Path bundled = MeshLoader.resolve(BUNDLED + name).toAbsolutePath().normalize();
            if (Platforms.files().exists(bundled)) {
                return bundled;
            }
        }
        return null;
    }

    /**
     * Every group a parsed file can call, and rewrites each statement's {@code type}, in the file
     * and in every module's groups, to the group it names. A group keeps its bare name unless two
     * loaded modules define it, then it is renamed after its module.
     *
     * @param parser     a parser that has parsed {@code file}'s source
     * @param statements what {@code parser.parseGraph()} returned, rewritten in place
     * @param file       the file the source came from, or {@code null} for plain text, which
     *                   cannot import
     * @throws RuntimeException naming the files when a module is missing or does not parse, an
     *                          import cycle closes, an imported name is not defined by its
     *                          module, or two groups are imported under one name
     * @return the groups by the name statements now carry; each imported group's
     *         {@link PythonParser.FunctionDef#sourceFile} is its module, relative to the root's folder
     */
    public static Map<String, PythonParser.FunctionDef> definitions(PythonParser parser,
            List<PythonParser.ParsedNode> statements, Path file) {
        if (parser.imports.isEmpty()) {
            return parser.functionDefs();
        }
        PythonParser.ImportStatement first = parser.imports.get(0);
        if (file == null) {
            throw new RuntimeException(LINE + first.line + ": import " + first.module
                    + " needs a source that was read from a file; this one is plain text");
        }
        Path root = file.toAbsolutePath().normalize();
        Map<Path, PythonParser> parsers = new LinkedHashMap<>();
        parsers.put(root, parser);
        Map<PythonParser.ImportStatement, List<Path>> targetsOf = new IdentityHashMap<>();
        Set<Path> loaded = new HashSet<>(List.of(root));
        Deque<Path> open = new ArrayDeque<>();
        Deque<Deque<Map.Entry<Path, Integer>>> pending = new ArrayDeque<>();
        Path opening = root;
        while (opening != null || !open.isEmpty()) {
            if (opening != null) {
                Deque<Map.Entry<Path, Integer>> work = new ArrayDeque<>();
                for (PythonParser.ImportStatement statement : parsers.get(opening).imports) {
                    Path directory = locate(opening.getParent(), statement.module);
                    Path module = directory.resolveSibling(directory.getFileName() + EXTENSION);
                    List<Path> targets = new ArrayList<>();
                    if (Platforms.files().isRegularFile(module)) {
                        targets.add(module);
                    } else if (statement.fromForm && Platforms.files().isDirectory(directory)) {
                        try (Stream<Path> members = Platforms.files().local().list(directory)) {
                            members.filter(member -> member.toString().endsWith(EXTENSION)).sorted().forEach(targets::add);
                            targets.remove(opening);
                        } catch (IOException unreadable) {
                            throw new RuntimeException(LINE + statement.line + OF + display(root, opening)
                                    + ": cannot list " + directory, unreadable);
                        }
                    } else {
                        throw new RuntimeException(LINE + statement.line + OF + display(root, opening)
                                + ": no module '" + statement.module
                                + "' here, in a folder above up to the repo root, or in Ixdar's bundled " + BUNDLED);
                    }
                    targetsOf.put(statement, targets);
                    for (Path target : targets) {
                        work.add(Map.entry(target, statement.line));
                    }
                }
                open.push(opening);
                pending.push(work);
                opening = null;
            }
            Deque<Map.Entry<Path, Integer>> work = pending.peek();
            if (work.isEmpty()) {
                open.pop();
                pending.pop();
                continue;
            }
            Map.Entry<Path, Integer> next = work.poll();
            Path target = next.getKey();
            String at = LINE + next.getValue() + OF + display(root, open.peek());
            if (open.contains(target)) {
                String cycle = display(root, target);
                for (Path step : open) {
                    cycle = display(root, step) + " -> " + cycle;
                }
                throw new RuntimeException(at + ": import cycle " + cycle);
            }
            if (!loaded.add(target)) {
                continue;
            }
            try {
                PythonParser imported = new PythonParser(new PythonLexer(
                        new String(Platforms.files().readAllBytes(target), StandardCharsets.UTF_8)));
                imported.parseGraph();
                parsers.put(target, imported);
            } catch (IOException unreadable) {
                throw new RuntimeException(at + ": cannot read " + display(root, target), unreadable);
            } catch (RuntimeException failure) {
                throw new RuntimeException(display(root, target) + ", imported from " + display(root, open.peek())
                        + ": " + failure.getMessage(), failure);
            }
            opening = target;
        }
        Map<Path, Map<String, String>> ownGroups = new HashMap<>();
        Map<String, PythonParser.FunctionDef> defs = new LinkedHashMap<>();
        Map<String, Path> moduleOfGroup = new HashMap<>();
        Map<String, String> exposed = new HashMap<>();
        for (Map.Entry<Path, PythonParser> module : parsers.entrySet()) {
            String qualifier = display(root, module.getKey()).replaceAll("\\.dsl$", "").replace('/', '.') + ".";
            Map<String, String> own = new HashMap<>();
            for (PythonParser.FunctionDef def : module.getValue().functionDefs().values()) {
                String bare = def.name;
                def.name = module.getKey().equals(root) ? bare : qualifier + bare;
                def.sourceFile = module.getKey().equals(root) ? null : display(root, module.getKey());
                defs.put(def.name, def);
                moduleOfGroup.put(def.name, module.getKey());
                own.put(bare, def.name);
            }
            ownGroups.put(module.getKey(), own);
        }
        for (Map.Entry<Path, PythonParser> module : parsers.entrySet()) {
            Map<String, String> scope = new HashMap<>(ownGroups.get(module.getKey()));
            for (PythonParser.ImportStatement statement : module.getValue().imports) {
                String at = LINE + statement.line + OF + display(root, module.getKey());
                Map<String, String> wanted = new LinkedHashMap<>();
                String prefix = statement.alias != null ? statement.alias : statement.module;
                for (Path target : targetsOf.get(statement)) {
                    Map<String, String> own = ownGroups.get(target);
                    for (String bare : statement.names.isEmpty() ? own.keySet() : statement.names) {
                        String local = statement.fromForm ? bare : prefix + "." + bare;
                        if (own.containsKey(bare) && wanted.put(local, own.get(bare)) != null) {
                            throw new RuntimeException(at + ": '" + bare + "' is defined in more than one module of "
                                    + statement.module);
                        }
                    }
                }
                statement.names.stream().filter(name -> !wanted.containsKey(name)).findFirst().ifPresent(name -> {
                    throw new RuntimeException(at + ": cannot import name '" + name + "' from " + statement.module
                            + ", which defines no such group");
                });
                for (Map.Entry<String, String> binding : wanted.entrySet()) {
                    String earlier = scope.get(binding.getKey());
                    if (earlier != null && !earlier.equals(binding.getValue())) {
                        throw new RuntimeException(at + ": duplicate group '" + binding.getKey() + "': defined in "
                                + display(root, moduleOfGroup.get(earlier)) + " and in "
                                + display(root, moduleOfGroup.get(binding.getValue())));
                    }
                    scope.put(binding.getKey(), binding.getValue());
                }
            }
            List<PythonParser.ParsedNode> body = new ArrayList<>(module.getKey().equals(root) ? statements : List.of());
            module.getValue().functionDefs().values().forEach(def -> body.addAll(def.body));
            if (module.getKey().equals(root)) {
                scope.forEach((local, group) -> {
                    if (local.equals(group.substring(group.lastIndexOf('.') + 1))) {
                        exposed.put(group, local);
                    }
                });
            }
            body.forEach(node -> {
                String group = scope.getOrDefault(node.type, node.type);
                node.type = exposed.getOrDefault(group, group);
            });
        }
        Map<String, PythonParser.FunctionDef> result = new LinkedHashMap<>();
        for (PythonParser.FunctionDef def : defs.values()) {
            def.name = exposed.getOrDefault(def.name, def.name);
            result.put(def.name, def);
        }
        return result;
    }

    private static String display(Path root, Path file) {
        Path folder = root.getParent();
        Path shown = folder != null && file.startsWith(folder) ? folder.relativize(file) : file;
        return shown.toString().replace('\\', '/');
    }
}
