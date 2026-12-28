package ixdar.tools.review;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.function.ToDoubleFunction;

import ixdar.gui.ui.Drawing;
import ixdar.gui.ui.menu.MenuScrollBar;

/** Screen rows for a thread at the current panel width. */
final class NoteLayout {
    public final ReviewNote note;
    public final List<String> body = new ArrayList<>();
    public final int sourceLine;
    public final int rows;
    public int firstRow;

    NoteLayout(ReviewNote note, int sourceLine, float width, ToDoubleFunction<String> measure) {
        this.note = note;
        this.sourceLine = sourceLine;
        if (note.warning != null && !note.warning.isEmpty()) {
            wrap(note.warning, width, measure);
        }
        wrap(note.text, width, measure);
        for (ReviewEntry reply : note.replies) {
            wrap("  > " + reply.text, width, measure);
        }
        rows = (note.status == ReviewBook.Status.OPEN ? 1 : 2) + body.size()
                + 2 * Math.ceilDiv(note.attachments.size(), MeshReview.COLUMNS);
    }

    /**
     * Order the threads and reveal the nearest group within the scroll limits.
     * @param review active document
     * @param pane available width
     * @param capacity visible rows
     * @param bar scroll position
     * @return ordered entries
     */
    public static List<NoteLayout> arrange(MeshReview review, float pane, int capacity, MenuScrollBar bar) {
        List<NoteLayout> ordered = new ArrayList<>();
        var font = Drawing.getDrawing().font;
        for (ReviewNote note : review.book.notes) {
            List<String> associated = note.associate(review.revision, review.book.sources.get(note.anchor.revision),
                    review.lines, review.geometry.objects);
            int link = note.anchor.revision.equals(review.revision) && note.anchor.lines.size() == 1
                    ? note.anchor.lines.getFirst() : 0;
            int line = review.geometry.objects.containsKey(link) ? link : review.geometry.objects.keySet().stream()
                    .filter(number -> number > 0 && number <= review.lines.length
                            && review.geometry.objects.get(number).stream().anyMatch(associated::contains))
                    .min(review.geometry.ranking(review.lines)).orElse(0);
            ordered.add(new NoteLayout(note, line, pane - review.row, text -> font.getWidth(text) * review.row * MeshReview.TEXT / font.fontHeight));
        }
        ordered.sort(Comparator.comparingInt((NoteLayout note) -> note.sourceLine == 0 ? Integer.MAX_VALUE : note.sourceLine)
                .thenComparing(note -> note.note.status == ReviewBook.Status.DONE));
        int rows = 0;
        int nearest = Integer.MAX_VALUE;
        for (NoteLayout note : ordered) {
            note.firstRow = rows;
            int distance = Math.abs(note.sourceLine - review.selectedLine);
            if (review.focusGeometry && note.sourceLine > 0 && distance < nearest) {
                nearest = distance;
                bar.scrollOffset = rows * review.row;
            }
            if (review.focusNote == note.note) {
                bar.scrollOffset = rows * review.row;
            }
            rows += note.rows;
        }
        review.focusNote = null;
        review.focusGeometry = false;
        bar.visibleLength = capacity * review.row;
        bar.contentLength = rows * review.row;
        bar.scrollBy(0);
        return ordered;
    }

    private void wrap(String text, float width, ToDoubleFunction<String> measure) {
        for (String line : text.split("\\R", -1)) {
            int start = 0;
            if (line.isEmpty()) {
                body.add(line);
            }
            while (start < line.length()) {
                int end = start;
                int boundary = start;
                while (end < line.length()) {
                    int next = line.offsetByCodePoints(end, 1);
                    if (end > start && measure.applyAsDouble(line.substring(start, next)) > width) {
                        if (boundary > start) {
                            end = boundary;
                        }
                        break;
                    }
                    end = next;
                    if (Character.isWhitespace(line.codePointBefore(end))) {
                        boundary = end;
                    }
                }
                body.add(line.substring(start, end));
                start = end;
            }
        }
    }
}
