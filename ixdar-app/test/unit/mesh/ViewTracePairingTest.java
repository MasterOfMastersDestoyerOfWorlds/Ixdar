package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.function.DoubleFunction;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.sculpt.StrokeSketch;
import ixdar.graphics.image.ReferenceOutlines;
import java.util.Map;

import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.nodes.picture.SvgToCurvesNode;
import ixdar.nodegraph.nodes.picture.ViewTracePairing;

/**
 * Known 3D curves projected into the cells of an orthographic multiview template, traced as two
 * strokes of one data-pair, and read back by svg_to_curves: the helix, the S-curve and a hook
 * whose height returns on itself, from front and side, from front and top, and the refusals.
 */
class ViewTracePairingTest {

    private static final int FRONT = 0;

    private static final int RIGHT = 1;

    private static final int BACK = 2;

    private static final int TOP = 4;

    private static final int CELL_SIZE = 256;

    private static final int COLUMNS = 4;

    private static final int VIEWS = 8;

    private static final float DISTANCE = 5f;

    private static final float FIELD_OF_VIEW = 30f;

    private static final int FRONT_SAMPLES = 240;

    private static final int PARTNER_SAMPLES = 170;

    private static final String PAIR = "arm";

    private static final String SOURCE = "test";

    private static final DoubleFunction<Vector3f> HELIX = turns -> new Vector3f(
            (float) (0.5 * Math.cos(turns * 6 * Math.PI)), (float) (1.4 * turns - 0.7),
            (float) (0.5 * Math.sin(turns * 6 * Math.PI)));

    private static final DoubleFunction<Vector3f> S_CURVE = along -> new Vector3f(
            (float) (0.4 * Math.sin(along * 2 * Math.PI)), (float) (1.4 * along - 0.7),
            (float) (0.3 * Math.cos(along * 2 * Math.PI) - 0.3));

    private static final DoubleFunction<Vector3f> SWEEP = along -> new Vector3f((float) (1.4 * along - 0.7),
            (float) (0.4 * Math.sin(along * 2 * Math.PI)), (float) (0.3 * Math.cos(along * 3) - 0.3));

    private static final DoubleFunction<Vector3f> HOOK = along -> new Vector3f(
            (float) (0.5 * Math.cos(along * 2)), (float) (0.7 * Math.sin(along * 1.5 * Math.PI)),
            (float) (0.4 * Math.sin(along * 3)));

    @Test
    void helixTracedInFrontAndSideIsRebuiltPointByPoint() {
        assertRebuilt(HELIX, FRONT, RIGHT, ViewTracePairing.MATCH_PATH, false);
        assertRebuilt(HELIX, FRONT, RIGHT, ViewTracePairing.MATCH_VALUE, false);
    }

    @Test
    void sCurveTracedInFrontAndSideIsRebuiltPointByPoint() {
        assertRebuilt(S_CURVE, FRONT, RIGHT, ViewTracePairing.MATCH_PATH, false);
        assertRebuilt(S_CURVE, FRONT, RIGHT, ViewTracePairing.MATCH_VALUE, false);
    }

    @Test
    void hookWhoseHeightReturnsOnItselfIsRebuiltByPathAndRefusedByValue() {
        assertRebuilt(HOOK, FRONT, RIGHT, ViewTracePairing.MATCH_PATH, false);
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> read(HOOK, FRONT, RIGHT, ViewTracePairing.MATCH_VALUE, false));
        assertTrue(refused.getMessage().contains("turns back") && refused.getMessage().contains(PAIR),
                refused.getMessage());
    }

    @Test
    void aPartnerDrawnTheOtherWayRoundIsMatchedEndToEnd() {
        assertRebuilt(HELIX, FRONT, RIGHT, ViewTracePairing.MATCH_PATH, true);
        assertRebuilt(HOOK, FRONT, RIGHT, ViewTracePairing.MATCH_PATH, true);
    }

    @Test
    void frontAndTopShareTheXAxisSoTheTopGivesDepth() {
        assertRebuilt(SWEEP, FRONT, TOP, ViewTracePairing.MATCH_PATH, false);
        assertRebuilt(SWEEP, TOP, FRONT, ViewTracePairing.MATCH_VALUE, true);
    }

    @Test
    void pairsThatCannotBeCombinedAreRefusedByName() {
        String sameAxes = assertThrows(IllegalArgumentException.class,
                () -> read(HELIX, FRONT, BACK, ViewTracePairing.MATCH_PATH, false)).getMessage();
        assertTrue(sameAxes.contains("same two axes") && sameAxes.contains(PAIR), sameAxes);
        String sameCell = assertThrows(IllegalArgumentException.class,
                () -> read(HELIX, FRONT, FRONT, ViewTracePairing.MATCH_PATH, false)).getMessage();
        assertTrue(sameCell.contains("another view"), sameCell);
        String lonely = assertThrows(IllegalArgumentException.class, () -> svgToCurves(
                template() + stroke(PAIR, FRONT, HELIX, FRONT_SAMPLES, false) + "</svg>",
                ViewTracePairing.MATCH_PATH)).getMessage();
        assertTrue(lonely.contains("exactly two"), lonely);
    }

    @Test
    void unpairedStrokesStayFlatAndPairedOnesAreAlsoFlat() {
        String svg = template() + stroke(PAIR, FRONT, HELIX, FRONT_SAMPLES, false)
                + stroke(PAIR, RIGHT, HELIX, PARTNER_SAMPLES, false) + stroke(null, FRONT, S_CURVE, FRONT_SAMPLES, false)
                + "</svg>";
        GraphNodeContext read = svgToCurves(svg, ViewTracePairing.MATCH_PATH);

        CurveGeometry flat = (CurveGeometry) read.getOutput(SvgToCurvesNode.CURVE.name, GeometryBundle.class).slots()
                .get(CurveGeometry.SLOT);
        CurveGeometry paired = (CurveGeometry) read.getOutput(SvgToCurvesNode.PAIRED.name, GeometryBundle.class).slots()
                .get(CurveGeometry.SLOT);
        assertEquals(3, flat.curveCount(), "every stroke stays a flat curve");
        assertEquals(1, paired.curveCount(), "one combined curve for the one pair");
        assertEquals(FRONT_SAMPLES, paired.pointCount(), "one point per vertex of the first stroke");
    }

    private static void assertRebuilt(DoubleFunction<Vector3f> curve, int firstCell, int secondCell, String match,
            boolean reversedPartner) {
        CurveGeometry rebuilt = read(curve, firstCell, secondCell, match, reversedPartner);
        StrokeSketch sketch = StrokeSketch.parse(template() + "</svg>", SOURCE);
        Vector3f pixel = new Vector3f();
        Vector3f nextPixel = new Vector3f();
        sketch.cellPlanePoint(sketch.cellCamera(firstCell), 0f, 0f, pixel);
        sketch.cellPlanePoint(sketch.cellCamera(firstCell), 1f, 0f, nextPixel);
        float pixelWorldSize = pixel.distance(nextPixel);
        assertEquals(FRONT_SAMPLES, rebuilt.pointCount());
        for (int point = 0; point < rebuilt.pointCount(); point++) {
            Vector3f expected = curve.apply(point / (FRONT_SAMPLES - 1.0));
            assertTrue(rebuilt.positions.at(point).distance(expected) <= pixelWorldSize,
                    String.format(Locale.ROOT, "%s point %d: %s against %s, a pixel is %.4f", match, point,
                            rebuilt.positions.at(point), expected, pixelWorldSize));
        }
    }

    private static CurveGeometry read(DoubleFunction<Vector3f> curve, int firstCell, int secondCell, String match,
            boolean reversedPartner) {
        String svg = template() + stroke(PAIR, firstCell, curve, FRONT_SAMPLES, false)
                + stroke(PAIR, secondCell, curve, PARTNER_SAMPLES, reversedPartner) + "</svg>";
        return (CurveGeometry) svgToCurves(svg, match).getOutput(SvgToCurvesNode.PAIRED.name, GeometryBundle.class).slots()
                .get(CurveGeometry.SLOT);
    }

    private static GraphNodeContext svgToCurves(String svg, String match) {
        NodeGraphRuntime graph = GeometryFixtures.graph("svg_traces.dsl");
        try {
            graph.executeGraphResult("traces", SvgToCurvesNode.CURVE.name, Map.of("traces.svg", svg, "traces.match", match));
            return graph.node("traces");
        } catch (RuntimeException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    private static String template() {
        float[][] angles = new float[VIEWS][];
        for (int view = 0; view < VIEWS; view++) {
            angles[view] = ReferenceOutlines.VIEW_AZIMUTH_ELEVATION_RADIANS[view];
        }
        return StrokeSketch.svgRoot(COLUMNS * CELL_SIZE, 2 * CELL_SIZE, COLUMNS * CELL_SIZE, 2 * CELL_SIZE,
                new Vector3f(), DISTANCE, FIELD_OF_VIEW, true, CELL_SIZE, CELL_SIZE, COLUMNS,
                StrokeSketch.angleViews(angles));
    }

    private static String stroke(String pair, int cell, DoubleFunction<Vector3f> curve, int samples,
            boolean reversed) {
        StrokeSketch sketch = StrokeSketch.parse(template() + "</svg>", SOURCE);
        PackedPoints world = new PackedPoints();
        for (int sample = 0; sample < samples; sample++) {
            world.append(curve.apply((reversed ? samples - 1 - sample : sample) / (samples - 1.0)));
        }
        float[] pixels = sketch.cellPixels(cell, CurveGeometry.singlePolyline(world, false), 0);
        return String.format(Locale.ROOT, "<polyline%s fill=\"none\" stroke=\"red\" points=\"%s\"/>%n",
                pair == null ? "" : " data-pair=\"" + pair + "\"", sketch.gridPoints(cell, pixels, samples));
    }
}
