package ixdar.geometry.mesh.data.sculpt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshFolds;
import ixdar.geometry.mesh.data.ops.MeshSmoothing;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.ops.MeshVertexOffset;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.platform.Platforms;

/**
 * Sculpts a surface with weighted strokes in one pass: the faces they reach are refined once, then
 * every stroke's move is summed on the refined surface ({@link DisplacementSum}), relaxed, and
 * symmetrised when asked.
 */
public final class StrokeSculpt {

    public static final String CREASE_LABEL = "crease";

    public static final int REPORTED_EDGES = 5;

    public static final String STROKE_SEPARATOR = ";";

    public static final String HEADER_SEPARATOR = ":";

    public static final String POINT_SEPARATOR = ",";

    public static final String FIELD_SEPARATOR = "\\s+";

    public static final String RADIUS_PREFIX = "r=";

    public static final String FILL_FLAG = "fill";

    public static final String MIRROR_FLAG = "mirror";

    public static final String SMOOTH_FLAG = "smooth";

    public static final String SILHOUETTE_FLAG = "silhouette";

    public static final String EYE_PREFIX = "eye=";

    public static final String EYE_VALUE_SEPARATOR = "/";

    public static final int EYE_AND_FORWARD_VALUES = 6;

    public static final int WEIGHTED_POINT_FIELDS = 4;

    public static final int REFLECTIONS = 4;

    public static final int UNFOLD_HALVINGS = 6;

    public static final int SUM_WORKERS = 6;

    public static final String SCULPT_SLOT = "_stroke_sculpt";

    /** Whether strokes move vertices (mode B) or only crease their chains (mode A). */
    public boolean displace = true;

    /** Crease weight every chain writes on its edges, whatever its depth. */
    public float creaseScale = 2f;

    /** Fraction of the tangential Laplacian each relax iteration applies to moved vertices. */
    public float tangentialRelax = 0.5f;

    /** Axis the pass is mirrored across and symmetrised about: 0, 1 or 2 for x, y or z, -1 for none. */
    public int symmetryAxis = -1;

    /** Per stroke of the last {@link #apply}'s text, in order: the largest distance it moved a vertex. */
    public float[] peakDisplacementByStroke = new float[0];

    /** Per stroke of the last {@link #apply}'s text: how many vertices it moved, its mirror copies included. */
    public int[] movedVerticesByStroke = new int[0];

    /** Per stroke of the last {@link #apply}'s text: faces of the output still folded inside out under it. */
    public int[] foldedFacesByStroke = new int[0];

    /**
     * Per stroke of the last {@link #apply}'s text: faces its moves would have folded that the
     * limiter held back, flattening the stroke there.
     */
    public int[] heldFoldsByStroke = new int[0];

    /**
     * The finest edges the last {@link #apply}'s refinement reaches: its floor, or the input's mean
     * edge after every round; a stroke steeper than they can draw terraces.
     */
    public float finestEdgeLength;

    /** Vertices the last {@link #apply} refined its input to. */
    public int refinedVertices;

    /**
     * The last {@link #apply}'s refined surface before any stroke moved it: the output's vertices in
     * the same dense order, at their places on the input's surface.
     */
    public MeshTopology refined;

    /** The refinement settings and, after {@link #apply}, its mirror twins. */
    public final StrokeRefinement refinement = new StrokeRefinement();

    /**
     * Add each guide's normal displacement at its nearest station, preserving the original sampling.
     *
     * @param mesh dense stock
     * @param guide polylines in stock coordinates
     * @param width half-width by arc fraction
     * @param depth signed displacement by arc fraction
     * @param profile transverse multiplier from left to right
     * @return stock displaced along its original normals
     * @throws IllegalArgumentException on negative width or nonfinite displacement
     */
    public HalfEdgeMesh relief(MeshTopology mesh, CurveGeometry guide, DoubleUnaryOperator width,
            DoubleUnaryOperator depth, DoubleUnaryOperator profile) {
        PackedPoints positions = new PackedPoints(mesh.vertexCount());
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();
        Vector3f tangent = new Vector3f();
        Vector3f delta = new Vector3f();
        Vector3f side = new Vector3f();
        movedVerticesByStroke = new int[1];
        for (int curve = 0; curve < guide.curveCount(); curve++) {
            int first = guide.firstPoint(curve);
            int count = guide.pointCount(curve);
            int segments = guide.closed[curve] ? count : count - 1;
            if (segments < 1) {
                continue;
            }
            float[] distance = new float[segments + 1];
            Vector3f[] path = new Vector3f[segments + 1];
            path[0] = guide.positions.at(first);
            for (int index = 1; index <= segments; index++) {
                path[index] = guide.positions.at(first + index % count);
                distance[index] = distance[index - 1] + path[index].distance(path[index - 1]);
            }
            for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
                int vertexId = mesh.vertexIdAt(vertex);
                mesh.vertexPosition(vertexId, point);
                mesh.vertexNormal(vertexId, normal);
                float nearest = Float.POSITIVE_INFINITY;
                float station = 0;
                float orientation = 0;
                for (int index = 0; index < segments; index++) {
                    tangent.set(path[index + 1]).sub(path[index]);
                    float squared = tangent.lengthSquared();
                    if (squared == 0) {
                        continue;
                    }
                    delta.set(point).sub(path[index]);
                    float fraction = Math.clamp(delta.dot(tangent) / squared, 0f, 1f);
                    delta.fma(-fraction, tangent);
                    if (delta.lengthSquared() < nearest) {
                        nearest = delta.lengthSquared();
                        orientation = normal.cross(tangent, side).dot(delta);
                        station = (distance[index] + fraction * (distance[index + 1] - distance[index])) / distance[segments];
                    }
                }
                float radius = (float) width.applyAsDouble(station);
                if (!Float.isFinite(radius) || radius < 0) {
                    throw new IllegalArgumentException("Stroke half-width must be finite and nonnegative");
                }
                if (nearest < radius * radius) {
                    float across = Math.copySign((float) Math.sqrt(nearest), orientation) / radius;
                    float height = (float) (depth.applyAsDouble(station) * profile.applyAsDouble((1 + across) * 0.5f));
                    if (!Float.isFinite(height)) {
                        throw new IllegalArgumentException("Stroke height must be finite");
                    }
                    positions.add(vertex, normal, height);
                }
            }
        }
        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            if (positions.get(vertex, delta).lengthSquared() > 0) {
                movedVerticesByStroke[0]++;
            }
            positions.add(vertex, mesh.vertexPosition(mesh.vertexIdAt(vertex), point));
        }
        return MeshVertexOffset.atPositions(mesh, positions);
    }

    /**
     * Sculpt a mesh with strokes {@code "d r=R [fill] [mirror] [smooth] [silhouette] [eye=...]: x y z
     * [w], ..."}, depth and radius in world units: a vertex moves d times weight times falloff.
     *
     * @param base    geometry to sculpt; its float crease marks are carried over
     * @param strokes strokes, each a header then its lifted points (silhouettes: view rays) with
     *                optional weights
     * @throws IllegalArgumentException when a stroke names no radius, its eye flag is malformed, a
     *                                  silhouette has none, or the base has non-manifold edges
     * @return the sculpted geometry with the strokes' crease marks merged in
     */
    public GeometryBundle apply(GeometryBundle base, String strokes) {
        MeshTopology mesh = base.mesh();
        String[] strokeTexts = strokes == null || strokes.isBlank() ? new String[0] : strokes.split(STROKE_SEPARATOR);
        peakDisplacementByStroke = new float[strokeTexts.length];
        movedVerticesByStroke = new int[strokeTexts.length];
        foldedFacesByStroke = new int[strokeTexts.length];
        heldFoldsByStroke = new int[strokeTexts.length];
        refinedVertices = mesh == null ? 0 : mesh.vertexCount();
        refined = mesh;
        if (mesh == null || mesh.vertexCount() == 0 || strokeTexts.length == 0) {
            return base;
        }
        if (!(mesh instanceof HalfEdgeMesh)) {
            MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
            analysis.analyze(mesh);
            float[] ends = analysis.unpairableEdgePositions(REPORTED_EDGES);
            StringBuilder where = new StringBuilder();
            for (int at = 0; at < ends.length; at += MeshTopologyAnalysis.FLOATS_PER_EDGE_ENDS) {
                where.append(String.format(Locale.ROOT, "%n  (%.4f %.4f %.4f) to (%.4f %.4f %.4f)", ends[at],
                        ends[at + 1], ends[at + 2], ends[at + 3], ends[at + 4], ends[at + 5]));
            }
            throw new IllegalArgumentException(String.format(Locale.ROOT, "stroke_sculpt's base has no half-edge form: "
                    + "%d non-manifold edges (three or more faces) and %d edges two faces wind the same way, in %d shells "
                    + "(several shells alone are fine). First %d offending edges:%s%nSculpting would have to change the base "
                    + "(and the sidecar anchors the strokes hold on its faces), so it does not: put repair_mesh between "
                    + "the loader and stroke_sculpt, draw the strokes on its output, or remesh the base from a volume.",
                    analysis.nonManifoldEdgeCount, analysis.unorientedEdgeCount, analysis.shellCount,
                    ends.length / MeshTopologyAnalysis.FLOATS_PER_EDGE_ENDS, where));
        }
        List<SculptStroke> copies = copies(strokeTexts, symmetryAxis);
        SculptStroke.refineTargets(copies, refinement.minimumEdgeLength, refinement.edgesPerWidth);
        double meanEdge = 0.0;
        for (int activeEdge = 0; activeEdge < mesh.edgeCount(); activeEdge++) {
            meanEdge += mesh.edgeLength(mesh.edgeIdAt(activeEdge)) / (double) mesh.edgeCount();
        }
        finestEdgeLength = Math.max(refinement.minimumEdgeLength,
                (float) meanEdge / (1 << StrokeRefinement.MAXIMUM_ROUNDS));
        refinement.symmetryAxis = symmetryAxis;
        refined = refinement.refine(mesh, copies, displace, EdgeMarks.floats(base, CREASE_LABEL));
        refinedVertices = refined.vertexCount();
        DisplacementSum sum = new DisplacementSum(refined, displace, creaseScale, strokeTexts.length);
        int workers = Math.min(SUM_WORKERS, strokeTexts.length);
        DisplacementSum[] parts = new DisplacementSum[workers];
        MeshTopology surface = refined;
        Platforms.get().parallel(IntStream.range(0, workers)).forEach(worker -> {
            DisplacementSum part = worker == 0 ? sum
                    : new DisplacementSum(surface, displace, creaseScale, strokeTexts.length, sum.bvh);
            for (SculptStroke copy : copies) {
                if (copy.source % workers == worker) {
                    part.add(copy);
                }
            }
            part.finishStroke();
            parts[worker] = part;
        });
        for (int worker = 1; worker < workers; worker++) {
            DisplacementSum part = parts[worker];
            PackedPoints drag = sum.dragByActiveVertexXyz;
            PackedPoints partDrag = part.dragByActiveVertexXyz;
            sum.offsetXyz.addScaled(part.offsetXyz, 1f);
            for (int vertex = 0; vertex < drag.size(); vertex++) {
                Vector3f partMove = partDrag.at(vertex);
                if (partMove.lengthSquared() > drag.at(vertex).lengthSquared()) {
                    drag.set(vertex, partMove);
                }
                sum.smoothByActiveVertex[vertex] = Math.max(sum.smoothByActiveVertex[vertex],
                        part.smoothByActiveVertex[vertex]);
            }
            for (int edgeId = 0; edgeId < sum.strokeCreaseByEdgeId.length; edgeId++) {
                sum.strokeCreaseByEdgeId[edgeId] = Math.max(sum.strokeCreaseByEdgeId[edgeId],
                        part.strokeCreaseByEdgeId[edgeId]);
            }
            for (int source = 0; source < strokeTexts.length; source++) {
                sum.peakDisplacementBySource[source] = Math.max(sum.peakDisplacementBySource[source],
                        part.peakDisplacementBySource[source]);
                sum.movedVerticesBySource[source] += part.movedVerticesBySource[source];
            }
        }
        peakDisplacementByStroke = sum.peakDisplacementBySource;
        movedVerticesByStroke = sum.movedVerticesBySource;
        MeshTopology sculpted = displace ? sum.sculpted(tangentialRelax) : refined;
        if (displace) {
            PackedPoints unmovedPoints = refined.packedPositions(null);
            PackedPoints step = sculpted.packedPositions(null);
            int[] twins = refinement.twinByActiveVertex;
            if (symmetryAxis >= 0) {
                PackedPoints moved = sculpted.packedPositions(null);
                for (int activeVertex = 0; activeVertex < twins.length; activeVertex++) {
                    int twin = twins[activeVertex];
                    Vector3f own = moved.at(activeVertex).sub(unmovedPoints.at(activeVertex));
                    Vector3f reflected = twin < 0 ? new Vector3f(own) : moved.at(twin).sub(unmovedPoints.at(twin));
                    if (twin >= 0) {
                        reflected.setComponent(symmetryAxis, -reflected.get(symmetryAxis));
                    }
                    step.set(activeVertex, own.add(reflected).mul(0.5f).add(unmovedPoints.at(activeVertex)));
                }
            }
            int[] every = new int[refined.vertexCount()];
            Arrays.setAll(every, index -> index);
            MeshFolds folds = new MeshFolds(refined, sum.activeVertexById, unmovedPoints);
            folds.update(step, every, every.length);
            countFolds(folds, sum, heldFoldsByStroke);
            MeshSmoothing.unfold(refined, sum.activeVertexById, unmovedPoints, step, sum.bvh, UNFOLD_HALVINGS, folds);
            folds.update(step, every, every.length);
            countFolds(folds, sum, foldedFacesByStroke);
            for (int stroke = 0; stroke < strokeTexts.length; stroke++) {
                heldFoldsByStroke[stroke] = Math.max(0, heldFoldsByStroke[stroke] - foldedFacesByStroke[stroke]);
            }
            sculpted = MeshVertexOffset.atPositions(refined, step);
        }
        float[] existingCreases = refinement.creases;
        float[] creases = new float[sculpted.edgeIdBound()];
        for (int edgeId = 0; edgeId < sum.strokeCreaseByEdgeId.length; edgeId++) {
            float crease = Math.max(sum.strokeCreaseByEdgeId[edgeId],
                    existingCreases != null && edgeId < existingCreases.length ? existingCreases[edgeId] : 0f);
            if (crease > 0f && refined.hasEdge(edgeId)) {
                int halfEdge = refined.edgeHalfEdge(edgeId);
                int sculptedEdge = sculpted == refined ? edgeId : sculpted.edgeBetween(
                        sculpted.vertexIdAt(sum.activeVertexById[refined.halfEdgeVertex(halfEdge)]),
                        sculpted.vertexIdAt(sum.activeVertexById[refined.halfEdgeEndVertex(halfEdge)]));
                if (sculptedEdge >= 0) {
                    creases[sculptedEdge] = Math.max(creases[sculptedEdge], crease);
                }
            }
        }
        GeometryBundle carried = refined == mesh ? base : GeometryBundle.ofMesh(refined);
        return EdgeMarks.with(carried.withMesh(sculpted), CREASE_LABEL, creases);
    }

    /**
     * Every stroke of a pass and its reflections, as a pass sums them: across the symmetry axis, and
     * across x for a stroke's own mirror flag, less copies that repeat it or that a fill joins.
     *
     * @param strokeTexts  the pass's strokes in text form, each its source index
     * @param symmetryAxis 0, 1 or 2 for the axis the pass mirrors across, -1 for none
     * @throws IllegalArgumentException when a stroke names no radius or its eye is malformed
     * @return the copies, those of one stroke consecutive
     */
    public static List<SculptStroke> copies(String[] strokeTexts, int symmetryAxis) {
        List<SculptStroke> copies = new ArrayList<>();
        for (int stroke = 0; stroke < strokeTexts.length; stroke++) {
            SculptStroke parsed = SculptStroke.parse(strokeTexts[stroke], stroke);
            int secondAxis = parsed != null && parsed.mirror && symmetryAxis != 0 ? 0 : -1;
            int earliest = copies.size();
            for (int reflection = 0; reflection < REFLECTIONS && parsed != null; reflection++) {
                boolean acrossFirst = (reflection & 1) != 0;
                boolean acrossSecond = (reflection & 2) != 0;
                if (acrossFirst && symmetryAxis < 0 || acrossSecond && secondAxis < 0) {
                    continue;
                }
                SculptStroke copy = SculptStroke.parse(strokeTexts[stroke], stroke);
                for (int axis = 0; axis < 3; axis++) {
                    if ((acrossFirst && axis == symmetryAxis) ^ (acrossSecond && axis == secondAxis)) {
                        copy.reflect(axis);
                    }
                }
                boolean taken = false;
                for (int earlier = copies.size() - 1; earlier >= earliest && !taken && copy.pointWeight.length > 0;
                        earlier--) {
                    taken = copies.get(earlier).absorbs(copy);
                }
                if (!taken) {
                    copies.add(copy);
                }
            }
        }
        return copies;
    }

    /**
     * Count the faces folding now that did not at the start, each charged to the stroke that moved
     * its corners farthest.
     *
     * @param folds   the folds at the positions to count
     * @param sum     the pass's sum, which knows each vertex's strongest stroke
     * @param byStroke receives the counts, one per stroke of the pass's text, cleared first
     */
    private static void countFolds(MeshFolds folds, DisplacementSum sum, int[] byStroke) {
        Arrays.fill(byStroke, 0);
        MeshTopology mesh = folds.mesh;
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            if (!folds.failedByFaceId[faceId] || folds.foldedAtStart[faceId]) {
                continue;
            }
            int source = -1;
            float farthest = 0f;
            for (int corner = 0; corner < mesh.faceVertexCount(faceId); corner++) {
                int activeVertex = sum.activeVertexById[mesh.faceVertexAt(faceId, corner)];
                if (sum.strongestMoveByActiveVertex[activeVertex] > farthest) {
                    farthest = sum.strongestMoveByActiveVertex[activeVertex];
                    source = sum.strongestSourceByActiveVertex[activeVertex];
                }
            }
            if (source >= 0) {
                byStroke[source]++;
            }
        }
    }
}
