package ixdar.tools.review;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.joml.Vector2f;

import ixdar.graphics.cameras.Camera2D;
import ixdar.graphics.render.color.Color;
import ixdar.platform.input.Keys;
import ixdar.tools.ControlHint;
import ixdar.tools.EditHistory;
import ixdar.tools.Tool;

/** One editable overlay per original image, retained while the review is open. */
final class AnnotationTool extends Tool {
    public final MeshReview review;
    public final EditHistory<List<ReviewStroke>> drawings = new EditHistory<>();
    public ReviewCapture baseline;
    public List<ReviewStroke> ink;
    public List<ReviewStroke> before;

    AnnotationTool(MeshReview review, ReviewCapture capture) {
        this.review = review;
        baseline = capture;
        ink = new ArrayList<>(capture.strokes);
    }

    @Override
    public String toolName() {
        return "Annotate";
    }

    @Override
    public void activate() {
        review.input.focused = false;
    }

    @Override
    public void deactivate() {
        review.wheel.dragging = false;
        review.input.focused = true;
    }

    @Override
    public void addControls(List<ControlHint> controls) {
        controls.add(new ControlHint(Keys.DRAG, "draw freehand"));
        controls.add(new ControlHint(Keys.DRAG, "select hue on wheel"));
        controls.add(new ControlHint(Keys.Z, true, false, "undo"));
        controls.add(new ControlHint(Keys.Z, true, true, "redo"));
        controls.add(new ControlHint("save-ink", Keys.S, true, "save", () -> save(false)));
        controls.add(new ControlHint("close-ink", Keys.ESCAPE, "save and return", this::escapePressed));
    }

    @Override
    public boolean escapePressed() {
        save(true);
        return true;
    }

    /**
     * Keep the current overlay editable when a stale write is refused.
     * @param close return to orbit on success
     * @return whether the edited strokes were persisted
     */
    public boolean save(boolean close) {
        try {
            ReviewBook current = ReviewBook.open(review.model);
            ReviewCapture capture = current.captures.stream()
                    .filter(item -> item.image.equals(baseline.image)).findFirst()
                    .orElseThrow(() -> new IOException("Capture missing"));
            capture.replaceInk(baseline, ink);
            current.save();
            review.book = current;
            baseline = capture;
            if (review.annotation == this) {
                review.drawing = capture;
            }
            if (review.target != null) {
                review.target = current.notes.stream().filter(note -> note.id.equals(review.target.id)).findFirst().orElse(null);
            }
            if (close) {
                if (drawings.undoDepth > 0 || drawings.redoDepth() > 0) {
                    review.lastDrawing = this;
                }
                review.drawing = null;
                review.switchSubTool(null);
                review.annotation = null;
                review.scene.refreshControls();
            }
            review.message = MeshReview.SAVE;
            return true;
        } catch (IOException error) {
            review.message = error.getMessage();
            return false;
        }
    }

    @Override
    public void drawOverlay(Camera2D camera, float lineThickness) {
        drawInk(review, ink, review.imageX, review.imageY, review.imageWidth, review.imageHeight, 1);
        float diameter = 2 * (review.row - 1);
        review.wheel.drawCentered(review.row, review.height - review.row, diameter, diameter,
                Color.fullHue(review.wheel.hue), camera);
        review.label("X", review.left - 2 * review.row, review.height - review.row, review.scene.palette.text);
        review.button(review.left - 3 * review.row, review.height - 2 * review.row, 3 * review.row, 2 * review.row,
                this::escapePressed);
    }

    /**
     * Project the same normalized strokes onto the editor or a gallery image.
     * @param review owner of the drawing primitives
     * @param ink current strokes
     * @param x left edge
     * @param y bottom edge
     * @param width displayed width
     * @param height displayed height
     * @param scale displayed pixels per editor pixel
     */
    public static void drawInk(MeshReview review, List<ReviewStroke> ink, float x, float y, float width, float height,
            float scale) {
        if (ink.isEmpty() || scale <= 0 || !Float.isFinite(scale)) {
            return;
        }
        review.line.setScaledStroke(2 * scale, false);
        for (ReviewStroke stroke : ink) {
            Vector2f previous = null;
            for (float[] point : stroke.points) {
                Vector2f screen = new Vector2f(x + width * point[0], y + height * point[1]);
                if (previous != null && !previous.equals(screen)) {
                    review.line.draw(previous, screen, Color.fullHue(stroke.hue), review.camera);
                }
                if (stroke.points.size() == 1) {
                    review.dot.draw(screen, Math.min(scale * review.row / MeshReview.PLOT_ROWS, height / MeshReview.ROWS),
                            Color.fullHue(stroke.hue), review.camera);
                }
                previous = screen;
            }
        }
    }

    @Override
    public EditHistory<List<ReviewStroke>> history() {
        return drawings;
    }

    @Override
    public boolean undo() {
        List<ReviewStroke> state = drawings.undo();
        if (state == null) {
            return false;
        }
        ink = state;
        return true;
    }

    @Override
    public boolean redo() {
        List<ReviewStroke> state = drawings.redo();
        if (state == null) {
            return false;
        }
        ink = state;
        return true;
    }

    /**
     * Save a history step outside the drawing editor, rolling it back if the file changed.
     * @param forward redo instead of undo
     * @return whether the saved drawing changed
     */
    public boolean restoreClosed(boolean forward) {
        if (!(forward ? redo() : undo())) {
            return false;
        }
        if (save(false)) {
            return true;
        }
        if (forward) {
            undo();
        } else {
            redo();
        }
        return false;
    }

    @Override
    public boolean onPress(float x, float y, int mods) {
        before = ink;
        ink = new ArrayList<>(ink);
        ink.add(new ReviewStroke(review.wheel.hue, new ArrayList<>()));
        onDrag(x, y);
        return true;
    }

    @Override
    public void onDrag(float x, float y) {
        if (review.wheel.dragging) {
            review.wheel.select(x, y);
        } else if (before != null) {
            ink.getLast().append((x - review.imageX) / review.imageWidth, (y - review.imageY) / review.imageHeight);
        }
    }

    @Override
    public boolean onRelease(float x, float y, boolean click) {
        if (before == null && review.wheel.dragging) {
            review.wheel.select(x, y);
            review.wheel.dragging = false;
            return true;
        }
        if (before == null) {
            return false;
        }
        drawings.push(MeshReview.DRAW, before, ink);
        before = null;
        return true;
    }
}
