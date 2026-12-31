package ixdar.platform.teavm;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Collection;

import org.teavm.extension.spi.resources.DefaultResourcesPolicy;

import ixdar.platform.Platforms;

/** Embed synchronous shader includes from the build output. Other web assets load asynchronously. */
public final class WebResources extends DefaultResourcesPolicy {
    private static final String DSL = "dsl";

    /** {@inheritDoc} */
    @Override
    public String[] supplyResources(Collection<? extends String> classes) {
        var folder = Platforms.files().resourceUrl(environment().classLoader(), DSL);
        if (folder == null) {
            return new String[0];
        }
        Path root = Path.of(URI.create(folder.toString()));
        try (var files = Platforms.files().local().walk(root)) {
            return files.filter(file -> file.toString().endsWith(".glsl"))
                    .map(file -> DSL + "/" + root.relativize(file).toString().replace('\\', '/'))
                    .sorted().toArray(String[]::new);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot list " + root, failure);
        }
    }
}
