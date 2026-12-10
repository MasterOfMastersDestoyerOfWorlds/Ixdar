package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * The inset library {@code dsl/lib/inset.dsl} run by {@code dsl/inset_demo.dsl}: a torus band with
 * four square and four round seats, whose result is closed, whose every seat has a flat floor at the
 * seat depth square to the surface normal, and whose stones rest on those floors.
 */
class InsetSeatsTest {

    private static final float SEAT_POINT_RADIUS = 1.25f;

    private static final float SEAT_DEPTH = 0.11f;

    private static final float SEAT_HALF_WIDTH = 0.13f;

    private static final float STONE_HALF_WIDTH = 0.11f;

    private static final int SEATS_PER_SHAPE = 4;

    private static final float FLOOR_TOLERANCE = 1e-4f;

    private static final float BAND_REACH = 0.2f;

    private static final String SEATED_BAND = "seated";

    private static NodeGraphRuntime demo() throws Exception {
        Path demo = Path.of(InsetSeatsTest.class.getResource("/dsl/inset_demo.dsl").toURI());
        return NodeGraphRuntime.fromSource(Files.readString(demo), demo);
    }

    private static MeshTopology mesh(NodeGraphRuntime graph, String id) throws Exception {
        return ((GeometryBundle) graph.executeGraphResult(id, "mesh")).mesh();
    }

    @Test
    void theBandWithAllSeatsCutIsClosedAndLosesVolume() throws Exception {
        NodeGraphRuntime graph = demo();
        MeshTopology plain = mesh(graph, "band");
        MeshTopology seated = mesh(graph, SEATED_BAND);

        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.analyze(seated);
        assertEquals(0, analysis.boundaryEdgeCount, "no open edge");
        assertEquals(0, analysis.nonManifoldEdgeCount, "no edge shared by three faces");
        assertEquals(0, analysis.unorientedEdgeCount, "every edge runs opposite ways in its two faces");
        assertEquals(0, analysis.inwardFaceCount, "no face winds inward");
        assertEquals(0, analysis.duplicatePositionVertexCount, "the boolean's duplicate vertices are welded");
        assertEquals(1, analysis.shellCount, "the cutters leave one shell");
        assertEquals(0, analysis.eulerCharacteristic, "the band is still a torus");
        assertTrue(CurveToMeshTest.signedVolume(seated) > 0f, "the seated band winds outward");
        assertTrue(CurveToMeshTest.signedVolume(seated) < CurveToMeshTest.signedVolume(plain),
                "recesses remove material");
    }

    @Test
    void everySeatHasAFlatFloorAtTheSeatDepthSquareToTheSurfaceNormal() throws Exception {
        PackedPoints at = mesh(demo(), SEATED_BAND).packedPositions(null);
        for (int seat = 0; seat < 2 * SEATS_PER_SHAPE; seat++) {
            boolean round = seat >= SEATS_PER_SHAPE;
            double angle = (seat % SEATS_PER_SHAPE) * Math.PI / 2 + (round ? Math.PI / 4 : 0);
            Vector3f normal = new Vector3f((float) Math.cos(angle), 0f, (float) Math.sin(angle));
            Vector3f centre = new Vector3f(normal).mul(SEAT_POINT_RADIUS);
            Vector3f tangent = new Vector3f(-normal.z, 0f, normal.x);
            int floorVertices = 0;
            float lowest = 0f;
            for (int vertex = 0; vertex < at.size(); vertex++) {
                Vector3f offset = new Vector3f(at.at(vertex)).sub(centre);
                if (Math.abs(offset.dot(tangent)) < SEAT_HALF_WIDTH + FLOOR_TOLERANCE
                        && Math.abs(offset.y) < SEAT_HALF_WIDTH + FLOOR_TOLERANCE) {
                    float height = offset.dot(normal);
                    if (Math.abs(height) > BAND_REACH) {
                        continue;
                    }
                    lowest = Math.min(lowest, height);
                    if (Math.abs(height + SEAT_DEPTH) < FLOOR_TOLERANCE) {
                        floorVertices++;
                    }
                }
            }
            assertEquals(-SEAT_DEPTH, lowest, FLOOR_TOLERANCE, "seat " + seat + " is cut to its depth and no deeper");
            assertTrue(floorVertices >= ExtractedQuadMesh.QUAD_CORNERS,
                    "seat " + seat + " has a flat floor, found " + floorVertices + " vertices on it");
        }
    }

    @Test
    void noSliverFaceAtTheSeatRims() throws Exception {
        MeshTopology seated = mesh(demo(), SEATED_BAND);
        PackedPoints at = seated.packedPositions(null);
        int[][] buffers = seated.faceCornerBuffers(seated.activeIndexById());
        double smallest = Math.PI;
        int start = 0;
        for (int face = 0; face < buffers[0].length; face++) {
            int corners = buffers[0][face];
            for (int corner = 0; corner < corners; corner++) {
                Vector3f here = new Vector3f(at.at(buffers[1][start + corner]));
                Vector3f before = new Vector3f(at.at(buffers[1][start + (corner + corners - 1) % corners])).sub(here);
                Vector3f after = new Vector3f(at.at(buffers[1][start + (corner + 1) % corners])).sub(here);
                double angle = Math.atan2(here.z, here.x);
                double fromSeat = Math.abs(angle - Math.round(angle / (Math.PI / 4)) * (Math.PI / 4));
                if (Math.hypot(here.x, here.z) > SEAT_POINT_RADIUS - SEAT_DEPTH - BAND_REACH
                        && fromSeat * SEAT_POINT_RADIUS < SEAT_HALF_WIDTH + BAND_REACH) {
                    smallest = Math.min(smallest, before.angle(after));
                }
            }
            start += corners;
        }
        assertTrue(smallest > 0.0, "no zero-area face near a seat, smallest corner " + Math.toDegrees(smallest));
    }

    @Test
    void everyStoneRestsOnItsFloorInsideTheSeatWalls() throws Exception {
        NodeGraphRuntime graph = demo();
        for (String set : new String[] {"square_set", "round_set"}) {
            PackedPoints at = mesh(graph, set).packedPositions(null);
            float lowest = Float.MAX_VALUE;
            float widest = 0f;
            for (int vertex = 0; vertex < at.size(); vertex++) {
                Vector3f position = new Vector3f(at.at(vertex));
                lowest = Math.min(lowest, (float) Math.hypot(position.x, position.z));
                widest = Math.max(widest, Math.abs(position.y));
            }
            assertEquals(SEAT_POINT_RADIUS - SEAT_DEPTH, lowest, FLOOR_TOLERANCE * 10,
                    set + " culets sit on the floors");
            assertTrue(widest <= STONE_HALF_WIDTH + FLOOR_TOLERANCE && widest < SEAT_HALF_WIDTH,
                    set + " fit inside the seat walls");
        }
    }
}
