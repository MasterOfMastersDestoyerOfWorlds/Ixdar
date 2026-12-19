package benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.graphics.render.model.HalfEdgeCompiledMeshData;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * VIEW-35: how far the mesh viewer's shading normals stand from the flat face they are drawn on, for
 * MESH-126's gabled ashlar wall with a round opening: the welded vertex normals the viewer drew
 * before beside the render buffer's split normals, written to tmp/view-35-shading-normals.txt.
 */
public final class SurfaceShadingNormalBenchmark {

    private static final String WALL = "test/resources/benchmark/stone_joint_overlapping_operand.dsl";

    private static final String RESULT_NODE = "final";

    private static final String PORT = "geometry";

    private static final String REPORT = "../tmp/view-35-shading-normals.txt";

    private static final double[] BENT_DEGREES = {5.0, 30.0, 60.0, 90.0};

    /**
     * Builds the wall and tabulates, for both normal sets, the corners bent past each angle off
     * their face and the worst bend; the split normals leave no corner past 90 degrees.
     *
     * @throws Exception when the graph cannot be built or the report written
     */
    @Test
    void tabulatesCornerBendOffTheFace() throws Exception {
        Path file = Path.of(WALL);
        NodeGraphRuntime graph = NodeGraphRuntime.fromSource(Files.readString(file), file);
        graph.executeGraphResult(RESULT_NODE, PORT);
        MeshTopology mesh = ((GeometryBundle) graph.getNodeOutput(RESULT_NODE, PORT)).mesh();
        int[] triangleVertex = mesh.triangulate(TriangulationRule.FAN, null);
        int[] faceOfTriangle = new int[mesh.triangleCount()];
        mesh.triangulate(TriangulationRule.FAN, faceOfTriangle);
        HalfEdgeCompiledMeshData compiled = HalfEdgeMeshRuntime.compileSurface(mesh);
        PackedPoints split = PackedPoints.view(compiled.vertices, HalfEdgeMeshRuntime.VEC3_SIZE,
                HalfEdgeMeshRuntime.VERTEX_STRIDE);
        int[][] bentPast = new int[2][BENT_DEGREES.length];
        double[] worst = new double[2];
        Vector3f face = new Vector3f();
        Vector3f shading = new Vector3f();
        for (int corner = 0; corner < triangleVertex.length; corner++) {
            mesh.faceNormal(faceOfTriangle[corner / 3], face);
            if (face.lengthSquared() == 0f) {
                continue;
            }
            for (int set = 0; set < 2; set++) {
                if (set == 0) {
                    mesh.vertexNormal(triangleVertex[corner], shading);
                } else {
                    split.get(compiled.indices[corner], shading);
                }
                double bend = Math.toDegrees(face.angle(shading));
                worst[set] = Math.max(worst[set], bend);
                for (int threshold = 0; threshold < BENT_DEGREES.length; threshold++) {
                    bentPast[set][threshold] += bend > BENT_DEGREES[threshold] ? 1 : 0;
                }
            }
        }
        StringBuilder report = new StringBuilder(String.format(Locale.ROOT,
                "MESH-126 gabled ashlar wall: %d faces, %d triangle corners, %d welded vertices, %d render vertices%n",
                mesh.faceCount(), triangleVertex.length, mesh.vertexCount(), compiled.weldedVertexOfRender.length));
        String[] names = {"welded (before)", "split (after)"};
        for (int set = 0; set < 2; set++) {
            report.append(names[set]).append(':');
            for (int threshold = 0; threshold < BENT_DEGREES.length; threshold++) {
                report.append(String.format(Locale.ROOT, " >%.0fdeg %d", BENT_DEGREES[threshold], bentPast[set][threshold]));
            }
            report.append(String.format(Locale.ROOT, " worst %.1fdeg%n", worst[set]));
        }
        Files.writeString(Path.of(REPORT), report.toString());
        assertEquals(0, bentPast[1][BENT_DEGREES.length - 1], report.toString());
    }
}
