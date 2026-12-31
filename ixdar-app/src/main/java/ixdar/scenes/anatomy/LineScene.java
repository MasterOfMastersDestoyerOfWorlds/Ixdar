package ixdar.scenes.anatomy;

import ixdar.annotations.scene.SceneAnnotation;
import ixdar.geometry.tsp.knot.Knot;
import ixdar.geometry.tsp.knot.Segment;
import ixdar.geometry.tsp.points.PointNd;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.sdf.SdfLine;
import ixdar.gui.ui.Drawing;
import ixdar.scenes.Scene;

@SceneAnnotation(id = "line-canvas")
public class LineScene extends Scene {
    public static final double ENDPOINT_OFFSET = 0.8;
    public static final int STROKE_WIDTH_SCALE = 20;
    public PointNd point2;
    public PointNd point1;

    /** The renderer the segment is drawn through, whose shader the code pane shows. */
    public SdfLine line;

    private Segment lineSegment;

    /**
     * Anatomy demo for a single solid SDF segment between two draggable
     * endpoints.
     */
    public LineScene() {
        super();
    }

    /**
     * Seed the shell with the two horizontal endpoints used as draggable
     * line anchors.
     */
    @Override
    public void initPoints() {
        super.initPoints();
        point1 = new PointNd.Double(-ENDPOINT_OFFSET, 0.0);
        point2 = new PointNd.Double(ENDPOINT_OFFSET, 0.0);
        shell.add(point1);
        shell.add(point2);
    }

    /**
     * Build the segment between the two anchor knots, configure the
     * solid stroke, and attach the code pane bound to its SDF shader.
     */
    @Override
    public void initGL() {
        super.initGL();
        Knot knot1 = new Knot(point1, shell);
        Knot knot2 = new Knot(point2, shell);
        lineSegment = new Segment(knot1, knot2, distanceMatrix);
        line = new SdfLine();
        Drawing.strokeSegment(line, lineSegment, STROKE_WIDTH_SCALE * Drawing.MIN_THICKNESS * camera2D.ScaleFactor, false,
                1f, 0f, true, false, false, camera2D);
        initCodePane("Line SDF", line.getShader(), line);
    }

    /**
     * Re-apply the stroke each frame (so resize/zoom updates take effect)
     * and draw the segment with a red-to-green gradient body.
     */
    @Override
    public void drawScene() {
        super.drawScene();
        Drawing.strokeSegment(line, lineSegment, STROKE_WIDTH_SCALE * Drawing.MIN_THICKNESS * camera2D.ScaleFactor, false,
                1f, 0f, true, false, false, camera2D);
        Color startColor = palette.error;
        Color endColor = palette.success;
        Drawing.drawGradientSegment(line, lineSegment, startColor, endColor, camera2D);
    }

}
