package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.RingBundle;
import ixdar.geometry.mesh.data.ops.MeshRepair;
import ixdar.geometry.mesh.data.ops.MeshRepairReport;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.ArrayMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;
import ixdar.geometry.mesh.data.rings.RingRegions;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.nodes.modifier.RepairMeshNode;

/**
 * One procedural fixture per defect class {@code repair_mesh} handles. No fixture reads a file:
 * every mesh here is built from coordinates in the test itself.
 */
class MeshRepairTest {

    private static final int TRIANGLE_CORNERS = 3;

    private static final double WELD_EPSILON = 1e-4;

    private static final int CUBE_FACES = 12;

    private static final int MOBIUS_SEGMENTS = 12;

    private static final double MOBIUS_HALF_WIDTH = 0.3;

    private static final int RIM_VERTICES = 6;

    private static final int OUTER_PER_RIM = 3;

    private static final double RIM_RADIUS = 1.0;

    private static final double OUTER_RADIUS = 1.1;

    private static final double TAU = Math.PI * 2;

    private static final float BUBBLE_RADIUS = 0.25f;

    private static final int OCTAHEDRON_FACES = 8;

    private static final int TETRAHEDRON_FACES = 4;

    private static final int CUBE_GRID = 8;

    private static final int CUBE_SIDES = 6;

    private static final int QUAD_CORNERS = 4;

    private static final int PATCH_FIRST = 2;

    private static final int PATCH_CELLS = 4;

    private static final int SHEET_ROW = 3;

    private static final int SCAN_HOLE_EDGES = 4096;

    private static final float SURFACE_EPSILON = 1e-4f;

    private static final double CUBE_TOP_HALF_AREA = 12;

    private static final double AREA_TOLERANCE = 1e-3;

    private static final int PIT_FIRST_CELL = 3;

    private static final float PIT_HALF_WIDTH = 0.25f;

    private static final int TUBE_ROWS = 2;

    private static final float CHAMBER_HALF_WIDTH = 0.75f;

    private static final float CHAMBER_ROOF = 0.5f;

    private static final float CHAMBER_FLOOR = -1.15f;

    private static final int CHAMBER_CELLS = 6;

    private static final int CHAMBER_ROWS = 5;

    private static final float SECONDARY_SHELL_OFFSET = 5f;

    private static final float CAP_SLIVER_OFFSET = 0.005f;

    private static final double CAP_UV_SEAM_SHIFT = 10.0;

    private static final float SPIKE_HEIGHT = 12f;

    private static final float FOLD_OVERSHOOT = 1.6f;

    private static final double MAX_ASPECT_AFTER_CAP_FLIP = 10.0;

    @Test
    void seamSplitSquareWeldsToFourVerticesWithUvsIntactPerCorner() {
        PackedPoints positions = new PackedPoints();
        positions.append(0, 0, 0);
        positions.append(1, 0, 0);
        positions.append(1, 1, 0);
        positions.append(0, 0, 0);
        positions.append(1, 1, 0);
        positions.append(0, 1, 0);
        int[] faces = { 0, 1, 2, 3, 4, 5 };
        double[] cornerU = { 0, 1, 1, 0, 1, 0 };
        double[] cornerV = { 0, 0, 1, 0, 1, 1 };
        GeometryBundle input = GeometryBundle.ofMesh(new ArrayMesh(positions, null, faces,
                TRIANGLE_CORNERS)).withSlot(CornerUvField.SLOT,
                        new CornerUvField(cornerU.clone(), cornerV.clone()));

        MeshRepair repair = repair(input, WELD_EPSILON, 0, 1);

        assertEquals(2, repair.report.weldedVertexCount, "the seam duplicates fuse");
        assertEquals(4, repair.report.outputVertexCount, "the square keeps four corners");
        assertEquals(2, repair.report.outputFaceCount, "no face is lost");
        CornerUvField uv = (CornerUvField) repair.output.slots().get(CornerUvField.SLOT);
        assertArrayEquals(cornerU, uv.cornerU, "u survives the weld per corner");
        assertArrayEquals(cornerV, uv.cornerV, "v survives the weld per corner");
    }

    @Test
    void finOnACubeBecomesItsOwnBoundaryFlap() {
        MeshRepair repair = repair(cubeWithFin(), 0, 0, 1);

        assertEquals(1, repair.report.nonManifoldEdgeCount, "the fin's root edge carries three faces");
        assertEquals(2, repair.report.splitVertexCount, "the fin gets its own copy of both endpoints");
        assertEquals(2, repair.report.shellCount, "the fin comes away as its own shell");
        assertArrayEquals(new int[] { CUBE_FACES, 1 }, repair.report.shellFaceCounts,
                "the cube keeps its twelve faces and the fin its one");
        assertArrayEquals(new boolean[] { false, false }, repair.report.shellContained,
                "the fin sticks out of the cube");
        assertEquals(0, repair.report.droppedShellCount, "min_shell_faces of one keeps the flap");
        assertEquals(1, repair.report.holeCount, "the flap has one boundary loop");
        assertArrayEquals(new int[] { 3 }, repair.report.holeEdgeCounts,
                "the flap's loop is its three edges");
        assertHalfEdgeBuildable(repair);
    }

    @Test
    void finBelowTheDebrisThresholdIsDroppedAndReported() {
        MeshRepair repair = repair(cubeWithFin(), 0, 0, 2);

        assertEquals(1, repair.report.droppedShellCount, "a one-face shell is debris at min two");
        assertEquals(1, repair.report.droppedShellFaceCount, "the dropped face is counted");
        assertEquals(CUBE_FACES, repair.report.outputFaceCount, "the cube is untouched");
        assertFalse(repair.report.hasUnrepaired(),
                "a dropped debris shell is a deliberate drop, not a tear strict refuses");
    }

    @Test
    void mobiusStripIsReportedNotSilentlyOriented() {
        MeshRepair repair = repair(mobiusStrip(), 0, 0, 1);

        assertTrue(repair.report.mobiusEdgeCount >= 1,
                "the twist makes at least one edge demand both windings");
        assertTrue(repair.report.nonManifoldEdgeCount >= 1,
                "the contradiction is reported as non-manifold");
        assertHalfEdgeBuildable(repair);
    }

    @Test
    void sphereWithAnInteriorBubbleDropsTheBubbleAndKeepsTheSphere() {
        MeshRepair repair = repair(sphereWithBubble(), 0, 0, 1);

        assertEquals(2, repair.report.shellCount, "the bubble is its own shell");
        assertArrayEquals(new int[] { OCTAHEDRON_FACES, TETRAHEDRON_FACES },
                repair.report.shellFaceCounts, "shells are reported largest first");
        assertArrayEquals(new boolean[] { false, true }, repair.report.shellContained,
                "ray parity puts the smaller shell inside the larger");
        assertArrayEquals(new boolean[] { true, false }, repair.report.shellKept,
                "an enclosed bubble is dropped even above the debris threshold");
        assertEquals(1, repair.report.droppedShellCount, "one shell goes");
        assertEquals(repair.report.shellFaceCounts[0], repair.report.outputFaceCount,
                "exactly the outer sphere survives");
        assertEquals(0, repair.report.outputBoundaryEdgeCount, "the sphere stays closed");
    }

    /** CRAW-130: two top holes meeting at one corner pinch it; the tangle is cleared and filled. */
    @Test
    void aFigureEightHoleIsClearedAndFilledClosed() {
        GridSoup soup = new GridSoup();
        soup.addCube(2, 4);

        assertTangleClearedAndClosed(repair(soup.bundle(), WELD_EPSILON, SCAN_HOLE_EDGES, 1));
    }

    /** CRAW-130: the top's middle row pressed onto the floor gives its edges four faces each. */
    @Test
    void anEdgeCarryingFourFacesIsClearedAndFilledClosed() {
        MeshRepair repair = repair(cubeWithTopPressedOntoTheFloor(2, CUBE_GRID - 2), WELD_EPSILON,
                SCAN_HOLE_EDGES, 1);

        assertTrue(repair.report.nonManifoldEdgeCount > 0, "the pressed edges carry four faces");
        assertTangleClearedAndClosed(repair);
    }

    /** CRAW-130: one top vertex pressed onto the floor is an hourglass vertex with two fans. */
    @Test
    void anHourglassVertexIsClearedAndFilledClosed() {
        MeshRepair repair = repair(cubeWithTopPressedOntoTheFloor(CUBE_GRID / 2, CUBE_GRID / 2), WELD_EPSILON,
                SCAN_HOLE_EDGES, 1);

        assertTrue(repair.report.splitVertexCount > 0, "the pressed vertex has two fans");
        assertTangleClearedAndClosed(repair);
    }

    @Test
    void aReversedPatchSharingTheSkinsWindingThroughABridgeIsTurnedOutward() {
        GeometryBundle scan = cubeWithReversedPatchAndBridge();
        MeshTopologyAnalysis before = new MeshTopologyAnalysis();
        before.analyze(scan.mesh());
        assertEquals(scan.mesh().faceCount(), before.patchFaceCounts[0],
                "the bridge joins the reversed patch and the skin into one consistently wound "
                        + "patch, which is what kept the patch reversed");
        assertTrue(before.unorientedEdgeCount >= PATCH_CELLS * 4 - 1,
                "the patch's rim is contested");
        assertEquals(PATCH_CELLS * PATCH_CELLS * 2, before.inwardFaceCount,
                "exactly the patch's faces wind into the cube");

        MeshRepair repair = repair(scan, 0, SCAN_HOLE_EDGES, 1);

        MeshTopology cube = repair.output.mesh();
        Vector3f corner = new Vector3f();
        double topArea = 0;
        for (int activeFace = 0; activeFace < cube.faceCount(); activeFace++) {
            int faceId = cube.faceIdAt(activeFace);
            boolean onTop = true;
            for (int index = 0; index < TRIANGLE_CORNERS; index++) {
                onTop &= cube.vertexPosition(cube.faceVertexAt(faceId, index), corner).z
                        > 1 - SURFACE_EPSILON;
            }
            if (onTop) {
                assertTrue(facesOutOfTheCube(cube, faceId), "top face " + faceId + " at "
                        + corner + " winds out of the cube");
                topArea += cube.faceArea(faceId);
            }
        }
        assertEquals(2 * 2, topArea, AREA_TOLERANCE,
                "the whole top was checked, however the bridge's tangle refilled it");
        assertTrue(repair.report.mobiusEdgeCount < PATCH_CELLS,
                "the contradiction is cut at the bridge, not around the patch's rim");
        assertEquals(0, repair.report.outputBoundaryEdgeCount, "and the repaired cube is closed");
        assertHalfEdgeBuildable(repair);
    }

    @Test
    void theRegionAboveARingAroundTheRepairedCubeHoldsOnlyOuterSurface() {
        MeshRepair repair = repair(cubeWithReversedPatchAndBridge(), 0, SCAN_HOLE_EDGES, 1);
        MeshTopology cube = repair.output.mesh();
        boolean[][] marks = new boolean[1][RingBundle.edgeIdCeiling(cube)];
        Vector3f tail = new Vector3f();
        Vector3f head = new Vector3f();
        int ringEdges = 0;
        for (int activeEdge = 0; activeEdge < cube.edgeCount(); activeEdge++) {
            int edgeId = cube.edgeIdAt(activeEdge);
            int halfEdge = cube.edgeHalfEdge(edgeId);
            cube.vertexPosition(cube.halfEdgeVertex(halfEdge), tail);
            cube.vertexPosition(cube.halfEdgeEndVertex(halfEdge), head);
            boolean onSides = Math.max(Math.abs(tail.x), Math.abs(tail.y)) > 1 - SURFACE_EPSILON
                    && Math.max(Math.abs(head.x), Math.abs(head.y)) > 1 - SURFACE_EPSILON;
            if (onSides && Math.abs(tail.z) < SURFACE_EPSILON && Math.abs(head.z) < SURFACE_EPSILON) {
                marks[0][edgeId] = true;
                ringEdges++;
            }
        }
        assertEquals(CUBE_GRID * 4, ringEdges, "the ring runs once around the cube's middle");

        RingRegions regions = new RingRegions(cube, new String[] { "middle" }, marks).build();

        int top = regions.regionByActiveFace[regions.nearestActiveFace(new Vector3f(0, 0, 1))];
        int bottom = regions.regionByActiveFace[regions.nearestActiveFace(new Vector3f(0, 0, -1))];
        assertTrue(top != bottom, "the ring separates the top half from the bottom");
        for (int activeFace = 0; activeFace < cube.faceCount(); activeFace++) {
            if (regions.regionByActiveFace[activeFace] == top) {
                assertTrue(facesOutOfTheCube(cube, cube.faceIdAt(activeFace)), "face "
                        + cube.faceIdAt(activeFace) + " of the top region lies on the cube "
                        + "and winds out of it");
            }
        }
        assertEquals(CUBE_TOP_HALF_AREA, regions.regionArea[top], AREA_TOLERANCE,
                "the top region is the cube's top half, with no second sheet over the patch");
    }

    @Test
    void aChamberFoldedOutThroughTheSkinIsTurnedToFaceOut() {
        MeshRepair welded = repair(cubeWithChamberThroughTheBottom(), WELD_EPSILON, 0, 1);
        MeshTopologyAnalysis before = new MeshTopologyAnalysis();
        before.analyze(welded.weldedMesh);
        assertEquals(0, before.unorientedEdgeCount,
                "the chamber is wound consistently with the skin, so no seam can turn it");

        MeshRepair repair = repair(cubeWithChamberThroughTheBottom(), WELD_EPSILON,
                SCAN_HOLE_EDGES, 1);

        MeshTopology cube = repair.output.mesh();
        Vector3f[] corners = { new Vector3f(), new Vector3f(), new Vector3f() };
        int floorFaces = 0;
        for (int activeFace = 0; activeFace < cube.faceCount(); activeFace++) {
            int faceId = cube.faceIdAt(activeFace);
            boolean onFloor = true;
            for (int index = 0; index < TRIANGLE_CORNERS; index++) {
                cube.vertexPosition(cube.faceVertexAt(faceId, index), corners[index]);
                onFloor &= corners[index].z < CHAMBER_FLOOR + SURFACE_EPSILON;
            }
            if (onFloor) {
                Vector3f normal = new Vector3f(corners[1]).sub(corners[0])
                        .cross(new Vector3f(corners[2]).sub(corners[0]));
                assertTrue(normal.z < 0, "floor face " + faceId
                        + " below the skin winds down, out of the solid, not into the chamber");
                floorFaces++;
            }
        }
        assertEquals(CHAMBER_CELLS * CHAMBER_CELLS * 2, floorFaces,
                "the whole floor was checked");
        assertHalfEdgeBuildable(repair);
    }

    /**
     * Turning the chamber out cuts its seam to the skin, and the two loops of the cut are filled
     * with opposite windings on top of each other; the pruning removes the fill that shows its
     * back, so from every repaired face every ray into its back hemisphere meets the surface.
     */
    @Test
    void noRepairedFaceShowsItsBackToTheOutside() {
        MeshRepair repair = repair(cubeWithChamberThroughTheBottom(), WELD_EPSILON,
                SCAN_HOLE_EDGES, 1);
        assertTrue(repair.report.exposedFaceCount > 0, "the overlapping fills were found exposed");

        MeshTopology mesh = repair.output.mesh();
        TriangleBvh bvh = TriangleBvh.over(mesh, new int[mesh.triangleCount()]);
        int[] stack = new int[Math.max(1, bvh.nodeCount)];
        Vector3f[] corners = { new Vector3f(), new Vector3f(), new Vector3f() };
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            for (int index = 0; index < TRIANGLE_CORNERS; index++) {
                mesh.vertexPosition(mesh.faceVertexAt(faceId, index), corners[index]);
            }
            Vector3f back = new Vector3f(corners[2]).sub(corners[0])
                    .cross(new Vector3f(corners[1]).sub(corners[0])).normalize();
            Vector3f centroid = new Vector3f(corners[0]).add(corners[1]).add(corners[2])
                    .div(TRIANGLE_CORNERS);
            assertFalse(bvh.hemisphereEscapes(centroid, back, stack),
                    "face " + faceId + " shows its back to the outside, straight on or at a slant");
        }
        assertEquals(0, repair.report.refillOpenHoleCount, "every loop the pruning opened is closed");
        assertHalfEdgeBuildable(repair);
    }

    /**
     * Whether a face lies in the plane of one side of the {@code [-1, 1]} cube and its winding
     * points out of that side.
     *
     * @param cube repaired cube
     * @param faceId face to test
     * @return true when the face is outer surface wound outward
     */
    private static boolean facesOutOfTheCube(MeshTopology cube, int faceId) {
        Vector3f[] corners = new Vector3f[TRIANGLE_CORNERS];
        for (int index = 0; index < TRIANGLE_CORNERS; index++) {
            corners[index] = cube.vertexPosition(cube.faceVertexAt(faceId, index));
        }
        Vector3f normal = new Vector3f(corners[1]).sub(corners[0])
                .cross(new Vector3f(corners[2]).sub(corners[0]));
        for (int axis = 0; axis < TRIANGLE_CORNERS; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                boolean onSide = true;
                for (Vector3f corner : corners) {
                    onSide &= corner.get(axis) * sign > 1 - SURFACE_EPSILON;
                }
                if (onSide) {
                    return normal.get(axis) * sign > 0;
                }
            }
        }
        return false;
    }

    @Test
    void sixEdgeHoleIsFilledAndFairedWhileTheLongLoopStaysOpen() {
        MeshRepair repair = repair(annulusWithSixEdgeHole(), 0, RIM_VERTICES, 1);

        assertEquals(2, repair.report.holeCount, "the annulus has an inner and an outer loop");
        assertArrayEquals(new int[] { RIM_VERTICES * OUTER_PER_RIM, RIM_VERTICES },
                repair.report.holeEdgeCounts, "loops are reported longest first");
        assertArrayEquals(new boolean[] { false, true }, repair.report.holeFilled,
                "only the six-edge loop is inside max_hole_edges");
        assertEquals(1, repair.report.openHoleCount, "the outer loop is reported open");
        assertEquals(1, repair.report.oversizedHoleCount, "and reported as over the cap");
        assertEquals(0, repair.report.unfillableHoleCount, "nothing failed to triangulate");
        assertTrue(repair.report.hasUnrepaired(), "a loop over the cap is what strict refuses");
        assertTrue(repair.report.fillFaceCount >= RIM_VERTICES - 2,
                "a hexagon needs at least four triangles");
        assertTrue(repair.report.fillVertexCount >= 1,
                "the refinement inserts at least one vertex for the fairing to move");
        assertEquals(RIM_VERTICES * OUTER_PER_RIM, repair.report.outputBoundaryEdgeCount,
                "only the outer loop is left open");
        assertHalfEdgeBuildable(repair);
    }

    @Test
    void fillVerticesGetNoTextureCoordinateAndAreReported() {
        GeometryBundle annulus = annulusWithSixEdgeHole();
        int corners = annulus.mesh().faceCount() * TRIANGLE_CORNERS;
        GeometryBundle withUv = annulus.withSlot(CornerUvField.SLOT,
                new CornerUvField(new double[corners], new double[corners]));

        MeshRepair repair = repair(withUv, 0, RIM_VERTICES, 1);

        assertEquals(repair.report.fillFaceCount * TRIANGLE_CORNERS,
                repair.report.unsetUvCornerCount, "every filled corner is reported unset");
        CornerUvField uv = (CornerUvField) repair.output.slots().get(CornerUvField.SLOT);
        assertEquals(repair.report.outputFaceCount, uv.faceCount(), "the field still covers faces");
        assertTrue(Double.isNaN(uv.cornerU[uv.cornerU.length - 1]),
                "the last corner belongs to a fill triangle and has no u");
        int[] fillFaces = repair.report.fillFaceIndices;
        assertEquals(repair.report.fillFaceCount, fillFaces.length, "every fill face is named");
        for (int face = 0; face < uv.faceCount(); face++) {
            boolean named = Arrays.binarySearch(fillFaces, face) >= 0;
            assertEquals(named, Double.isNaN(uv.cornerU[face * TRIANGLE_CORNERS]),
                    "face " + face + " is named exactly when the filling minted it");
        }
    }

    @Test
    void theReportIsByteStableAcrossRuns() {
        String first = repair(cubeWithFin(), WELD_EPSILON, RIM_VERTICES, 2).report.toText();
        String second = repair(cubeWithFin(), WELD_EPSILON, RIM_VERTICES, 2).report.toText();

        assertEquals(first, second, "two runs over one mesh render the same report");
        assertTrue(first.startsWith("mesh repair report\n"), "the report names itself first");
    }

    @Test
    void strictModeFailsOnALoopOverTheCap() {
        RepairMeshNode node = new RepairMeshNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(RepairMeshNode.GEOMETRY.name, cubeWithFin());
        context.setInput(RepairMeshNode.MAX_HOLE_EDGES.name, 0);
        context.setInput(RepairMeshNode.MIN_SHELL_FACES.name, 1);
        context.setInput(RepairMeshNode.STRICT.name, true);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> node.evaluate(context));

        assertTrue(failure.getMessage().contains("over max_hole_edges"), "the reason is named");
        assertTrue(failure.getMessage().contains("oversizedHoleCount=1"), "the report is attached");
    }

    @Test
    void strictModeIgnoresADroppedDebrisShell() {
        RepairMeshNode node = new RepairMeshNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(RepairMeshNode.GEOMETRY.name, cubeWithFin());
        context.setInput(RepairMeshNode.MIN_SHELL_FACES.name, 2);
        context.setInput(RepairMeshNode.STRICT.name, true);
        node.evaluate(context);

        GeometryBundle output = context.getOutput(RepairMeshNode.GEOMETRY.name, GeometryBundle.class);
        MeshRepairReport report = (MeshRepairReport) output.slots().get(MeshRepairReport.SLOT);
        assertEquals(1, report.droppedShellCount, "the fin is still dropped as debris");
        assertEquals(0, report.openHoleCount, "and the cube that remains is closed");
    }

    @Test
    void aCleanRepairPassesStrictMode() {
        RepairMeshNode node = new RepairMeshNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(RepairMeshNode.GEOMETRY.name, cubeWithFin());
        context.setInput(RepairMeshNode.MIN_SHELL_FACES.name, 1);
        context.setInput(RepairMeshNode.STRICT.name, true);
        node.evaluate(context);

        GeometryBundle output = context.getOutput(RepairMeshNode.GEOMETRY.name, GeometryBundle.class);
        assertFalse(output.slots().isEmpty(), "the report and the boundary marks ride the output");
        MeshRepairReport report = (MeshRepairReport) output.slots().get(MeshRepairReport.SLOT);
        assertEquals(0, report.outputBoundaryEdgeCount,
                "the default cap fills the flap's loop, leaving no boundary at all");
    }

    @Test
    void keepLargestShellDropsSecondaryShellsAboveMinShellFaces() {
        GridSoup soup = new GridSoup();
        soup.addCube();
        PackedPoints positions = soup.positions.copy();
        int primaryVertices = positions.size();
        PackedPoints secondary = octahedronPositions(1f);
        for (int index = 0; index < secondary.size(); index++) {
            Vector3f point = secondary.at(index);
            positions.append(point.x + SECONDARY_SHELL_OFFSET, point.y, point.z);
        }
        int[] secondaryFaces = octahedronFaces();
        int[] allFaces = Arrays.copyOf(soup.faces, soup.faceCount * TRIANGLE_CORNERS + secondaryFaces.length);
        for (int slot = 0; slot < secondaryFaces.length; slot++) {
            allFaces[soup.faceCount * TRIANGLE_CORNERS + slot] = primaryVertices + secondaryFaces[slot];
        }
        GeometryBundle input = GeometryBundle.ofMesh(new ArrayMesh(positions, null, allFaces, TRIANGLE_CORNERS));

        RepairMeshNode node = new RepairMeshNode();
        MapNodeContext context = new MapNodeContext(node);
        context.setInput(RepairMeshNode.GEOMETRY.name, input);
        context.setInput(RepairMeshNode.WELD_EPSILON.name, WELD_EPSILON);
        context.setInput(RepairMeshNode.MIN_SHELL_FACES.name, 1);
        context.setInput(RepairMeshNode.KEEP_LARGEST_SHELL.name, true);
        context.setInput(RepairMeshNode.STRICT.name, true);
        node.evaluate(context);

        GeometryBundle output = context.getOutput(RepairMeshNode.GEOMETRY.name, GeometryBundle.class);
        MeshRepairReport report = (MeshRepairReport) output.slots().get(MeshRepairReport.SLOT);
        MeshTopologyAnalysis topology = new MeshTopologyAnalysis();
        topology.analyze(output.mesh());
        assertEquals(1, topology.shellCount, "only the largest shell remains");
        assertEquals(1, report.droppedShellCount, "the secondary shell is dropped despite min_shell_faces=1");
        assertEquals(0, topology.boundaryEdgeCount, "the remaining shell stays closed");
    }

    @Test
    void obtuseCapSliverFlipsAcrossUvSeamAndPreservesValidUvs() {
        PackedPoints positions = new PackedPoints();
        positions.append(-1, -1, -1);
        positions.append(1, -1, -1);
        positions.append(1, 1, -1);
        positions.append(-1, 1, -1);
        positions.append(-1, -1, 1);
        positions.append(1, -1, 1);
        positions.append(1, 1, 1);
        positions.append(-1, 1, 1);
        positions.append(0, -CAP_SLIVER_OFFSET, 1);
        int[] capFaces = {
            0, 2, 1, 0, 3, 2,
            0, 1, 5, 0, 5, 4,
            1, 2, 6, 1, 6, 5,
            2, 3, 7, 2, 7, 6,
            3, 0, 4, 3, 4, 7,
            4, 5, 8, 5, 6, 8,
            4, 8, 6,
            4, 6, 7
        };
        int capFace = CUBE_FACES;
        int topNeighbour = CUBE_FACES + 1;
        int corners = capFaces.length;
        double[] cornerU = new double[corners];
        double[] cornerV = new double[corners];
        for (int face = 0; face < capFaces.length / TRIANGLE_CORNERS; face++) {
            double shift = face == topNeighbour ? CAP_UV_SEAM_SHIFT : 0;
            for (int corner = 0; corner < TRIANGLE_CORNERS; corner++) {
                int slot = face * TRIANGLE_CORNERS + corner;
                Vector3f point = positions.at(capFaces[slot]);
                cornerU[slot] = point.x + shift;
                cornerV[slot] = point.y + shift;
            }
        }
        GeometryBundle input = GeometryBundle.ofMesh(new ArrayMesh(positions, null, capFaces, TRIANGLE_CORNERS))
                .withSlot(CornerUvField.SLOT, new CornerUvField(cornerU, cornerV));
        double beforeAspect = worstAspectRatio(input.mesh());
        assertTrue(beforeAspect > MAX_ASPECT_AFTER_CAP_FLIP * MAX_ASPECT_AFTER_CAP_FLIP,
                "fixture starts with an extreme obtuse cap sliver (face " + capFace + ")");

        MeshRepair repair = repair(input, 0, SCAN_HOLE_EDGES, 1);

        assertHalfEdgeBuildable(repair);
        assertEquals(0, repair.report.outputBoundaryEdgeCount, "flipping keeps the cube closed");
        double afterAspect = worstAspectRatio(repair.output.mesh());
        assertTrue(afterAspect < MAX_ASPECT_AFTER_CAP_FLIP,
                "the obtuse cap sliver flips into well-shaped triangles, got max AR=" + afterAspect);
        CornerUvField uv = (CornerUvField) repair.output.slots().get(CornerUvField.SLOT);
        for (int slot = 0; slot < uv.cornerU.length; slot++) {
            assertFalse(Double.isNaN(uv.cornerU[slot]) || Double.isNaN(uv.cornerV[slot]),
                    "UVs stay valid across the UV-seam cap flip");
        }
    }

    @Test
    void rawScanConePastHalfTurnIsClearedAndRefilled() {
        GridSoup soup = new GridSoup();
        soup.addCube();
        int columns = CUBE_GRID + 1;
        int spikeRow = CUBE_GRID / 2;
        int spikeCol = CUBE_GRID / 2;
        int spikeVertex = spikeRow * columns + spikeCol;
        Vector3f spikePoint = soup.positions.at(spikeVertex);
        soup.positions.set(spikeVertex, spikePoint.x, spikePoint.y, SPIKE_HEIGHT);

        MeshRepair repair = repair(soup.bundle(), WELD_EPSILON, SCAN_HOLE_EDGES, 1);

        assertHalfEdgeBuildable(repair);
        assertEquals(0, repair.report.outputBoundaryEdgeCount, "the cleared cone refills cleanly");
        assertTrue(repair.report.coneClearedFaceCount > 0, "the raw scan spike is detected and cleared");
        HalfEdgeMesh repaired = (HalfEdgeMesh) repair.output.mesh();
        int[] activeOf = new int[repaired.vertexIdBound()];
        PackedPoints points = repaired.packedPositions(activeOf);
        double[] angleSum = new double[repaired.vertexCount()];
        for (int activeFace = 0; activeFace < repaired.faceCount(); activeFace++) {
            int faceId = repaired.faceIdAt(activeFace);
            int a = activeOf[repaired.faceVertexAt(faceId, 0)];
            int b = activeOf[repaired.faceVertexAt(faceId, 1)];
            int c = activeOf[repaired.faceVertexAt(faceId, 2)];
            angleSum[a] += TriangleGeometry.cornerAngle(points, a, b, c);
            angleSum[b] += TriangleGeometry.cornerAngle(points, b, c, a);
            angleSum[c] += TriangleGeometry.cornerAngle(points, c, a, b);
        }
        for (int vertex = 0; vertex < angleSum.length; vertex++) {
            assertTrue(Math.abs(TAU - angleSum[vertex]) < Math.PI,
                    "vertex " + vertex + " stays under a half-turn defect, got " + Math.toDegrees(angleSum[vertex]));
        }
    }

    @Test
    void unfoldDoesNotOverClearCleanlyUnfoldedVertices() {
        GridSoup soup = new GridSoup();
        soup.addCube();
        int columns = CUBE_GRID + 1;
        int row = CUBE_GRID / 2;
        int col = CUBE_GRID / 2;
        int shiftedVertex = row * columns + col;
        float cellSize = 2f / CUBE_GRID;
        Vector3f shifted = soup.positions.at(shiftedVertex);
        soup.positions.set(shiftedVertex, shifted.x + cellSize * FOLD_OVERSHOOT, shifted.y, shifted.z);

        MeshRepair repair = new MeshRepair(soup.bundle());
        repair.weldEpsilon = WELD_EPSILON;
        repair.maxHoleEdges = SCAN_HOLE_EDGES;
        repair.minShellFaces = 1;
        repair.pruneExposed = false;
        repair.build();

        assertHalfEdgeBuildable(repair);
        assertEquals(0, repair.report.outputBoundaryEdgeCount, "unfolding leaves a closed surface");
        assertTrue(repair.report.foldedFaceCount > 0, "the pushed vertex folds its adjacent face");
        assertEquals(0, repair.report.stillFoldedFaceCount, "unfold straightens the fold in place");
        assertEquals(0, repair.report.foldClearedFaceCount,
                "cleanly unfolded vertices are not needlessly cleared and refilled");
    }

    private static double worstAspectRatio(MeshTopology mesh) {
        double worst = 0;
        PackedPoints points = new PackedPoints(mesh.vertexCount());
        int[] activeOf = new int[mesh.vertexIdBound()];
        for (int active = 0; active < mesh.vertexCount(); active++) {
            int vertexId = mesh.vertexIdAt(active);
            activeOf[vertexId] = active;
            points.set(active, mesh.vertexPosition(vertexId));
        }
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            int a = activeOf[mesh.faceVertexAt(faceId, 0)];
            int b = activeOf[mesh.faceVertexAt(faceId, 1)];
            int c = activeOf[mesh.faceVertexAt(faceId, 2)];
            double doubleArea = TriangleGeometry.cross(points, a, b, c).length();
            double longest = Math.sqrt(TriangleGeometry.longestEdgeSquared(points, a, b, c));
            double perimeter = Math.sqrt(points.distanceSquared(a, b))
                    + Math.sqrt(points.distanceSquared(b, c))
                    + Math.sqrt(points.distanceSquared(c, a));
            double ratio = doubleArea > 0 ? longest * perimeter / (2 * doubleArea) : Double.POSITIVE_INFINITY;
            worst = Math.max(worst, ratio);
        }
        return worst;
    }

    /**
     * Runs a repair with the three parameters the node exposes.
     *
     * @param input bundle to repair
     * @param weldEpsilon weld distance, zero to skip the weld
     * @param maxHoleEdges longest boundary loop to fill
     * @param minShellFaces debris threshold
     * @return the finished repair, carrying its report and output
     */
    private static MeshRepair repair(GeometryBundle input, double weldEpsilon, int maxHoleEdges,
            int minShellFaces) {
        MeshRepair repair = new MeshRepair(input);
        repair.weldEpsilon = weldEpsilon;
        repair.maxHoleEdges = maxHoleEdges;
        repair.minShellFaces = minShellFaces;
        repair.build();
        return repair;
    }

    /**
     * Asserts the repaired mesh is what the half-edge build accepts, which is the whole point of
     * the non-manifold split.
     *
     * @param repair a finished repair
     */
    private static void assertHalfEdgeBuildable(MeshRepair repair) {
        HalfEdgeMesh built = (HalfEdgeMesh) repair.output.mesh();
        assertEquals(repair.report.outputFaceCount, built.faceCount(),
                "every repaired face is accepted");
        assertEquals(repair.report.outputVertexCount, built.vertexCount(),
                "every repaired vertex is accepted");
    }

    /**
     * Asserts the repair cleared a tangle and left a closed half-edge surface with no edge of zero
     * length.
     *
     * @param repair a finished repair
     */
    private static void assertTangleClearedAndClosed(MeshRepair repair) {
        assertTrue(repair.report.tangleDeletedFaceCount > 0, "the faces round the tangle are cleared");
        assertHalfEdgeBuildable(repair);
        assertEquals(0, repair.report.outputBoundaryEdgeCount, "the surface is closed");
        HalfEdgeMesh repaired = (HalfEdgeMesh) repair.output.mesh();
        for (int activeEdge = 0; activeEdge < repaired.edgeCount(); activeEdge++) {
            assertTrue(repaired.edgeLength(repaired.edgeIdAt(activeEdge)) > 0, "every edge has length");
        }
    }

    /**
     * A gridded outward cube whose top's middle row, between two steps, is pressed straight down
     * onto the floor's matching vertices, which the weld then fuses.
     *
     * @param firstStep first pressed step along the top's middle row
     * @param lastStep  last pressed step, inclusive
     * @return the fixture bundle
     */
    private static GeometryBundle cubeWithTopPressedOntoTheFloor(int firstStep, int lastStep) {
        GridSoup soup = new GridSoup();
        soup.addCube();
        int columns = CUBE_GRID + 1;
        for (int step = firstStep; step <= lastStep; step++) {
            Vector3f pressed = soup.positions.at(step * columns + CUBE_GRID / 2);
            soup.positions.set(step * columns + CUBE_GRID / 2, pressed.x, pressed.y, -1);
        }
        return soup.bundle();
    }

    /**
     * An outward gridded cube whose top carries an inward-wound square, joined consistently to the
     * bottom by a sheet through the inside, as a scan's flipped patch reaches its skin elsewhere.
     *
     * @return the fixture bundle
     */
    private static GeometryBundle cubeWithReversedPatchAndBridge() {
        int side = CUBE_GRID + 1;
        int[] vertexOfLattice = new int[side * side * side];
        Arrays.fill(vertexOfLattice, -1);
        PackedPoints positions = new PackedPoints(vertexOfLattice.length + 2 * CUBE_GRID);
        int vertexCount = 0;
        int[] faces = new int[(CUBE_SIDES * CUBE_GRID + 2) * CUBE_GRID * 2 * TRIANGLE_CORNERS];
        int faceCount = 0;
        int[] lattice = new int[TRIANGLE_CORNERS];
        int[] cell = new int[QUAD_CORNERS];
        for (int axis = 0; axis < TRIANGLE_CORNERS; axis++) {
            for (int high = 0; high < 2; high++) {
                for (int across = 0; across < CUBE_GRID; across++) {
                    for (int along = 0; along < CUBE_GRID; along++) {
                        for (int corner = 0; corner < QUAD_CORNERS; corner++) {
                            lattice[axis] = high * CUBE_GRID;
                            lattice[(axis + 1) % TRIANGLE_CORNERS] = across
                                    + (corner == 1 || corner == 2 ? 1 : 0);
                            lattice[(axis + 2) % TRIANGLE_CORNERS] = along + (corner >= 2 ? 1 : 0);
                            int key = (lattice[0] * side + lattice[1]) * side + lattice[2];
                            if (vertexOfLattice[key] < 0) {
                                vertexOfLattice[key] = vertexCount;
                                positions.set(vertexCount++, -1 + 2f * lattice[0] / CUBE_GRID,
                                        -1 + 2f * lattice[1] / CUBE_GRID, -1 + 2f * lattice[2] / CUBE_GRID);
                            }
                            cell[corner] = vertexOfLattice[key];
                        }
                        boolean top = axis == 2 && high == 1;
                        boolean patch = top && across >= PATCH_FIRST
                                && across < PATCH_FIRST + PATCH_CELLS && along >= PATCH_FIRST
                                && along < PATCH_FIRST + PATCH_CELLS;
                        boolean sheetEnd = across == PATCH_FIRST + PATCH_CELLS && axis == 2
                                && (along == SHEET_ROW
                                        || high == 0 && along == SHEET_ROW + 1);
                        if ((high == 0) != patch) {
                            if (!sheetEnd) {
                                faceCount = appendFace(faces, faceCount, cell[0], cell[2], cell[1]);
                            }
                            faceCount = appendFace(faces, faceCount, cell[0], cell[3], cell[2]);
                        } else {
                            faceCount = appendFace(faces, faceCount, cell[0], cell[1], cell[2]);
                            if (!sheetEnd) {
                                faceCount = appendFace(faces, faceCount, cell[0], cell[2], cell[3]);
                            }
                        }
                    }
                }
            }
        }
        int[] railA = new int[CUBE_GRID + 1];
        int[] railB = new int[CUBE_GRID + 1];
        int sheetX = PATCH_FIRST + PATCH_CELLS;
        railA[0] = vertexOfLattice[(sheetX * side + SHEET_ROW) * side + CUBE_GRID];
        railB[0] = vertexOfLattice[(sheetX * side + SHEET_ROW + 1) * side + CUBE_GRID];
        railA[CUBE_GRID] = vertexOfLattice[((sheetX + 1) * side + SHEET_ROW) * side];
        railB[CUBE_GRID] = vertexOfLattice[((sheetX + 1) * side + SHEET_ROW + 1) * side];
        for (int step = 1; step < CUBE_GRID; step++) {
            for (int rail = 0; rail < 2; rail++) {
                positions.set(vertexCount, -1 + 2f * (sheetX + (float) step / CUBE_GRID) / CUBE_GRID,
                        -1 + 2f * (SHEET_ROW + rail) / CUBE_GRID, 1 - 2f * step / CUBE_GRID);
                if (rail == 0) {
                    railA[step] = vertexCount++;
                } else {
                    railB[step] = vertexCount++;
                }
            }
        }
        for (int step = 0; step < CUBE_GRID; step++) {
            faceCount = appendFace(faces, faceCount, railA[step], railB[step], railB[step + 1]);
            faceCount = appendFace(faces, faceCount, railA[step], railB[step + 1], railA[step + 1]);
        }
        int footC = vertexOfLattice[((sheetX + 1) * side + SHEET_ROW + 2) * side];
        faceCount = appendFace(faces, faceCount, railB[CUBE_GRID - 1], footC, railB[CUBE_GRID]);
        positions.resize(vertexCount);
        return GeometryBundle.ofMesh(new ArrayMesh(positions, null, Arrays.copyOf(faces,
                faceCount * TRIANGLE_CORNERS), TRIANGLE_CORNERS));
    }

    /**
     * An outward cube whose top pit opens into a chamber bulging out through the bottom, wound
     * consistently throughout, as IMG_4113's eyes fold through its head.
     *
     * @return the fixture bundle
     */
    private static GeometryBundle cubeWithChamberThroughTheBottom() {
        GridSoup soup = new GridSoup();
        soup.addCube(PIT_FIRST_CELL);
        float pit = PIT_HALF_WIDTH;
        float tubeHeight = 1 - CHAMBER_ROOF;
        soup.add(new float[] { pit, -pit, CHAMBER_ROOF }, new float[] { 0, 0, tubeHeight },
                new float[] { 0, 2 * pit, 0 }, TUBE_ROWS, 2, -1);
        soup.add(new float[] { -pit, -pit, CHAMBER_ROOF }, new float[] { 0, 2 * pit, 0 },
                new float[] { 0, 0, tubeHeight }, 2, TUBE_ROWS, -1);
        soup.add(new float[] { -pit, pit, CHAMBER_ROOF }, new float[] { 2 * pit, 0, 0 },
                new float[] { 0, 0, tubeHeight }, 2, TUBE_ROWS, -1);
        soup.add(new float[] { -pit, -pit, CHAMBER_ROOF }, new float[] { 0, 0, tubeHeight },
                new float[] { 2 * pit, 0, 0 }, TUBE_ROWS, 2, -1);
        float half = CHAMBER_HALF_WIDTH;
        float width = 2 * half;
        float height = CHAMBER_ROOF - CHAMBER_FLOOR;
        soup.add(new float[] { -half, -half, CHAMBER_ROOF }, new float[] { 0, width, 0 },
                new float[] { width, 0, 0 }, CHAMBER_CELLS, CHAMBER_CELLS,
                (CHAMBER_CELLS - 2) / 2);
        soup.add(new float[] { -half, -half, CHAMBER_FLOOR }, new float[] { width, 0, 0 },
                new float[] { 0, width, 0 }, CHAMBER_CELLS, CHAMBER_CELLS, -1);
        soup.add(new float[] { half, -half, CHAMBER_FLOOR }, new float[] { 0, 0, height },
                new float[] { 0, width, 0 }, CHAMBER_ROWS, CHAMBER_CELLS, -1);
        soup.add(new float[] { -half, -half, CHAMBER_FLOOR }, new float[] { 0, width, 0 },
                new float[] { 0, 0, height }, CHAMBER_CELLS, CHAMBER_ROWS, -1);
        soup.add(new float[] { -half, half, CHAMBER_FLOOR }, new float[] { width, 0, 0 },
                new float[] { 0, 0, height }, CHAMBER_CELLS, CHAMBER_ROWS, -1);
        soup.add(new float[] { -half, -half, CHAMBER_FLOOR }, new float[] { 0, 0, height },
                new float[] { width, 0, 0 }, CHAMBER_ROWS, CHAMBER_CELLS, -1);
        return soup.bundle();
    }

    /** Gridded parallelograms emitted as unwelded triangles, for fixtures the weld joins. */
    private static final class GridSoup {

        /** Vertices written. */
        private PackedPoints positions = new PackedPoints();

        /** Flat triangle index buffer. */
        private int[] faces = new int[0];

        /** Faces written. */
        private int faceCount;

        /**
         * Appends the six outward sides of the cube {@code [-1, 1]^3}, the top first, each a
         * {@link #CUBE_GRID} grid.
         *
         * @param topHoleFirstCells the top's two-by-two holes, as for {@link #add}
         */
        void addCube(int... topHoleFirstCells) {
            float[][][] sides = { { { -1, -1, 1 }, { 2, 0, 0 }, { 0, 2, 0 } },
                { { -1, -1, -1 }, { 0, 2, 0 }, { 2, 0, 0 } }, { { 1, -1, -1 }, { 0, 2, 0 }, { 0, 0, 2 } },
                { { -1, -1, -1 }, { 0, 0, 2 }, { 0, 2, 0 } }, { { -1, 1, -1 }, { 0, 0, 2 }, { 2, 0, 0 } },
                { { -1, -1, -1 }, { 2, 0, 0 }, { 0, 0, 2 } } };
            for (int side = 0; side < sides.length; side++) {
                add(sides[side][0], sides[side][1], sides[side][2], CUBE_GRID, CUBE_GRID,
                        side == 0 ? topHoleFirstCells : new int[0]);
            }
        }

        /**
         * Appends one gridded parallelogram wound along {@code along x across}, leaving out
         * two-by-two blocks of cells on its diagonal when asked.
         *
         * @param origin first corner
         * @param along first edge
         * @param across second edge
         * @param alongCells cells along the first edge
         * @param acrossCells cells along the second edge
         * @param holeFirstCells per skipped block its first cell on both edges; -1 or none for none
         */
        void add(float[] origin, float[] along, float[] across, int alongCells, int acrossCells,
                int... holeFirstCells) {
            int first = positions.size();
            int columns = acrossCells + 1;
            for (int step = 0; step <= alongCells; step++) {
                for (int cross = 0; cross <= acrossCells; cross++) {
                    positions.append(origin[0] + along[0] * step / alongCells + across[0] * cross / acrossCells,
                            origin[1] + along[1] * step / alongCells + across[1] * cross / acrossCells,
                            origin[2] + along[2] * step / alongCells + across[2] * cross / acrossCells);
                }
            }
            faces = Arrays.copyOf(faces,
                    (faceCount + alongCells * acrossCells * 2) * TRIANGLE_CORNERS);
            for (int step = 0; step < alongCells; step++) {
                for (int cross = 0; cross < acrossCells; cross++) {
                    int cellStep = step;
                    int cellCross = cross;
                    if (Arrays.stream(holeFirstCells).anyMatch(hole -> hole >= 0 && cellStep - hole >= 0
                            && cellStep - hole < 2 && cellCross - hole >= 0 && cellCross - hole < 2)) {
                        continue;
                    }
                    int corner = first + step * columns + cross;
                    faceCount = appendFace(faces, faceCount, corner, corner + columns,
                            corner + columns + 1);
                    faceCount = appendFace(faces, faceCount, corner, corner + columns + 1,
                            corner + 1);
                }
            }
        }

        /**
         * The soup written so far.
         *
         * @return a bundle over the unwelded triangles
         */
        GeometryBundle bundle() {
            return GeometryBundle.ofMesh(new ArrayMesh(positions.copy(), null, Arrays.copyOf(faces,
                    faceCount * TRIANGLE_CORNERS), TRIANGLE_CORNERS));
        }
    }

    /**
     * A unit cube of twelve outward triangles with one extra triangle glued to the bottom-front
     * edge, which gives that edge a third incident face.
     *
     * @return the fixture bundle
     */
    private static GeometryBundle cubeWithFin() {
        PackedPoints positions = new PackedPoints();
        for (int z = 0; z < 2; z++) {
            positions.append(0, 0, z);
            positions.append(1, 0, z);
            positions.append(1, 1, z);
            positions.append(0, 1, z);
        }
        positions.append(0.5f, -0.5f, -0.5f);
        int[] faces = {
            0, 3, 2, 0, 2, 1,
            4, 5, 6, 4, 6, 7,
            0, 1, 5, 0, 5, 4,
            3, 7, 6, 3, 6, 2,
            0, 4, 7, 0, 7, 3,
            1, 2, 6, 1, 6, 5,
            0, 1, 8,
        };
        return GeometryBundle.ofMesh(new ArrayMesh(positions, null, faces, TRIANGLE_CORNERS));
    }

    /**
     * A triangulated Mobius band: a closed ladder whose last rung swaps its two rails, so no
     * consistent winding exists.
     *
     * @return the fixture bundle
     */
    private static GeometryBundle mobiusStrip() {
        PackedPoints positions = new PackedPoints(MOBIUS_SEGMENTS * 2);
        for (int segment = 0; segment < MOBIUS_SEGMENTS; segment++) {
            double angle = TAU * segment / MOBIUS_SEGMENTS;
            double half = angle / 2;
            double outer = 1 + MOBIUS_HALF_WIDTH * Math.cos(half);
            double inner = 1 - MOBIUS_HALF_WIDTH * Math.cos(half);
            double height = MOBIUS_HALF_WIDTH * Math.sin(half);
            positions.set(segment * 2, (float) (outer * Math.cos(angle)), (float) (outer * Math.sin(angle)),
                    (float) height);
            positions.set(segment * 2 + 1, (float) (inner * Math.cos(angle)), (float) (inner * Math.sin(angle)),
                    (float) -height);
        }
        int[] faces = new int[MOBIUS_SEGMENTS * 2 * TRIANGLE_CORNERS];
        for (int segment = 0; segment < MOBIUS_SEGMENTS; segment++) {
            int railA = segment * 2;
            int railB = segment * 2 + 1;
            boolean last = segment == MOBIUS_SEGMENTS - 1;
            int nextA = last ? 1 : (segment + 1) * 2;
            int nextB = last ? 0 : (segment + 1) * 2 + 1;
            int slot = segment * 2 * TRIANGLE_CORNERS;
            faces[slot] = railA;
            faces[slot + 1] = railB;
            faces[slot + 2] = nextB;
            faces[slot + TRIANGLE_CORNERS] = railA;
            faces[slot + TRIANGLE_CORNERS + 1] = nextB;
            faces[slot + TRIANGLE_CORNERS + 2] = nextA;
        }
        return GeometryBundle.ofMesh(new ArrayMesh(positions, null, faces, TRIANGLE_CORNERS));
    }

    /**
     * An octahedron of eight faces with a smaller closed tetrahedron floating inside it.
     *
     * @return the fixture bundle
     */
    private static GeometryBundle sphereWithBubble() {
        PackedPoints positions = octahedronPositions(1);
        int[] sphereFaces = octahedronFaces();
        int sphereVertexCount = positions.size();
        PackedPoints bubblePositions = tetrahedronPositions(BUBBLE_RADIUS);
        for (int vertex = 0; vertex < bubblePositions.size(); vertex++) {
            positions.append(bubblePositions.at(vertex));
        }
        int[] bubbleFaces = tetrahedronFaces();
        int[] faces = Arrays.copyOf(sphereFaces, sphereFaces.length + bubbleFaces.length);
        for (int index = 0; index < bubbleFaces.length; index++) {
            faces[sphereFaces.length + index] = bubbleFaces[index] + sphereVertexCount;
        }
        return GeometryBundle.ofMesh(new ArrayMesh(positions, null, faces, TRIANGLE_CORNERS));
    }

    /**
     * The four corners of a regular tetrahedron at the given radius.
     *
     * @param radius distance of each vertex from the origin
     * @return the four corners
     */
    private static PackedPoints tetrahedronPositions(float radius) {
        float leg = (float) (radius / Math.sqrt(TRIANGLE_CORNERS));
        PackedPoints positions = new PackedPoints();
        positions.append(leg, leg, leg);
        positions.append(leg, -leg, -leg);
        positions.append(-leg, leg, -leg);
        positions.append(-leg, -leg, leg);
        return positions;
    }

    /**
     * The four outward-wound faces of a tetrahedron over {@link #tetrahedronPositions}.
     *
     * @return flat triangle index buffer
     */
    private static int[] tetrahedronFaces() {
        return new int[] { 0, 1, 2, 0, 2, 3, 0, 3, 1, 1, 3, 2 };
    }

    /**
     * The six axis vertices of an octahedron at the given radius.
     *
     * @param radius distance of each vertex from the origin
     * @return the six vertices
     */
    private static PackedPoints octahedronPositions(float radius) {
        PackedPoints positions = new PackedPoints();
        positions.append(radius, 0, 0);
        positions.append(-radius, 0, 0);
        positions.append(0, radius, 0);
        positions.append(0, -radius, 0);
        positions.append(0, 0, radius);
        positions.append(0, 0, -radius);
        return positions;
    }

    /**
     * The eight outward-wound faces of an octahedron over {@link #octahedronPositions}.
     *
     * @return flat triangle index buffer
     */
    private static int[] octahedronFaces() {
        return new int[] {
            0, 2, 4, 2, 1, 4, 1, 3, 4, 3, 0, 4,
            2, 0, 5, 1, 2, 5, 3, 1, 5, 0, 3, 5,
        };
    }

    /**
     * Appends one triangle to a flat index buffer.
     *
     * @param faces buffer to write into
     * @param faceCount faces already written
     * @param cornerA first corner
     * @param cornerB second corner
     * @param cornerC third corner
     * @return the new face count
     */
    private static int appendFace(int[] faces, int faceCount, int cornerA, int cornerB,
            int cornerC) {
        faces[faceCount * TRIANGLE_CORNERS] = cornerA;
        faces[faceCount * TRIANGLE_CORNERS + 1] = cornerB;
        faces[faceCount * TRIANGLE_CORNERS + 2] = cornerC;
        return faceCount + 1;
    }

    /**
     * A flat annulus whose inner rim is a six-edge hole and whose outer ring is three times as
     * dense, so the hole fill has a finer neighbourhood to match and the refinement has to insert.
     *
     * @return the fixture bundle
     */
    private static GeometryBundle annulusWithSixEdgeHole() {
        int outerCount = RIM_VERTICES * OUTER_PER_RIM;
        PackedPoints positions = new PackedPoints(RIM_VERTICES + outerCount);
        for (int rim = 0; rim < RIM_VERTICES; rim++) {
            double angle = TAU * rim / RIM_VERTICES;
            positions.set(rim, (float) (RIM_RADIUS * Math.cos(angle)), (float) (RIM_RADIUS * Math.sin(angle)), 0f);
        }
        for (int outer = 0; outer < outerCount; outer++) {
            double angle = TAU * outer / outerCount;
            positions.set(RIM_VERTICES + outer, (float) (OUTER_RADIUS * Math.cos(angle)),
                    (float) (OUTER_RADIUS * Math.sin(angle)), 0f);
        }
        int[] faces = new int[RIM_VERTICES * (OUTER_PER_RIM + 1) * TRIANGLE_CORNERS];
        int faceCount = 0;
        for (int rim = 0; rim < RIM_VERTICES; rim++) {
            int nextRim = (rim + 1) % RIM_VERTICES;
            for (int step = 0; step < OUTER_PER_RIM; step++) {
                int outer = RIM_VERTICES + (rim * OUTER_PER_RIM + step) % outerCount;
                int nextOuter = RIM_VERTICES + (rim * OUTER_PER_RIM + step + 1) % outerCount;
                faceCount = appendFace(faces, faceCount, rim, outer, nextOuter);
            }
            int lastOuter = RIM_VERTICES + (rim * OUTER_PER_RIM + OUTER_PER_RIM) % outerCount;
            faceCount = appendFace(faces, faceCount, rim, lastOuter, nextRim);
        }
        return GeometryBundle.ofMesh(new ArrayMesh(positions, null, faces, TRIANGLE_CORNERS));
    }
}
