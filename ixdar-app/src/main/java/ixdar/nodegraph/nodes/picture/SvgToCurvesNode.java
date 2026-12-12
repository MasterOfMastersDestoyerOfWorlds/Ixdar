package ixdar.nodegraph.nodes.picture;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

import org.joml.Vector3f;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.sculpt.StrokeSketch;
import ixdar.graphics.cameras.Camera3D;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;

/**
 * A multiview SVG's drawn shapes as world curves: each shape's points placed on
 * the plane through its cell's orbit centre facing that cell's camera, its
 * stroke attributes kept on the curve.
 */
@MeshNodeAnnotation(id = SvgToCurvesNode.NODE_ID, category = NodeCategory.CURVE_OPERATIONS)
public class SvgToCurvesNode implements MeshNode {

    public static final String NODE_ID = "svg_to_curves";

    public static final InputPort SVG = new InputPort("svg", PortType.STRING, "");

    public static final InputPort MATCH = new InputPort("match", PortType.STRING, ViewTracePairing.MATCH_PATH);

    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    public static final OutputPort PAIRED = new OutputPort("paired", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(SVG, MATCH);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY, PAIRED);
    }

    @Override
    public String description() {
        return "Reads a multiview SVG template (multiview --svg, fit_references, or one drawn by hand) into world "
                + "curves: every polyline and polygon placed on the plane through its cell's orbit centre facing "
                + "that cell's camera, so drawn and traced outlines can be used in 3D or fed to silhouette_hull's "
                + "outlines. Also builds a 3D curve from the same stroke traced in two views (a front and a side "
                + "trace, or front and top): two strokes with one data-pair name give one curve in `paired`, the "
                + "first stroke's two coordinates plus the depth the second shows at the same place along the axis "
                + "the two views share.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                MATCH.name, "How the two strokes of a data-pair are lined up along the axis their cells share "
                        + "(front and side share height, front and top share x; found from the cells' cameras): "
                        + "\"path\" (default) pairs the points at the same fraction of each stroke's total travel "
                        + "along that axis, back and forth counted, so a curl or hook whose height returns on itself "
                        + "stays in order and the strokes may differ a little in extent; \"value\" pairs the points "
                        + "at the same coordinate (beyond the partner's stretch it takes the partner's end depth) "
                        + "and refuses a stroke that turns back, the pair's name and the point in the message. "
                        + "Either way, where the shared coordinate is nearly flat (a turn) depth is only as exact "
                        + "as the traces' sampling, so trace a curl from the view pair whose shared axis rises "
                        + "steadily.",
                PAIRED.name, "One open world curve per data-pair name, in the order the names first appear, "
                        + "with attribute " + StrokeSketch.VIEW_ATTRIBUTE + " (the first stroke's cell) and the "
                        + "template. Draw both strokes of a pair as polylines with the same data-pair=\"name\" in "
                        + "two different cells, either direction (matched end to end by which way the shared "
                        + "coordinate travels). The curve has one point per vertex of the first stroke (draw the "
                        + "more detailed trace first), each lifted along the first cell's view direction to the "
                        + "depth the second stroke has there: front and side give x and y from the front and z "
                        + "from the side. A name on one stroke, three, a polygon, two strokes in one cell, two "
                        + "views sharing no axis, or a stroke that never moves along the shared axis is refused "
                        + "with the name. Strokes without data-pair stay flat curves in `geometry`, where a "
                        + "paired stroke also appears flat. Exact for orthographic cells; a perspective cell "
                        + "lays its stroke on the plane through its orbit centre as `geometry` does.",
                SVG.name, "SVG text, or a path resolved as stroke_sculpt resolves its svg.",
                GEOMETRY.name, "One world curve per shape, closed for a polygon or a polyline ending where it "
                        + "starts, with curve attributes " + StrokeSketch.VIEW_ATTRIBUTE + " (its cell), "
                        + StrokeSketch.DEPTH_CURVE_ATTRIBUTE + " and " + StrokeSketch.RADIUS_CURVE_ATTRIBUTE
                        + " (data-depth and data-radius, 0 when absent) and " + StrokeSketch.SILHOUETTE_CURVE_ATTRIBUTE
                        + " (1 for data-kind=\"silhouette\"), and the SVG as the template that sees them.");
    }

    @Override
    public void evaluate(NodeContext ctx) {
        String source = ctx.getInputValue(SVG.name) instanceof String text ? text.trim() : "";
        if (source.isEmpty()) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            ctx.setOutput(PAIRED.name, GeometryBundle.empty());
            return;
        }
        StrokeSketch sketch = StrokeSketch.load(ctx, source, NODE_ID);
        String match = ctx.getInputValue(MATCH.name) instanceof String text ? text.trim() : ViewTracePairing.MATCH_PATH;
        CurveGeometry paired = ViewTracePairing.combine(sketch, match.isEmpty() ? ViewTracePairing.MATCH_PATH : match,
                NODE_ID);
        ctx.setOutput(PAIRED.name, paired == null ? GeometryBundle.empty()
                : GeometryBundle.empty().withSlot(CurveGeometry.SLOT, paired).withSlot(StrokeSketch.TEMPLATE_SLOT,
                        sketch.text));
        PackedPoints positions = new PackedPoints();
        int[] offsets = { 0 };
        boolean[] closed = new boolean[0];
        float[][] attributes = new float[4][0];
        Vector3f point = new Vector3f();
        for (String shape : sketch.shapes) {
            int cell = sketch.shapeCell(shape);
            if (cell < 0) {
                continue;
            }
            float[] pixels = sketch.cellPixels(shape, cell);
            int points = pixels.length / 2;
            boolean repeated = points > 2 && pixels[0] == pixels[pixels.length - 2]
                    && pixels[1] == pixels[pixels.length - 1];
            boolean loop = repeated || shape.startsWith("<" + StrokeSketch.POLYGON);
            points -= repeated ? 1 : 0;
            Camera3D camera = sketch.cellCamera(cell);
            int start = offsets[offsets.length - 1];
            for (int at = 0; at < points; at++) {
                sketch.cellPlanePoint(camera, pixels[at * 2], pixels[at * 2 + 1], point);
                positions.append(point);
            }
            offsets = Arrays.copyOf(offsets, offsets.length + 1);
            offsets[offsets.length - 1] = start + points;
            closed = Arrays.copyOf(closed, closed.length + 1);
            closed[closed.length - 1] = loop;
            Matcher kind = StrokeSketch.KIND_ATTRIBUTE.matcher(shape);
            float[] row = { cell, number(StrokeSketch.DEPTH_ATTRIBUTE.matcher(shape)),
                    number(StrokeSketch.RADIUS_ATTRIBUTE.matcher(shape)),
                    kind.find() && StrokeSketch.SILHOUETTE.equals(kind.group(1)) ? 1f : 0f };
            for (int field = 0; field < row.length; field++) {
                attributes[field] = Arrays.copyOf(attributes[field], closed.length);
                attributes[field][closed.length - 1] = row[field];
            }
        }
        if (closed.length == 0) {
            ctx.setOutput(GEOMETRY.name, GeometryBundle.empty());
            return;
        }
        CurveGeometry curves = new CurveGeometry(positions, offsets, closed, Map.of(), Map.of(
                StrokeSketch.VIEW_ATTRIBUTE, attributes[0], StrokeSketch.DEPTH_CURVE_ATTRIBUTE, attributes[1],
                StrokeSketch.RADIUS_CURVE_ATTRIBUTE, attributes[2], StrokeSketch.SILHOUETTE_CURVE_ATTRIBUTE,
                attributes[3]));
        ctx.setOutput(GEOMETRY.name, GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curves)
                .withSlot(StrokeSketch.TEMPLATE_SLOT, sketch.text));
    }

    /**
     * An attribute's number, 0 when the shape does not carry it or it does not
     * parse.
     *
     * @param attribute the attribute's matcher over the shape
     * @return the value
     */
    private static float number(Matcher attribute) {
        try {
            return attribute.find() ? Float.parseFloat(attribute.group(1)) : 0f;
        } catch (NumberFormatException unreadable) {
            return 0f;
        }
    }
}
