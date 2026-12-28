package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshBevel;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.quadlayout.extraction.ExtractedQuadMesh;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * {@code bevel} on a hand-built unit cube and on a flat strip: the cube's twelve edges become strips and its eight corners caps, the
 * result is a closed manifold, and a mesh with no sharp edge passes through unchanged.
 */
class MeshBevelTest {

    private static final float WIDTH = 0.1f;
    private static final float ROOF_WIDTH = 0.31f;
    private static final int ROOF_SEGMENTS = 6;

    private static final float RIGHT_ANGLE = 30f;

    private static final int CUBE_VERTICES = 8;

    private static final int CUBE_FACES = 6;

    private static final int CUBE_EDGES = 12;

    private static final int CUBE_CORNERS = 8;

    private static final int EULER_CHARACTERISTIC = 2;

    private static final float TOLERANCE = 1e-5f;

    private static final int[] CUBE_QUADS = {0, 2, 3, 1, 4, 5, 7, 6, 0, 1, 5, 4, 2, 6, 7, 3, 0, 4, 6, 2, 1, 3, 7, 5};

    private static final float STONE_HALF_WIDTH = 0.15f;

    private static final float STONE_HALF_HEIGHT = 0.1f;

    private static final float STONE_DEPTH = 0.1f;

    private static final float RING_SIDE = 0.02f;

    private static final float RING_TOP = 0.0066f;

    private static final float PANEL_RISE = 0.004f;

    private static final float STONE_TWIST = 0.003f;

    private static final float STONE_BEVEL_WIDTH = 0.006f;

    private static final float STONE_BEVEL_ANGLE = 35f;

    @Test
    void chamferOfACubeIsAClosedManifoldWithAStripPerEdgeAndACapPerCorner() {
        MeshBevel bevel = bevelled(cube(), CUBE_QUADS, WIDTH, 1, RIGHT_ANGLE);

        assertEquals(CUBE_EDGES, bevel.bevelledEdges, "all twelve edges are sharp");
        assertEquals(CUBE_FACES + CUBE_EDGES + CUBE_CORNERS, bevel.faceSizes.length, "faces, strips and caps");
        assertEquals(CUBE_CORNERS * 3, bevel.positions.size(), "each of the 24 face corners became a vertex");
        MeshBevel rounded = bevelled(cube(), CUBE_QUADS, WIDTH, 2, RIGHT_ANGLE);
        assertEquals(CUBE_FACES + CUBE_EDGES * 2 + CUBE_CORNERS * 4, rounded.faceSizes.length, "four triangles per rounded corner");
        for (MeshBevel result : new MeshBevel[] {bevel, rounded}) {
            int cornerTotal = Arrays.stream(result.faceSizes).sum();
            assertEquals(EULER_CHARACTERISTIC, result.positions.size() - cornerTotal / 2 + result.faceSizes.length, "a sphere topology");
            HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocateMixed(result.positions, result.faceSizes, result.faceCorners);
            assertEquals(result.faceSizes.length, mesh.faceCount(), "a half-edge mesh can be built from the result");
        }
    }

    @Test
    void roundedBevelPointsTakeTheInputVertexTheyRound() {
        MeshBevel rounded = bevelled(cube(), CUBE_QUADS, WIDTH, 2, RIGHT_ANGLE);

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
        MeshBevel bevel = bevelled(cube(), CUBE_QUADS, WIDTH, 1, RIGHT_ANGLE);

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

    /**
     * MESH-130: a 6 mm bevel on an ashlar stone whose 6.6 mm front ring is twisted 3 mm, or flat, leaves every face facing the way its
     * source face does.
     */
    @Test
    void narrowRingOfATiltedStoneKeepsEveryFaceOutward() {
        for (float twist : new float[] {STONE_TWIST, 0f}) {
            PackedPoints positions = new PackedPoints(0);
            float[] depths = {0f, STONE_DEPTH, STONE_DEPTH, STONE_DEPTH + PANEL_RISE};
            float[] halfWidths = {STONE_HALF_WIDTH, STONE_HALF_WIDTH, STONE_HALF_WIDTH - RING_SIDE, STONE_HALF_WIDTH - RING_SIDE};
            float[] halfHeights = {STONE_HALF_HEIGHT, STONE_HALF_HEIGHT, STONE_HALF_HEIGHT - RING_TOP, STONE_HALF_HEIGHT - RING_TOP};
            for (int layer = 0; layer < depths.length; layer++) {
                for (int corner = 0; corner < ExtractedQuadMesh.QUAD_CORNERS; corner++) {
                    float x = (corner == 1 || corner == 2 ? 1f : -1f) * halfWidths[layer];
                    float y = (corner >= 2 ? 1f : -1f) * halfHeights[layer];
                    float bend = layer == 0 ? 0f : twist * x / STONE_HALF_WIDTH * y / STONE_HALF_HEIGHT;
                    positions.append(x, y, depths[layer] + bend);
                }
            }
            int[] corners = {0, 3, 2, 1, 0, 1, 5, 4, 1, 2, 6, 5, 2, 3, 7, 6, 3, 0, 4, 7, 4, 5, 9, 8, 5, 6, 10, 9, 6, 7, 11, 10, 7, 4, 8, 11,
                8, 9, 13, 12, 9, 10, 14, 13, 10, 11, 15, 14, 11, 8, 12, 15, 12, 13, 14, 15};

            MeshBevel bevel = bevelled(positions, corners, STONE_BEVEL_WIDTH, 1, STONE_BEVEL_ANGLE);

            int[] sizes = new int[corners.length / ExtractedQuadMesh.QUAD_CORNERS];
            Arrays.fill(sizes, ExtractedQuadMesh.QUAD_CORNERS);
            HalfEdgeMesh stone = HalfEdgeMeshOps.bulkAllocateMixed(positions, sizes, corners);
            stone.computeNormals();
            HalfEdgeMesh result = HalfEdgeMeshOps.bulkAllocateMixed(bevel.positions, bevel.faceSizes, bevel.faceCorners);
            result.computeNormals();
            for (int face = 0; face < result.faceCount(); face++) {
                Vector3f outputNormal = result.faceNormalAtActiveIndex(face, new Vector3f());
                Vector3f sourceNormal = stone.faceNormalAtActiveIndex(bevel.sourceFace[face], new Vector3f());
                assertTrue(outputNormal.dot(sourceNormal) > 0f, "twist " + twist + ": output face " + face + " faces the way input face "
                        + bevel.sourceFace[face] + " does, " + outputNormal + " against " + sourceNormal);
            }
        }
    }

    @Test
    void penroseRoofHasClosedOutwardTrianglesEvenAtRoundedCorners() {
        PackedPoints points = cube();
        for (int vertex = 0; vertex < points.size(); vertex++) {
            Vector3f point = points.at(vertex).mul(0.5f);
            points.set(vertex, point.x, point.y, point.z);
        }
        MeshBevel roof = bevelled(points, CUBE_QUADS, ROOF_WIDTH, ROOF_SEGMENTS, RIGHT_ANGLE);
        HalfEdgeMesh mesh = HalfEdgeMeshOps.bulkAllocateMixed(roof.positions, roof.faceSizes, roof.faceCorners);
        for (int edge = 0; edge < mesh.edgeCount(); edge++) {
            assertTrue(!mesh.isBoundaryEdge(edge), "open roof edge " + edge);
        }
        int start = 0;
        int inward = 0;
        for (int size : roof.faceSizes) {
            Vector3f anchor = roof.positions.at(roof.faceCorners[start]);
            for (int step = 1; step < size - 1; step++) {
                Vector3f first = roof.positions.at(roof.faceCorners[start + step]).sub(anchor);
                Vector3f second = roof.positions.at(roof.faceCorners[start + step + 1]).sub(anchor);
                Vector3f normal = first.cross(second);
                assertTrue(normal.length() > TOLERANCE, "collapsed triangle");
                if (normal.dot(anchor) <= 0f) {
                    inward++;
                }
            }
            start += size;
        }
        assertEquals(0, inward, "triangles facing the cube centre");
    }

    @Test
    void scaledVaultCapHasNoFolds() throws Exception {
        var graph = NodeGraphRuntime.fromSource("""
                rounded = bevel(geometry=cube().mesh, width=0.31, segments=6)
                cap = transform_geometry(geometry=rounded.geometry, translation=<0, -0.095, 0>, scale=<2.98, 1.67, 3.14>)
                """);
        GeometryBundle cap = (GeometryBundle) graph.executeGraphResult("cap", "geometry");
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.analyze(cap.mesh());
        assertEquals(1, analysis.shellCount);
        assertEquals(0, analysis.boundaryEdgeCount);
        assertEquals(0, analysis.nonManifoldEdgeCount);
        assertEquals(0, analysis.inwardShellCount());
        assertEquals(0, analysis.foldedFaceCount());
    }

    private static PackedPoints cube() {
        PackedPoints positions = new PackedPoints(0);
        for (int vertex = 0; vertex < CUBE_VERTICES; vertex++) {
            positions.append((vertex & 1) == 0 ? -1f : 1f, (vertex & 2) == 0 ? -1f : 1f, (vertex & 4) == 0 ? -1f : 1f);
        }
        return positions;
    }

    private static MeshBevel bevelled(PackedPoints positions, int[] quadCorners, float width, int segments, float angle) {
        int[] sizes = new int[quadCorners.length / ExtractedQuadMesh.QUAD_CORNERS];
        Arrays.fill(sizes, ExtractedQuadMesh.QUAD_CORNERS);
        boolean[] selected = new boolean[sizes.length];
        Arrays.fill(selected, true);
        MeshBevel bevel = new MeshBevel();
        bevel.bevel(positions, sizes, quadCorners, selected, width, segments, angle);
        return bevel;
    }
}
