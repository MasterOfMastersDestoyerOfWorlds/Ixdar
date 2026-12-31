package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.analysis.segmentation.MeshSegmenter;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * Dense iteration visits each live ID once. Removing a slot can move the last ID
 * into its place, so active order can differ from ID order.
 */
class ActiveIdSetTest {

    private static final int GRID = 6;

    @Test
    void positionCopiesKeepIdHolesDistinctFromDenseOrder() {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        assertEquals(new Vector3f(), mesh.vertexCentroid());
        var vertices = GeometryFixtures.row(GRID);
        for (int id = 0; id < GRID; id++) {
            mesh.addVertex(vertices.get(id, 0), 1, 2);
        }
        assertEquals(mesh.packedPositions(null).at(1), mesh.copyPositionsById().at(1));
        mesh.removeVertex(1);
        PackedPoints byId = mesh.copyPositionsById();
        assertEquals(mesh.vertexIdBound(), byId.size());
        assertEquals(new Vector3f(), byId.at(1));
        int[] active = mesh.activeIndexById();
        assertEquals(MeshTopology.NONE, active[1]);
        PackedPoints dense = mesh.packedPositions(null);
        assertEquals(dense.centroid(), mesh.vertexCentroid());
        for (int index = 0; index < mesh.vertexCount(); index++) {
            int id = mesh.vertexIdAt(index);
            assertEquals(index, active[id]);
            assertEquals(dense.at(index), byId.at(id));
        }
        assertArrayEquals(new int[] {0, 2, 3, 4, 5},
                MeshSegmenter.segmentClusters(mesh, 1, false).values().iterator().next());
        byId.set(0, 1, 1, 1);
        dense.set(0, 2, 2, 2);
        assertEquals(new Vector3f(0, 1, 2), mesh.vertexPosition(0));
    }

    @Test
    void denseWalkEnumeratesExactlyTheLiveFacesAfterInterleavedRemoval() {
        HalfEdgeMesh mesh = buildGrid();
        Set<Integer> live = new HashSet<>(faceIdsInDenseOrder(mesh));
        assertEquals(mesh.faceCount(), live.size(), "the initial walk lists each face once");

        List<Integer> ordered = new ArrayList<>(live);
        for (int index = 0; index < ordered.size(); index += 3) {
            int faceId = ordered.get(index);
            mesh.deactivateFace(faceId);
            live.remove(faceId);

            List<Integer> walk = faceIdsInDenseOrder(mesh);
            assertEquals(live.size(), mesh.faceCount(),
                    "the count follows the removals");
            assertEquals(live.size(), walk.size(),
                    "the dense walk is exactly as long as the live set");
            assertEquals(live, new HashSet<>(walk),
                    "the dense walk enumerates exactly the live faces");
            assertFalse(mesh.hasFace(faceId), "a removed face is no longer live");
        }
    }

    @Test
    void removingTheOnlyAndThenTheLastElementEmptiesTheWalk() {
        HalfEdgeMesh mesh = buildGrid();
        List<Integer> faces = faceIdsInDenseOrder(mesh);
        for (int faceId : faces) {
            mesh.deactivateFace(faceId);
        }
        assertEquals(0, mesh.faceCount(), "removing every face empties the set");
        assertTrue(faceIdsInDenseOrder(mesh).isEmpty(), "an emptied set walks nothing");
        assertThrows(IndexOutOfBoundsException.class, () -> mesh.faceIdAt(0),
                "an emptied set has no position zero");
    }

    @Test
    void idsAddedBeyondTheInitialCapacityStayAddressable() {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        Set<Integer> created = new HashSet<>();
        var vertices = GeometryFixtures.row(200);
        for (int index = 0; index < vertices.size(); index++) {
            created.add(mesh.createVertexSlot(vertices.get(index, 0), 0f, 0f));
        }
        assertEquals(created.size(), mesh.vertexCount(),
                "every vertex minted past the initial capacity is live");

        Set<Integer> walk = new HashSet<>();
        for (int activeIndex = 0; activeIndex < mesh.vertexCount(); activeIndex++) {
            walk.add(mesh.vertexIdAt(activeIndex));
        }
        assertEquals(created, walk, "the dense walk lists every minted vertex once");

        for (int vertexId : new ArrayList<>(created)) {
            if (vertexId % 2 == 0) {
                mesh.deactivateVertex(vertexId);
                created.remove(vertexId);
            }
        }
        walk.clear();
        for (int activeIndex = 0; activeIndex < mesh.vertexCount(); activeIndex++) {
            walk.add(mesh.vertexIdAt(activeIndex));
        }
        assertEquals(created, walk, "the walk still lists exactly the survivors");
    }

    /**
     * The face ids reachable by walking the dense active index.
     *
     * @param mesh mesh to walk
     * @return the face ids in dense order
     */
    private List<Integer> faceIdsInDenseOrder(HalfEdgeMesh mesh) {
        List<Integer> faces = new ArrayList<>(mesh.faceCount());
        for (int activeIndex = 0; activeIndex < mesh.faceCount(); activeIndex++) {
            faces.add(mesh.faceIdAt(activeIndex));
        }
        return faces;
    }

    /**
     * Builds a small triangulated grid via the shared {@link Grids} fixture.
     *
     * @return the grid as a half-edge mesh
     */
    private HalfEdgeMesh buildGrid() {
        return GeometryFixtures.triangulatedGrid(GRID, GRID);
    }
}
