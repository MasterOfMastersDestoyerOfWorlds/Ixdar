package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.csg.MeshBooleanResult;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.labels.FaceLabels;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.field.FloatField;
import ixdar.nodegraph.field.Vector3Field;
import ixdar.nodegraph.nodes.data.TagGeometryNode;
import ixdar.nodegraph.runtime.FaceContributions;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

class FaceContributionsTest {
    private static final String OFFSET = "offset";
    private static final String CUTTER = "mesh_b";
    private static final String DENSE = "dense";
    private static final String SPARSE = "sparse";

    private HalfEdgeMesh triangles() {
        PackedPoints corners = GeometryFixtures.planar(new float[] {0, 0, 1, 0, 0, 1, 2, 0, 3, 0, 2, 1}, false).positions;
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int unused = mesh.addVertex(0, 0, 0);
        for (int start : new int[] {0, 3}) {
            int a = mesh.addVertex(corners.at(start));
            int b = mesh.addVertex(corners.at(start + 1));
            int c = mesh.addVertex(corners.at(start + 2));
            mesh.addFace(a, b, c);
        }
        mesh.removeVertex(unused);
        return mesh;
    }

    private int[] coverage(FaceContributions tracked, HalfEdgeMesh mesh, GraphNodeContext operation, GraphNodeContext source) {
        tracked.record(operation);
        return tracked.surfaces.get(mesh).get(source).stream().toArray();
    }

    @Test
    void sparseAndDenseTagsAgreeAfterRemoval() {
        HalfEdgeMesh mesh = triangles();
        boolean[] sparse = new boolean[mesh.vertexIdBound()];
        boolean[] dense = new boolean[mesh.vertexCount()];
        for (int i = 0; i < dense.length; i++) {
            int id = mesh.vertexIdAt(i);
            dense[i] = sparse[id] = id > 3;
        }
        FaceLabels labels = new FaceLabels(GeometryBundle.ofMesh(mesh).withSlot(TagGeometryNode.TAGS_SLOT,
                Map.of(DENSE, dense, SPARSE, sparse)));
        assertArrayEquals(new boolean[]{false, true}, labels.maskByName.get(SPARSE));
        assertArrayEquals(labels.maskByName.get(DENSE), labels.maskByName.get(SPARSE));
    }

    @Test
    void onlyMovedSamplesWithNonzeroInputsContribute() {
        HalfEdgeMesh mesh = triangles();
        FaceContributions tracked = new FaceContributions();
        GraphNodeContext source = new GraphNodeContext();
        GraphNodeContext move = new GraphNodeContext();
        move.type = "set_position";
        move.input(OFFSET, source, NodeGraphRuntime.RESULT);
        move.setOutput(NodeGraphRuntime.GEOMETRY, GeometryBundle.ofMesh(mesh));
        PackedPoints offset = new PackedPoints(mesh.vertexCount());
        move.setInputValue(OFFSET, new Vector3Field(offset));
        float[] values = new float[mesh.vertexCount()];
        for (int i = 0; i < values.length; i++) {
            if (mesh.vertexIdAt(i) == 1) {
                offset.set(i, 1, 0, 0);
            }
            values[i] = 1;
        }
        source.setOutput(NodeGraphRuntime.RESULT, new FloatField(values));
        tracked.record(source);
        assertArrayEquals(new int[]{0}, coverage(tracked, mesh, move, source));
        source.setOutput(NodeGraphRuntime.RESULT, FloatField.constant(0, values.length));
        tracked.record(source);
        assertEquals(0, coverage(tracked, mesh, move, source).length);
        source.setOutput(NodeGraphRuntime.RESULT, new FloatField(values));
        move.setInputValue(OFFSET, new Vector3Field(new PackedPoints(values.length)));
        tracked.record(source);
        assertEquals(0, coverage(tracked, mesh, move, source).length);
    }

    @Test
    void cutterOnlyCoversTheNewFace() {
        HalfEdgeMesh mesh = triangles();
        mesh.writeFaceLayer(HalfEdgeMesh.SOURCE_OPERAND, new int[]{0, 0});
        mesh.writeFaceLayer(HalfEdgeMesh.SOURCE_FACE, new int[]{0, 1});
        mesh.writeFaceLayer(MeshBooleanResult.FACE_ORIGIN_LAYER, new int[]{0, MeshBooleanResult.ORIGIN_NEW});
        GraphNodeContext cutter = new GraphNodeContext();
        GraphNodeContext cut = new GraphNodeContext();
        cut.type = "mesh_boolean";
        cut.input(CUTTER, cutter, NodeGraphRuntime.GEOMETRY);
        cut.setInputValue(CUTTER, GeometryBundle.ofMesh(triangles()));
        cut.setOutput(NodeGraphRuntime.GEOMETRY, GeometryBundle.ofMesh(mesh));
        FaceContributions tracked = new FaceContributions();
        assertArrayEquals(new int[]{1}, coverage(tracked, mesh, cut, cutter));
        assertEquals(tracked.surfaces.get(mesh).get(cut), tracked.surfaces.get(mesh).get(cutter));
    }
}
