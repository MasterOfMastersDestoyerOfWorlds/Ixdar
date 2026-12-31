package ixdar.tools.review;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;

import org.joml.Vector2f;
import org.joml.Vector3f;

import ixdar.gui.ui.actions.Action;
import ixdar.gui.ui.code.CodePane;
import ixdar.gui.ui.code.DslColorizer;
import ixdar.gui.ui.text.HyperWord;

/** DSL statements and inline plots share the shader pane's wrapping and scroll coordinates. */
final class DslCodePane extends CodePane {
    public static final int MAX_HIGHLIGHTS = 512;
    public final MeshReview review;
    public final List<HyperWord> markers = new ArrayList<>();
    public final List<ReviewCurve> curves = new ArrayList<>();
    public int[] rows = new int[0];

    DslCodePane(MeshReview review) {
        super("REVIEW_SOURCE", review.scene, DslColorizer::colorize);
        this.review = review;
        scrollBox.bounds.setUpdateCallback(bounds -> bounds.update(review.left, review.split + review.row,
                review.width - review.left, review.height - review.split - 3 * review.row));
    }

    /** Rebuild the document after graph evaluation. Reserve actual scroll rows for curve editors. */
    public void load() {
        scrollBox.clearRows();
        markers.clear();
        List<ReviewCurve> previous = List.copyOf(curves);
        curves.clear();
        hoverLineIndex = -1;
        rows = new int[review.lines.length];
        Matcher matcher = ReviewCurve.CALL.matcher(review.source);
        boolean found = matcher.find();
        int start = 0;
        for (int index = 0; index < rows.length; index++) {
            rows[index] = scrollBox.text.lines - 1;
            int number = index + 1;
            List<String> owners = review.geometry.objects.getOrDefault(number, List.of());
            Action select = owners.isEmpty() ? null : () -> {
                if (review.activeSubTool == null) {
                    review.select(number, true);
                }
            };
            int end = start + review.lines[index].length();
            int from = start;
            while (found && matcher.start() < end) {
                if (matcher.group(1) != null && matcher.end() <= end) {
                    try {
                        ReviewCurve curve = new ReviewCurve(matcher,
                                curves.size() < previous.size() ? previous.get(curves.size()) : null);
                        addSource(number, review.source.substring(from, matcher.start(1) - 1),
                                () -> review.selectedLine == number, select);
                        curves.add(curve);
                        for (int slot = 0; slot <= MeshReview.PLOT_ROWS; slot++) {
                            scrollBox.text.newLine();
                        }
                        markers.add(scrollBox.text.addWord(".", canvas.palette.panel));
                        scrollBox.text.newLine();
                        from = matcher.end();
                    } catch (IllegalArgumentException error) {
                        review.message = error.getMessage();
                    }
                }
                found = matcher.find();
            }
            addSource(number, review.source.substring(from, end),
                    () -> review.selectedLine == number, select);
            scrollBox.text.newLine();
            start = end + 1;
        }
    }

    /** Sample the linked surface for hover and selection without a draw call per mesh vertex. */
    public void draw() {
        scrollBox.draw(review.camera);
        review.camera.resetView();
        if (review.activeSubTool != null) {
            return;
        }
        Vector3f point = new Vector3f();
        int line = review.noteHover > 0 ? review.noteHover : hoverLineIndex > 0 ? hoverLineIndex : review.selectedLine;
        List<String> owners = review.geometry.objects.getOrDefault(line, List.of());
        int count = owners.stream().mapToInt(owner -> review.geometry.vertices.get(owner).length).sum();
        int stride = Math.max(1, Math.ceilDiv(count, MAX_HIGHLIGHTS));
        int index = 0;
        for (String owner : owners) {
            int[] vertices = review.geometry.vertices.get(owner);
            for (; index < vertices.length; index += stride) {
                review.geometry.mesh.vertexPosition(vertices[index], point);
                Vector3f projected = review.scene.surfaceRuntime().projectToPixels(review.scene.camera, point);
                if (projected != null && projected.x >= 0 && projected.x < review.left
                        && projected.y >= 0 && projected.y < review.height && projected.z >= 0 && projected.z <= 1) {
                    review.dot.draw(new Vector2f(projected.x, review.height - projected.y),
                            2, canvas.palette.warning, review.camera);
                }
            }
            index -= vertices.length;
        }
    }
}
