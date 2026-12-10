package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.function.BiConsumer;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveArc;
import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.CurveSegments;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.curve.CircleCurveNode;
import ixdar.nodegraph.nodes.curve.CurvePrimitiveBezierNode;
import ixdar.nodegraph.nodes.curve.CurveToMeshNode;
import ixdar.nodegraph.nodes.curve.JoinCurvesNode;
import ixdar.nodegraph.nodes.curve.MergeCurvesNode;
import ixdar.nodegraph.nodes.curve.OffsetCurveNode;
import ixdar.nodegraph.nodes.curve.ResampleCurveNode;
import ixdar.nodegraph.nodes.transform.TransformGeometryNode;

/**
 * The exact shape {@link CurveGeometry} carries beside its points: makers write it, rigid movers
 * carry it, resampling and sweeping read it, and anything else drops it so it cannot go stale.
 */
class CurveSegmentsTest {

    private static final double TOLERANCE = 1e-6;

    private static final int RESOLUTION = 24;

    private static final float RADIUS = 1.25f;

    private static final Vector3d CENTRE = new Vector3d(0.5, 0.16, -0.25);

    private static final int SHAPE_SAMPLES = 50;

    private static final int RESAMPLED = 7;

    private static final Vector3d[] ARC_POINTS = { new Vector3d(-2.0, 1.5, 0.25), new Vector3d(0.5, 3.0, 1.0),
        new Vector3d(2.5, 0.5, 0.75) };

    private static final int TUBE_SIDES = 6;

    private static final int TUBE_RESOLUTION = 4;

    @Test
    void everyOperationThatMakesPointsWithoutSegmentsDropsThem() {
        CurveGeometry circle = fullCircle();
        assertTrue(circle.segments.all(), "the maker writes the shape");

        assertFalse(circle.withPositions(circle.positions.copy()).segments.any(), "withPositions");
        assertFalse(circle.resampled(RESAMPLED).segments.any(), "resampled");
        assertFalse(circle.resampledBySpacing(0.3f).segments.any(), "resampledBySpacing");
        assertFalse(circle.subdivided(0.3f).segments.any(), "subdivided");
        assertFalse(circle.simplified(0.01f).segments.any(), "simplified");
        assertFalse(new CurveGeometry(circle.positions, circle.curveOffsets, circle.closed, Map.of(), Map.of())
                .segments.any(), "the constructor without segments");
        assertFalse(circle.sampledOnShape(circle.evenArcLengths(RESAMPLED)).segments.any(), "sampledOnShape");
        assertTrue(circle.transformed(new Matrix4f().translation(1f, 2f, 3f)).segments.all(),
                "an affine transform moves points and shape together");
    }

    @Test
    void segmentsWhoseEndsMissThePointsAreRefused() {
        CurveGeometry circle = fullCircle();
        PackedPoints moved = circle.positions.copy();
        moved.transformPositions(new Matrix4f().translation(1f, 0f, 0f));
        assertThrows(IllegalArgumentException.class, () -> new CurveGeometry(moved, circle.curveOffsets,
                circle.closed, Map.of(), Map.of(), circle.segments), "a stale shape cannot be attached");
    }

    @Test
    void everyArcPointOfEveryCircleModeLiesOnItsCircle() {
        CurveGeometry full = fullCircle();
        assertEquals(4, full.segments.curveOffsets[1], "a full turn is four quarter-turn pieces");
        assertEquals(Math.cos(Math.PI / 4), full.segments.weights[0], TOLERANCE, "weight cos(theta / 2)");
        assertOnCircle(full, CENTRE, RADIUS);

        CurveGeometry angles = curve(circleNode().with(CircleCurveNode.START_ANGLE, 30f)
                .with(CircleCurveNode.END_ANGLE, 200f), CircleCurveNode.GEOMETRY);
        assertOnCircle(angles, CENTRE, RADIUS);
        assertEquals(2, angles.segments.curveOffsets[1], "170 degrees is two pieces");

        CurveGeometry three = curve(circleNode().with(CircleCurveNode.MODE, CircleCurveNode.THREE_POINTS)
                .with(CircleCurveNode.START, vector(ARC_POINTS[0])).with(CircleCurveNode.MIDDLE, vector(ARC_POINTS[1]))
                .with(CircleCurveNode.END, vector(ARC_POINTS[2])), CircleCurveNode.GEOMETRY);
        Vector3d start = new Vector3d(three.segments.controls[0], three.segments.controls[1],
                three.segments.controls[2]);
        assertEquals(0.0, start.distance(ARC_POINTS[0]), TOLERANCE, "the shape starts at the first point");
        Vector3d centre = CurveArc.throughThreePoints(ARC_POINTS[0], ARC_POINTS[1], ARC_POINTS[2]).centre;
        assertOnCircle(three, centre, centre.distance(ARC_POINTS[0]));
    }

    @Test
    void aBezierMakerWritesItsLineOrCubic() {
        CurveGeometry cubic = bezier(RESOLUTION);
        assertEquals(CurveSegments.CUBIC, cubic.segments.kinds[0]);
        assertEquals(RESOLUTION + 1, cubic.pointCount(0));
        CurveGeometry line = bezier(1);
        assertEquals(CurveSegments.LINE, line.segments.kinds[0], "resolution 1 draws its chord");
        Vector3d middle = new Vector3d();
        cubic.segments.evaluate(0, 0.5, middle, null);
        assertEquals(cubic.positions.get(RESOLUTION / 2, 1), middle.y, TOLERANCE, "the points sample the cubic");
    }

    @Test
    void anAffineTransformKeepsTheShapeExactEvenWhenItBecomesAnEllipse() {
        CurveGeometry circle = fullCircle();
        Vector3Value scale = new Vector3Value(2f, 1f, 0.5f);
        CurveGeometry moved = curve(new MapNodeContext(new TransformGeometryNode())
                .with(TransformGeometryNode.GEOMETRY, bundle(circle)).with(TransformGeometryNode.SCALE, scale)
                .with(TransformGeometryNode.TRANSLATION, new Vector3Value(1f, 0f, 0f)),
                TransformGeometryNode.GEOMETRY_OUT);
        assertTrue(moved.segments.all());
        Vector3d original = new Vector3d();
        Vector3d image = new Vector3d();
        atEverySample(circle.segments, (segment, t) -> {
            circle.segments.evaluate(segment, t, original, null);
            moved.segments.evaluate(segment, t, image, null);
            assertEquals(2.0 * original.x + 1.0, image.x, TOLERANCE);
            assertEquals(original.y, image.y, TOLERANCE);
            assertEquals(0.5 * original.z, image.z, TOLERANCE);
        });
    }

    @Test
    void mergeCarriesTheShapesAndLeavesTheCurvesWithoutOneEmpty() {
        CurveGeometry plain = CurveGeometry.planar(new float[] { 0f, 0f, 1f, 0f, 1f, 1f }, false);
        MapNodeContext merge = new MapNodeContext(new MergeCurvesNode());
        merge.with(MergeCurvesNode.CURVE_INPUTS.get(0), bundle(fullCircle()));
        merge.with(MergeCurvesNode.CURVE_INPUTS.get(1), bundle(plain));
        merge.with(MergeCurvesNode.CURVE_INPUTS.get(2), bundle(bezier(RESOLUTION)));
        CurveGeometry merged = curve(merge, MergeCurvesNode.GEOMETRY);
        assertEquals(3, merged.curveCount());
        assertTrue(merged.segments.has(0));
        assertFalse(merged.segments.has(1), "a curve with no shape stays without one");
        assertTrue(merged.segments.has(2));
        assertFalse(merged.samplesOnShape(), "one curve without a shape means sampling the points");
    }

    @Test
    void joinRoundingWritesLineArcLineAndRoundedPointsStayOnTheArc() {
        CurveGeometry rising = line(0f, 0f, 1f, 1f);
        CurveGeometry falling = line(1f, 1f, 2f, 0f);
        CurveGeometry joined = curve(new MapNodeContext(new JoinCurvesNode())
                .with(JoinCurvesNode.CURVE_A, bundle(rising)).with(JoinCurvesNode.CURVE_B, bundle(falling))
                .with(JoinCurvesNode.RADIUS, 0.3f).with(JoinCurvesNode.RESOLUTION, RESOLUTION), JoinCurvesNode.GEOMETRY);
        CurveSegments shape = joined.segments;
        assertEquals(CurveSegments.LINE, shape.kinds[0]);
        assertEquals(CurveSegments.RATIONAL_QUADRATIC, shape.kinds[1], "the rounding is an arc");
        assertEquals(CurveSegments.LINE, shape.kinds[shape.kinds.length - 1]);
        Vector3d end = new Vector3d();
        Vector3d start = new Vector3d();
        for (int segment = 0; segment + 1 < shape.kinds.length; segment++) {
            shape.evaluate(segment, 1.0, end, null);
            shape.evaluate(segment + 1, 0.0, start, null);
            assertEquals(0.0, end.distance(start), TOLERANCE, "segment " + segment + " meets the next");
        }
    }

    @Test
    void joiningCurvesWithoutShapesGivesNoShape() {
        CurveGeometry joined = curve(new MapNodeContext(new JoinCurvesNode())
                .with(JoinCurvesNode.CURVE_A, bundle(line(0f, 0f, 1f, 0f)))
                .with(JoinCurvesNode.CURVE_B, bundle(CurveGeometry.planar(new float[] { 1f, 0f, 1f, 1f }, false))), JoinCurvesNode.GEOMETRY);
        assertFalse(joined.segments.any());
    }

    @Test
    void resamplingACircleSamplesTheCircleNotItsPolygon() {
        CurveGeometry circle = fullCircle();
        CurveGeometry resampled = curve(new MapNodeContext(new ResampleCurveNode())
                .with(ResampleCurveNode.CURVE, bundle(circle)).with(ResampleCurveNode.MODE, ResampleCurveNode.COUNT_MODE)
                .with(ResampleCurveNode.COUNT, RESAMPLED + 1), ResampleCurveNode.GEOMETRY_OUT);
        assertEquals(RESAMPLED + 1, resampled.pointCount(0));
        assertFalse(resampled.segments.any(), "samples are plain points");
        assertOnCircle(resampled, CENTRE, RADIUS);
        double chord = Math.sqrt(resampled.positions.distanceSquared(0, resampled.positions.at(1)));
        for (int point = 1; point <= RESAMPLED; point++) {
            assertEquals(chord, Math.sqrt(resampled.positions.distanceSquared(point,
                    resampled.positions.at((point + 1) % (RESAMPLED + 1)))), 1e-5, "evenly spaced round the circle");
        }
        CurveGeometry polygon = circle.withPositions(circle.positions.copy());
        CurveGeometry onPolygon = polygon.resampled(RESAMPLED);
        double inside = 0;
        for (int point = 0; point < onPolygon.pointCount(0); point++) {
            inside = Math.max(inside, RADIUS - new Vector3d(onPolygon.positions.get(point, 0),
                    onPolygon.positions.get(point, 1), onPolygon.positions.get(point, 2)).distance(CENTRE));
        }
        assertTrue(inside > TOLERANCE, "the same resample on the polygon lies inside the circle");
    }

    @Test
    void sweepingACurveWithAShapeUsesTheShapesTangentsAtEveryRing() {
        CurveGeometry arc = curve(circleNode().with(CircleCurveNode.START_ANGLE, 0f)
                .with(CircleCurveNode.END_ANGLE, 90f).with(CircleCurveNode.RESOLUTION, TUBE_RESOLUTION),
                CircleCurveNode.GEOMETRY);
        MeshTopology tube = new MapNodeContext(new CurveToMeshNode()).with(CurveToMeshNode.CURVE, bundle(arc))
                .with(CurveToMeshNode.RADIUS, 0.05f).with(CurveToMeshNode.RESOLUTION, TUBE_SIDES)
                .with(CurveToMeshNode.FILL_CAPS, false).eval().output(CurveToMeshNode.GEOMETRY, GeometryBundle.class)
                .mesh();
        for (int ring = 0; ring <= TUBE_RESOLUTION; ring++) {
            double angle = Math.PI / 2 * ring / TUBE_RESOLUTION;
            Vector3d tangent = new Vector3d(-Math.sin(angle), 0.0, Math.cos(angle));
            Vector3d centre = new Vector3d(CENTRE).add(RADIUS * Math.cos(angle), 0.0, RADIUS * Math.sin(angle));
            for (int side = 0; side < TUBE_SIDES; side++) {
                Vector3f vertex = tube.vertexPosition(tube.vertexIdAt(ring * TUBE_SIDES + side));
                assertEquals(0.0, new Vector3d(vertex.x, vertex.y, vertex.z).sub(centre).dot(tangent), 1e-5,
                        "ring " + ring + " lies in the plane normal to the circle's own tangent");
            }
        }
    }

    @Test
    void roundOffsetPointsAreExactlyTheOffsetDistanceFromTheirCorner() {
        CurveGeometry square = CurveGeometry.planar(new float[] { 0f, 0f, 2f, 0f, 2f, 2f, 0f, 2f }, true);
        CurveGeometry grown = curve(new MapNodeContext(new OffsetCurveNode())
                .with(OffsetCurveNode.CURVES, bundle(square)).with(OffsetCurveNode.DISTANCE, 0.5f)
                .with(OffsetCurveNode.ARC_RESOLUTION, RESOLUTION), OffsetCurveNode.GEOMETRY);
        double[][] corners = { { 0, 0 }, { 2, 0 }, { 2, 2 }, { 0, 2 } };
        for (int point = 0; point < grown.pointCount(); point++) {
            double nearest = Double.MAX_VALUE;
            for (double[] corner : corners) {
                nearest = Math.min(nearest, Math.hypot(grown.positions.get(point, 0) - corner[0],
                        grown.positions.get(point, 1) - corner[1]));
            }
            assertEquals(0.5, nearest, TOLERANCE, "point " + point);
        }
    }

    private static CurveGeometry fullCircle() {
        return curve(circleNode(), CircleCurveNode.GEOMETRY);
    }

    private static CurveGeometry curve(MapNodeContext context, OutputPort port) {
        return (CurveGeometry) context.eval().output(port, GeometryBundle.class).slots().get(CurveGeometry.SLOT);
    }

    private static MapNodeContext circleNode() {
        return new MapNodeContext(new CircleCurveNode()).with(CircleCurveNode.RADIUS, RADIUS)
                .with(CircleCurveNode.RESOLUTION, RESOLUTION)
                .with(CircleCurveNode.CENTER, vector(CENTRE));
    }

    private static CurveGeometry bezier(int resolution) {
        return curve(new MapNodeContext(new CurvePrimitiveBezierNode())
                .with(CurvePrimitiveBezierNode.RESOLUTION, resolution)
                .with(CurvePrimitiveBezierNode.START, new Vector3Value(0f, 0f, 0f))
                .with(CurvePrimitiveBezierNode.HANDLE_START, new Vector3Value(0f, 1f, 0f))
                .with(CurvePrimitiveBezierNode.HANDLE_END, new Vector3Value(1f, 1f, 0f))
                .with(CurvePrimitiveBezierNode.END, new Vector3Value(1f, 0f, 0f)), CurvePrimitiveBezierNode.GEOMETRY);
    }

    private static CurveGeometry line(float x0, float y0, float x1, float y1) {
        return curve(new MapNodeContext(new CurvePrimitiveBezierNode())
                .with(CurvePrimitiveBezierNode.RESOLUTION, 1)
                .with(CurvePrimitiveBezierNode.START, new Vector3Value(x0, y0, 0f))
                .with(CurvePrimitiveBezierNode.END, new Vector3Value(x1, y1, 0f)), CurvePrimitiveBezierNode.GEOMETRY);
    }

    private static GeometryBundle bundle(CurveGeometry curve) {
        return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, curve);
    }

    private static void assertOnCircle(CurveGeometry curve, Vector3d centre, double radius) {
        for (int point = 0; point < curve.pointCount(); point++) {
            assertEquals(radius, new Vector3d(curve.positions.get(point, 0), curve.positions.get(point, 1),
                    curve.positions.get(point, 2)).distance(centre), TOLERANCE, "point " + point);
        }
        Vector3d onShape = new Vector3d();
        atEverySample(curve.segments, (segment, t) -> {
            curve.segments.evaluate(segment, t, onShape, null);
            assertEquals(radius, onShape.distance(centre), TOLERANCE, "segment " + segment + " at " + t);
        });
    }

    private static void atEverySample(CurveSegments shape, BiConsumer<Integer, Double> visit) {
        for (int segment = 0; segment < shape.kinds.length; segment++) {
            for (int step = 0; step <= SHAPE_SAMPLES; step++) {
                visit.accept(segment, step / (double) SHAPE_SAMPLES);
            }
        }
    }

    private static Vector3Value vector(Vector3d value) {
        return new Vector3Value((float) value.x, (float) value.y, (float) value.z);
    }
}
