package unit.platform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ixdar.platform.Platforms;
import ixdar.platform.file.PlatformFiles;
import ixdar.platform.file.TextFile;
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
            assertTrue(Platforms.get().fileExists(file.toString()));
            assertArrayEquals(content, Platforms.files().readAllBytes(file));

            Platforms.init(new HeadlessPlatform() {
                @Override
                public PlatformFiles files() {
                    return PlatformFiles.BUNDLED;
                }
            }, GlStandIn.create());
            assertFalse(Platforms.files().exists(file));
            assertFalse(Platforms.get().fileExists(file.toString()));
            assertThrows(IOException.class, () -> Platforms.get().writeTextFile(new TextFile(file.toString()), false));
            assertThrows(IOException.class, () -> Platforms.files().readAllBytes(file));
            assertThrows(IOException.class, () -> Platforms.files().local());
            try (var shader = Platforms.files().resource("dsl/lib/glsl/noise.glsl")) {
                assertTrue(shader.read() >= 0);
            }
        } finally {
            Platforms.init(original, gl);
        }
    }

    @Test
    void desktopTextWritesCreateParentsAndRespectAppend(@TempDir Path directory) throws IOException {
        var desktop = new HeadlessPlatform();
        String path = directory.resolve("nested/notes.txt").toString();
        String first = "first";
        String second = "second";
        var text = new TextFile(path);
        text.getLines().add(first);
        desktop.writeTextFile(text, false);
        text.getLines().set(0, second);
        desktop.writeTextFile(text, true);
        assertEquals(List.of(first, second), desktop.loadExternalFile(path).getLines());
        desktop.writeTextFile(text, false);
        assertEquals(List.of(second), desktop.loadExternalFile(path).getLines());
    }

    @Test
    void stagedBinaryFileCanBeReadAndRemoved() throws IOException {
        var disk = new HeadlessPlatform().files().local();
        Path staged = disk.createTempFile("ixdar-test", ".bin");
        try {
            byte[] bytes = { 0, -1, 10 };
            disk.write(staged, bytes);
            try (var input = disk.newInputStream(staged)) {
                assertArrayEquals(bytes, input.readAllBytes());
            }
        } finally {
            disk.deleteIfExists(staged);
        }
        assertFalse(disk.exists(staged));
    }
}
