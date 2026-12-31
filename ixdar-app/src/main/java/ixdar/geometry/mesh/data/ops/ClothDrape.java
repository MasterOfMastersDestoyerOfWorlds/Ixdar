package ixdar.geometry.mesh.data.ops;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Intersectionf;
import org.joml.Vector3f;

import ixdar.geometry.mesh.data.analysis.segmentation.SemanticPatchDecomposer;
import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;
import ixdar.numeric.graph.Dijkstra;
import ixdar.numeric.graph.ShortestPathForest;
import ixdar.numeric.graph.UnionFind;

/**
 * A one-off position-based settle of a sheet (Muller et al. 2007): gravity, then edge, diagonal
 * and bending lengths, the body's surface and self separation, allocating nothing per frame.
 */
public final class ClothDrape {

    private static final float SECONDS_PER_FRAME = 1f / 30f;

    private static final float MIN_PAIR_LENGTH = 1e-9f;

    private static final float MAX_STEP_PER_SEPARATION = 0.4f;

    private static final int FINAL_SEPARATION_PASSES = 12;

    private static final int RELATED_RINGS = 2;

    private static final float REST_EXEMPT_FACTOR = 1.5f;

    private static final int TRIANGLE_PASSES = 2;

    private static final int FINAL_TRIANGLE_PASSES = 32;

    private static final int[] FEATURE_FIRST_CORNER = {0, 1, 2, 0, 1, 2};

    private static final int[] FEATURE_SECOND_CORNER = {-1, -1, -1, 1, 2, 0};

    private static final Vector3f WINDING_AXIS = new Vector3f(0f, 1f, 0f);

    /** Settings of one settle; {@code triangleCollision} also keeps the cloth between its vertices out of the body. */
    public record Settings(float gravity, int frames, int iterations, float stretch, float bend, float offset,
            float friction, float damping, float selfDistance, boolean triangleCollision) {
    }

    private final PackedPoints positions;
    private final int[] pairA;
    private final int[] pairB;
    private final float[] restLength;
    private final int stretchPairs;
    private final int stitchStart;
    private final int edgeCount;
    private final int[] triangleCorners;
    private final int[][] related;
    private ClothTriangleCollision triangles;
    private TriangleBvh bodyTree;
    private PackedPoints bodyTriangleNormals;
    private PackedPoints bodyVertexNormals;
    private int[] bodyStack;
    private final Vector3f cornerNormal = new Vector3f();
    private final Vector3f difference = new Vector3f();
    private final Vector3f point = new Vector3f();
    private final Vector3f before = new Vector3f();
    private final Vector3f closest = new Vector3f();
    private final Vector3f normal = new Vector3f();

    private ClothDrape(MeshTopology sheet, float selfDistance, int[][] seams) {
        this.positions = sheet.packedPositions(null);
        int count = positions.size();
        int[] activeOfId = sheet.activeIndexById();
        List<int[]> faceTriangles = new ArrayList<>();
        List<int[]> bends = new ArrayList<>();
        Map<Long, Integer> oppositeOfEdge = new HashMap<>();
        List<int[]> pairs = SeamPairs.edgeEnds(sheet);
        edgeCount = pairs.size();
        for (int activeFace = 0; activeFace < sheet.faceCount(); activeFace++) {
            int faceId = sheet.faceIdAt(activeFace);
            int corners = sheet.faceVertexCount(faceId);
            for (int first = 0; first < corners; first++) {
                int last = first == 0 ? corners - 1 : corners;
                for (int second = first + 2; second < last; second++) {
                    pairs.add(new int[] {activeOfId[sheet.faceVertexAt(faceId, first)],
                        activeOfId[sheet.faceVertexAt(faceId, second)]});
                }
            }
            for (int corner = 2; corner < corners; corner++) {
                int[] triangle = {activeOfId[sheet.faceVertexAt(faceId, 0)],
                    activeOfId[sheet.faceVertexAt(faceId, corner - 1)], activeOfId[sheet.faceVertexAt(faceId, corner)]};
                faceTriangles.add(triangle);
                for (int side = 0; side < triangle.length; side++) {
                    int from = triangle[side];
                    int to = triangle[(side + 1) % triangle.length];
                    long key = (long) Math.min(from, to) << Integer.SIZE | Math.max(from, to);
                    Integer other = oppositeOfEdge.remove(key);
                    if (other == null) {
                        oppositeOfEdge.put(key, triangle[(side + 2) % triangle.length]);
                    } else {
                        bends.add(new int[] {other, triangle[(side + 2) % triangle.length]});
                    }
                }
            }
        }
        triangleCorners = new int[faceTriangles.size() * 3];
        for (int triangle = 0; triangle < faceTriangles.size(); triangle++) {
            System.arraycopy(faceTriangles.get(triangle), 0, triangleCorners, triangle * 3, 3);
        }
        stretchPairs = pairs.size();
        List<int[]> linked = new ArrayList<>(pairs);
        linked.addAll(Arrays.asList(seams));
        related = relatedPoints(linked, count, selfDistance);
        pairs.addAll(bends);
        stitchStart = pairs.size();
        pairs.addAll(Arrays.asList(seams));
        pairA = new int[pairs.size()];
        pairB = new int[pairs.size()];
        restLength = new float[pairs.size()];
        for (int pair = 0; pair < pairs.size(); pair++) {
            pairA[pair] = pairs.get(pair)[0];
            pairB[pair] = pairs.get(pair)[1];
            restLength[pair] = (float) Math.sqrt(positions.difference(pairA[pair], pairB[pair], difference));
        }
    }

    /**
     * Per point, the points separation leaves alone: itself, those within {@link #RELATED_RINGS}
     * links, and those already nearer than the separation distance at rest (a pleat's facing folds).
     */
    private int[][] relatedPoints(List<int[]> pairs, int count, float selfDistance) {
        int[] degree = new int[count];
        for (int[] pair : pairs) {
            degree[pair[0]]++;
            degree[pair[1]]++;
        }
        int[][] linked = new int[count][];
        for (int vertex = 0; vertex < count; vertex++) {
            linked[vertex] = new int[degree[vertex]];
        }
        Arrays.fill(degree, 0);
        for (int[] pair : pairs) {
            linked[pair[0]][degree[pair[0]]++] = pair[1];
            linked[pair[1]][degree[pair[1]]++] = pair[0];
        }
        int[][] restNear = selfDistance > 0f
                ? new ParticleSeparation(count).within(positions, selfDistance * REST_EXEMPT_FACTOR)
                : new int[count][0];
        int[][] result = new int[count][];
        int[] seenBy = new int[count];
        Arrays.fill(seenBy, -1);
        int[] reached = new int[count];
        for (int vertex = 0; vertex < count; vertex++) {
            int size = 0;
            reached[size++] = vertex;
            seenBy[vertex] = vertex;
            int frontierStart = 0;
            for (int ring = 0; ring < RELATED_RINGS; ring++) {
                int frontierEnd = size;
                for (int index = frontierStart; index < frontierEnd; index++) {
                    for (int neighbor : linked[reached[index]]) {
                        if (seenBy[neighbor] != vertex) {
                            seenBy[neighbor] = vertex;
                            reached[size++] = neighbor;
                        }
                    }
                }
                frontierStart = frontierEnd;
            }
            for (int near : restNear[vertex]) {
                if (seenBy[near] != vertex) {
                    seenBy[near] = vertex;
                    reached[size++] = near;
                }
            }
            result[vertex] = Arrays.copyOf(reached, size);
            Arrays.sort(result[vertex]);
        }
        return result;
    }

    /**
     * Lets a sheet fall and settle. A gathered seam shares endpoints across stitches, so its
     * connected vertices settle at one mean position. Pinned vertices alone set that mean
     * when present and remain fixed.
     *
     * @param sheet    the sheet at rest; its edge lengths are the lengths to keep
     * @param pinned   per active vertex, whether it stays where it is
     * @param body     the closed surface, wound outward, the sheet may not enter, or null for none
     * @param settings gravity, frame and iteration counts and the stiffnesses
     * @param seams    pairs of active vertices stitched to zero distance, as {@link SeamPairs} returns them
     * @return the settled position of every active vertex
     */
    public static PackedPoints settle(MeshTopology sheet, boolean[] pinned, MeshTopology body,
            Settings settings, int[][] seams) {
        ClothDrape solver = new ClothDrape(sheet, settings.selfDistance, seams);
        if (body != null) {
            solver.attachBody(body);
        }
        PackedPoints positions = solver.positions;
        int count = positions.size();
        int[] anchor = new int[count];
        float[] anchorLength = new float[count];
        solver.tether(sheet, pinned, anchor, anchorLength);
        if (body != null && settings.triangleCollision) {
            solver.triangles = new ClothTriangleCollision(body, solver.bodyTree,
                    solver.bodyTriangleNormals, solver.bodyVertexNormals, positions, solver.triangleCorners, Arrays.copyOf(solver.pairA, solver.edgeCount),
                    Arrays.copyOf(solver.pairB, solver.edgeCount), pinned, settings.offset);
        }
        PackedPoints velocity = new PackedPoints(count);
        PackedPoints previous = positions.copy();
        ParticleSeparation separation = new ParticleSeparation(count);
        Vector3f point = solver.point;
        Vector3f before = solver.before;
        float fall = settings.gravity * SECONDS_PER_FRAME * SECONDS_PER_FRAME;
        float keep = 1f - settings.damping;
        float stepLimit = settings.selfDistance * MAX_STEP_PER_SEPARATION;
        for (int frame = 0; frame < settings.frames; frame++) {
            previous.copyFrom(positions);
            for (int vertex = 0; vertex < count; vertex++) {
                if (!pinned[vertex]) {
                    positions.add(vertex, velocity.get(vertex, point), keep);
                    positions.set(vertex, 1, positions.get(vertex, 1) - fall);
                }
            }
            for (int iteration = 0; iteration < settings.iterations; iteration++) {
                solver.satisfyPairs(pinned, settings);
                for (int vertex = 0; vertex < count; vertex++) {
                    float length = anchor[vertex] < 0 ? 0f
                            : (float) Math.sqrt(positions.difference(anchor[vertex], vertex, solver.difference));
                    if (length > anchorLength[vertex]) {
                        positions.add(vertex, solver.difference, (anchorLength[vertex] - length) / length);
                    }
                }
            }
            if (settings.selfDistance > 0f) {
                separation.push(positions, solver.related, pinned, settings.selfDistance);
            }
            solver.collide(pinned, previous, settings, TRIANGLE_PASSES);
            for (int vertex = 0; vertex < count; vertex++) {
                positions.get(vertex, point).sub(previous.get(vertex, before));
                float length = point.length();
                float scale = settings.selfDistance > 0f && length > stepLimit ? stepLimit / length : 1f;
                velocity.set(vertex, point.mul(scale));
            }
        }
        for (int pass = 0; pass < FINAL_SEPARATION_PASSES && settings.selfDistance > 0f; pass++) {
            separation.push(positions, solver.related, pinned, settings.selfDistance);
            previous.copyFrom(positions);
            solver.collide(pinned, previous, settings, TRIANGLE_PASSES);
        }
        previous.copyFrom(positions);
        solver.collide(pinned, previous, settings, FINAL_TRIANGLE_PASSES);
        if (seams.length > 0) {
            int[] groups = UnionFind.singletons(count);
            for (int[] seam : seams) {
                UnionFind.union(groups, seam[0], seam[1]);
            }
            boolean[] anchored = new boolean[count];
            for (int vertex = 0; vertex < count; vertex++) {
                groups[vertex] = UnionFind.find(groups, vertex);
                anchored[groups[vertex]] |= pinned[vertex];
            }
            int[] contributors = new int[count];
            for (int vertex = 0; vertex < count; vertex++) {
                contributors[vertex] = anchored[groups[vertex]] && !pinned[vertex] ? -1 : groups[vertex];
            }
            PackedPoints means = positions.groupMeans(contributors, count);
            for (int vertex = 0; vertex < count; vertex++) {
                if (!pinned[vertex]) {
                    positions.set(vertex, means.get(groups[vertex], point));
                }
            }
        }
        return positions;
    }

    /**
     * Puts every free vertex inside the body or nearer to it than the offset back at the offset above
     * its closest point, keeping a friction share of its slide since {@code previous}. The side is
     * the nearest face's normal, or at an edge or corner the tree's winding number.
     */
    private void collide(boolean[] pinned, PackedPoints previous, Settings settings,
            int triangleReaches) {
        if (triangles != null) {
            triangles.markAllMoved();
        }
        for (int pass = 0; pass <= (triangles == null ? 0 : triangleReaches); pass++) {
            if (pass > 0) {
                triangles.lifts = 0;
                triangles.resolveEdges();
                triangles.resolvePoints();
                if (triangles.lifts == 0) {
                    break;
                }
            }
            for (int vertex = 0; vertex < pinned.length && bodyTree != null; vertex++) {
                if (triangles != null) {
                    boolean moved = triangles.pushed[vertex];
                    triangles.pushed[vertex] = false;
                    if (pass > 0 && !moved) {
                        continue;
                    }
                }
                positions.get(vertex, point);
                int triangle = bodyTree.nearestSurfacePoint(point, closest, bodyStack);
                float distance = bodyTree.nearestDistance;
                boolean inside;
                if (bodyTree.nearestFeature == Intersectionf.POINT_ON_TRIANGLE_FACE) {
                    bodyTriangleNormals.get(triangle, normal);
                    inside = point.sub(closest, difference).dot(normal) < 0f;
                } else {
                    int feature = bodyTree.nearestFeature - Intersectionf.POINT_ON_TRIANGLE_VERTEX_0;
                    int corner = triangle * TriangleBvh.TRIANGLE_CORNERS;
                    bodyVertexNormals.get(bodyTree.triangleCorners[corner + FEATURE_FIRST_CORNER[feature]], normal);
                    if (FEATURE_SECOND_CORNER[feature] >= 0) {
                        normal.add(bodyVertexNormals.get(
                                bodyTree.triangleCorners[corner + FEATURE_SECOND_CORNER[feature]], cornerNormal));
                    }
                    if (normal.lengthSquared() == 0f) {
                        bodyTriangleNormals.get(triangle, normal);
                    }
                    normal.normalize();
                    inside = bodyTree.agreedWinding(point, WINDING_AXIS, bodyStack) != 0;
                }
                distance = inside ? -distance : distance;
                if (triangles != null) {
                    triangles.bodyDistance[vertex] = distance;
                    triangles.bodySide.set(vertex, normal);
                }
                if (pinned[vertex] || distance >= settings.offset) {
                    continue;
                }
                closest.fma(settings.offset, normal);
                closest.sub(previous.get(vertex, before), point);
                point.fma(-point.dot(normal), normal);
                positions.set(vertex, closest.fma(-settings.friction, point));
                if (triangles != null) {
                    triangles.moved[vertex] = true;
                }
            }
        }
    }

    /** Indexes the body's triangles for the nearest-surface queries of {@link #collide}. */
    private void attachBody(MeshTopology surface) {
        bodyTree = TriangleBvh.over(surface, new int[surface.triangleCount()]);
        bodyStack = new int[Math.max(1, bodyTree.nodeCount)];
        int[] corners = Arrays.copyOf(bodyTree.triangleCorners, bodyTree.triangleCount * TriangleBvh.TRIANGLE_CORNERS);
        bodyTriangleNormals = TriangleGeometry.normals(bodyTree.positions, corners);
        bodyVertexNormals = SemanticPatchDecomposer.vertexNormals(corners, bodyTriangleNormals,
                bodyTree.positions.size());
    }

    /**
     * Long-range attachments (Kim, Chentanez and Muller-Fischer 2012): ties each free vertex to its
     * nearest pinned vertex along the sheet, no farther than that rest distance, so a hanging sheet
     * does not sag longer than it is cut. Without pins every anchor is -1.
     */
    private void tether(MeshTopology sheet, boolean[] pinned, int[] anchor, float[] anchorLength) {
        Arrays.fill(anchor, -1);
        int[] sources = new int[pinned.length];
        int pins = 0;
        for (int vertex = 0; vertex < pinned.length; vertex++) {
            sources[pins] = sheet.vertexIdAt(vertex);
            pins += pinned[vertex] ? 1 : 0;
        }
        if (pins == 0) {
            return;
        }
        ShortestPathForest forest = Dijkstra.forest(sheet, Arrays.copyOf(sources, pins),
                Dijkstra.edgeLengths(sheet));
        int[] activeOfId = sheet.activeIndexById();
        for (int vertex = 0; vertex < pinned.length; vertex++) {
            int id = sheet.vertexIdAt(vertex);
            if (Double.isInfinite(forest.distance[id])) {
                continue;
            }
            int root = id;
            while (forest.parent[root] != root) {
                root = forest.parent[root];
            }
            anchor[vertex] = activeOfId[root];
            anchorLength[vertex] = (float) forest.distance[id];
        }
    }

    /** One Gauss-Seidel sweep over the stretch and bend constraints. */
    private void satisfyPairs(boolean[] pinned, Settings settings) {
        for (int pair = 0; pair < pairA.length; pair++) {
            int a = pairA[pair];
            int b = pairB[pair];
            float weightA = pinned[a] ? 0f : 1f;
            float weightB = pinned[b] ? 0f : 1f;
            float length = (float) Math.sqrt(positions.difference(a, b, difference));
            if (weightA + weightB == 0f || length < MIN_PAIR_LENGTH) {
                continue;
            }
            float stiffness = pair >= stitchStart ? 1f : pair < stretchPairs ? settings.stretch : settings.bend;
            float correction = stiffness * (length - restLength[pair]) / (length * (weightA + weightB));
            positions.add(a, difference, correction * weightA);
            positions.add(b, difference, -correction * weightB);
        }
    }
}
