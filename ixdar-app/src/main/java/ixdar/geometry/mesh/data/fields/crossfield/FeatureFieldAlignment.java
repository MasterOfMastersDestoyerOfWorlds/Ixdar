package ixdar.geometry.mesh.data.fields.crossfield;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.quadlayout.gridmap.IntegerGridMap;
import ixdar.numeric.graph.UnionFind;
import ixdar.numeric.sparse.DirectSolver;
import ixdar.numeric.sparse.matrix.NormalMatrix;
import ixdar.numeric.sparse.ordering.OrderingMethod;

/**
 * Turns a cross field until it runs exactly along every alignment edge in both faces and turns at
 * least a quarter between consecutive ones around a vertex, keeping its period jumps and cones.
 *
 * <p>
 * See also: BZK09 Section 5.2, MPZ14 supplement Section 3 conditions 2 and 4
 */
public final class FeatureFieldAlignment {

    private static final double FULL_TURN = 2.0 * Math.PI;

    private static final double QUARTER_TURN = FULL_TURN / IntegerGridMap.QUARTER_TURNS;

    private final CrossField field;

    private final HalfEdgeMesh mesh;

    /** Per active edge, the field arm its canonical half-edge runs along in that half-edge's face. */
    private final int[] arm;

    /** The half-edges of the alignment edges that have a face, both sides of an edge in turn. */
    private final int[] featureHalfEdges;

    /** Per feature half-edge, the active edge its sector starts at, counter-clockwise. */
    private final int[] sectorStart;

    /** Per feature half-edge, the active edge its sector ends at. */
    private final int[] sectorEnd;

    /** Quarter turns the field makes across each sector under the current arms. */
    private final int[] sectorTurn;

    private FeatureFieldAlignment(CrossField field) {
        this.field = field;
        this.mesh = field.mesh;
        this.arm = new int[field.edgeCount];
        int[] halfEdges = new int[2 * field.edgeCount];
        int count = 0;
        for (int activeEdge = 0; activeEdge < field.edgeCount; activeEdge++) {
            if (field.alignmentEdges.get(activeEdge)) {
                int canonical = mesh.edgeHalfEdge(mesh.edgeIdAt(activeEdge));
                for (int halfEdge : new int[] { canonical, mesh.halfEdgeTwin(canonical) }) {
                    if (mesh.halfEdgeFace(halfEdge) != MeshTopology.NONE) {
                        halfEdges[count++] = halfEdge;
                    }
                }
            }
        }
        this.featureHalfEdges = Arrays.copyOf(halfEdges, count);
        this.sectorStart = new int[count];
        this.sectorEnd = new int[count];
        this.sectorTurn = new int[count];
    }

    /**
     * Aligns a populated field to its alignment edges in place: an arm per edge, arms moved where a
     * sector is closed, then {@link CrossField#theta} re-solved with the feature faces fixed.
     *
     * @param field cross field with frames, transport, angles and period jumps set
     */
    public static void align(CrossField field) {
        if (field.hasAlignmentEdges()) {
            FeatureFieldAlignment alignment = new FeatureFieldAlignment(field);
            alignment.chooseNearestArms();
            alignment.measureSectors();
            alignment.moveConesOntoCorners();
            alignment.openClosedSectors();
            alignment.solveAngles();
        }
    }

    /** Gives every alignment edge the arm nearest to it over both its faces. */
    private void chooseNearestArms() {
        double[] nearest = new double[field.edgeCount];
        Arrays.fill(nearest, Double.NaN);
        for (int halfEdge : featureHalfEdges) {
            int edgeId = mesh.halfEdgeEdge(halfEdge);
            int activeEdge = field.edgeIdToActive[edgeId];
            double angle = angleToField(halfEdge) + (mesh.edgeHalfEdge(edgeId) == halfEdge ? 0.0
                    : (field.periodJump[activeEdge] + 2) * QUARTER_TURN);
            nearest[activeEdge] = Double.isNaN(nearest[activeEdge]) ? angle
                    : nearest[activeEdge] + Math.IEEEremainder(angle - nearest[activeEdge], FULL_TURN) / 2.0;
            arm[activeEdge] = (int) Math.round(nearest[activeEdge] / QUARTER_TURN);
        }
    }

    /**
     * Measures the field's turn over every sector between consecutive alignment edges around a
     * vertex, carrying the period jumps of the spokes crossed. A vertex with one such edge has one
     * sector, its whole cone, which no arm can change.
     */
    private void measureSectors() {
        for (int sector = 0; sector < featureHalfEdges.length; sector++) {
            int spoke = featureHalfEdges[sector];
            int startArm = armOf(spoke);
            double angle = angleToField(spoke);
            int branch = 0;
            int crossed;
            do {
                int incoming = mesh.halfEdgePrev(spoke);
                angle += mesh.cornerAngle(spoke);
                int crossedEdgeId = mesh.halfEdgeEdge(incoming);
                crossed = field.edgeIdToActive[crossedEdgeId];
                if (mesh.isBoundaryEdge(crossedEdgeId)) {
                    branch += 2;
                    spoke = incoming;
                } else {
                    branch += mesh.edgeHalfEdge(crossedEdgeId) == incoming ? field.periodJump[crossed]
                            : -field.periodJump[crossed];
                    spoke = mesh.halfEdgeTwin(incoming);
                }
                double across = angleToField(spoke) + branch * QUARTER_TURN;
                int turns = (int) Math.round((angle - across) / FULL_TURN);
                branch += IntegerGridMap.QUARTER_TURNS * turns;
                angle = across + turns * FULL_TURN;
            } while (!field.alignmentEdges.get(crossed));
            sectorStart[sector] = field.edgeIdToActive[mesh.halfEdgeEdge(featureHalfEdges[sector])];
            sectorEnd[sector] = crossed;
            sectorTurn[sector] = armOf(spoke) + branch - startArm;
        }
    }

    /**
     * Moves a cone beside a crease corner onto it, by the period jump of the spoke between them,
     * where that brings the sector holding the cone nearer its own angle.
     *
     * <p>
     * See also: BZK09 Section 3, where cones are mesh vertices
     */
    private void moveConesOntoCorners() {
        int[] indexData = field.singularityIndex4.data();
        int[] activeVertexById = new int[mesh.vertexIdBound()];
        for (int activeVertex = 0; activeVertex < indexData.length; activeVertex++) {
            activeVertexById[mesh.vertexIdAt(activeVertex)] = activeVertex;
        }
        for (int sector = 0; sector < featureHalfEdges.length; sector++) {
            int corner = activeVertexById[mesh.halfEdgeVertex(featureHalfEdges[sector])];
            double angle = mesh.cornerAngle(featureHalfEdges[sector]);
            List<Integer> spokes = new ArrayList<>();
            int incoming = mesh.halfEdgePrev(featureHalfEdges[sector]);
            while (!field.alignmentEdges.get(field.edgeIdToActive[mesh.halfEdgeEdge(incoming)])) {
                int spoke = mesh.halfEdgeTwin(incoming);
                spokes.add(spoke);
                angle += mesh.cornerAngle(spoke);
                incoming = mesh.halfEdgePrev(spoke);
            }
            int ownTurn = Math.max(1, (int) Math.round(angle / QUARTER_TURN));
            for (int spoke : spokes) {
                int cone = activeVertexById[mesh.halfEdgeEndVertex(spoke)];
                int excess = sectorTurn[sector] - ownTurn;
                if (indexData[cone] == 0 || indexData[cone] * excess < indexData[cone] * indexData[cone]) {
                    continue;
                }
                int edgeId = mesh.halfEdgeEdge(spoke);
                field.periodJump[field.edgeIdToActive[edgeId]] += mesh.edgeHalfEdge(edgeId) == spoke
                        ? indexData[cone]
                        : -indexData[cone];
                sectorTurn[sector] -= indexData[cone];
                indexData[corner] += indexData[cone];
                indexData[cone] = 0;
            }
        }
    }

    /**
     * Opens every closed sector a quarter at a time by raising its end or lowering its start,
     * whichever adds less squared angle along the edges, moving along the edges that keep other
     * sectors open. One that neither side can open stays closed.
     */
    private void openClosedSectors() {
        for (int sector = 0; sector < sectorTurn.length; sector++) {
            boolean movable = true;
            while (sectorTurn[sector] < 1 && movable) {
                movable = false;
                int bestStep = 0;
                double bestCost = Double.POSITIVE_INFINITY;
                boolean[] bestMoving = new boolean[field.edgeCount];
                for (int step = -1; step <= 1; step += 2) {
                    int[] leading = step > 0 ? sectorStart : sectorEnd;
                    int[] following = step > 0 ? sectorEnd : sectorStart;
                    boolean[] moving = new boolean[field.edgeCount];
                    moving[following[sector]] = true;
                    boolean grew = true;
                    while (grew) {
                        grew = false;
                        for (int other = 0; other < sectorTurn.length; other++) {
                            if (sectorTurn[other] <= 1 && moving[leading[other]] && !moving[following[other]]) {
                                moving[following[other]] = true;
                                grew = true;
                            }
                        }
                    }
                    double cost = 0.0;
                    for (int halfEdge : featureHalfEdges) {
                        int edgeId = mesh.halfEdgeEdge(halfEdge);
                        if (moving[field.edgeIdToActive[edgeId]]) {
                            double turn = angleToField(halfEdge) - armOf(halfEdge) * QUARTER_TURN;
                            double moved = turn - step * QUARTER_TURN;
                            cost += mesh.edgeLength(edgeId) * (moved * moved - turn * turn);
                        }
                    }
                    if (!moving[leading[sector]] && cost < bestCost) {
                        movable = true;
                        bestStep = step;
                        bestCost = cost;
                        bestMoving = moving;
                    }
                }
                for (int other = 0; other < sectorTurn.length; other++) {
                    sectorTurn[other] += (bestMoving[sectorEnd[other]] ? bestStep : 0)
                            - (bestMoving[sectorStart[other]] ? bestStep : 0);
                }
                for (int activeEdge = 0; activeEdge < arm.length; activeEdge++) {
                    arm[activeEdge] += bestMoving[activeEdge] ? bestStep : 0;
                }
            }
        }
    }

    /**
     * Fixes each feature face's turn onto its edge's arm and spreads the turns over the rest with
     * BZK09 Equation 1 at the field's own period jumps. A shell without alignment edges stays put.
     */
    private void solveAngles() {
        double[] turn = new double[field.faceCount];
        boolean[] fixed = new boolean[field.faceCount];
        for (int halfEdge : featureHalfEdges) {
            int activeFace = field.faceIdToActive[mesh.halfEdgeFace(halfEdge)];
            if (!fixed[activeFace]) {
                fixed[activeFace] = true;
                turn[activeFace] = angleToField(halfEdge) - armOf(halfEdge) * QUARTER_TURN;
            }
        }
        int[] rowFaceA = new int[field.interiorRowCount];
        int[] rowFaceB = new int[field.interiorRowCount];
        int[] shell = UnionFind.singletons(field.faceCount);
        int rows = 0;
        for (int activeEdge = 0; activeEdge < field.edgeCount; activeEdge++) {
            int edgeId = mesh.edgeIdAt(activeEdge);
            if (!mesh.isBoundaryEdge(edgeId)) {
                int halfEdge = mesh.edgeHalfEdge(edgeId);
                rowFaceA[rows] = field.faceIdToActive[mesh.halfEdgeFace(halfEdge)];
                rowFaceB[rows] = field.faceIdToActive[mesh.halfEdgeFace(mesh.halfEdgeTwin(halfEdge))];
                UnionFind.union(shell, rowFaceA[rows], rowFaceB[rows]);
                rows++;
            }
        }
        boolean[] shellAligned = new boolean[field.faceCount];
        for (int activeFace = 0; activeFace < field.faceCount; activeFace++) {
            shellAligned[UnionFind.find(shell, activeFace)] |= fixed[activeFace];
        }
        boolean anyFree = false;
        for (int activeFace = 0; activeFace < field.faceCount; activeFace++) {
            fixed[activeFace] |= !shellAligned[UnionFind.find(shell, activeFace)];
            anyFree |= !fixed[activeFace];
        }
        if (anyFree) {
            turn = DirectSolver.solve(new NormalMatrix(field.faceCount, rows, rowFaceA, rowFaceB,
                    new double[rows]), turn, fixed, OrderingMethod.AMD);
        }
        for (int activeFace = 0; activeFace < field.faceCount; activeFace++) {
            field.theta[activeFace] += (float) turn[activeFace];
        }
    }

    /**
     * An alignment edge's arm as the half-edge's own face counts it, lifted to its own angle.
     *
     * @param halfEdge half-edge of an alignment edge
     * @return the arm, in quarter turns from the face's field direction
     */
    private int armOf(int halfEdge) {
        int edgeId = mesh.halfEdgeEdge(halfEdge);
        int activeEdge = field.edgeIdToActive[edgeId];
        int own = mesh.edgeHalfEdge(edgeId) == halfEdge ? arm[activeEdge]
                : arm[activeEdge] - field.periodJump[activeEdge] - 2;
        return own + IntegerGridMap.QUARTER_TURNS
                * (int) Math.round((angleToField(halfEdge) - own * QUARTER_TURN) / FULL_TURN);
    }

    /**
     * The angle of a half-edge in its own face, measured from that face's field direction.
     *
     * @param halfEdge half-edge with a face
     * @return angle in radians
     */
    private double angleToField(int halfEdge) {
        int activeFace = field.faceIdToActive[mesh.halfEdgeFace(halfEdge)];
        Vector3f along = mesh.vertexPosition(mesh.halfEdgeEndVertex(halfEdge), new Vector3f())
                .sub(mesh.vertexPosition(mesh.halfEdgeVertex(halfEdge), new Vector3f()));
        return Math.atan2(along.dot(field.faceY[activeFace]), along.dot(field.faceX[activeFace]))
                - field.theta[activeFace];
    }
}
