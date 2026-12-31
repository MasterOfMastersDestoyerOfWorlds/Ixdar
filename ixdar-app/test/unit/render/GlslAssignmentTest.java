package unit.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.glsl.SurfaceFile;
import ixdar.glsl.SurfaceFunction;
import ixdar.glsl.GlslAssignment;
import ixdar.glsl.GLSLColorizer;
import ixdar.glsl.GLSLExpressionParser;
import ixdar.scenes.Scene;
import ixdar.glsl.GLSLParseText;
import ixdar.glsl.ShaderBranchInjector;
import ixdar.glsl.SurfaceSource;
import ixdar.glsl.GLSLImports;

/**
 * The statements the material code pane offers: which lines set a value, its type, the GLSL that
 * shows it, and where it is found again after the file is saved.
 */
class GlslAssignmentTest {

    private static final String HEAD = "Surface surface(vec3 position, vec3 normal, int label, Surface s) {\n";

    private static final String SHARED = "#version 300 es\nprecision highp float;\n" + SurfaceSource.MARKER
            + "\nvoid main() {}\n";

    private static final String FLOAT = "float";

    private static final String VEC3 = "vec3";

    private static final String ROUGHNESS = "s.roughness";

    private static final String EDGE = "    float edge = 0.5;\n";

    private static final String DULL = "    s.roughness = 0.9;\n";

    private static final String END = "}\n";

    private static final String RETURN = "    return s;\n" + END;

    private static SurfaceFile file(String text) {
        return new SurfaceFile("test.glsl", null, text);
    }

    private static List<GlslAssignment> inside(String body) {
        return GLSLExpressionParser.of(file(HEAD + body + END));
    }

    private static SurfaceFunction function(SurfaceFile file, SurfaceFile... libraries) {
        return new SurfaceFunction(file, List.of(libraries), null, 1, new float[] { 1f, 1f, 1f }, 0f, 1f);
    }

    private static String targets(List<GlslAssignment> statements) {
        StringBuilder text = new StringBuilder();
        for (GlslAssignment statement : statements) {
            text.append(statement.line).append(' ').append(statement.type).append(' ').append(statement.target)
                    .append('\n');
        }
        return text.toString();
    }

    @Test
    void cursorAndPreviewAgreeOnQualifiedDeclarationsAndCompoundAssignments() {
        String declaration = "highp float edge = 0.5;";
        String update = "edge *= 0.25;";
        List<GlslAssignment> assignments = GLSLExpressionParser.fragment("void main() {\n" + declaration
                + "\n" + update + "\n}");
        Map<String, GLSLParseText> values = new HashMap<>();
        GLSLExpressionParser.evaluateAndAssign(declaration, values);
        GLSLExpressionParser.evaluateAndAssign(update, values);
        assertEquals(2, assignments.size());
        assertEquals(assignments.getFirst().target, assignments.getLast().target);
        assertEquals(0.125f, values.get(assignments.getLast().target).data.x);
    }

    @Test
    void cursorUsesTheSameArithmeticInsideVectorsAndSwizzles() {
        Map<String, GLSLParseText> values = new HashMap<>();
        GLSLExpressionParser.evaluateAndAssign("vec2 point = vec2(2.0 + 3.0 * 4.0, 9.0 / 3.0 - 1.0);", values);
        GLSLExpressionParser.evaluateAndAssign("vec3 tint = vec3(point.yx, 6.0);", values);
        GLSLExpressionParser.evaluateAndAssign("vec3 result = mix(tint, vec3(0.0), 0.5);", values);
        var result = values.get("result").data;
        assertEquals(1f, result.x);
        assertEquals(7f, result.y);
        assertEquals(3f, result.z);
        assertEquals(11f, GLSLExpressionParser.evaluateAndAssign("dot(result, vec3(1.0))", values).data.x);
    }

    @Test
    void cursorEvaluatesOnlyTheSelectedBranch() {
        List<String> lines = List.of("float edge = 0.5;", "uniform float gain; // live",
                "if (edge > 1.0) {", "edge = 3.0;",
                "} else if (edge > 0.0) {", "edge += 1.0;", "} else {", "edge = 0.0;", "}");
        Map<String, GLSLParseText> values = new HashMap<>();
        GLSLExpressionParser.evaluateAndAssign("float gain = 2.0;", values);
        List<GLSLParseText> suffixes = new ArrayList<>(Collections.nCopies(lines.size(), GLSLParseText.BLANK));
        GLSLExpressionParser.evaluateAndAssign(lines, values, suffixes);
        assertTrue(suffixes.get(1).text.contains(GLSLParseText.formatFixed(2f)));
        assertTrue(suffixes.get(3).text.contains(GLSLExpressionParser.SKIP));
        assertEquals(1.5f, values.get("edge").data.x);
    }

    @Test
    void inlineBranchesRespectNestedCallsAndSkipUnselectedAssignments() {
        Map<String, GLSLParseText> values = new HashMap<>();
        GLSLExpressionParser.evaluateAndAssign("vec2 origin = vec2(3.0, 4.0);", values);
        String choice = "if (distance(origin.rg, vec2(0.0)) >= max(4.0, 5.0)) "
                + "{ if (0.0) chosen = 1.0; else chosen = 2.0; } else chosen = 3.0;";
        assertEquals(2f, GLSLExpressionParser.evaluateAndAssign(choice, values).data.x);
        assertEquals(2f, values.get("chosen").data.x);
        assertEquals(4f, GLSLExpressionParser.evaluateAndAssign(
                "if ((1.0 + 1.0) < 1.0) unknown; else origin.g;", values).data.x);
    }

    @Test
    void dottedNamesStayTogetherWhenColorized() {
        String field = "_surface2.coat_1.rgb";
        var tokens = GLSLColorizer.colorize(field + " = 1.0;", Scene.activePalette());
        assertEquals(List.of(field), tokens.getFirst().text);
    }

    @Test
    void bothPanesCaptureTheSameMultilineStatementWithoutBreakingTheElseBranch() {
        String lines = "    float edge = 0.5; // ignore this = 0;\n"
                + "    if (edge > 0.0) edge *=\n        0.25; else edge = 1.0;\n";
        String fragment = "layout(location=0) out vec4 colour;\nvoid main() {\n" + lines
                + "    colour = vec4(edge);\n}\n";
        Map<Integer, GlslAssignment> rows = GLSLExpressionParser.byLine(GLSLExpressionParser.fragment(fragment));
        GlslAssignment value = rows.get(4);
        assertEquals(value, rows.get(5));
        assertEquals(FLOAT, value.type);
        String preview = ShaderBranchInjector.preview(value);
        assertTrue(preview.contains("0.25; ixdarPreview = vec4(vec3(float(edge)), 1.0); } else"), preview);
        assertTrue(preview.contains("colour = ixdarPreview;"));
        SurfaceFile material = file(HEAD + lines + RETURN);
        GlslAssignment other = GLSLExpressionParser.byLine(GLSLExpressionParser.of(material)).get(3);
        assertEquals(value.target, other.target);
        assertTrue(ShaderBranchInjector.preview(other).contains("0.25; showValue(edge); } else"));
    }

    @Test
    void fragmentSkipsCommentsHelperFunctionsAndUnsupportedValues() {
        String fragment = "out vec4 colour;\nfloat f() { return 1.; }\nvoid main() {\n"
                + "/* float hidden = 0.; */\nmat3 matrix = mat3(1.);\n"
                + "vec2 uv = gl_FragCoord.xy;\ncolour = vec4(uv, f(), 1.);\n}";
        Map<Integer, GlslAssignment> rows = GLSLExpressionParser.byLine(GLSLExpressionParser.fragment(fragment));
        assertEquals(2, rows.size());
        assertTrue(ShaderBranchInjector.preview(rows.get(6)).contains("vec4(vec2(uv), 0.0, 1.0)"));
        assertTrue(ShaderBranchInjector.preview(rows.get(7)).contains("ixdarPreview = vec4(colour);"));
    }

    @Test
    void steelBlackenedsLinesSetLocalsAndFieldsOfTheSurface() {
        SurfaceFile steel = GLSLImports.find(null, null, "lib/glsl/steel_blackened.glsl", new HashMap<>());
        List<GlslAssignment> statements = GLSLExpressionParser.of(steel);
        assertEquals("7 float HAMMER\n8 float HAMMER_DEPTH\n9 float GRAIN\n10 float GRAIN_DEPTH\n"
                + "14 vec3 drift\n15 vec4 dents\n16 vec4 grain\n17 float patches\n18 float ridge\n"
                + "19 vec3 s.baseColor\n20 float s.roughness\n21 vec3 s.normal\n22 Surface return\n", targets(statements));
        assertTrue(statements.get(0).refusal.contains("the same at every point"), statements.get(0).refusal);
        GlslAssignment normal = statements.get(statements.size() - 2);
        assertEquals("", normal.refusal);
        assertTrue(ShaderBranchInjector.preview(normal).contains("; showNormal(s.normal); }"));
        assertFalse(normal.finished);
    }

    @Test
    void everyReturnOfTheSurfaceFunctionIsTheFinishedMaterialAndAHelpersIsNot() {
        List<GlslAssignment> statements = GLSLExpressionParser.of(file("Surface worn(Surface s) {\n" + RETURN + HEAD
                + "    if (label == 1) return s;\n" + RETURN));
        assertEquals(List.of(false, true, true), statements.stream().map(statement -> statement.finished).toList());
        assertEquals("return is a Surface, which is not one value to draw", statements.get(0).refusal);
        assertEquals("", statements.get(1).refusal);
        assertEquals(statements.get(1).file.body, ShaderBranchInjector.preview(statements.get(1)), "the model already shows it");
    }

    @Test
    void everyBundledMaterialFileIsReadWithoutALineWhoseTypeIsUnknown() {
        for (String name : List.of("shuffle", "noise", "fractal", "hammer", "raised", "grass", "stone", "wood")) {
            SurfaceFile library = GLSLImports.find(null, null, "lib/glsl/" + name + ".glsl", new HashMap<>());
            List<GlslAssignment> statements = GLSLExpressionParser.of(library);
            assertFalse(statements.isEmpty(), name);
            for (GlslAssignment statement : statements) {
                assertFalse(statement.type.isEmpty(), name + ":" + statement.line + " " + statement.target);
            }
        }
    }

    @Test
    void aValueIsShownRightAfterItsStatementWithEveryLineKept() {
        String body = EDGE + "    if (label == 1) s.roughness *= edge;\n    else {\n        s.normal.x = 0.0;\n    }\n";
        List<GlslAssignment> statements = inside(body);
        assertEquals("2 float edge\n3 float s.roughness\n5 float s.normal.x\n", targets(statements));
        assertTrue(ShaderBranchInjector.preview(statements.get(0)).contains("float edge = 0.5; showValue(edge);\n"),
                "a declaration stays in scope: " + ShaderBranchInjector.preview(statements.get(0)));
        assertTrue(ShaderBranchInjector.preview(statements.get(1)).contains(
                "if (label == 1) { s.roughness *= edge; showValue(s.roughness); }\n"),
                "a branch without braces runs both or neither: " + ShaderBranchInjector.preview(statements.get(1)));
        for (GlslAssignment statement : statements) {
            assertEquals((HEAD + body + END).lines().count(), ShaderBranchInjector.preview(statement).lines().count());
        }
    }

    @Test
    void aReturnAndAStatementOverSeveralLinesAreEachOneStatement() {
        SurfaceFile library = file("vec3 tint(vec3 p, float by) {\n    for (int i = 0; i < 3; i++) p[i] += by;\n"
                + "    return mix(p,\n            vec3(by), 0.5);\n}\nvoid none() {\n    return;\n}\n");
        List<GlslAssignment> statements = GLSLExpressionParser.of(library);
        assertEquals("2 float p[i]\n3 vec3 return\n", targets(statements));
        GlslAssignment returned = statements.get(1);
        assertEquals("tint", returned.function);
        assertEquals(returned.line + 1, returned.lastLine);
        assertTrue(ShaderBranchInjector.preview(returned).contains("{ vec3 shownReturn = mix(p,\n            vec3(by), 0.5); "
                + "showValue(shownReturn); return shownReturn; }"), ShaderBranchInjector.preview(returned));
    }

    @Test
    void comparisonsHeadersAndDirectivesAreNotStatements() {
        assertEquals("", targets(inside("#define HALF = 0.5;\n    if (label == 2) { }\n    while (label >= 3) { }\n")));
    }

    @Test
    void whatIsNotOneValueIsRefusedByName() {
        assertEquals("slopes is a whole array; click a line that sets one value",
                inside("    float slopes[2] = float[2](0.0, 1.0);\n").get(0).refusal);
        assertEquals("turn is a mat3, which is not one value to draw",
                inside("    mat3 turn = mat3(1.0);\n").get(0).refusal);
        assertEquals("", inside("    float slopes[2];\n    slopes[1] = 1.0;\n").get(0).refusal);
    }

    @Test
    void theJoinedShaderShowsTheValueAndKeepsItsLineNumbers() {
        SurfaceFile library = file("float half_of(float v) {\n    return v * 0.5;\n}\n");
        SurfaceFunction function = function(new SurfaceFile("own.glsl", null, HEAD + DULL + RETURN), library);
        SurfaceSource source = new SurfaceSource(function, List.of());
        assertFalse(source.joined(SHARED).contains("SHOWS_VALUE"));
        source.shown = GLSLExpressionParser.of(library).get(0);
        String text = source.joined(SHARED);
        assertTrue(text.startsWith("#version 300 es\n#define SHOWS_VALUE\n#line 2 0\nprecision"), text);
        assertTrue(text.contains("#line 1 2\n" + ShaderBranchInjector.preview(source.shown)), text);
        assertTrue(text.contains("#line 4 0\nvoid main"), text);
    }

    @Test
    void aSavedFileIsSearchedForTheSameStatement() {
        GlslAssignment dull = inside(EDGE + DULL).get(1);
        Map<String, Integer> lineOfSaved = Map.of(
                EDGE + "\n\n" + DULL, 5,
                "    s.roughness = 0.1;\n\n\n" + DULL, 5,
                "    s.roughness = 0.1;\n", 2);
        lineOfSaved.forEach((body, line) -> {
            GlslAssignment found = SurfaceSource.reselect(dull, function(file(HEAD + body + RETURN)));
            assertEquals(line, found.line, body);
            assertEquals(ROUGHNESS, found.target);
            assertEquals(FLOAT, found.type);
        });
        assertNull(SurfaceSource.reselect(dull, function(file(HEAD + EDGE + RETURN))),"the line is gone");
    }

    @Test
    void anUnfinishedFileIsReadWithoutFailing() {
        for (String broken : List.of("    vec3 p = vec3(1.0;\n", "    s.roughness = ;\n", "}}}} s = 1;\n", "((((")) {
            GLSLExpressionParser.of(file(HEAD + broken));
        }
        assertEquals(VEC3, inside("    vec3 p = position;\n    vec3 q = p(;\n").get(0).type);
    }
}
