package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashSet;
import java.util.Set;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.nodes.modifier.SolidifyMeshNode;

/**
 * Solidifying a sheet whose holes touch at a corner: the corner is split so every hole gets its
 * own walls, and a sheet with no pinch keeps the layout it always had.
 */
public class SolidifyPinchedBoundaryTest {

    private static final int GRID = 3;
    private static final float THICKNESS = 0.1f;
    private static final Set<Integer> CORNER_HOLES = Set.of(GRID, 1);

    /** Two holes touching at a corner solidify into a closed shell with one extra vertex pair. */
    @Test
    public void twoHolesSharingACornerSolidifyIntoAClosedShell() {
        MeshTopology sheet = ClothTestMeshes.gridWithHoles(GRID, GRID, 0f, CORNER_HOLES);
        MeshTopology shell = SolidifyMeshNode.solidify(sheet, THICKNESS);
        assertEquals((sheet.vertexCount() + 1) * 2, shell.vertexCount(), "the pinched corner gets a second copy");
        for (int activeEdge = 0; activeEdge < shell.edgeCount(); activeEdge++) {
            assertFalse(shell.isBoundaryEdge(shell.edgeIdAt(activeEdge)), "every edge of the shell has two faces");
        }
    }

    /** The corners around a pinched vertex fall into two fans, each numbered apart. */
    @Test
    public void pinchedCornerSplitsIntoTwoFans() {
        MeshTopology sheet = ClothTestMeshes.gridWithHoles(GRID, GRID, 0f, CORNER_HOLES);
        int quadCount = sheet.faceCount();
        int[] cornerStart = new int[quadCount + 1];
        for (int quad = 0; quad <= quadCount; quad++) {
            cornerStart[quad] = quad * 4;
        }
        int[] cornerOutput = new int[quadCount * 4];
        int[] cornerSource = new int[quadCount * 4];
        int outerCount = SolidifyMeshNode.splitFans(sheet, cornerStart, cornerOutput, cornerSource);
        assertEquals(sheet.vertexCount() + 1, outerCount);
        Set<Integer> fansOfPinch = new HashSet<>();
        for (int corner = 0; corner < cornerSource.length; corner++) {
            if (sheet.vertexPosition(cornerSource[corner], new Vector3f()).equals(new Vector3f(-0.5f, 0f, -0.5f), 1e-4f)) {
                fansOfPinch.add(cornerOutput[corner]);
            }
        }
        assertEquals(2, fansOfPinch.size());
    }

    /** A sheet with one ordinary hole has no pinch: outer layer is the sheet, copies follow in order. */
    @Test
    public void sheetWithoutAPinchKeepsItsVertexLayout() {
        MeshTopology sheet = ClothTestMeshes.gridWithHoles(GRID, GRID, 0f, Set.of(GRID * GRID / 2));
        MeshTopology shell = SolidifyMeshNode.solidify(sheet, THICKNESS);
        int vertexCount = sheet.vertexCount();
        assertEquals(vertexCount * 2, shell.vertexCount());
        Vector3f original = new Vector3f();
        Vector3f copied = new Vector3f();
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            sheet.vertexPosition(sheet.vertexIdAt(activeVertex), original);
            shell.vertexPosition(shell.vertexIdAt(activeVertex), copied);
            assertEquals(0f, original.distance(copied), 1e-6f, "the outer layer is the sheet itself");
            shell.vertexPosition(shell.vertexIdAt(vertexCount + activeVertex), copied);
            assertEquals(THICKNESS, original.distance(copied), 1e-5f, "the offset copy follows its original by the thickness");
        }
    }
}
