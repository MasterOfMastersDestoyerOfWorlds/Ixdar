package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.curve.CurveBooleanNode;
import ixdar.nodegraph.nodes.curve.FillCurveNode;

/**
 * fill_curve faces the side a curve's winding faces (the right-hand rule: the normal a counter-clockwise outline has seen from
 * that side), whichever plane the curve lies in, and fills a hole the same way when it winds against its outline.
 */
class FillCurveWindingTest {

    private static final float[][] SQUARE = {{0, 0}, {10, 0}, {10, 10}, {0, 10}};

    private static final float[][] HOLE = {{3, 3}, {3, 7}, {7, 7}, {7, 3}};

    @Test
    void anOutlineInTheXyPlaneFacesWhereItsWindingFaces() {
        assertFacing(loop(SQUARE, Frame.XY, false), 0, 0, 1);
        assertFacing(loop(SQUARE, Frame.XY, true), 0, 0, -1);
    }

    @Test
    void anOutlineInTheHorizontalPlaneFacesWhereItsWindingFaces() {
        assertFacing(loop(SQUARE, Frame.XZ_UP, false), 0, 1, 0);
        assertFacing(loop(SQUARE, Frame.XZ_UP, true), 0, -1, 0);
    }

    @Test
    void anOutlineInTheXzPlaneWoundTheOtherWayFacesDown() {
        assertFacing(loop(SQUARE, Frame.XZ_DOWN, false), 0, -1, 0);
        assertFacing(loop(SQUARE, Frame.XZ_DOWN, true), 0, 1, 0);
    }

    @Test
    void anOutlineWithAHoleFacesWhereItsWindingFacesInBothFrames() {
        for (Frame frame : new Frame[] {Frame.XY, Frame.XZ_UP, Frame.XZ_DOWN}) {
            for (boolean reversed : new boolean[] {false, true}) {
                float[] expected = frame.normal(reversed);
                MeshTopology mesh = fill(List.of(loop(SQUARE, frame, reversed), loop(HOLE, frame, !reversed)));
                assertTrue(mesh.faceCount() > 1, frame + " reversed=" + reversed);
                for (int face = 0; face < mesh.faceCount(); face++) {
                    Vector3f normal = mesh.faceNormal(mesh.faceIdAt(face));
                    assertEquals(0f, normal.distance(expected[0], expected[1], expected[2]), 1e-4f,
                            frame + " reversed=" + reversed + " face " + face);
                }
            }
        }
    }

    @Test
    void aBooleanKeepsTheWindingOfItsShapesWhateverTheToolWindsLikeSoTheFillFacesThatWay() {
        for (Frame frame : Frame.values()) {
            for (boolean reversed : new boolean[] {false, true}) {
                CurveBooleanNode clip = new CurveBooleanNode();
                MapNodeContext context = new MapNodeContext(clip);
                context.setInput(CurveBooleanNode.A.name, curves(List.of(loop(SQUARE, frame, reversed))));
                context.setInput(CurveBooleanNode.B.name, curves(List.of(loop(HOLE, frame, !reversed))));
                context.setInput(CurveBooleanNode.OPERATION.name, CurveBooleanNode.INTERSECTION);
                clip.evaluate(context);
                MeshTopology mesh = fill(context.getOutput(CurveBooleanNode.CURVE.name, GeometryBundle.class));
                float[] expected = frame.normal(reversed);
                assertEquals(1, mesh.faceCount(), frame + " reversed=" + reversed);
                assertEquals(0f, mesh.faceNormal(mesh.faceIdAt(0)).distance(expected[0], expected[1], expected[2]), 1e-4f,
                        frame + " reversed=" + reversed);
            }
        }
    }

    @Test
    void reversingAnOutlineKeepsTheFilledShapeAndFlipsItsFaces() {
        for (Frame frame : Frame.values()) {
            MeshTopology forward = fill(List.of(loop(SQUARE, frame, false), loop(HOLE, frame, true)));
            MeshTopology backward = fill(List.of(loop(SQUARE, frame, true), loop(HOLE, frame, false)));
            assertEquals(forward.faceCount(), backward.faceCount(), frame.toString());
            assertEquals(forward.vertexCount(), backward.vertexCount(), frame.toString());
        }
    }

    private enum Frame {
        /** Points (a, b) at (x, y, 0): a counter-clockwise loop has its normal on +Z. */
        XY,
        /** Points (a, b) at (x, 0, -z): a counter-clockwise loop seen from above, its normal on +Y. */
        XZ_UP,
        /** Points (a, b) at (x, 0, z): a counter-clockwise loop in (x, z) faces down in the x-north, z-east frame. */
        XZ_DOWN;

        float[] point(float a, float b) {
            return switch (this) {
                case XY -> new float[] {a, b, 0f};
                case XZ_UP -> new float[] {a, 0f, -b};
                case XZ_DOWN -> new float[] {a, 0f, b};
            };
        }

        float[] normal(boolean reversed) {
            float sign = reversed ? -1f : 1f;
            return switch (this) {
                case XY -> new float[] {0f, 0f, sign};
                case XZ_UP -> new float[] {0f, sign, 0f};
                case XZ_DOWN -> new float[] {0f, -sign, 0f};
            };
        }
    }

    private static PackedPoints loop(float[][] corners, Frame frame, boolean reversed) {
        float[] coordinates = new float[corners.length * 3];
        for (int corner = 0; corner < corners.length; corner++) {
            float[] source = corners[reversed ? corners.length - 1 - corner : corner];
            float[] at = frame.point(source[0], source[1]);
            System.arraycopy(at, 0, coordinates, corner * 3, 3);
        }
        return GeometryFixtures.points(coordinates);
    }

    private static void assertFacing(PackedPoints outline, float x, float y, float z) {
        MeshTopology mesh = fill(List.of(outline));
        assertEquals(1, mesh.faceCount());
        Vector3f normal = mesh.faceNormal(mesh.faceIdAt(0));
        assertEquals(0f, normal.distance(x, y, z), 1e-4f, "face normal " + normal);
    }

    private static GeometryBundle curves(List<PackedPoints> loops) {
        boolean[] closed = new boolean[loops.size()];
        Arrays.fill(closed, true);
        return GeometryBundle.empty().withSlot(CurveGeometry.SLOT, CurveGeometry.of(new ArrayList<>(loops), closed));
    }

    private static MeshTopology fill(List<PackedPoints> loops) {
        return fill(curves(loops));
    }

    private static MeshTopology fill(GeometryBundle curves) {
        FillCurveNode node = new FillCurveNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(FillCurveNode.CURVES.name, curves);
        node.evaluate(context);
        return context.getOutput(FillCurveNode.MESH.name, GeometryBundle.class).mesh();
    }
}
