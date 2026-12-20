package ixdar.platform.teavm;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.teavm.classlib.ResourceSupplier;
import org.teavm.classlib.ResourceSupplierContext;

/**
 * Tells TeaVM to build Ixdar's bundled GLSL material files into the web bundle, where
 * {@code getResourceAsStream} then finds them. Registered under {@code META-INF/services}.
 */
public class GlslResourceSupplier implements ResourceSupplier {

    private static final String FOLDER = "dsl";

    /**
     * Every {@code .glsl} file below {@code dsl/}.
     *
     * @param context supplies the class path the bundle is built from
     * @return the files' resource names, such as {@code dsl/lib/glsl/noise.glsl}
     */
    @Override
    public String[] supplyResources(ResourceSupplierContext context) {
        URL folder = context.getClassLoader().getResource(FOLDER);
        if (folder == null) {
            return new String[0];
        }
        Path root = Path.of(URI.create(folder.toString()));
        try (Stream<Path> files = Files.walk(root)) {
            return files.map(file -> FOLDER + "/" + root.relativize(file).toString().replace('\\', '/'))
                    .filter(name -> name.endsWith(".glsl")).sorted().toArray(String[]::new);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("cannot list " + root, unreadable);
        }
    }
}
