package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMeshOps;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.graphics.render.model.HalfEdgeCompiledMeshData;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;

/**
 * VIEW-35: the mesh viewer's render buffer shades a flat face flat beside a sharp edge and keeps a
 * finely faceted curve smooth, where one averaged normal per welded vertex bent flat faces.
 */
class SurfaceShadingNormalTest {

    private static final float FLAT = 0.9999f;

    private static final int PRISM_SIDES = 24;

    private static final float KNIFE_HALF_WIDTH = 0.02f;

    private static final float KNIFE_LENGTH = 3f;

    private static final float[] CUBE_POINTS = {
        0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1};

    private static final int[] CUBE_TRIANGLES = {
        0, 2, 1, 0, 3, 2, 4, 5, 6, 4, 6, 7, 0, 1, 5, 0, 5, 4,
        1, 2, 6, 1, 6, 5, 2, 3, 7, 2, 7, 6, 3, 0, 4, 3, 4, 7};

    private static final float[] KNIFE_POINTS = {
        0, 0, 0, -KNIFE_HALF_WIDTH, 1, 0, KNIFE_HALF_WIDTH, 1, 0,
        0, 0, KNIFE_LENGTH, -KNIFE_HALF_WIDTH, 1, KNIFE_LENGTH, KNIFE_HALF_WIDTH, 1, KNIFE_LENGTH};

    private static final int[] KNIFE_TRIANGLES = {
        0, 2, 1, 3, 4, 5, 0, 1, 4, 0, 4, 3, 1, 2, 5, 1, 5, 4, 2, 0, 3, 2, 3, 5};

    /**
     * Every drawn corner of the cube and of the knife carries its own face's normal: the welded
     * normal bent the cube's faces 55 degrees and turned the knife's faces edge on to the light.
     */
    @Test
    void flatFacesShadeFlatBesideSharpEdges() {
        float[][] fixturePoints = {CUBE_POINTS, KNIFE_POINTS};
        int[][] fixtureTriangles = {CUBE_TRIANGLES, KNIFE_TRIANGLES};
        int[] cornersOfFlatFaces = {24, 18};
        for (int fixture = 0; fixture < fixturePoints.length; fixture++) {
            PackedPoints points = new PackedPoints(fixturePoints[fixture].length / 3);
            for (int point = 0; point < points.size(); point++) {
                points.set(point, fixturePoints[fixture][3 * point], fixturePoints[fixture][3 * point + 1],
                        fixturePoints[fixture][3 * point + 2]);
            }
            HalfEdgeMesh mesh = HalfEdgeMeshOps.buildFromIndexedMesh(points, fixtureTriangles[fixture]);
            HalfEdgeCompiledMeshData compiled = HalfEdgeMeshRuntime.compileSurface(mesh);
            assertEquals(cornersOfFlatFaces[fixture], compiled.weldedVertexOfRender.length,
                    "one render vertex per corner of each flat face, its two triangles sharing it");
            PackedPoints normals = PackedPoints.view(compiled.vertices, HalfEdgeMeshRuntime.VEC3_SIZE,
                    HalfEdgeMeshRuntime.VERTEX_STRIDE);
            int[] faceOfTriangle = new int[mesh.triangleCount()];
            mesh.triangulate(TriangulationRule.FAN, faceOfTriangle);
            Vector3f faceNormal = new Vector3f();
            for (int corner = 0; corner < compiled.indices.length; corner++) {
                mesh.faceNormal(faceOfTriangle[corner / 3], faceNormal);
                float dot = normals.at(compiled.indices[corner]).dot(faceNormal);
                assertTrue(dot > FLAT, "fixture " + fixture + " corner " + corner + " shades "
                        + Math.toDegrees(Math.acos(Math.min(dot, 1f))) + " degrees off its flat face");
            }
        }
    }

    /** A 24-sided tube: its sides meet at 15 degrees and share one smooth, radial normal per vertex. */
    @Test
    void finelyFacetedSidesStaySmooth() {
        PackedPoints ring = new PackedPoints(2 * PRISM_SIDES);
        for (int side = 0; side < PRISM_SIDES; side++) {
            double angle = 2.0 * Math.PI * side / PRISM_SIDES;
            ring.set(side, (float) Math.cos(angle), (float) Math.sin(angle), 0f);
            ring.set(PRISM_SIDES + side, (float) Math.cos(angle), (float) Math.sin(angle), 1f);
        }
        int[] sides = new int[PRISM_SIDES * 6];
        for (int side = 0, at = 0; side < PRISM_SIDES; side++) {
            int next = (side + 1) % PRISM_SIDES;
            int[] quad = {side, next, PRISM_SIDES + next, side, PRISM_SIDES + next, PRISM_SIDES + side};
            System.arraycopy(quad, 0, sides, at, quad.length);
            at += quad.length;
        }
        HalfEdgeMesh tube = HalfEdgeMeshOps.buildFromIndexedMesh(ring, sides);
        HalfEdgeCompiledMeshData compiled = HalfEdgeMeshRuntime.compileSurface(tube);
        assertEquals(2 * PRISM_SIDES, compiled.weldedVertexOfRender.length, "no side edge is sharp");
        PackedPoints normals = PackedPoints.view(compiled.vertices, HalfEdgeMeshRuntime.VEC3_SIZE,
                HalfEdgeMeshRuntime.VERTEX_STRIDE);
        for (int renderVertex = 0; renderVertex < compiled.weldedVertexOfRender.length; renderVertex++) {
            Vector3f radial = ring.at(compiled.weldedVertexOfRender[renderVertex]).mul(1f, 1f, 0f).normalize();
            assertTrue(normals.at(renderVertex).dot(radial) > FLAT,
                    "a side vertex shades along the radius, as the curve it samples");
        }
    }
}
