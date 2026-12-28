package ixdar.tools.review;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class ReviewCapture {
    private static final String CONFLICT = "Drawing changed externally";

    public String image;
    public String revision;
    public ReviewCamera camera;
    public List<ReviewStroke> strokes;

    ReviewCapture(String image, String revision, ReviewCamera camera, List<ReviewStroke> strokes) {
        this.image = image;
        this.revision = revision;
        this.camera = camera;
        this.strokes = new ArrayList<>(strokes);
    }

    /**
     * Update the reopened image only if the saved strokes still match the editor's baseline.
     * @param previous image opened in the editor
     * @param ink edited strokes
     * @throws IOException on a concurrent change
     */
    public void replaceInk(ReviewCapture previous, List<ReviewStroke> ink) throws IOException {
        if (strokes.size() != previous.strokes.size()) {
            throw new IOException(CONFLICT);
        }
        for (int i = 0; i < strokes.size(); i++) {
            ReviewStroke a = strokes.get(i);
            ReviewStroke b = previous.strokes.get(i);
            if (a.hue != b.hue || !Arrays.deepEquals(a.points.toArray(), b.points.toArray())) {
                throw new IOException(CONFLICT);
            }
        }
        strokes.clear();
        strokes.addAll(ink);
    }
}
