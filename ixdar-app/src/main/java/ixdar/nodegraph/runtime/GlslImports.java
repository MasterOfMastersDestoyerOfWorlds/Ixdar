package ixdar.nodegraph.runtime;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import ixdar.geometry.mesh.data.bundle.SurfaceFile;
import ixdar.geometry.mesh.data.bundle.SurfaceFunction;

/**
 * Finds the GLSL files a material's {@code #include} lines name, where {@link DslImports} finds a
 * DSL module. The browser has no files on disk and reads Ixdar's own from the bundle instead.
 */
public final class GlslImports {

    private static final String BUNDLED = "dsl/";

    private static final String AT_LINE = ":";

    private static final String UNREADABLE = ": cannot be read: ";

    private GlslImports() {
    }

    /**
     * Read one file.
     *
     * @param name    what messages call it
     * @param path    its absolute path
     * @param watched gets the file and when it was last saved, whether or not it can be used
     * @throws IllegalArgumentException when it cannot be read or is refused
     * @return the file
     */
    public static SurfaceFile read(String name, Path path, Map<String, Long> watched) {
        watched.put(path.toString(), new File(path.toString()).lastModified());
        try {
            return new SurfaceFile(name, path.toString(),
                    new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new IllegalArgumentException(name + UNREADABLE + unreadable.getMessage(), unreadable);
        }
    }

    /**
     * Find a file by name: in a folder or the nearest one above it, up to the repository root, else
     * in Ixdar's bundled {@code dsl/} folder.
     *
     * @param folder   the folder to start from, or {@code null} for the bundled files alone
     * @param includer the file naming it, or {@code null}; one out of the bundle has its own bundled
     *                 folder and those above it searched
     * @param name     relative path such as {@code lib/glsl/noise.glsl}
     * @param watched  gets the file and when it was last saved, or where it was expected when
     *                 missing
     * @throws IllegalArgumentException when it cannot be read or is refused
     * @return the file, or {@code null} when there is none
     */
    public static SurfaceFile find(Path folder, SurfaceFile includer, String name, Map<String, Long> watched) {
        Path path = DslImports.nearest(folder, name);
        if (path != null) {
            return read(name, path, watched);
        }
        String place = includer == null || includer.path != null ? "" : includer.name;
        do {
            place = place.substring(0, Math.max(0, place.lastIndexOf('/')));
            String bundledName = place.isEmpty() ? name : place + "/" + name;
            try (InputStream bundled = GlslImports.class.getClassLoader()
                    .getResourceAsStream(BUNDLED + bundledName)) {
                if (bundled != null) {
                    return new SurfaceFile(bundledName, null,
                            new String(bundled.readAllBytes(), StandardCharsets.UTF_8));
                }
            } catch (IOException unreadable) {
                throw new IllegalArgumentException(name + UNREADABLE + unreadable.getMessage(), unreadable);
            }
        } while (!place.isEmpty());
        if (folder != null) {
            watched.put(folder.resolve(name).toString(), 0L);
        }
        return null;
    }

    /**
     * Put a material together from the file defining its {@code surface} function and every file
     * that one includes, directly or not, each once and after the ones it needs.
     *
     * @param file      the file defining {@code surface}
     * @param folder    the DSL file's folder, where GLSL that is in no file looks up its includes;
     *                  or {@code null}
     * @param seed      noise seed
     * @param baseColor linear RGB it starts from
     * @param metallic  metallic it starts from
     * @param roughness roughness it starts from
     * @param watched   gets every file read and when it was last saved
     * @throws IllegalArgumentException naming the including file and line when an included file is
     *                                  missing or includes itself, or the file that is refused
     * @return the material
     */
    public static SurfaceFunction load(SurfaceFile file, Path folder, int seed, float[] baseColor,
            float metallic, float roughness, Map<String, Long> watched) {
        List<Iterator<Map.Entry<Integer, String>>> pending = new ArrayList<>(
                List.of(file.includes.entrySet().iterator()));
        List<SurfaceFile> open = new ArrayList<>(List.of(file));
        List<SurfaceFile> libraries = new ArrayList<>();
        while (!open.isEmpty()) {
            int last = open.size() - 1;
            SurfaceFile includer = open.get(last);
            if (!pending.get(last).hasNext()) {
                pending.remove(last);
                open.remove(last);
                if (last > 0) {
                    libraries.add(includer);
                }
                continue;
            }
            Map.Entry<Integer, String> line = pending.get(last).next();
            String at = includer.name + AT_LINE + line.getKey() + ": ";
            Path start = last == 0 ? folder : null;
            if (includer.path != null) {
                start = Path.of(includer.path).getParent();
            }
            SurfaceFile target = find(start, includer, line.getValue(), watched);
            if (target == null) {
                throw new IllegalArgumentException(at + "no GLSL file '" + line.getValue()
                        + "' here, in a folder above, or in Ixdar's bundled " + BUNDLED);
            }
            String cycle = "";
            for (SurfaceFile step : open) {
                cycle += !cycle.isEmpty() || step.isSameFile(target) ? step.name + " -> " : "";
            }
            if (!cycle.isEmpty()) {
                throw new IllegalArgumentException(at + "includes itself: " + cycle + target.name);
            }
            boolean present = false;
            for (SurfaceFile other : libraries) {
                present |= other.isSameFile(target);
            }
            if (!present) {
                open.add(target);
                pending.add(target.includes.entrySet().iterator());
            }
        }
        return new SurfaceFunction(file, libraries, folder, seed, baseColor, metallic, roughness);
    }
}
