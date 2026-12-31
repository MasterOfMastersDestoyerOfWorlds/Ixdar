package ixdar.tools.review;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ixdar.graphics.cameras.Bounds;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.text.SpecialGlyphs;
import ixdar.gui.ui.Drawing;
import ixdar.gui.ui.menu.MenuScrollBar;
import ixdar.platform.Platforms;
import ixdar.platform.input.Keys;

/** Newest images first, clipped to the sidebar with a horizontal thumb. */
final class ReviewGallery {
    public static final int UUID_LENGTH = 36;
    public final MeshReview review;
    public final Bounds bounds = new Bounds(0, 0, 0, 0, "REVIEW_GALLERY");
    public final MenuScrollBar bar = new MenuScrollBar(bounds, true, Drawing.FONT_HEIGHT_PIXELS);
    public boolean pressed;

    ReviewGallery(MeshReview review) {
        this.review = review;
    }

    /** Show the original review.images independently from their vector overlays. */
    public void drawCaptures() {
        float pane = review.width - review.left;
        float slot = pane / MeshReview.COLUMNS;
        review.label(review.attachTo == null ? "Screenshots  " + review.book.captures.size() : "Choose a screenshot", review.left + review.row / 2, review.split, review.scene.palette.text);
        if (review.attachTo != null) {
            review.label(MeshReview.CANCEL, review.left + 3 * slot, review.split, review.scene.palette.linkText);
            review.button(review.left + 3 * slot, review.split - review.row / 2, slot * 2, review.row, () -> review.attachTo = null);
        } else if (review.drawing == null) {
            review.label("+ Capture", review.left + 3 * slot, review.split, review.scene.palette.linkText);
            review.button(review.left + 3 * slot, review.split - review.row / 2, slot * 2, review.row, () -> review.key(Keys.P.keyCode, true, false));
        }
        draw();
        float heading = review.split - (MeshReview.THUMB + 1) * review.row;
        if (!review.filter.isEmpty()) {
            review.label("Clear selection", review.left + 3 * slot, heading, review.scene.palette.linkText);
            review.button(review.left + 3 * slot, heading - review.row / 2, slot * 2, review.row, () -> {
                review.filter = List.of();
                review.anchor = null;
                review.selectedLine = 0;
                review.linkedNote = null;
                review.notes.bar.scrollOffset = 0;
                review.message = "";
            });
        }
        review.label("Notes  " + review.book.notes.size(), review.left + review.row / 2, heading, review.scene.palette.text);
        if (review.drawing != null) {
            ReviewImage image = review.images.get(review.drawing.image);
            if (image == null) {
                return;
            }
            float scale = image.editorScale(review);
            review.imageWidth = image.texture.width * scale;
            review.imageHeight = image.texture.height * scale;
            review.imageX = (review.left - review.imageWidth) / 2;
            review.imageY = review.toolbarHeight + (review.height - review.toolbarHeight - 2 * review.row - review.imageHeight) / 2;
            review.box.draw(0, 0, review.left, review.height, 0, 0, review.scene.palette.background, Color.TRANSPARENT, review.camera);
            image.draw(review.imageX, review.imageY, review.imageWidth, review.imageHeight, review.scene.palette.text, review.camera);
            review.annotation.drawOverlay(review.camera, 2);
        }
    }

    /**
     * Use the dominant axis so diagonal swipes move the strip only once.
     * @param dx horizontal movement, positive toward the left
     * @param dy vertical movement, positive upward
     * @param slot thumbnail spacing in pixels
     */
    public void scroll(double dx, double dy, float slot) {
        double delta = Math.abs(dx) >= Math.abs(dy) ? dx : dy;
        bar.scrollBy((float) (-delta * slot));
    }

    /**
     * Render an annotated preview in either the gallery or a note.
     * @param capture evidence to display
     * @param x left
     * @param y bottom
     * @param width available width
     * @param imageHeight available height
     * @throws IOException if the original is unavailable
     */
    public void thumbnail(ReviewCapture capture, float x, float y, float width, float imageHeight) throws IOException {
        String file = capture.image;
        if (!review.images.containsKey(file)) {
            if (!Path.of(file).getFileName().toString().equals(file)) {
                throw new IOException("Invalid image reference");
            }
            review.images.put(file, new ReviewImage(review.model.resolveSibling(file)));
        }
        ReviewImage image = review.images.get(file);
        float scale = Math.min((width - 2) / image.texture.width, imageHeight / image.texture.height);
        float w = image.texture.width * scale;
        float h = image.texture.height * scale;
        float imageX = x + (width - w) / 2;
        float imageY = y + (imageHeight - h) / 2;
        image.draw(imageX, imageY, w, h, review.scene.palette.text, review.camera);
        AnnotationTool editor = review.annotations.get(file);
        AnnotationTool.drawInk(review, editor == null ? capture.strokes : editor.ink, imageX, imageY, w, h,
                scale / image.editorScale(review));
    }

    /** Keep the hit rectangles in framebuffer space while the image viewport clips partial cards. */
    public void draw() {
        float row = review.row;
        float width = review.width - review.left;
        float bottom = review.split - MeshReview.THUMB * row;
        float slot = row * MeshReview.THUMB;
        int count = review.book.captures.size();
        bounds.update(review.left, bottom, width, slot - row);
        bar.visibleLength = width;
        bar.contentLength = slot * count;
        bar.scrollBy(0);
        float pad = bar.isNeeded() ? MenuScrollBar.WIDTH_PIXELS : 0;
        float imageHeight = bounds.viewHeight - row - pad;
        review.camera.updateView((int) review.left, (int) bottom, (int) width, (int) bounds.viewHeight);
        int first = (int) (bar.scrollOffset / slot);
        for (int index = first; index < count && index * slot - bar.scrollOffset < width; index++) {
            ReviewCapture capture = review.book.captures.get(count - index - 1);
            String file = capture.image;
            float x = index * slot - bar.scrollOffset;
            float start = Math.max(0, x);
            float span = Math.min(width, x + slot) - start;
            try {
                thumbnail(capture, x, pad + row, slot, imageHeight);
                if (review.drawing == null) {
                    review.button(review.left + start, bottom + pad + row, span, imageHeight, () -> {
                        if (review.attachTo == null) {
                            review.open(capture);
                        } else {
                            toggleAttachment(capture);
                        }
                    });
                }
            } catch (IOException failure) {
                review.label("Missing", x + row, pad + 2 * row, review.scene.palette.warning);
            }
            if (review.drawing == null) {
                List<ReviewNote> owners = review.book.notes.stream().filter(note -> note.attachments.contains(file)).toList();
                boolean choosing = review.attachTo != null;
                boolean attached = choosing ? review.attachTo.attachments.contains(file) : review.draft.contains(file);
                boolean linked = !choosing && !attached && !owners.isEmpty();
                float boundary = Math.clamp(x + slot - row, start, start + span);
                String caption = linked ? "Linked (" + owners.size() + ")" : attached ? "Detach" : "Attach";
                review.label(caption, x + row / 4, pad + row / 2, review.scene.palette.linkText);
                review.button(review.left + start, bottom + pad, boundary - start, row, () -> {
                    if (linked) {
                        int next = (owners.indexOf(review.linkedNote) + 1) % owners.size();
                        review.linkedNote = owners.get(next);
                        review.focusNote = review.linkedNote;
                        review.message = review.linkedNote.text;
                    } else {
                        toggleAttachment(capture);
                    }
                });
                if (!choosing && !attached) {
                    review.label(linked ? "+" : SpecialGlyphs.DELETE, x + slot - row, pad + row / 2,
                            linked ? review.scene.palette.linkText : review.scene.palette.mutedText);
                    review.button(review.left + boundary, bottom + pad, start + span - boundary, row, () -> {
                        if (linked) {
                            toggleAttachment(capture);
                        } else {
                            remove(capture);
                        }
                    });
                }
            }
        }
        if (bar.isNeeded()) {
            bar.draw(review.camera);
        }
        review.camera.resetView();
        if (!review.draft.isEmpty()) {
            review.draftStart = Math.clamp(review.draftStart, 0, Math.max(0, review.draft.size() - MeshReview.COLUMNS));
            review.previews(review.draft, review.draftStart, review.toolbarHeight + 2 * row, true);
        }
    }

    /**
     * Attach to the current draft or save the change directly on the chosen thread.
     * @param capture selected image
     */
    public void toggleAttachment(ReviewCapture capture) {
        String file = capture.image;
        ReviewNote note = review.attachTo;
        if (note == null) {
            if (!review.draft.remove(file)) {
                review.draft.add(file);
                review.draftStart = review.draft.size() - 1;
            }
            review.input.focused = true;
            return;
        }
        List<String> previous = note.attachments;
        note.attachments = new ArrayList<>(previous);
        boolean detached = note.attachments.remove(file);
        if (!detached) {
            note.attachments.add(file);
        }
        try {
            review.book.save();
            review.attachTo = null;
            review.focusNote = note;
            review.linkedNote = note;
            review.message = detached ? "Screenshot detached" : "Screenshot attached";
        } catch (IOException failure) {
            note.attachments = previous;
            review.message = failure.getMessage();
        }
    }

    /**
     * Publish the book before removing an unreferenced generated image.
     * @param capture selected original
     */
    public void remove(ReviewCapture capture) {
        String file = capture.image;
        if (review.book.notes.stream().anyMatch(note -> note.attachments.contains(file))) {
            review.message = "Detach from notes before deleting";
            return;
        }
        int index = review.book.captures.indexOf(capture);
        review.book.captures.remove(index);
        try {
            review.book.save();
        } catch (IOException failure) {
            review.book.captures.add(index, capture);
            review.message = failure.getMessage();
            return;
        }
        ReviewImage image = review.images.remove(file);
        if (image != null) {
            image.texture.delete();
        }
        AnnotationTool removed = review.annotations.remove(file);
        review.subTools.remove(removed);
        if (review.lastDrawing == removed) {
            review.lastDrawing = null;
        }
        review.draft.remove(file);
        review.message = "Screenshot deleted";
        String prefix = review.model.getFileName() + ".";
        String suffix = file.endsWith(MeshReview.CAPTURE_SUFFIX) ? MeshReview.CAPTURE_SUFFIX : ".png";
        if (file.startsWith(prefix) && file.endsWith(suffix) && file.length() == prefix.length() + UUID_LENGTH + suffix.length()) {
            String id = file.substring(prefix.length(), prefix.length() + UUID_LENGTH);
            try {
                if (UUID.fromString(id).toString().equals(id)) {
                    Platforms.files().local().deleteIfExists(review.model.resolveSibling(file));
                }
            } catch (IllegalArgumentException | IOException failure) {
                review.message = "Removed from gallery. PNG retained.";
            }
        }
    }
}
