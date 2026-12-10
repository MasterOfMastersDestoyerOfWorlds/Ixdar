package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.paths.query.NearestVertex;
import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;

/**
 * Pushes out of a surface the cloth between its vertices: surface points through cloth triangles and
 * cloth edges cutting surface triangles (the point-triangle and edge-triangle pairs of Bridson,
 * Fedkiw and Anderson 2002, "Robust treatment of collisions, contact and friction for cloth
 * animation").
 */
public final class ClothTriangleCollision {

    private static final float HALF = 0.5f;

    private static final float MIN_SPREAD = 1e-12f;

    private static final float MIN_ALIGNMENT = 0.5f;

    /** Per cloth point, whether a resolve moved it since the caller last cleared the flag. */
    public final boolean[] pushed;
    /**
     * Per cloth point, whether it moved since the triangles and edges it belongs to were last tested;
     * a test of an untouched triangle would repeat its last answer, so it is skipped.
     */
    public final boolean[] moved;
    /** Per cloth point, its signed distance to the surface, written by the caller. */
    public final float[] bodyDistance;
    /** Per cloth point, the outward surface normal nearest it, written by the caller. */
    public final PackedPoints bodySide;
    /** Lifts done since the caller last zeroed it. */
    public int lifts;
    private final boolean[] movedThisPass;
    private final TriangleBvh bodyTree;
    private final PackedPoints triangleNormals;
    private final int[] bodyStack;
    private final PackedPoints cloth;
    private final int[] triangles;
    private final int[] edgeStart;
    private final int[] edgeEnd;
    private final boolean[] pinned;
    private final float offset;
    private final NearestVertex bodyPoints;
    private final PackedPoints bodyNormals;
    private final int[] touched = new int[3];
    private final float[] weight = new float[3];
    private final int[] cellLow = new int[3];
    private final int[] cellHigh = new int[3];
    private final Vector3f cornerA = new Vector3f();
    private final Vector3f cornerB = new Vector3f();
    private final Vector3f cornerC = new Vector3f();
    private final Vector3f bodyPoint = new Vector3f();
    private final Vector3f bodyNormal = new Vector3f();
    private final Vector3f clothNormal = new Vector3f();
    private final Vector3f scratch = new Vector3f();
    private final Vector3f edgeStartAt = new Vector3f();
    private final Vector3f edgeEndAt = new Vector3f();
    private final Vector3f edgeDirection = new Vector3f();
    private final Vector3f rayOrigin = new Vector3f();
    private int touchedCount;

    /**
     * Prepares the collision of one cloth against one surface.
     *
     * @param body            the surface the cloth may not enter, wound outward
     * @param bodyTree        a tree over the surface's triangles, as {@link TriangleBvh#over} builds it
     * @param triangleNormals the unit normal of each tree triangle
     * @param vertexNormals   the unit normal of each surface vertex, by vertex id
     * @param cloth           the cloth's points, read live as they move
     * @param triangles       three cloth point indices per triangle
     * @param edgeStart       first point of each cloth edge
     * @param edgeEnd         second point of each cloth edge
     * @param pinned          per cloth point, whether it must not move
     * @param offset          clearance kept from the surface
     */
    public ClothTriangleCollision(MeshTopology body, TriangleBvh bodyTree, PackedPoints triangleNormals,
            PackedPoints vertexNormals, PackedPoints cloth, int[] triangles, int[] edgeStart, int[] edgeEnd,
            boolean[] pinned, float offset) {
        this.bodyTree = bodyTree;
        this.triangleNormals = triangleNormals;
        this.bodyStack = new int[Math.max(1, bodyTree.nodeCount)];
        this.cloth = cloth;
        this.triangles = triangles;
        this.edgeStart = edgeStart;
        this.edgeEnd = edgeEnd;
        this.pinned = pinned;
        this.pushed = new boolean[pinned.length];
        this.moved = new boolean[pinned.length];
        this.movedThisPass = new boolean[pinned.length];
        this.bodyDistance = new float[pinned.length];
        this.bodySide = new PackedPoints(pinned.length);
        this.offset = offset;
        this.bodyPoints = NearestVertex.over(body);
        this.bodyNormals = new PackedPoints(bodyPoints.entryVertexId.length);
        for (int slot = 0; slot < bodyNormals.size(); slot++) {
            bodyNormals.set(slot, vertexNormals.get(bodyPoints.entryVertexId[slot], bodyNormal));
        }
    }

    /**
     * Lifts the cloth where a cloth edge passes through a surface triangle, so the edge clears the
     * surface at the crossing. Every crossing counts: the segment is cast again from each one.
     */
    public void resolveEdges() {
        for (int edge = 0; edge < edgeStart.length; edge++) {
            int start = edgeStart[edge];
            int end = edgeEnd[edge];
            if (pinned[start] && pinned[end] || !moved[start] && !moved[end]) {
                continue;
            }
            cloth.get(start, edgeStartAt);
            cloth.get(end, edgeEndAt);
            if (Math.min(bodyDistance[start], bodyDistance[end]) > HALF * edgeStartAt.distance(edgeEndAt) + offset) {
                continue;
            }
            edgeEndAt.sub(edgeStartAt, edgeDirection);
            float along = 0f;
            rayOrigin.set(edgeStartAt);
            for (int hit = bodyTree.nearestHit(rayOrigin, edgeDirection, 1.0 - along, bodyStack); hit >= 0;
                    hit = bodyTree.nearestHit(rayOrigin, edgeDirection, 1.0 - along, bodyStack)) {
                along += (float) bodyTree.hitParameter;
                rayOrigin.set(edgeStartAt).fma(along, edgeDirection);
                triangleNormals.get(hit, bodyNormal);
                touched[0] = start;
                touched[1] = end;
                weight[0] = 1f - along;
                weight[1] = along;
                touchedCount = 2;
                lift(bodyNormal, offset);
            }
        }
    }

    /**
     * Lifts every cloth triangle that a surface point has come through: a point whose projection lies
     * inside the triangle and on its outer side, or less than the clearance below it. A triangle's
     * outer side is the way the surface faces at its corners.
     */
    public void resolvePoints() {
        for (int triangle = 0; triangle < triangles.length; triangle += 3) {
            if (!moved[triangles[triangle]] && !moved[triangles[triangle + 1]] && !moved[triangles[triangle + 2]]) {
                continue;
            }
            cloth.get(triangles[triangle], cornerA);
            cloth.get(triangles[triangle + 1], cornerB);
            cloth.get(triangles[triangle + 2], cornerC);
            float longest = (float) Math.sqrt(Math.max(cornerA.distanceSquared(cornerB),
                    Math.max(cornerB.distanceSquared(cornerC), cornerC.distanceSquared(cornerA))));
            if (Math.min(bodyDistance[triangles[triangle]], Math.min(bodyDistance[triangles[triangle + 1]],
                    bodyDistance[triangles[triangle + 2]])) > longest) {
                continue;
            }
            float reach = HALF * longest + offset;
            boolean reachesGrid = true;
            for (int axis = 0; axis < cellLow.length; axis++) {
                float lowest = Math.min(cornerA.get(axis), Math.min(cornerB.get(axis), cornerC.get(axis)));
                float highest = Math.max(cornerA.get(axis), Math.max(cornerB.get(axis), cornerC.get(axis)));
                cellLow[axis] = Math.max(0,
                        (int) Math.floor((lowest - reach - bodyPoints.origin.get(axis)) / bodyPoints.cellSize));
                cellHigh[axis] = Math.min(bodyPoints.cellsPerAxis[axis] - 1,
                        (int) Math.floor((highest + reach - bodyPoints.origin.get(axis)) / bodyPoints.cellSize));
                reachesGrid &= cellLow[axis] <= cellHigh[axis];
            }
            if (!reachesGrid) {
                continue;
            }
            cornerB.sub(cornerA, edgeStartAt).cross(cornerC.sub(cornerA, edgeEndAt), clothNormal).normalize();
            bodySide.get(triangles[triangle], bodyNormal).add(bodySide.get(triangles[triangle + 1], scratch))
                    .add(bodySide.get(triangles[triangle + 2], scratch));
            float outer = Math.signum(clothNormal.dot(bodyNormal));
            clothNormal.mul(outer);
            for (int cellX = cellLow[0]; cellX <= cellHigh[0]; cellX++) {
                for (int cellY = cellLow[1]; cellY <= cellHigh[1]; cellY++) {
                    int row = (cellX * bodyPoints.cellsPerAxis[1] + cellY) * bodyPoints.cellsPerAxis[2];
                    for (int slot = bodyPoints.cellStart[row + cellLow[2]];
                            slot < bodyPoints.cellStart[row + cellHigh[2] + 1]; slot++) {
                        bodyPoints.entryPositions.get(slot, bodyPoint);
                        float height = bodyPoint.sub(cornerA, scratch).dot(clothNormal);
                        if (height <= -HALF * offset || height > reach) {
                            continue;
                        }
                        bodyNormals.get(slot, bodyNormal);
                        if (clothNormal.dot(bodyNormal) < MIN_ALIGNMENT
                                || !TriangleGeometry.barycentric(cornerA, cornerB, cornerC, bodyPoint, weight)
                                || Math.min(weight[0], Math.min(weight[1], weight[2])) < 0f) {
                            continue;
                        }
                        System.arraycopy(triangles, triangle, touched, 0, touched.length);
                        touchedCount = touched.length;
                        lift(clothNormal, height + offset);
                        cloth.get(triangles[triangle], cornerA);
                        cloth.get(triangles[triangle + 1], cornerB);
                        cloth.get(triangles[triangle + 2], cornerC);
                        cornerB.sub(cornerA, edgeStartAt).cross(cornerC.sub(cornerA, edgeEndAt), clothNormal)
                                .normalize().mul(outer);
                    }
                }
            }
        }
        System.arraycopy(movedThisPass, 0, moved, 0, moved.length);
        Arrays.fill(movedThisPass, false);
    }

    /** Marks every point moved, as after the solver's step, so the next resolve tests everything. */
    public void markAllMoved() {
        Arrays.fill(moved, true);
    }

    /**
     * Moves the touched points along a direction so that the weighted mix of them rises by
     * {@code amount}, pinned points keeping their place and no point moving farther than
     * {@code amount} (a point mostly held by pinned neighbours gives only part of the lift).
     */
    private void lift(Vector3f direction, float amount) {
        float spread = 0f;
        float heaviest = 0f;
        float freeShare = 0f;
        for (int corner = 0; corner < touchedCount; corner++) {
            spread += pinned[touched[corner]] ? 0f : weight[corner] * weight[corner];
            heaviest = pinned[touched[corner]] ? heaviest : Math.max(heaviest, weight[corner]);
            freeShare += pinned[touched[corner]] ? 0f : weight[corner];
        }
        if (spread < MIN_SPREAD || freeShare < HALF) {
            return;
        }
        lifts++;
        for (int corner = 0; corner < touchedCount; corner++) {
            if (!pinned[touched[corner]]) {
                pushed[touched[corner]] = true;
                moved[touched[corner]] = true;
                movedThisPass[touched[corner]] = true;
                cloth.add(touched[corner], direction, weight[corner] * amount /Math.max(spread, heaviest));
            }
        }
    }
}
