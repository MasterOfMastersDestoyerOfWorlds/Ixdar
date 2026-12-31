package ixdar.glsl;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Insert a preview at the statement itself so the GPU decides which branches reach it. */
public final class ShaderBranchInjector {
    private static final Pattern DRAWN = Pattern.compile("|float|int|uint|bool|i?vec[234]");

    private static final Pattern OUTPUT = Pattern.compile("\\bout\\s+(?:(?:lowp|mediump|highp)\\s+)?vec4\\s+(\\w+)\\s*;");
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void)?\\s*\\)\\s*\\{");

    private ShaderBranchInjector() {
    }

    /**
     * Explain when an assignment cannot produce a per-fragment preview.
     * @param value parsed statement
     * @param array whether the target is a whole array
     * @return reason for declining the preview, or the empty string
     */
    public static String refusal(GlslAssignment value, boolean array) {
        String target = value.target;
        return value.finished ? "" : value.function.isEmpty() ? target + " is a constant, the same at every point, so there is nothing to draw"
                : array ? target + " is a whole array; click a line that sets one value"
                : !DRAWN.matcher(value.type).matches() ? target + " is a " + value.type + ", which is not one value to draw"
                : "";
    }

    /**
     * Keep declarations in scope and unbraced branches intact. A fragment wrapper writes the last
     * captured value after main finishes. Materials already have a capture hook in the mesh shader.
     * @param value statement selected in either pane
     * @throws IllegalArgumentException for a fragment type without a colour conversion
     * @return instrumented source, or the original body for a finished or unsupported selection
     */
    public static String preview(GlslAssignment value) {
        String body = value.body;
        if (value.finished || !value.refusal.isEmpty()) {
            return body;
        }
        String target = value.returnedExpression == null ? value.target : "shownReturn";
        String capture;
        if (value.file == null) {
            String colour = switch (value.type) {
                case "float", "int", "uint", "bool" -> "vec4(vec3(float(" + target + ")), 1.0)";
                case "vec2", "ivec2" -> "vec4(vec2(" + target + "), 0.0, 1.0)";
                case "vec3", "ivec3" -> "vec4(vec3(" + target + "), 1.0)";
                case "vec4", "ivec4" -> "vec4(" + target + ")";
                default -> throw new IllegalArgumentException(value.type);
            };
            capture = "ixdarPreview = " + colour + ";";
        } else {
            capture = (value.normal ? "showNormal(" : "showValue(") + target + ");";
        }
        String replacement = value.statement + " " + capture;
        if (value.returnedExpression != null) {
            replacement = value.type + " shownReturn = " + value.returnedExpression + "; " + capture
                    + " return shownReturn;";
        }
        if (!value.declares) {
            replacement = "{ " + replacement + " }";
        }
        String edited = body.substring(0, value.start) + replacement + body.substring(value.end);
        if (value.file != null) {
            return edited;
        }
        Matcher main = MAIN.matcher(edited);
        Matcher output = OUTPUT.matcher(body);
        if (!main.find() || !output.find()) {
            return body;
        }
        return edited.substring(0, main.start()) + "vec4 ixdarPreview; void ixdarOriginal() {"
                + edited.substring(main.end()) + "\nvoid main() { ixdarPreview = vec4(0.0, 0.0, 0.0, 1.0); "
                + "ixdarOriginal(); " + output.group(1) + " = ixdarPreview; }\n";
    }
}
