package ixdar.glsl;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A material written as GLSL: the file defining {@code surface}, the library files it includes, and
 * the numbers it starts from.
 */
public final class SurfaceFunction {

    public static final String SIGNATURE =
            "Surface surface(vec3 position, vec3 normal, int label, Surface s)";

    private static final Pattern SURFACE =
            Pattern.compile("\\b(Surface|void)\\s+surface\\s*\\((?s:.*\\breturn\\b)?");

    /** The file, or the inline text, that defines {@code surface}. */
    public final SurfaceFile file;

    /** Every file it includes, directly or not, each once and after the ones it needs. */
    public final List<SurfaceFile> libraries;

    /** The DSL file's folder, where inline text looks up its includes; {@code null} for none. */
    public final Path folder;

    /** Which noise its {@code noise} calls give, as {@code GradientNoise} takes it. */
    public final int seed;

    /** Linear RGB base colour the function starts from. */
    public final float[] baseColor;

    /** Metallic the function starts from. */
    public final float metallic;

    /** Roughness the function starts from. */
    public final float roughness;

    /** The x of every {@code LABEL_x} the function or a library of it tells apart. */
    public final TreeSet<String> labelNames;

    /** Whether the noise table of {@link #seed} is read, so two seeds draw differently. */
    public final boolean readsPermutation;

    /**
     * Put a material together.
     *
     * @param file      the file defining {@code surface}
     * @param libraries the files it includes, in the order they must be joined
     * @param folder    the DSL file's folder, or {@code null}
     * @param seed      noise seed
     * @param baseColor linear RGB it starts from
     * @param metallic  metallic it starts from
     * @param roughness roughness it starts from
     * @throws IllegalArgumentException when {@code file} defines no {@link #SIGNATURE surface}, or
     *                                  one that does not return the material
     */
    public SurfaceFunction(SurfaceFile file, List<SurfaceFile> libraries, Path folder, int seed,
            float[] baseColor, float metallic, float roughness) {
        this.file = file;
        this.libraries = List.copyOf(libraries);
        this.folder = folder;
        this.seed = seed;
        this.baseColor = baseColor;
        this.metallic = metallic;
        this.roughness = roughness;
        labelNames = new TreeSet<>(file.labelNames);
        boolean permutes = file.readsPermutation;
        for (SurfaceFile library : libraries) {
            labelNames.addAll(library.labelNames);
            permutes |= library.readsPermutation;
        }
        readsPermutation = permutes;
        Matcher surface = SURFACE.matcher(file.body);
        boolean defined = surface.find();
        if (!defined || surface.group(1).equals("void") || !surface.group().endsWith("return")) {
            int line = defined ? file.body.substring(0, surface.start()).split("\n", -1).length : 1;
            throw new IllegalArgumentException(file.name + ":" + line + ": "
                    + (defined ? "surface does not return the material" : "defines no surface function")
                    + "; write " + SIGNATURE + " { ... return s; }");
        }
    }

    /**
     * Whether another material compiles to the same shader and goes on doing so as files are saved,
     * which the numbers they start from do not affect.
     *
     * @param other the other material
     * @return true when both are made of the same files with the same text and, where they read
     *         noise, the same seed
     */
    public boolean compilesLike(SurfaceFunction other) {
        List<String> parts = new ArrayList<>();
        List<String> otherParts = new ArrayList<>();
        for (SurfaceFile library : libraries) {
            parts.addAll(List.of(String.valueOf(library.path), library.text));
        }
        for (SurfaceFile library : other.libraries) {
            otherParts.addAll(List.of(String.valueOf(library.path), library.text));
        }
        return String.valueOf(file.path).equals(String.valueOf(other.file.path))
                && file.text.equals(other.file.text) && parts.equals(otherParts)
                && (!readsPermutation || seed == other.seed);
    }
}
