package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.nodes.modifier.InsetFacesNode;

/**
 * inset_faces takes faces of different corner counts in one mesh: a triangle, a quad and a pentagon, each its own island.
 */
class InsetFacesMixedSizesTest {

    private static final int[] FACE_SIZES = {3, 4, 5};

    @Test
    void trianglesQuadsAndPentagonsInsetTogether() {
        float[][] corners = {{0, 0}, {1, 0}, {0.5f, 1}, {3, 0}, {4, 0}, {4, 1}, {3, 1}, {6, 0}, {7, 0}, {7.5f, 1}, {6.5f, 1.5f}, {5.8f, 1}};
        MapNodeContext context = PlanarFixtures.evaluateOnIslands(new InsetFacesNode(), InsetFacesNode.GEOMETRY.name, corners,
                FACE_SIZES, InsetFacesNode.INSET.name, 0.25f);
        MeshTopology out = context.getOutput(InsetFacesNode.GEOMETRY_OUT.name, GeometryBundle.class).mesh();
        assertEquals(FACE_SIZES.length + 3 + 4 + 5, out.faceCount(), "one inner face per face and one side quad per edge");
        BoolField generated = context.getOutput(InsetFacesNode.GENERATED_OUT.name, BoolField.class);
        int inner = 0;
        for (int face = 0; face < out.faceCount(); face++) {
            inner += generated.get(face) ? 1 : 0;
        }
        assertEquals(FACE_SIZES.length, inner);
        assertTrue(out.vertexCount() == 2 * corners.length);
    }
}
