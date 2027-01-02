package ixdar.glsl;

import ixdar.graphics.render.shaders.ShaderProgram;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.numeric.noise.GradientNoise;

/**
 * Joins one material's {@link SurfaceFunction} and the library files it includes into the mesh
 * shader's text, and reads a driver's error back as the line of the file it came from.
 */
public final class SurfaceSource {

    public static final String MARKER = "// SURFACE_FUNCTION";

    private static final int LABEL_NOT_ON_MESH = -2;

    private static final int FUNCTION_STRING = 1;

    private static final int FIRST_LIBRARY_STRING = 2;

    private static final Pattern STUDIO_LIGHTING =
            Pattern.compile("\\bvec3\\s+studioLighting\\s*\\([^()]*\\)\\s*\\{");

    private static final Pattern DRIVER_ERROR =
            Pattern.compile("(?:ERROR:\\s*)?(\\d+)[:(](\\d+)(?:\\(\\d+\\))?\\)?\\s*:\\s*(.*)");

    /** The function joined now; a saved edit replaces it. */
    public SurfaceFunction function;

    /** The mesh's label names, smallest label first, every character GLSL bars from a name as _. */
    public List<String> labels;

    /**
     * The statement whose value is drawn in place of the material, {@code null} for the material.
     * Each {@link #joined} finds it again in the function as saved, {@code null} once it is gone.
     */
    public GlslAssignment shown;

    /**
     * Prepare one material's text.
     *
     * @param function the material's surface function
     * @param labels   the mesh's label names, as {@link #labels} holds them
     */
    public SurfaceSource(SurfaceFunction function, List<String> labels) {
        this.function = function;
        this.labels = labels;
    }

    /**
     * The mesh shader with this material's function in place of {@link #MARKER}, above every input
     * the shader declares, so the function can name none of them. Before it stand the numbers of the
     * labels it uses, the seed's noise table if a file reads it, and the files it includes.
     *
     * @param shared the mesh shader's text
     * @return the text to compile, its line numbers kept per file by {@code #line}
     */
    public String joined(String shared) {
        int marker = shared.indexOf(MARKER);
        if (marker < 0) {
            return shared;
        }
        shown = shown == null ? null : reselect(shown, function);
        StringBuilder text = new StringBuilder(shared.substring(0, marker));
        int nextSharedLine = text.toString().split(ShaderProgram.N, -1).length + 1;
        if (shown != null) {
            text.insert(text.indexOf(ShaderProgram.N) + 1, "#define SHOWS_VALUE\n#line 2 0\n");
        }
        text.append("#define SURFACE_FUNCTION\n");
        if (function.readsPermutation) {
            int[] permutation = new GradientNoise(function.seed).permutation;
            text.append("const int " + SurfaceFile.PERMUTATION + "[256] = int[256](");
            for (int entry = 0; entry < GradientNoise.TABLE_SIZE; entry++) {
                text.append(entry == 0 ? "" : ", ").append(permutation[entry]);
            }
            text.append(");\n");
        }
        for (String name : function.labelNames) {
            int number = labels.indexOf(name);
            text.append("const int " + SurfaceFile.LABEL_CONSTANT + name + " = "
                    + (number < 0 ? LABEL_NOT_ON_MESH : number) + ";\n");
        }
        for (int library = 0; library < function.libraries.size(); library++) {
            SurfaceFile file = function.libraries.get(library);
            text.append("#line 1 " + (FIRST_LIBRARY_STRING + library) + "\n"
                    + (shown != null && shown.file == file ? ShaderBranchInjector.preview(shown) : file.body) + "\n");
        }
        text.append("#line 1 " + FUNCTION_STRING + "\n"
                + (shown != null && shown.file == function.file ? ShaderBranchInjector.preview(shown) : function.file.body)
                + "\n");
        if (STUDIO_LIGHTING.matcher(text).find()) {
            text.append("#define HAS_STUDIO_LIGHTING\n");
        }
        return text.append("#line " + nextSharedLine + " 0")
                .append(shared.substring(marker + MARKER.length())).toString();
    }

    /**
     * The {@code label} argument for faces carrying several labels, as a face does that has its
     * own and its object's: the smallest of them the function names.
     *
     * @param carried the faces' labels, as bits numbered like {@link #labels}
     * @return that label's number, or {@link MeshLabels#UNLABELLED} when the function names none
     */
    public int labelOf(BitSet carried) {
        for (int label = carried.nextSetBit(0); label >= 0; label = carried.nextSetBit(label + 1)) {
            if (label < labels.size() && function.labelNames.contains(labels.get(label))) {
                return labels.indexOf(labels.get(label));
            }
        }
        return MeshLabels.UNLABELLED;
    }

    /**
     * A driver's first error as {@code file:line: message}; the ones after it follow from it.
     * Drivers write {@code ERROR: 1:7: ...} (macOS, WebGL, AMD), {@code 1(7) : ...} (NVIDIA) or
     * {@code 1:7(12): ...} (Mesa).
     *
     * @param driverLog what the driver said, empty when it compiled
     * @return the error, in the file left unfinished when one is, since the driver sees that only
     *         in a later file; the log itself when it names no line; empty for an empty log
     */
    public String located(String driverLog) {
        for (String line : driverLog.split(ShaderProgram.N)) {
            Matcher error = DRIVER_ERROR.matcher(line.trim());
            if (!error.matches() || error.group(3).startsWith("warning")) {
                continue;
            }
            for (SurfaceFile library : function.libraries) {
                if (!library.unfinished.isEmpty()) {
                    return library.unfinished;
                }
            }
            if (!function.file.unfinished.isEmpty()) {
                return function.file.unfinished;
            }
            int string = Integer.parseInt(error.group(1));
            int library = string - FIRST_LIBRARY_STRING;
            String file = string == FUNCTION_STRING ? function.file.name
                    : library >= 0 && library < function.libraries.size() ? function.libraries.get(library).name
                    : "mesh.fs, joined with " + function.file.name;
            return file + ":" + error.group(2) + ": " + error.group(3);
        }
        return driverLog.trim();
    }

    /**
     * This statement in a material whose files may have been saved since: the one in the same
     * function setting the same thing, unchanged if one is, else the nearest by line.
     *
     * @param selected the statement selected before reloading
     * @param saved the material as it is now
     * @return the statement there, or {@code null} when it is gone
     */
    public static GlslAssignment reselect(GlslAssignment selected, SurfaceFunction saved) {
        List<SurfaceFile> files = new ArrayList<>(saved.libraries);
        files.add(saved.file);
        GlslAssignment nearest = null;
        for (SurfaceFile current : files) {
            if (!current.isSameFile(selected.file)) {
                continue;
            }
            for (GlslAssignment candidate : GlslExpressionParser.parse(current.body, current)) {
                boolean same = candidate.statement.equals(selected.statement);
                boolean nearestSame = nearest != null && nearest.statement.equals(selected.statement);
                if (candidate.target.equals(selected.target) && candidate.function.equals(selected.function)
                        && (nearest == null || same && !nearestSame || same == nearestSame
                                && Math.abs(candidate.line - selected.line) < Math.abs(nearest.line - selected.line))) {
                    nearest = candidate;
                }
            }
        }
        return nearest == null || !nearest.refusal.isEmpty() ? null : nearest;
    }
}
