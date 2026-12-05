package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.ops.MeshBevel;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh;

/**
 * {@code bevel} on a hand-built unit cube and on a flat strip: the cube's twelve edges become strips and its eight corners caps, the
 * result is a closed manifold, and a mesh with no sharp edge passes through unchanged.
 */
class MeshBevelTest {

    private static final float WIDTH = 0.1f;

    private static final float RIGHT_ANGLE = 30f;

    private static final int CUBE_VERTICES = 8;

    private static final int CUBE_FACES = 6;

    private static final int CUBE_EDGES = 12;

    private static final int CUBE_CORNERS = 8;

    private static final int EULER_CHARACTERISTIC = 2;

    private static final float TOLERANCE = 1e-5f;

    @Test
    void chamferOfACubeIsAClosedManifoldWithAStripPerEdgeAndACapPerCorner() {
        MeshBevel bevel = bevelled(1);

        assertEquals(CUBE_EDGES, bevel.bevelledEdges, "all twelve edges are sharp");
        assertEquals(CUBE_FACES + CUBE_EDGES + CUBE_CORNERS, bevel.faceSizes.length, "faces, strips and caps");
        assertEquals(CUBE_CORNERS * 3, bevel.positions.size(), "each of the 24 face corners became a vertex");
        MeshBevel rounded = bevelled(2);
        assertEquals(CUBE_FACES + CUBE_EDGES * 2 + CUBE_CORNERS, rounded.faceSizes.length, "two quads across each edge");
        for (MeshBevel result : new MeshBevel[] {bevel, rounded}) {
            int cornerTotal = Arrays.stream(result.faceSizes).sum();
            assertEquals(EULER_CHARACTERISTIC, result.positions.size() - cornerTotal / 2 + result.faceSizes.length, "a sphere topology");
            HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocateMixed(result.positions, result.faceSizes, result.faceCorners);
            assertEquals(result.faceSizes.length, mesh.faceCount(), "a half-edge mesh can be built from the result");
        }
    }

    @Test
    void roundedBevelPointsTakeTheInputVertexTheyRound() {
        MeshBevel rounded = bevelled(2);

        assertEquals(rounded.positions.size(), rounded.sourceVertex.length);
        for (int vertex = 0; vertex < rounded.positions.size(); vertex++) {
            int source = rounded.sourceVertex[vertex];
            assertTrue(source >= 0 && source < CUBE_VERTICES, "every output vertex names an input vertex");
            for (int axis = 0; axis < PackedPoints.XYZ; axis++) {
                float cubeSide = (source >> axis & 1) == 0 ? -1f : 1f;
                assertTrue(rounded.positions.get(vertex, axis) * cubeSide > 0f, "a vertex sits in the octant of the cube corner it came from");
            }
        }
    }

    @Test
    void bevelledCubeStaysInsideTheOriginalAndKeepsItsFlatFaces() {
        MeshBevel bevel = bevelled(1);

        long onFace = 0;
        for (int vertex = 0; vertex < bevel.positions.size(); vertex++) {
            int atExtreme = 0;
            for (int axis = 0; axis < PackedPoints.XYZ; axis++) {
                float value = Math.abs(bevel.positions.get(vertex, axis));
                assertTrue(value <= 1f + TOLERANCE, "no vertex leaves the cube");
                if (Math.abs(value - 1f) < TOLERANCE) {
                    atExtreme++;
                }
            }
            if (atExtreme == 1) {
                onFace++;
            }
        }
        assertEquals(bevel.positions.size(), onFace, "every corner of a shrunk face still lies on exactly one original face");
    }

    @Test
    void flatStripWithNoSharpEdgeIsUnchanged() {
        PackedPoints positions = new PackedPoints(0);
        positions.append(0f, 0f, 0f);
        positions.append(1f, 0f, 0f);
        positions.append(2f, 0f, 0f);
        positions.append(0f, 1f, 0f);
        positions.append(1f, 1f, 0f);
        positions.append(2f, 1f, 0f);
        int[] sizes = {ExtractedQuadMesh.QUAD_CORNERS, ExtractedQuadMesh.QUAD_CORNERS};
        int[] corners = {0, 1, 4, 3, 1, 2, 5, 4};
        MeshBevel bevel = new MeshBevel();

        bevel.bevel(positions, sizes, corners, new boolean[] {true, true}, WIDTH, 1, RIGHT_ANGLE);

        assertEquals(0, bevel.bevelledEdges, "the faces are coplanar");
        assertEquals(2, bevel.faceSizes.length, "no strip or cap added");
        assertEquals(positions.size(), bevel.positions.size(), "no vertex moved or added");
    }

    private static MeshBevel bevelled(int segments) {
        PackedPoints positions = new PackedPoints(0);
        for (int vertex = 0; vertex < CUBE_VERTICES; vertex++) {
            positions.append((vertex & 1) == 0 ? -1f : 1f, (vertex & 2) == 0 ? -1f : 1f, (vertex & 4) == 0 ? -1f : 1f);
        }
        int[] sizes = new int[CUBE_FACES];
        Arrays.fill(sizes, ExtractedQuadMesh.QUAD_CORNERS);
        int[] corners = {0, 2, 3, 1, 4, 5, 7, 6, 0, 1, 5, 4, 2, 6, 7, 3, 0, 4, 6, 2, 1, 3, 7, 5};
        boolean[] selected = new boolean[CUBE_FACES];
        Arrays.fill(selected, true);
        MeshBevel bevel = new MeshBevel();
        bevel.bevel(positions, sizes, corners, selected, WIDTH, segments, RIGHT_ANGLE);
        return bevel;
    }
}
