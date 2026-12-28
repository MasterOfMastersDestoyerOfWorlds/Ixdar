package ixdar.tools.review;

import java.util.List;

final class ReviewStroke {
    public float hue;
    public List<float[]> points;

    ReviewStroke(float hue, List<float[]> points) {
        this.hue = hue;
        this.points = points;
    }

    /**
     * Clip a pointer sample to the image.
     * @param x normalized horizontal position
     * @param y normalized vertical position
     */
    public void append(float x, float y) {
        points.add(new float[]{Math.clamp(x, 0f, 1f), Math.clamp(y, 0f, 1f)});
    }
}
