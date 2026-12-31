package ixdar.automation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassHierarchyResolver;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.CodeTransform;
import java.lang.classfile.MethodModel;
import java.lang.classfile.MethodTransform;
import java.lang.classfile.attribute.CodeAttribute;
import java.lang.classfile.attribute.LineNumberInfo;
import java.lang.classfile.attribute.LineNumberTableAttribute;
import java.lang.classfile.attribute.SourceFileAttribute;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import ixdar.platform.Platforms;

/**
 * Java agent recording which methods of a change a run enters, so {@code ixd wt done} can refuse a
 * launch entry that never runs the code its ticket changed. {@code ixdar-cli launch --probe-changes}
 * attaches it; only the changed methods are instrumented, each with one call at its entry.
 */
public final class ChangedMethodProbe implements ClassFileTransformer {

    public static final String REQUEST_REPORT = "report";

    public static final String REQUEST_CLASSES = "classes";

    public static final String REQUEST_CHANGE = "change";

    public static final String REPORT_METHOD = "method";

    public static final String REPORT_ENTERED = "entered";

    public static final String REPORT_UNCLAIMED = "unclaimed";

    public static final String REPORT_PRELOADED = "preloaded";

    public static final String REPORT_ERROR = "error";

    public static final String FIELD_SEPARATOR = "\t";

    public static final String CLASS_SUFFIX = ".class";

    public static final ClassDesc PROBE_CLASS = ClassDesc.of(ChangedMethodProbe.class.getName());

    public static final String HIT_METHOD = "hit";

    public static final MethodTypeDesc HIT_TYPE = MethodTypeDesc.of(ConstantDescs.CD_void, ConstantDescs.CD_int);

    /** Whether each probe's method has been entered, indexed by probe id. */
    public static boolean[] entered = new boolean[0];

    /** The report file the planned probes and every first entry are written to. */
    public static Path report;

    /** Probe ids by internal class name, then by method name followed by its descriptor. */
    public static Map<String, Map<String, Integer>> probesByClass = new HashMap<>();

    /**
     * Read the request, find every compiled method holding a changed line, write them to the
     * report, and install the transformer that instruments those methods as their classes load.
     *
     * @param arguments path of the request file: tab-separated {@code report <path>},
     *                  {@code classes <dir>} and {@code change <package path>/<File>.java <lines>} rows
     * @param instrumentation the JVM's instrumentation
     * @throws IOException when the request or a class file cannot be read, or the report written
     */
    public static void premain(String arguments, Instrumentation instrumentation) throws IOException {
        List<Path> classDirectories = new ArrayList<>();
        Map<String, Set<Integer>> changedLines = new HashMap<>();
        for (String row : Platforms.files().local().readAllLines(Path.of(arguments))) {
            String[] fields = row.split(FIELD_SEPARATOR);
            if (fields[0].equals(REQUEST_REPORT)) {
                report = Path.of(fields[1]);
            } else if (fields[0].equals(REQUEST_CLASSES)) {
                classDirectories.add(Path.of(fields[1]));
            } else if (fields[0].equals(REQUEST_CHANGE) && fields.length > 2) {
                Set<Integer> lines = changedLines.computeIfAbsent(fields[1], key -> new TreeSet<>());
                for (String line : fields[2].trim().split(" +")) {
                    lines.add(Integer.parseInt(line));
                }
            }
        }
        Set<String> changedPackages = new TreeSet<>();
        for (String source : changedLines.keySet()) {
            changedPackages.add(source.substring(0, Math.max(0, source.lastIndexOf('/'))));
        }
        List<String> classNames = new ArrayList<>();
        List<String> sources = new ArrayList<>();
        List<MethodModel> methods = new ArrayList<>();
        for (Path directory : classDirectories) {
            if (!Platforms.files().isDirectory(directory)) {
                continue;
            }
            try (Stream<Path> walk = Platforms.files().local().walk(directory)) {
                for (Path classFile : walk.filter(path -> path.toString().endsWith(CLASS_SUFFIX)).toList()) {
                    String relative = directory.relativize(classFile).toString().replace('\\', '/');
                    String packagePath = relative.substring(0, Math.max(0, relative.lastIndexOf('/')));
                    if (!changedPackages.contains(packagePath)) {
                        continue;
                    }
                    ClassModel model = ClassFile.of().parse(Platforms.files().readAllBytes(classFile));
                    Optional<SourceFileAttribute> sourceFile = model.findAttribute(Attributes.sourceFile());
                    String source = (packagePath.isEmpty() ? "" : packagePath + "/")
                            + sourceFile.map(attribute -> attribute.sourceFile().stringValue()).orElse("");
                    if (!changedLines.containsKey(source)) {
                        continue;
                    }
                    for (MethodModel method : model.methods()) {
                        classNames.add(model.thisClass().asInternalName());
                        sources.add(source);
                        methods.add(method);
                    }
                }
            }
        }
        int methodCount = methods.size();
        int[] firstLines = new int[methodCount];
        int[] lastLines = new int[methodCount];
        List<Set<Integer>> methodLines = new ArrayList<>();
        for (int index = 0; index < methodCount; index++) {
            Set<Integer> lines = new TreeSet<>();
            Optional<CodeAttribute> code = methods.get(index).findAttribute(Attributes.code());
            Optional<LineNumberTableAttribute> table = code.flatMap(body -> body.findAttribute(Attributes.lineNumberTable()));
            for (LineNumberInfo info : table.map(LineNumberTableAttribute::lineNumbers).orElse(List.of())) {
                lines.add(info.lineNumber());
            }
            methodLines.add(lines);
            firstLines[index] = lines.isEmpty() ? 0 : ((TreeSet<Integer>) lines).first();
            lastLines[index] = lines.isEmpty() ? 0 : ((TreeSet<Integer>) lines).last();
        }
        List<Set<Integer>> claimed = new ArrayList<>();
        for (int index = 0; index < methodCount; index++) {
            claimed.add(new TreeSet<>());
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Set<Integer>> change : changedLines.entrySet()) {
            Set<Integer> unclaimed = new TreeSet<>();
            for (int line : change.getValue()) {
                int innermost = -1;
                boolean exact = false;
                for (int index = 0; index < methodCount; index++) {
                    if (!sources.get(index).equals(change.getKey())) {
                        continue;
                    }
                    if (methodLines.get(index).contains(line)) {
                        claimed.get(index).add(line);
                        exact = true;
                    } else if (firstLines[index] <= line && line <= lastLines[index] && (innermost < 0
                            || lastLines[index] - firstLines[index] < lastLines[innermost] - firstLines[innermost])) {
                        innermost = index;
                    }
                }
                if (!exact && innermost >= 0) {
                    claimed.get(innermost).add(line);
                } else if (!exact) {
                    unclaimed.add(line);
                }
            }
            if (!unclaimed.isEmpty()) {
                text.append(REPORT_UNCLAIMED).append(FIELD_SEPARATOR).append(change.getKey()).append(FIELD_SEPARATOR)
                        .append(joined(unclaimed)).append('\n');
            }
        }
        int probes = 0;
        for (int index = 0; index < methodCount; index++) {
            if (claimed.get(index).isEmpty()) {
                continue;
            }
            MethodModel method = methods.get(index);
            String name = method.methodName().stringValue();
            probesByClass.computeIfAbsent(classNames.get(index), key -> new HashMap<>())
                    .put(name + method.methodType().stringValue(), probes);
            text.append(REPORT_METHOD).append(FIELD_SEPARATOR).append(probes).append(FIELD_SEPARATOR)
                    .append(classNames.get(index).replace('/', '.')).append(FIELD_SEPARATOR).append(name)
                    .append(FIELD_SEPARATOR).append(firstLines[index]).append(FIELD_SEPARATOR).append(lastLines[index])
                    .append(FIELD_SEPARATOR).append(sources.get(index)).append(FIELD_SEPARATOR)
                    .append(joined(claimed.get(index))).append('\n');
            probes++;
        }
        for (Class<?> loaded : instrumentation.getAllLoadedClasses()) {
            for (int probe : probesByClass.getOrDefault(loaded.getName().replace('.', '/'), Map.of()).values()) {
                text.append(REPORT_PRELOADED).append(FIELD_SEPARATOR).append(probe).append('\n');
            }
        }
        entered = new boolean[probes];
        Platforms.files().local().createDirectories(report.toAbsolutePath().getParent());
        Platforms.files().local().write(report, text.toString().getBytes(StandardCharsets.UTF_8));
        instrumentation.addTransformer(new ChangedMethodProbe());
    }

    /**
     * Record the first entry of a probed method; the instrumented code calls this at every entry.
     *
     * @param probe the method's probe id
     */
    public static void hit(int probe) {
        if (entered[probe]) {
            return;
        }
        synchronized (ChangedMethodProbe.class) {
            if (entered[probe]) {
                return;
            }
            entered[probe] = true;
            append(REPORT_ENTERED + FIELD_SEPARATOR + probe + "\n");
        }
    }

    /**
     * Append one row to the report.
     *
     * @param row the row, newline included
     * @throws UncheckedIOException when the report cannot be written, which the gate reading it could not tell from a
     *                              method that never ran
     */
    public static void append(String row) {
        try {
            Platforms.files().local().append(report, row.getBytes(StandardCharsets.UTF_8));
        } catch (IOException lost) {
            throw new UncheckedIOException(lost);
        }
    }

    /**
     * Space-separated line numbers.
     *
     * @param lines the lines
     * @return the lines as text
     */
    public static String joined(Set<Integer> lines) {
        StringBuilder text = new StringBuilder();
        for (int line : lines) {
            text.append(text.isEmpty() ? "" : " ").append(line);
        }
        return text.toString();
    }

    /**
     * Prepend a call to {@link #hit} to each probed method of a class as it loads.
     * Resolve stack maps from resources first to avoid recursively loading the class being transformed.
     *
     * @param loader the defining loader, whose resources resolve the class hierarchy for stack maps
     * @param className the internal class name
     * @param redefined the class being redefined, or {@code null} on first load
     * @param domain the protection domain
     * @param bytes the class file
     * @return the instrumented class file, or {@code null} for a class with no probe
     */
    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> redefined, ProtectionDomain domain,
            byte[] bytes) {
        Map<String, Integer> methodProbes = className == null ? null : probesByClass.get(className);
        if (methodProbes == null) {
            return null;
        }
        try {
            ClassHierarchyResolver resolver = ClassHierarchyResolver.ofResourceParsing(loader)
                    .orElse(ClassHierarchyResolver.defaultResolver());
            ClassFile classFile = ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(resolver));
            ClassTransform insert = (builder, element) -> {
                Integer probe = element instanceof MethodModel method
                        ? methodProbes.get(method.methodName().stringValue() + method.methodType().stringValue())
                        : null;
                if (probe == null) {
                    builder.with(element);
                    return;
                }
                builder.transformMethod((MethodModel) element, MethodTransform.transformingCode(CodeTransform.ofStateful(() -> {
                    boolean[] started = {false};
                    return (code, codeElement) -> {
                        if (!started[0]) {
                            started[0] = true;
                            code.loadConstant(probe);
                            code.invokestatic(PROBE_CLASS, HIT_METHOD, HIT_TYPE);
                        }
                        code.with(codeElement);
                    };
                })));
            };
            return classFile.transformClass(classFile.parse(bytes), insert);
        } catch (RuntimeException failure) {
            append(REPORT_ERROR + FIELD_SEPARATOR + className + FIELD_SEPARATOR + failure + "\n");
            return null;
        }
    }
}
