package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.geometry.JoinGeometryNode;
import ixdar.nodegraph.nodes.transform.TransformGeometryNode;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.runtime.WindingAudit;

/**
 * An inside-out shell or a fold inside a sound one is found and blamed on the node that made it, a
 * cavity or another shell overlapping is not one, and a mirror on a named line is rerun undone.
 */
class WindingAuditTest {

    private static final float SOLID_SIZE = 10;

    private static final float VOID_CORNER = 1;

    private static final float OVERLAP_CORNER = 0.2f;

    private static final float BOX_WIDTH = 4;

    private static final float ROOF_APEX = 2;

    private static final float PRESSED_APEX = -1;

    private static final float APEX_X = 2.3f;

    private static final float APEX_Y = 2.1f;

    private static final String MIRRORED_DSL = "box = cube(size=1.0)\n"
            + "mirrored = transform_geometry(geometry=box.mesh, scale=<-1.0, 1.0, 1.0>)\n";

    @Test
    void aShellTurnedInsideOutIsWoundInwardAndAnOutwardOneIsNot() {
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.duplicateTolerance = 0;
        analysis.analyze(tetrahedron(0, 1, false));
        assertEquals(0, analysis.inwardShellCount(), "the fixture winds outward");
        analysis.analyze(tetrahedron(0, 1, true));
        assertEquals(1, analysis.inwardShellCount(), "reversing every face turns it inside out");
        assertTrue(analysis.shellSignedVolumes[0] < 0, "with a negative signed volume");
    }

    @Test
    void aCavityOrAnotherShellOverlappingIsNoFault() {
        HalfEdgeMesh[][] pairs = { { tetrahedron(0, SOLID_SIZE, false), tetrahedron(VOID_CORNER, 1, true) },
            { tetrahedron(0, 1, false), tetrahedron(OVERLAP_CORNER, 1, false) } };
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.duplicateTolerance = 0;
        for (HalfEdgeMesh[] pair : pairs) {
            GeometryBundle joined = new MapNodeContext(new JoinGeometryNode())
                    .with(JoinGeometryNode.A, GeometryBundle.ofMesh(pair[0]))
                    .with(JoinGeometryNode.B, GeometryBundle.ofMesh(pair[1]))
                    .eval().output(JoinGeometryNode.GEOMETRY, GeometryBundle.class);
            analysis.analyze(joined.mesh());
            assertEquals(2, analysis.shellCount, "two shells, one inside or across the other");
            assertEquals(0, analysis.inwardShellCount(), "neither is wound inward");
            assertEquals(0, analysis.foldedFaceCount(), "and parity over each shell alone folds nothing");
        }
        assertTrue(analysis.inwardFaceCount > 0, "though parity over the whole mesh calls the overlap inward");
    }

    @Test
    void theNodeThatIntroducesAFaultIsTheOriginAndOneMovingItIsNot() {
        HalfEdgeMesh[][] cases = { { tetrahedron(0, 1, false), tetrahedron(0, 1, true), tetrahedron(2, 1, true) },
            { pressedBox(ROOF_APEX), pressedBox(PRESSED_APEX), pressedBox(PRESSED_APEX) } };
        WindingAudit audit = new WindingAudit();
        for (HalfEdgeMesh[] stages : cases) {
            GeometryBundle faulty = GeometryBundle.ofMesh(stages[1]);
            GraphNodeContext introducing = new GraphNodeContext();
            introducing.setInputValue(TransformGeometryNode.GEOMETRY.name, GeometryBundle.ofMesh(stages[0]));
            introducing.setOutput(TransformGeometryNode.GEOMETRY_OUT.name, faulty);
            GraphNodeContext moving = new GraphNodeContext();
            moving.setInputValue(TransformGeometryNode.GEOMETRY.name, faulty);
            moving.setOutput(TransformGeometryNode.GEOMETRY_OUT.name, GeometryBundle.ofMesh(stages[2]));
            assertTrue(audit.addIfOrigin(introducing), "sound in, faulty out");
            assertFalse(audit.addIfOrigin(moving), "faulty in: the fault is upstream");
        }
        assertEquals(1, audit.originOutputWinding.get(0)[WindingAudit.INWARD_SHELLS], "the inverted tetrahedron");
        assertTrue(audit.originOutputWinding.get(1)[WindingAudit.FOLDED_FACES] > 0, "the pressed box");
    }

    @Test
    void aRoofPressedThroughTheFloorFoldsFacesInsideAPositiveShell() {
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        analysis.duplicateTolerance = 0;
        analysis.analyze(pressedBox(ROOF_APEX));
        assertEquals(0, analysis.foldedFaceCount(), "a box under a pitched roof folds nothing");
        analysis.analyze(pressedBox(PRESSED_APEX));
        assertEquals(1, analysis.shellCount, "the pressed box is still one closed shell");
        assertTrue(analysis.shellSignedVolumes[0] > 0, "with a positive volume");
        assertEquals(0, analysis.inwardShellCount(), "so no shell is wound inward");
        assertTrue(analysis.foldedFaceCount() > 0, "but the floor under the pushed-through roof is folded");
        assertTrue(analysis.foldDepth(0) > 0, "to a measured depth");
    }

    @Test
    void aMirrorOnANamedLineIsRerunUndoneAndHidesNothingOnAnOutwardCube() throws Exception {
        WindingAudit audit = new WindingAudit();
        audit.audit(() -> NodeGraphRuntime.fromSource(MIRRORED_DSL), "scratch.dsl", "mirrored",
                TransformGeometryNode.GEOMETRY_OUT.name, List.of("scratch.dsl:2"));
        assertEquals(0, audit.outputWinding[0], "a mirrored cube still winds outward");
        assertTrue(audit.origins.isEmpty(), "no node wound inward");
        assertEquals(1, audit.mirrors.size(), "the mirror on line 2 is found");
        assertEquals(0, audit.outputInwardShellsUnmirrored.get(0), "and undoing it changes no winding");
    }

    /**
     * A closed box wound outward whose top is a fan to one apex: above it a pitched roof, below its
     * floor the roof pushed through, as a press pushes skin.
     *
     * @param apexZ height of the apex; the box spans zero to one
     * @return the box
     */
    private static HalfEdgeMesh pressedBox(float apexZ) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        float[][] square = { { 0, 0 }, { BOX_WIDTH, 0 }, { BOX_WIDTH, BOX_WIDTH }, { 0, BOX_WIDTH } };
        int[] floor = new int[square.length];
        int[] top = new int[square.length];
        for (int corner = 0; corner < square.length; corner++) {
            floor[corner] = mesh.addVertex(square[corner][0], square[corner][1], 0);
            top[corner] = mesh.addVertex(square[corner][0], square[corner][1], 1);
        }
        int apex = mesh.addVertex(APEX_X, APEX_Y, apexZ);
        mesh.addFace(floor[0], floor[2], floor[1]);
        mesh.addFace(floor[0], floor[3], floor[2]);
        for (int corner = 0; corner < square.length; corner++) {
            int next = (corner + 1) % square.length;
            mesh.addFace(floor[corner], floor[next], top[next], top[corner]);
            mesh.addFace(top[corner], top[next], apex);
        }
        mesh.computeNormals();
        return mesh;
    }

    /**
     * The corner tetrahedron at {@code (corner, corner, corner)} with legs {@code size} long, its
     * faces wound outward, or every one reversed as a node with the winding bug makes them.
     *
     * @param corner   coordinate of the right-angled corner on each axis
     * @param size     length of the three legs
     * @param insideOut whether to reverse every face
     * @return the tetrahedron
     */
    private static HalfEdgeMesh tetrahedron(float corner, float size, boolean insideOut) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int origin = mesh.addVertex(corner, corner, corner);
        int alongX = mesh.addVertex(corner + size, corner, corner);
        int alongY = mesh.addVertex(corner, corner + size, corner);
        int alongZ = mesh.addVertex(corner, corner, corner + size);
        int[][] faces = { { origin, alongY, alongX }, { origin, alongX, alongZ }, { origin, alongZ, alongY },
            { alongX, alongY, alongZ } };
        for (int[] face : faces) {
            if (insideOut) {
                mesh.addFace(face[2], face[1], face[0]);
            } else {
                mesh.addFace(face[0], face[1], face[2]);
            }
        }
        mesh.computeNormals();
        return mesh;
    }
}
