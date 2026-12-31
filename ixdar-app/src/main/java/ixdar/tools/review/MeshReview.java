package ixdar.tools.review;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import ixdar.graphics.cameras.Bounds;
import ixdar.graphics.cameras.Camera2D;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.sdf.SdfCircle;
import ixdar.graphics.render.sdf.SdfLine;
import ixdar.graphics.render.sdf.SdfRoundedRect;
import ixdar.graphics.render.text.Font;
import ixdar.gui.ui.ColorWheel;
import ixdar.gui.ui.Drawing;
import ixdar.gui.ui.text.HyperString;
import ixdar.gui.ui.text.TextBox;
import ixdar.platform.Platform.CursorShape;
import ixdar.platform.Platforms;
import ixdar.platform.input.KeyNames;
import ixdar.platform.input.Keys;
import ixdar.scenes.Scene;
import ixdar.scenes.model.ModelScene;
import ixdar.scenes.model.ViewCapture;
import ixdar.tools.ControlHint;
import ixdar.tools.EditHistory;
import ixdar.tools.Tool;

/** Live orbit and linked evidence for one on-disk graph. */
public class MeshReview extends Tool {
    public static final float INSET = 0.38f;
    public static final float TEXT = 0.72f;
    public static final int ROWS = 38;
    public static final int MIN_ROW = 18;
    public static final int DIVIDER_REACH = 5;
    public static final int PLOT_ROWS = 4;
    public static final int THUMB = 5;
    public static final int MIN_PANE_ROWS = 12;
    public static final String CAPTURE_SUFFIX = ".dslnotes.png";
    public static final int COLUMNS = 5;
    public static final String SEPARATOR = ", ";
    public static final String LINE_BREAK = "\n";
    public static final String SAVE = "Saved";
    public static final String CANCEL = "Cancel";
    public static final String GENERAL = "General";
    public static final String EDIT = "Curve";
    public static final String DRAW = "Ink";
    /** Rebuild the host mesh from the edited graph. */
    @FunctionalInterface
    public interface GraphPreview {
        /**
         * Preview the edited graph.
         * @param source edited DSL
         * @throws Exception if the graph fails to load
         */
        void show(String source) throws Exception;
    }

    public final ModelScene scene;
    public final Camera2D camera;
    public final Path model;
    public final TextBox input;
    public final EditHistory<String> curves = new EditHistory<>();
    public final Map<String, AnnotationTool> annotations = new HashMap<>();
    public final DslCodePane pane;
    public AnnotationTool annotation;
    public AnnotationTool lastDrawing;
    public boolean sourcePressed;
    public float toolbarHeight;
    public final SdfRoundedRect box = new SdfRoundedRect();
    public final SdfLine line = new SdfLine();
    public final SdfCircle dot = new SdfCircle();
    public final ColorWheel wheel = new ColorWheel();
    public final Map<String, ReviewImage> images = new HashMap<>();
    public final List<Runnable> actions = new ArrayList<>();
    public ReviewBook book;
    public ReviewGeometry geometry;
    public ReviewAnchor anchor;
    public final List<String> draft = new ArrayList<>();
    public int selectedLine;
    public int noteHover;
    public int draftStart;
    public ReviewCapture drawing;
    public ReviewNote target;
    public List<String> filter = List.of();
    public String saved;
    public String source;
    public String revision;
    public String preview;
    public String message = "";
    public boolean editing;
    public float width;
    public float left;
    public float height;
    public float row;
    public float split;

    public int contributor;
    public String[] lines;
    public final ReviewGallery gallery = new ReviewGallery(this);
    public final ReviewNotes notes = new ReviewNotes(this);
    public float inset = INSET;
    public boolean resizing;
    public final Bounds divider = new Bounds(0, 0, 0, 0, "REVIEW_DIVIDER");
    public boolean focusGeometry;
    public boolean framedSelection;
    public final Bounds visibleView = new Bounds(0, 0, 0, 0, "REVIEW_VIEW");
    public ReviewNote focusNote;
    public ReviewNote linkedNote;
    public ReviewNote attachTo;
    public final List<float[]> regions = new ArrayList<>();
    public final CurveTool editor = new CurveTool(this);
    public int pickX = -1;
    public int pickY;
    public float imageX;
    public float imageY;
    public float imageWidth;
    public float imageHeight;

    public float pressX;
    public boolean pressed;

    private final GraphPreview graphPreview;
    private final Runnable onClose;

    /**
     * Open the notes for the viewer's current graph.
     * @param scene owner of the editable mesh
     * @param path file backing the graph
     * @param graphPreview applies curve edits to the live mesh
     * @param onClose releases the active session
     * @throws IOException when the graph or notes cannot be read
     */
    public MeshReview(ModelScene scene, String path, GraphPreview graphPreview, Runnable onClose) throws IOException {
        this.scene = scene;
        this.graphPreview = graphPreview;
        this.onClose = onClose;
        camera = scene.camera2D;
        input = new TextBox("REVIEW_NOTE", () -> scene.activeTool == this, null);
        input.focused = true;
        model = Platforms.files().local().realPath(Path.of(path));
        book = ReviewBook.open(model);
        saved = Platforms.files().local().readString(model);
        source = saved;
        lines = source.split(LINE_BREAK, -1);
        revision = UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();
        geometry = new ReviewGeometry(scene);
        subTools.add(editor);
        pane = new DslCodePane(this);
        pane.load();
    }

    @Override
    public String toolName() {
        return "mesh-review";
    }

    @Override
    public void activate() {
        scene.tools.add(this);
        input.place(scene.webViews, bounds -> bounds.update(left + row / 2, toolbarHeight + 2,
                width - left - row, 2 * (row - 2)));
        preview = source;
    }

    @Override
    public void deactivate() {
        onClose.run();
        scene.tools.remove(this);
        scene.camera.projectionCenter.zero();
        scene.webViews.remove(input.viewId());
        images.values().forEach(image -> image.texture.delete());
        images.clear();
    }

    @Override
    public void addControls(List<ControlHint> controls) {
        if (annotation != null) {
            annotation.addControls(controls);
            return;
        }
        if (editor.hoveredPlot || activeSubTool == editor) {
            editor.addControls(controls);
        } else {
            controls.add(new ControlHint(Keys.DRAG, "orbit"));
            controls.add(new ControlHint(Keys.DRAG, false, true, "pan"));
            controls.add(new ControlHint(Keys.CLICK, "pick surface"));
        }
        controls.addAll(List.of(
                new ControlHint("capture-visible", Keys.P, true, true, "capture visible", () -> key(Keys.P.keyCode, true, true)),
                new ControlHint("submit-note", Keys.ENTER, "post note", () -> key(Keys.ENTER.keyCode, false, false)),
                new ControlHint("previous-source", Keys.TAB, false, true, "previous line", () -> key(Keys.TAB.keyCode, false, true)),
                new ControlHint("next-source", Keys.TAB, "next line", () -> key(Keys.TAB.keyCode, false, false))));
        controls.add(new ControlHint("save-curves", Keys.S, true, "save curves", () -> {
            try {
                if (!source.equals(saved)) {
                    ReviewBook.replace(model, saved.getBytes(StandardCharsets.UTF_8), source.getBytes(StandardCharsets.UTF_8));
                    saved = source;
                }
                message = SAVE;
            } catch (IOException failure) {
                message = failure.getMessage();
            }
        }));
    }

    @Override
    public EditHistory<?> history() {
        AnnotationTool current = annotation == null ? lastDrawing : annotation;
        return current == null ? curves : current.history();
    }

    @Override
    public boolean undo() {
        if (annotation != null) {
            return annotation.undo();
        }
        if (lastDrawing != null) {
            return lastDrawing.restoreClosed(false);
        }
        preview = curves.undo();
        return preview != null;
    }

    @Override
    public boolean redo() {
        if (annotation != null) {
            return annotation.redo();
        }
        if (lastDrawing != null) {
            return lastDrawing.restoreClosed(true);
        }
        preview = curves.redo();
        return preview != null;
    }

    /**
     * Save the unmarked framebuffer before the next UI pass.
     * @param capture captured scene without review controls
     * @throws IOException if either evidence file cannot be written
     */
    public void start(ViewCapture capture) throws IOException {
        String name = model.getFileName() + "." + UUID.randomUUID() + CAPTURE_SUFFIX;
        Path image = model.resolveSibling(name);
        capture.saveImage(image, Map.of());
        ReviewCapture photo = new ReviewCapture(name, revision, new ReviewCamera(scene.camera, scene.surfaceRuntime().isOrthographic()),
                new ArrayList<>());
        book.sources.putIfAbsent(revision, source);
        book.captures.add(photo);
        try {
            book.save();
        } catch (IOException failure) {
            book.captures.remove(photo);
            Platforms.files().local().deleteIfExists(image);
            throw failure;
        }
        gallery.bar.scrollOffset = 0;
        if (scene.activeTool == this) {
            if (target != null || !input.value.isBlank() || !draft.isEmpty() || selectedLine > 0) {
                draft.add(name);
                draftStart = draft.size() - 1;
            }
            open(photo);
        } else {
            scene.switchTool(this);
        }
    }

    /**
     * Resume the selected image's history for this review session.
     * @param capture original screenshot
     */
    public void open(ReviewCapture capture) {
        attachTo = null;
        linkedNote = null;
        drawing = capture;
        annotation = annotations.computeIfAbsent(capture.image, image -> {
            AnnotationTool tool = new AnnotationTool(this, capture);
            subTools.add(tool);
            return tool;
        });
        switchSubTool(annotation);
        scene.refreshControls();
        message = "";
    }

    /** Run graph changes and GPU picks on the rendering thread before drawing the surface. */
    @Override
    public void perFrame() {
        if (preview != null) {
            try {
                graphPreview.show(preview);
                source = preview;
                lines = source.split(LINE_BREAK, -1);
                geometry = new ReviewGeometry(scene);
                selectedLine = 0;
                pane.load();
                revision = UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();
                anchor = null;
                filter = List.of();
                message = source.equals(saved) ? "Pick a surface or click a source line" : "Preview   Ctrl+S to save";
            } catch (Exception failure) {
                message = failure.toString();
            }
            preview = null;
        }
        if (pickX >= 0) {
            ReviewAnchor hit = geometry.pick(pickX, pickY, revision);
            pickX = -1;
            if (hit != null) {
                anchor = hit;
                contributor = 0;
                hit.lines.removeIf(line -> line < 1 || line > lines.length);
                hit.lines.sort(geometry.ranking(lines));
                if (hit.lines.isEmpty()) {
                    selectedLine = 0;
                    filter = hit.tags.stream().filter(geometry.vertices::containsKey).toList();
                    message = "No matching statement";
                } else {
                    select(hit.lines.getFirst(), false);
                }
                notes.bar.scrollOffset = 0;
                input.focused = true;
            }
        }
    }

    /**
     * Focus one contributor while preserving the picked point when cycling.
     * @param number one-based source line
     * @param frame move the camera for explicit link clicks
     */
    public void select(int number, boolean frame) {
        selectedLine = number;
        filter = geometry.objects.get(number);
        focusGeometry = true;
        linkedNote = null;
        attachTo = null;
        pane.scrollBox.centreRow(pane.rows[number - 1]);
        if (frame) {
            anchor = null;
            framedSelection = true;
            geometry.frame(filter, scene.camera.frameBounds(visibleView, width, height));
        }
        message = anchor != null && anchor.lines.size() > 1
                ? "Tab cycles " + anchor.lines.size() + " contributors" : "";
    }

    @Override
    public TextBox focusedTextBox() {
        return input.focused ? input : null;
    }

    @Override
    public boolean onKey(int code, int mods) {
        boolean control = (mods & KeyNames.MOD_CONTROL) != 0;
        if (control && (code == Keys.Z.keyCode || code == Keys.Y.keyCode)
                || scene.controls.get(Scene.TOOL_SECTION).stream().anyMatch(hint -> hint.matches(code, mods))) {
            return false;
        }
        key(code, control, (mods & KeyNames.MOD_SHIFT) != 0);
        return true;
    }

    /**
     * Consume editing shortcuts before global scene bindings.
     * @param code platform key
     * @param control control modifier
     * @param shift shift modifier
     */
    public void key(int code, boolean control, boolean shift) {
        Keys key = Keys.of(code);
        try {
            if (key == Keys.TAB && anchor != null && !anchor.lines.isEmpty()) {
                contributor = Math.floorMod(contributor + (shift ? -1 : 1), anchor.lines.size());
                select(anchor.lines.get(contributor), false);
            } else if (control && key == Keys.P) {
                if (drawing == null) {
                    scene.requestedView = new ViewCapture(scene, shift ? Math.max(1, (int) left) : 0,
                            shift ? Math.max(1, Math.round(height - toolbarHeight)) : 0);
                }
            } else if (key == Keys.ESCAPE) {
                if (attachTo != null) {
                    attachTo = null;
                } else if (target != null || !input.value.isEmpty() || !draft.isEmpty()) {
                    draft.clear();
                    input.value = "";
                    target = null;
                } else if (!source.equals(saved)) {
                    message = "Save curves or undo to exit";
                } else {
                    scene.switchTool(scene.orbitTool);
                }
            } else if (input.focused && key == Keys.ENTER && !input.value.isBlank()) {
                String text = input.value.strip();
                if (target == null) {
                    book.sources.putIfAbsent(revision, source);
                    ReviewAnchor point = anchor;
                    ReviewAnchor link = new ReviewAnchor(revision, null, point == null
                            ? new ReviewCamera(scene.camera, scene.surfaceRuntime().isOrthographic()) : point.camera,
                            point == null ? -1 : point.x, point == null ? -1 : point.y, point == null ? -1 : point.face,
                            point == null ? null : point.triangle, point == null ? null : point.barycentric,
                            point == null ? null : point.position, filter, selectedLine > 0 ? List.of(selectedLine) : List.of());
                    ReviewNote note = new ReviewNote(text, link);
                    note.attachments.addAll(draft);
                    book.notes.add(note);
                } else if (editing) {
                    target.text = text;
                    target.attachments = new ArrayList<>(draft);
                } else {
                    target.replies.add(new ReviewEntry(text));
                    for (String file : draft) {
                        if (!target.attachments.contains(file)) {
                            target.attachments.add(file);
                        }
                    }
                }
                book.save();
                focusNote = target == null ? book.notes.getLast() : target;
                draft.clear();
                target = null;
                input.value = "";
                message = SAVE;
            } else if (input.focused && key == Keys.BACKSPACE && !input.value.isEmpty()) {
                input.backspace(control);
            }
        } catch (IOException failure) {
            message = failure.getMessage();
            if (drawing == null && key == Keys.ENTER) {
                try {
                    book = ReviewBook.open(model);
                    if (target != null) {
                        target = book.notes.stream().filter(note -> note.id.equals(target.id)).findFirst().orElse(null);
                    }
                } catch (IOException reload) {
                    message = reload.getMessage();
                }
            }
        }
    }

    /**
     * Route wheel movement by pane, leaving live zoom untouched.
     * @param x pointer x
     * @param y pointer y
     * @param deltaX horizontal swipe movement
     * @param delta vertical wheel or swipe movement
     * @return whether consumed
     */
    @Override
    public boolean onScroll(float x, float y, double deltaX, double delta) {
        if (x < left) {
            return drawing != null;
        }
        if (y > split) {
            pane.scrollBox.onScrollDelta(0, delta, x, y, 0);
        } else if (y > split - THUMB * row) {
            gallery.scroll(deltaX, delta, THUMB * row);
        } else if (draft.size() > COLUMNS && y >= toolbarHeight + 2 * row && y < toolbarHeight + 4 * row) {
            draftStart = Math.clamp(draftStart - (int) Math.signum(deltaX == 0 ? delta : deltaX), 0, draft.size() - COLUMNS);
        } else {
            notes.box.onScrollDelta(deltaX, delta, x, y, 0);
        }
        return true;
    }

    @Override
    public CursorShape cursorShape(float x, float y) {
        if (divider.contains(x, y)) {
            return CursorShape.RESIZE_EW;
        }
        return input.scrollBox.bounds.contains(x, y) ? CursorShape.TEXT : CursorShape.DEFAULT;
    }

    @Override
    public boolean onPress(float x, float y, int mods) {
        if (drawing != null && x < left) {
            input.focused = false;
        }
        resizing = divider.contains(x, y);
        if (resizing) {
            return true;
        }
        notes.pressed = notes.bar.isNeeded() && notes.bar.contains(x, y);
        if (notes.pressed) {
            notes.box.onPress(x, y);
            return true;
        }
        gallery.pressed = gallery.bar.press(x, y);
        if (gallery.pressed) {
            return true;
        }
        pressX = x;
        pressed = x >= left || drawing != null;
        if (!pressed) {
            return false;
        }
        if (drawing != null && wheel.center != null && wheel.center.distance(x, y) <= wheel.width / 2) {
            wheel.dragging = true;
            wheel.select(x, y);
            return true;
        }
        if (drawing != null && x < left && y < height - 2 * row && x >= imageX && x <= imageX + imageWidth
                && y >= imageY && y <= imageY + imageHeight) {
            return annotation.onPress(x, y, mods);
        } else if (drawing == null && editor.onPress(x, y, mods)) {
            switchSubTool(editor);
            return true;
        }
        sourcePressed = pane.scrollBox.bounds.contains(x, y);
        if (sourcePressed) {
            pane.scrollBox.onPress(x, y);
        }
        return true;
    }

    @Override
    public void onDrag(float x, float y) {
        if (resizing) {
            float minimum = Math.min(width / 2, row * MIN_PANE_ROWS);
            inset = 1 - Math.clamp(x, minimum, width - minimum) / width;
        } else if (notes.pressed) {
            notes.box.onDrag(x, y);
        } else if (gallery.pressed) {
            gallery.bar.dragTo(x, y);
        } else if (sourcePressed) {
            pane.scrollBox.onDrag(x, y);
        } else if (annotation != null) {
            annotation.onDrag(x, y);
        } else if (activeSubTool == editor) {
            editor.onDrag(x, y);
        }
    }

    @Override
    public boolean onRelease(float x, float y, boolean click) {
        if (notes.pressed) {
            notes.box.onRelease(x, y, click);
            notes.pressed = false;
            return true;
        }
        if (resizing || gallery.pressed) {
            onDrag(x, y);
            resizing = false;
            gallery.pressed = false;
            gallery.bar.release();
            return true;
        }
        if (sourcePressed) {
            sourcePressed = false;
            pane.scrollBox.onRelease(x, y, click);
        } else if (annotation != null && annotation.onRelease(x, y, click)) {
            pressed = false;
            return true;
        } else if (activeSubTool == editor) {
            editor.onRelease(x, y, click);
            switchSubTool(null);
        } else if (click && pressed) {
            for (int index = regions.size() - 1; index >= 0; index--) {
                float[] region = regions.get(index);
                if (x >= region[0] && x < region[2] && y >= region[1] && y < region[3]) {
                    actions.get(index).run();
                    break;
                }
            }
        } else if (click && x < left && drawing == null && !scene.mouse.heldPressDragged) {
            pickX = (int) x;
            pickY = (int) height - 1 - (int) y;
        }
        pressed = false;
        return true;
    }

    /**
     * Register the hit area in the same coordinates as its label.
     * @param x left
     * @param y bottom
     * @param span width
     * @param size height
     * @param action click handler
     */
    public void button(float x, float y, float span, float size, Runnable action) {
        regions.add(new float[]{x, y, x + span, y + size});
        actions.add(action);
    }

    /**
     * Left-align using font advances, including non-ASCII note text.
     * @param text visible text
     * @param x left
     * @param y row centre
     * @param color foreground
     */
    public void label(String text, float x, float y, Color color) {
        Font font = Drawing.getDrawing().font;
        HyperString words = new HyperString();
        if (text.isBlank()) {
            return;
        }
        words.addWordExact(text, color, TextBox.NO_ACTION, TextBox.NO_ACTION, null);
        font.drawHyperString(words, x + font.getWidth(text) * row * TEXT / (2 * font.fontHeight), y, row * TEXT, camera);
    }

    /**
     * Keep a label inside its available width without covering nearby actions.
     * @param text single line to fit
     * @param span available pixels
     * @return the original or a shortened label
     */
    public String fitLabel(String text, float span) {
        Font font = Drawing.getDrawing().font;
        float available = span * font.fontHeight / (row * TEXT);
        if (font.getWidth(text) <= available) {
            return text;
        }
        int end = text.length();
        while (end > 0 && font.getWidth(text.substring(0, end) + "...") > available) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end) + "...";
    }

    @Override
    public void drawOverlay(Camera2D canvas, float lineThickness) {
        width = Platforms.get().getFrameBufferWidth();
        height = Platforms.get().getFrameBufferHeight();
        left = width * (1 - inset);
        row = Math.max(MIN_ROW, height / ROWS);
        toolbarHeight = scene.toolbarPane.scrollBox.bounds.viewHeight;
        visibleView.update(0, toolbarHeight, left, height - toolbarHeight);
        if (framedSelection) {
            scene.camera.frameBounds(visibleView, width, height);
        }
        split = (height + toolbarHeight) / 2;
        float paneWidth = width - left;
        actions.clear();
        regions.clear();
        box.draw(left, 0, paneWidth, height, 0, 0, scene.palette.panel, Color.TRANSPARENT, camera);
        divider.update(left - DIVIDER_REACH, toolbarHeight, 2 * DIVIDER_REACH, height - toolbarHeight);
        box.draw(left, toolbarHeight, 1, height - toolbarHeight, 0, 0,
                scene.palette.gridLine, Color.TRANSPARENT, camera);
        pane.draw();
        editor.drawOverlay(camera, lineThickness);
        String heading = editor.readout == null ? "SOURCE    " + model.getFileName() : editor.readout;
        label(fitLabel(heading, paneWidth - row), left + row / 2, height - row, scene.palette.linkText);
        gallery.drawCaptures();
        notes.drawNotes();
        notes.drawInput();
    }


    /**
     * Show the assigned name and node type without the parameter list.
     * @param number one-based source line
     * @return compact source link
     */
    public String statement(int number) {
        String text = lines[number - 1].strip();
        int end = text.indexOf('(');
        return (end < 0 ? text : text.substring(0, end)).replace(" = ", "  /  ");
    }

    /**
     * Draw a row of linked evidence. Draft images have separate detach buttons.
     * @param files attachment names
     * @param start first visible index
     * @param bottom lower edge of the preview row
     * @param composing allow detaching from the draft
     */
    public void previews(List<String> files, int start, float bottom, boolean composing) {
        float slot = (width - left - row) / COLUMNS;
        for (int index = start; index < Math.min(files.size(), start + COLUMNS); index++) {
            String file = files.get(index);
            float x = left + row / 2 + (index - start) * slot;
            float span = composing ? slot - row / 2 : slot;
            ReviewCapture capture = book.captures.stream().filter(item -> item.image.equals(file)).findFirst().orElse(null);
            try {
                gallery.thumbnail(capture == null ? new ReviewCapture(file, revision, null, List.of()) : capture,
                        x, bottom + 2, span, 2 * row - 4);
                if (drawing == null && capture != null) {
                    button(x, bottom, span, 2 * row, () -> open(capture));
                }
            } catch (IOException failure) {
                label("?", x, bottom + row, scene.palette.warning);
            }
            if (composing && drawing == null) {
                label("x", x + span, bottom + row, scene.palette.linkText);
                button(x + span, bottom, slot - span, 2 * row, () -> draft.remove(file));
            }
        }
    }


}
