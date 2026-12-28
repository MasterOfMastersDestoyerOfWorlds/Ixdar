package ixdar.tools.review;

import java.util.List;

final class ReviewAnchor {
    public String revision;
    public String capture;
    public ReviewCamera camera;
    public int x;
    public int y;
    public int face;
    public int[] triangle;
    public float[] barycentric;
    public float[] position;
    public List<String> tags;
    public List<Integer> lines;

    ReviewAnchor(String revision, String capture, ReviewCamera camera, int x, int y, int face,
            int[] triangle, float[] barycentric, float[] position, List<String> tags, List<Integer> lines) {
        this.revision = revision;
        this.capture = capture;
        this.camera = camera;
        this.x = x;
        this.y = y;
        this.face = face;
        this.triangle = triangle;
        this.barycentric = barycentric;
        this.position = position;
        this.tags = tags;
        this.lines = lines;
    }
}
