package unit.platform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.platform.Platforms;
import ixdar.platform.file.PlatformFiles;
import ixdar.platform.gl.headless.HeadlessPlatform;
import unit.GlStandIn;

class PlatformFilesTest {
    @Test
    void changingThePlatformChangesStorage(@TempDir Path directory) throws IOException {
        var original = Platforms.get();
        var gl = Platforms.gl();
        Path file = directory.resolve("local.dsl");
        byte[] content = { 1, 2, 3 };
        try {
            Platforms.init(new HeadlessPlatform(), GlStandIn.create());
            Platforms.files().local().write(file, content);
            assertTrue(Platforms.files().isRegularFile(file));
            assertArrayEquals(content, Platforms.files().readAllBytes(file));

            Platforms.init(new HeadlessPlatform() {
                @Override
                public PlatformFiles files() {
                    return PlatformFiles.BUNDLED;
                }
            }, GlStandIn.create());
            assertFalse(Platforms.files().exists(file));
            assertThrows(IOException.class, () -> Platforms.files().readAllBytes(file));
            assertThrows(IOException.class, () -> Platforms.files().local());
            try (var shader = Platforms.files().resource("dsl/lib/glsl/noise.glsl")) {
                assertTrue(shader.read() >= 0);
            }
        } finally {
            Platforms.init(original, gl);
        }
    }
}
