package ixdar.glsl;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import ixdar.geometry.mesh.data.paths.query.SurfacePicker;
import ixdar.graphics.cameras.Bounds;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.graphics.render.model.MeshMaterials;
import ixdar.graphics.render.shaders.ShaderProgram;
import ixdar.graphics.render.text.ColorText;
import ixdar.gui.ui.ErrorToasts;
import ixdar.gui.ui.actions.Action;
import ixdar.gui.ui.code.CodePane;
import ixdar.gui.ui.text.HyperString;
import ixdar.input.PointerDispatcher;
import ixdar.platform.Platforms;
import ixdar.platform.input.Keys;
import ixdar.platform.input.PointerRegion;
import ixdar.scenes.model.ModelScene;

/**
 * A material's own GLSL over the right half of the view, one file at a time: a click on a statement
 * draws the value it sets on that material's faces, {@code return s;} the finished material.
 */
public final class SurfaceCodePane extends CodePane implements PointerRegion {

    public static final String VIEW_SURFACE_CODE = "SURFACE_CODE";

    public static final float WIDTH_SHARE = 0.5f;

    private static final String SOURCE = "material code";

    private static final String WHOLE_NUMBER = "a colour for each number";

    private static final Map<String, String> COLOUR_MEANING_BY_TYPE = Map.of(
            "float", "0 black, 1 white", "bool", "true white, false black",
            "vec2", "x red, y green", "vec3", "red, green, blue", "vec4", "w: -1 black, 1 white",
            "int", WHOLE_NUMBER, "uint", WHOLE_NUMBER, "ivec2", WHOLE_NUMBER, "ivec3", WHOLE_NUMBER,
            "ivec4", WHOLE_NUMBER);

    /** The viewer whose material is shown. */
    public final ModelScene scene;

    /** The materials of the model the pane was opened on. */
    public MeshMaterials materials;

    /** The material shown, an index into {@link #materials}; negative while the pane is closed. */
    public int material = -1;

    /** The file shown, one of the material's. */
    public SurfaceFile file;

    /** The files the shown one was reached through, the last left first. */
    public final Deque<SurfaceFile> openedFrom = new ArrayDeque<>();

    private final Predicate<SurfacePicker> pickCursor;
    private final ErrorToasts errors;

    private final Bounds modelBounds = new Bounds(0, 0, 0, 0, bounds -> bounds.update(0, 0,
            (1f - WIDTH_SHARE) * Platforms.get().getFrameBufferWidth(), Platforms.get().getFrameBufferHeight()), "");

    private SurfaceFile codeFile;

    /**
     * A closed pane.
     *
     * @param scene the viewer whose materials it opens on
     * @param pickCursor picks a face at the current cursor position
     * @param errors displays shader and selection errors
     */
    public SurfaceCodePane(ModelScene scene, Predicate<SurfacePicker> pickCursor, ErrorToasts errors) {
        super(VIEW_SURFACE_CODE, scene, GlslColorizer::colorize);
        this.scene = scene;
        this.pickCursor = pickCursor;
        this.errors = errors;
    }

    @Override
    public boolean shown() {
        return super.shown() && material >= 0 && !scene.activeTool.replacesView();
    }

    /**
     * Lay the code over the window's right side, above the toolbar, and take the wheel and the
     * clicks over it.
     *
     * @param views the camera's views it joins
     */
    public void placeOverModel(Map<String, Bounds> views) {
        Bounds toolbar = scene.toolbarPane.scrollBox.bounds;
        place(views, bounds -> bounds.update((1f - WIDTH_SHARE) * Platforms.get().getFrameBufferWidth(),
                toolbar.offsetY + toolbar.viewHeight, WIDTH_SHARE * Platforms.get().getFrameBufferWidth(),
                Platforms.get().getFrameBufferHeight() - toolbar.offsetY - toolbar.viewHeight));
        PointerDispatcher.current().subscribe(scrollBox.bounds, scrollBox);
    }

    /**
     * Open on the material under the cursor; with the cursor on that same material, or on none,
     * close the pane.
     */
    public void toggleAtCursor() {
        SurfacePicker picker = new SurfacePicker();
        boolean onModel = pickCursor.test(picker);
        MeshMaterials shownMaterials = onModel ? scene.surfaceRuntime().materials : null;
        int index = onModel ? shownMaterials.materialAt(picker.faceId) : -1;
        if (material >= 0 && (index < 0 || index == material)) {
            close();
        } else if (index < 0) {
            errors.show(SOURCE, "put the cursor on a part whose material is written in GLSL");
        } else if (shownMaterials.shaders[index] == null) {
            errors.show(SOURCE, shownMaterials.materials[index].name
                    + " is made of numbers, with no GLSL to step through");
        } else {
            close();
            materials = shownMaterials;
            material = index;
            openFile(materials.shaders[index].source.function.file);
        }
    }

    /** Uncover the model, drawn with its materials. */
    private void close() {
        if (material >= 0) {
            showMaterial();
        }
        openedFrom.clear();
        material = -1;
        scene.refreshControls();
    }

    /**
     * Show another file of the material from its first line; the value drawn stays.
     *
     * @param opened one of the material's files
     */
    private void openFile(SurfaceFile opened) {
        file = opened;
        scrollBox.scrollBar.scrollOffset = 0f;
        scene.refreshControls();
    }

    /** One step back: from an included file to the one it was opened from, else close the pane. */
    public void stepBack() {
        if (openedFrom.isEmpty()) {
            close();
        } else {
            openFile(openedFrom.pop());
        }
    }

    /**
     * What {@link #stepBack} does next, for the controls.
     *
     * @return the description
     */
    public String stepBackDescription() {
        return openedFrom.isEmpty() ? "close the material's code" : "back to " + openedFrom.peek().name;
    }

    /**
     * Once a frame, before the model is drawn: follow the files as they are saved and the model as
     * it is reloaded.
     */
    public void follow() {
        HalfEdgeMeshRuntime runtime = scene.surfaceRuntime();
        if (material >= 0 && runtime != null && runtime.materials != materials) {
            String name = materials.materials[material].name;
            PointerDispatcher.current().unsubscribe(this);
            materials = runtime.materials;
            material = -1;
            for (int index = 0; index < materials.shaders.length; index++) {
                if (materials.shaders[index] != null && materials.materials[index].name.equals(name)) {
                    material = index;
                }
            }
            if (material < 0) {
                close();
            }
        }
        modelBounds.recalc();
        if (material < 0) {
            return;
        }
        if (materials.valueShader != null) {
            GlslAssignment shown = materials.valueShader.source.shown;
            String problem = materials.valueShader.linked ? "" : materials.valueShader.problem();
            if (shown == null || !problem.isEmpty()) {
                showMaterial();
                errors.show(SOURCE, shown == null ? "the line whose value was shown is no longer in the file"
                        : "cannot draw " + shown.target + ": " + problem);
            }
        }
        SurfaceFunction function = materials.shaders[material].source.function;
        SurfaceFile saved = function.file;
        for (SurfaceFile library : function.libraries) {
            saved = library.isSameFile(file) ? library : saved;
        }
        file = saved;
    }

    /**
     * The file as written, each statement that sets a value a click target and each include line
     * opening the file it names. Append indentation directly because the ColorText constructor
     * splits on spaces and drops whitespace-only tokens.
     *
     * @return the code, rebuilt only for another file or another save of it
     */
    @Override
    public HyperString rows() {
        if (file == codeFile) {
            return scrollBox.text;
        }
        codeFile = file;
        hoverLineIndex = -1;
        scrollBox.clearRows();
        HyperString code = scrollBox.text;
        Map<Integer, GlslAssignment> statements = GlslExpressionParser.byLine(GlslExpressionParser.of(file));
        String[] written = file.text.split("\\r?\\n", -1);
        String[] compiled = file.body.split(ShaderProgram.N, -1);
        for (int index = 0; index < written.length; index++) {
            String line = written[index];
            int number = index + 1;
            int comment = line.startsWith(compiled[index]) && !file.includes.containsKey(number)
                    ? compiled[index].length() : line.length();
            SurfaceFile included = null;
            for (SurfaceFile library : materials.shaders[material].source.function.libraries) {
                String name = file.includes.get(number);
                included = name != null && ("/" + library.name).endsWith("/" + name) ? library : included;
            }
            GlslAssignment statement = statements.get(number);
            SurfaceFile target = included;
            Action click = target != null ? () -> {
                openedFrom.push(file);
                openFile(target);
            } : statement == null ? null : () -> {
                showMaterial();
                errors.show(SOURCE, statement.refusal);
                if (statement.refusal.isEmpty() && !statement.finished) {
                    materials.showValue(material, statement);
                    PointerDispatcher.current().clickBounds.add(modelBounds);
                    PointerDispatcher.current().clickRegions.add(this);
                }
            };
            String explanation = statement != null && !statement.finished && number == statement.lastLine
                    ? " // " + (statement.normal ? "x red, y green, z blue"
                            : COLOUR_MEANING_BY_TYPE.get(statement.type)) : "";
            addSource(statement == null ? number : statement.line, palette -> {
                if (target != null) {
                    return List.of(new ColorText<>(line, palette.linkText));
                }
                List<ColorText<?>> tokens = colorizer.apply(line.substring(0, comment), palette);
                int indent = line.length() - line.stripLeading().length();
                if (indent > 0) {
                    ColorText<?> leading = new ColorText<>();
                    leading.resetText();
                    leading.addWord(line.substring(0, indent), palette.text);
                    tokens.addFirst(leading);
                }
                if (comment < line.length()) {
                    tokens.add(new ColorText<>(line.substring(comment).trim(), palette.mutedText));
                }
                return tokens;
            }, () -> {
                GlslAssignment shown = materials.valueShader == null ? null : materials.valueShader.source.shown;
                return statement != null && (shown == null ? statement.finished
                        : shown.line == statement.line && shown.target.equals(statement.target)
                                && shown.file.isSameFile(file));
            }, click, explanation);
            code.newLine();
        }
        code.wrap();
        return code;
    }

    /** Draw the material as itself and leave clicks on the model to the active tool. */
    private void showMaterial() {
        PointerDispatcher.current().unsubscribe(this);
        materials.showValue(material, null);
    }

    /**
     * A click on the model while a value is drawn on it brings the material back.
     *
     * @param button button index
     */
    @Override
    public void onClick(int button) {
        if (button == Keys.MOUSE_BUTTON_LEFT) {
            showMaterial();
        }
    }

    /**
     * Unused: the pane is subscribed for clicks on the model alone, and its box scrolls itself.
     *
     * @param scrollUp     unused
     * @param deltaSeconds unused
     */
    @Override
    public void onScroll(boolean scrollUp, double deltaSeconds) {
    }
}
