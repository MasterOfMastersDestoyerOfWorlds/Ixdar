package ixdar.tools.review;

import java.util.List;

import org.joml.Vector2f;

import ixdar.graphics.cameras.Camera2D;
import ixdar.graphics.render.color.Color;
import ixdar.gui.ui.Drawing;
import ixdar.platform.input.KeyNames;
import ixdar.platform.input.Keys;
import ixdar.tools.ControlHint;
import ixdar.tools.Tool;

/** Edits one inline plot at a time while the source pane owns scrolling. */
final class CurveTool extends Tool {
    public static final int DIVISIONS = 4;
    public static final int MIDPOINT = DIVISIONS / 2;
    public final MeshReview review;
    public ReviewCurve current;
    public Vector2f draggedPoint;
    public boolean changed;
    public boolean hoveredPlot;
    public String readout;

    CurveTool(MeshReview review) {
        this.review = review;
    }

    @Override
    public String toolName() {
        return "Curve";
    }

    @Override
    public void activate() {
        review.scene.refreshControls();
    }

    @Override
    public void deactivate() {
        current = null;
        draggedPoint = null;
        changed = false;
        review.scene.refreshControls();
    }

    @Override
    public void addControls(List<ControlHint> controls) {
        controls.add(new ControlHint(Keys.CLICK, "add point"));
        controls.add(new ControlHint(Keys.DRAG, "move point"));
        controls.add(new ControlHint(Keys.CLICK, false, true, "remove point"));
    }

    @Override
    public boolean onPress(float x, float y, int mods) {
        for (ReviewCurve plot : review.pane.curves) {
            if (!plot.visible || !plot.bounds.contains(x, y)) {
                continue;
            }
            current = plot;
            float nearest = review.row / 2;
            for (Vector2f point : plot.points) {
                float distance = plot.screen(point).distance(x, y);
                if (distance < nearest) {
                    nearest = distance;
                    draggedPoint = point;
                }
            }
            plot.beginDrag(draggedPoint, x, y);
            if ((mods & KeyNames.MOD_SHIFT) != 0) {
                if (draggedPoint != null && plot.points.size() > 2) {
                    plot.points.remove(draggedPoint);
                    changed = true;
                }
                draggedPoint = null;
            } else if (draggedPoint == null) {
                draggedPoint = new Vector2f();
                plot.points.add(draggedPoint);
                onDrag(x, y);
            }
            return true;
        }
        return false;
    }

    @Override
    public void onDrag(float x, float y) {
        if (draggedPoint != null) {
            current.move(draggedPoint, x, y);
            changed = true;
        }
    }

    @Override
    public boolean onRelease(float x, float y, boolean click) {
        if (changed) {
            try {
                review.preview = current.replace(review.source);
                review.lastDrawing = null;
                review.curves.push(MeshReview.EDIT, review.source, review.preview);
            } catch (IllegalArgumentException error) {
                review.message = error.getMessage();
                review.pane.load();
            }
        }
        return true;
    }

    @Override
    public void drawOverlay(Camera2D camera, float lineThickness) {
        readout = null;
        var font = Drawing.getDrawing().font;
        float scale = review.row * MeshReview.TEXT / font.fontHeight;
        float mouseX = review.scene.mouse.normalizedPosX;
        float mouseY = review.scene.mouse.normalizedPosY;
        float height = MeshReview.PLOT_ROWS * Drawing.FONT_HEIGHT_PIXELS;
        boolean hovering = false;
        review.line.setStroke(lineThickness, false);
        for (int index = 0; index < review.pane.curves.size(); index++) {
            ReviewCurve plot = review.pane.curves.get(index);
            float axisY = review.pane.markers.get(index).yScreenOffset;
            float bottom = axisY + Drawing.FONT_HEIGHT_PIXELS;
            float radius = review.row / MeshReview.PLOT_ROWS;
            plot.padding = radius + 1;
            float gutter = review.row;
            for (int tick = 0; tick <= DIVISIONS; tick += MIDPOINT) {
                gutter = Math.max(gutter, font.getWidth(tickLabel(plot.lower.y, plot.upper.y, tick)) * scale);
            }
            float left = review.left + gutter + review.row / 2;
            float span = review.width - left - review.row;
            plot.bounds.update(left, bottom, span, height);
            plot.visible = axisY >= review.pane.scrollBox.bounds.offsetY && bottom + height <= review.height - 2 * review.row
                    && Math.min(span, height) > 2 * plot.padding;
            if (!plot.visible) {
                continue;
            }
            boolean inside = review.drawing == null && plot.bounds.contains(mouseX, mouseY);
            hovering |= inside;
            var palette = review.scene.palette;
            review.box.draw(plot.bounds.offsetX, bottom, span, height, 0, 1, palette.background, palette.mutedText, camera);
            float innerWidth = span - 2 * plot.padding;
            float innerHeight = height - 2 * plot.padding;
            for (int tick = 0; tick <= DIVISIONS; tick++) {
                float x = left + plot.padding + innerWidth * tick / DIVISIONS;
                float y = bottom + plot.padding + innerHeight * tick / DIVISIONS;
                review.box.draw(x, bottom + plot.padding, 1, innerHeight, 0, 0, palette.gridLine, Color.TRANSPARENT, camera);
                review.box.draw(left + plot.padding, y, innerWidth, 1, 0, 0, palette.gridLine, Color.TRANSPARENT, camera);
                if (tick % MIDPOINT == 0) {
                    String vertical = tickLabel(plot.lower.y, plot.upper.y, tick);
                    String horizontal = tickLabel(plot.lower.x, plot.upper.x, tick);
                    review.label(vertical, left - radius - font.getWidth(vertical) * scale, y, palette.mutedText);
                    float width = font.getWidth(horizontal) * scale;
                    float start = Math.max(left, Math.min(x - width / 2, left + span - width));
                    review.label(horizontal, start, axisY + Drawing.FONT_HEIGHT_PIXELS / 2, palette.mutedText);
                }
            }
            Vector2f previous = null;
            for (Vector2f point : plot.points) {
                Vector2f screen = plot.screen(point);
                if (previous != null && !previous.equals(screen)) {
                    review.line.draw(previous, screen, palette.linkText, camera);
                }
                previous = screen;
            }
            Vector2f selected = current == plot ? draggedPoint : null;
            float nearest = review.row / 2;
            for (Vector2f point : plot.points) {
                Vector2f screen = plot.screen(point);
                float distance = screen.distance(mouseX, mouseY);
                if (inside && current == null && distance < nearest) {
                    selected = point;
                    nearest = distance;
                }
                review.dot.draw(screen, radius, palette.warning, camera);
            }
            if (selected != null) {
                readout = "(" + selected.x + MeshReview.SEPARATOR + selected.y + ")";
                review.dot.draw(plot.screen(selected), radius, palette.highlight, camera);
            }
        }
        if (hoveredPlot != hovering) {
            hoveredPlot = hovering;
            review.scene.refreshControls();
        }
    }

    private static String tickLabel(float low, float high, int tick) {
        float value = low + (high - low) * tick / DIVISIONS;
        return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
    }
}
