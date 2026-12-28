package ixdar.tools.review;

import java.io.IOException;

import org.joml.Vector2f;

import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.text.SpecialGlyphs;
import ixdar.graphics.cameras.Bounds;
import ixdar.gui.ui.Drawing;
import ixdar.gui.ui.menu.MenuScrollBar;
import ixdar.gui.ui.menu.MenuScrollBox;

/** Posted threads and the composer share the space below the gallery. */
final class ReviewNotes {
    public static final String[] NOTE_GLYPHS = {SpecialGlyphs.EYE, SpecialGlyphs.REPLY, SpecialGlyphs.EDIT, SpecialGlyphs.DELETE};
    public static final String[] NOTE_ACTIONS = {"Center", "Reply", "Edit", "Delete"};
    public final MeshReview review;
    public final Bounds bounds = new Bounds(0, 0, 0, 0, "REVIEW_NOTES");
    public final MenuScrollBar bar = new MenuScrollBar(bounds, false, Drawing.FONT_HEIGHT_PIXELS);
    public final MenuScrollBox box = new MenuScrollBox(bounds, bar, () -> true);
    public boolean pressed;

    ReviewNotes(MeshReview review) {
        this.review = review;
    }

    /** Order notes by their current source statement and reveal the closest group on selection. */
    public void drawNotes() {
        float right = review.width - MenuScrollBar.WIDTH_PIXELS;
        float pane = right - review.left;
        float slot = Math.min(pane / (2 * NOTE_GLYPHS.length), review.row * 1.5f);
        float actionLeft = right - NOTE_GLYPHS.length * slot;
        review.noteHover = 0;
        float floor = review.toolbarHeight + (review.draft.isEmpty() ? 3.5f : 5.5f) * review.row;
        float top = review.split - (MeshReview.THUMB + 2) * review.row;
        int capacity = Math.max(1, (int) Math.ceil((top - floor) / review.row));
        bounds.update(review.left, top - (capacity - 0.5f) * review.row, review.width - review.left, capacity * review.row);
        for (NoteLayout entry : NoteLayout.arrange(review, pane, capacity, bar)) {
            ReviewNote note = entry.note;
            float cursor = top + (Math.round(bar.scrollOffset / review.row) - entry.firstRow) * review.row;
            int link = entry.sourceLine;
            boolean done = note.status == ReviewBook.Status.DONE;
            if (entry.firstRow > 0 && cursor > floor && cursor < top) {
                review.box.draw(review.left + review.row / 2, cursor + review.row / 2, pane - review.row, 1, 0, 0,
                        review.scene.palette.gridLine, Color.TRANSPARENT, review.camera);
            }
            if ((review.linkedNote != null ? note == review.linkedNote : review.attachTo != null ? note == review.attachTo : link > 0 && link == review.selectedLine)
                    && cursor > floor && cursor <= top) {
                review.box.draw(review.left + 2, cursor - review.row / 2, 2, review.row, 0, 0, review.scene.palette.linkText, Color.TRANSPARENT, review.camera);
            }
            Color color = done ? review.scene.palette.mutedText : review.scene.palette.text;
            boolean pending = note.status == ReviewBook.Status.REVIEW;
            boolean actionHovered = false;
            float attachLeft = actionLeft - 2 * slot;
            if (cursor > floor && cursor <= top) {
                if (pending) {
                    review.dot.draw(new Vector2f(review.left + review.row / 2, cursor), review.row / 2,
                            review.scene.palette.warning, review.camera);
                    review.label("~", review.left + review.row / MeshReview.PLOT_ROWS, cursor, review.scene.palette.background);
                }
                if (pending || done) {
                    review.label(done ? "Done / reopen" : "Needs review", review.left + review.row, cursor, color);
                }
                float bottom = cursor - review.row / 2;
                boolean canCenter = link > 0 && review.drawing == null;
                for (int index = canCenter ? 0 : 1; index < NOTE_GLYPHS.length; index++) {
                    float x = actionLeft + index * slot;
                    boolean hovered = review.scene.mouse.normalizedPosX >= x && review.scene.mouse.normalizedPosX < x + slot
                            && review.scene.mouse.normalizedPosY >= bottom && review.scene.mouse.normalizedPosY < bottom + review.row;
                    if (hovered) {
                        actionHovered = true;
                        review.label(NOTE_ACTIONS[index], actionLeft - 2 * slot, cursor, review.scene.palette.linkText);
                    }
                    review.label(NOTE_GLYPHS[index], x + (slot - review.row * MeshReview.TEXT) / 2, cursor, hovered ? review.scene.palette.linkText : color);
                }
                if (!actionHovered && review.drawing == null) {
                    review.label(note == review.attachTo ? MeshReview.CANCEL : "+ Image", attachLeft + review.row / 2, cursor, review.scene.palette.linkText);
                }
                review.button(review.left, bottom, Math.min(2 * pane / MeshReview.COLUMNS, attachLeft - review.left), review.row, () -> {
                    if (pending || done) {
                        ReviewBook.Status previous = note.status;
                        note.transition();
                        try {
                            review.book.save();
                        } catch (IOException failure) {
                            note.status = previous;
                            note.history.removeLast();
                            review.message = failure.getMessage();
                        }
                    }
                });
                if (review.drawing == null) {
                    review.button(attachLeft, bottom, actionLeft - attachLeft, review.row, () -> {
                        if (review.target != null) {
                            review.message = "Finish editing or replying first";
                            return;
                        }
                        review.attachTo = review.attachTo == note ? null : note;
                        review.linkedNote = null;
                    });
                }
                if (canCenter) {
                    review.button(actionLeft, bottom, slot, review.row, () -> review.select(link, true));
                }
                review.button(actionLeft + slot, bottom, 2 * slot, review.row, () -> {
                    review.attachTo = null;
                    if (review.target != null || !review.input.value.isBlank() || !review.draft.isEmpty()) {
                        review.message = "Post or Esc to clear your draft first";
                        return;
                    }
                    review.target = note;
                    review.editing = review.pressX >= actionLeft + 2 * slot;
                    review.input.value = "";
                    if (review.editing) {
                        review.draft.addAll(note.attachments);
                        review.draftStart = 0;
                        review.input.append(note.text);
                    }
                    review.input.focused = true;
                });
                review.button(right - slot, bottom, slot, review.row, () -> {
                    int index = review.book.notes.indexOf(note);
                    review.book.notes.remove(note);
                    try {
                        review.book.save();
                        if (review.linkedNote == note) {
                            review.linkedNote = null;
                        }
                        if (review.attachTo == note) {
                            review.attachTo = null;
                        }
                        if (review.target == note) {
                            review.draft.clear();
                            review.input.value = "";
                            review.target = null;
                        }
                    } catch (IOException failure) {
                        review.book.notes.add(index, note);
                        review.message = failure.getMessage();
                    }
                });
            }
            if (pending || done) {
                cursor -= review.row;
            }
            if (cursor > floor && cursor <= top) {
                int number = link;
                String title = number > 0 ? review.statement(number) : note.anchor.tags.isEmpty()
                        ? MeshReview.GENERAL : note.anchor.tags.getFirst().replace("source/", "");
                float span = attachLeft - review.left - review.row / 2;
                review.label(review.fitLabel(title, span), review.left + review.row / 2, cursor, number > 0 ? review.scene.palette.linkText : review.scene.palette.mutedText);
                if (number > 0 && review.drawing == null) {
                    if (review.scene.mouse.normalizedPosX > review.left && review.scene.mouse.normalizedPosX < attachLeft
                            && Math.abs(review.scene.mouse.normalizedPosY - cursor) < review.row / 2) {
                        review.noteHover = number;
                    }
                    review.button(review.left, cursor - review.row / 2, attachLeft - review.left, review.row, () -> review.select(number, true));
                }
            }
            cursor -= review.row;
            for (String text : entry.body) {
                if (cursor > floor && cursor <= top) {
                    review.label(text, review.left + review.row / 2, cursor, color);
                }
                cursor -= review.row;
            }
            for (int start = 0; start < note.attachments.size(); start += MeshReview.COLUMNS) {
                if (cursor - review.row > floor && cursor <= top) {
                    review.previews(note.attachments, start, cursor - review.row * 1.5f, false);
                }
                cursor -= 2 * review.row;
            }
        }
        if (bar.isNeeded()) {
            bar.draw(review.camera);
        }
    }

    /** Draw the note editor above the standard tool hints. */
    public void drawInput() {
        float pane = review.width - review.left;
        review.box.draw(review.left, review.toolbarHeight, pane, 2 * review.row, 0, 1, review.scene.palette.background, review.input.focused ? review.scene.palette.highlight : review.scene.palette.mutedText, review.camera);
        String prompt = review.selectedLine > 0 ? review.lines[review.selectedLine - 1].split("=", 2)[0].strip() : MeshReview.GENERAL;
        if (review.target != null) {
            prompt = review.editing ? "Editing" : "Replying";
        }
        float y = review.toolbarHeight + (review.draft.isEmpty() ? 2.5f : 4.5f) * review.row;
        float available = pane - review.row;
        float detailWidth = Drawing.getDrawing().font.getWidth(review.message) * review.row * MeshReview.TEXT / Drawing.getDrawing().font.fontHeight;
        float reserved = review.message.isEmpty() ? 0 : Math.min(available, detailWidth + review.row / 2);
        if (available - reserved > review.row) {
            review.label(review.fitLabel(prompt, available - reserved), review.left + review.row / 2, y, review.scene.palette.linkText);
        }
        if (!review.message.isEmpty()) {
            review.label(review.fitLabel(review.message, available), review.width - review.row / 2 - Math.min(available, detailWidth), y, review.scene.palette.mutedText);
        }
        review.input.placeholder = review.target == null ? "Write a note..." : review.editing ? "Edit note..." : "Reply...";
        review.input.draw(review.camera);
        review.camera.resetView();
        review.button(review.left, review.toolbarHeight, pane, 2 * review.row, () -> review.input.focused = true);
    }
}
