package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.Vector3Value;
import ixdar.nodegraph.nodes.curve.CircleCurveNode;
import ixdar.nodegraph.nodes.modifier.DeformAlongCurveNode;

/**
 * {@code deform_along_curve} on hand-built flat strips and a circle: vertices land on the circle's
 * radius plus depth, a full lap welds into a watertight ring, the bent edges stay within the
 * curve's own sampling error, and faces keep facing outward.
 */
class DeformAlongCurveNodeTest {

    private static final float EPSILON = 1e-5f;

    private static final float RADIUS = 1.5f;

    private static final float HEIGHT = 0.6f;

    private static final int ROWS = 3;

    private static final int CIRCLE_RESOLUTION = 32;

    private static final float FULL_TURN_DEGREES = 360f;

    private static final float HALF_TURN_DEGREES = 180f;

    private static final float TWO_PI = (float) (2.0 * Math.PI);

    private static GeometryBundle circle(float sweepDegrees) {
        return new MapNodeContext(new CircleCurveNode())
                .with(CircleCurveNode.RADIUS, RADIUS)
                .with(CircleCurveNode.RESOLUTION, CIRCLE_RESOLUTION)
                .with(CircleCurveNode.START_ANGLE, 0f)
                .with(CircleCurveNode.END_ANGLE, -sweepDegrees)
                .eval()
                .output(CircleCurveNode.CURVE, GeometryBundle.class);
    }

    private static MeshTopology strip(int columns, float arcLength) {
        return GeometryFixtures.geometry("strip.dsl", Map.of("strip.u_tiles", columns,
                "strip.v_tiles", ROWS,
                "strip.u_tile_size", arcLength / columns,
                "strip.v_tile_size", HEIGHT / ROWS)).mesh();
    }

    private static MeshTopology bend(MeshTopology flat, GeometryBundle curve) {
        return new MapNodeContext(new DeformAlongCurveNode())
                .with(DeformAlongCurveNode.GEOMETRY, GeometryBundle.ofMesh(flat))
                .with(DeformAlongCurveNode.CURVE, curve)
                .with(DeformAlongCurveNode.ARC_AXIS, "X")
                .with(DeformAlongCurveNode.SIDE_AXIS, "Z")
                .with(DeformAlongCurveNode.DEPTH_AXIS, "Y")
                .with(DeformAlongCurveNode.SIDE_DIRECTION, new Vector3Value(0f, 1f, 0f))
                .eval()
                .output(DeformAlongCurveNode.GEOMETRY_OUT, GeometryBundle.class)
                .mesh();
    }

    @Test
    void fullLapStripLiesOnTheCircleAndWeldsIntoAWatertightRing() {
        MeshTopology flat = strip(CIRCLE_RESOLUTION / 2, TWO_PI * RADIUS);

        MeshTopology ring = bend(flat, circle(FULL_TURN_DEGREES));

        assertTrue(ring.vertexCount() > flat.vertexCount() - (ROWS + 1), "edges longer than a curve sample are cut");
        float lowest = Float.POSITIVE_INFINITY;
        float highest = Float.NEGATIVE_INFINITY;
        for (int vertex = 0; vertex < ring.vertexCount(); vertex++) {
            Vector3f position = ring.vertexPosition(ring.vertexIdAt(vertex));
            assertEquals(RADIUS, (float) Math.hypot(position.x, position.z), EPSILON, "vertex " + vertex + " is on the circle");
            lowest = Math.min(lowest, position.y);
            highest = Math.max(highest, position.y);
        }
        assertEquals(HEIGHT, highest - lowest, EPSILON, "the height along the side axis is kept");
        assertEquals(0, ring.vertexCount() - ring.edgeCount() + ring.faceCount(), "a ring of quads is a cylinder");
        for (int edge = 0; edge < ring.edgeCount(); edge++) {
            int edgeId = ring.edgeIdAt(edge);
            if (ring.isBoundaryEdge(edgeId)) {
                float from = ring.vertexPosition(ring.halfEdgeVertex(ring.edgeHalfEdge(edgeId))).y;
                float to = ring.vertexPosition(ring.halfEdgeEndVertex(ring.edgeHalfEdge(edgeId))).y;
                assertEquals(from, to, EPSILON, "only the top and bottom rims are open, the seam is closed");
            }
        }
        for (int vertex = 0; vertex < ring.vertexCount(); vertex++) {
            for (int other = vertex + 1; other < ring.vertexCount(); other++) {
                assertTrue(ring.vertexPosition(ring.vertexIdAt(vertex))
                        .distanceSquared(ring.vertexPosition(ring.vertexIdAt(other))) > 0f, "no two vertices coincide");
            }
        }
    }

    @Test
    void bentEdgesStayWithinTheCurvesOwnSamplingError() {
        MeshTopology ring = bend(strip(2, TWO_PI * RADIUS), circle(FULL_TURN_DEGREES));

        float sampleSagitta = RADIUS * (1f - (float) Math.cos(Math.PI / CIRCLE_RESOLUTION));
        for (int edge = 0; edge < ring.edgeCount(); edge++) {
            int half = ring.edgeHalfEdge(ring.edgeIdAt(edge));
            Vector3f middle = ring.vertexPosition(ring.halfEdgeVertex(half))
                    .add(ring.vertexPosition(ring.halfEdgeEndVertex(half))).mul(0.5f);
            float stray = RADIUS - (float) Math.hypot(middle.x, middle.z);
            assertTrue(stray <= sampleSagitta + EPSILON, "edge " + edge + " strays " + stray + " from the circle");
        }
    }

    @Test
    void stripOverAnOpenArcIsNotWeldedAndRunsStraightOnBeforeTheCurveStarts() {
        MeshTopology flat = strip(CIRCLE_RESOLUTION / 4, (float) Math.PI * RADIUS);

        MeshTopology arch = bend(flat, circle(HALF_TURN_DEGREES));

        int boundary = 0;
        for (int edge = 0; edge < arch.edgeCount(); edge++) {
            boundary += arch.isBoundaryEdge(arch.edgeIdAt(edge)) ? 1 : 0;
        }
        assertTrue(boundary > 2 * ROWS, "an arc short of a lap is not welded: its two ends stay open");
        for (int vertex = 0; vertex < arch.vertexCount(); vertex++) {
            Vector3f position = arch.vertexPosition(arch.vertexIdAt(vertex));
            assertTrue(position.z < EPSILON || Math.abs(position.x - RADIUS) < EPSILON,
                    "before the curve starts the strip continues along its start tangent");
        }
    }

    @Test
    void ringFacesLookOutwardWithAMirroredAxisSet() {
        MeshTopology ring = bend(strip(CIRCLE_RESOLUTION, TWO_PI * RADIUS), circle(FULL_TURN_DEGREES));

        for (int face = 0; face < ring.faceCount(); face++) {
            int faceId = ring.faceIdAt(face);
            Vector3f centre = new Vector3f();
            for (int corner = 0; corner < ring.faceVertexCount(faceId); corner++) {
                centre.add(ring.vertexPosition(ring.faceVertexAt(faceId, corner)));
            }
            centre.y = 0f;
            assertTrue(ring.faceNormal(faceId).dot(centre.normalize()) > 0.9f, "face " + face + " looks away from the axis");
        }
    }
}
