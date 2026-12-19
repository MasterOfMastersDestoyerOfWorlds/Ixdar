package ixdar.geometry.mesh.data.paths.query;

import java.util.stream.IntStream;

import ixdar.geometry.mesh.data.analysis.curvature.PrincipalDirectionField;
import ixdar.geometry.mesh.data.analysis.segmentation.SemanticPatchDecomposer;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;
import ixdar.geometry.mesh.data.representation.TriangleSoup;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.numeric.graph.Dijkstra;
import ixdar.numeric.graph.ShortestPathForest;
import ixdar.platform.Platforms;

/**
 * A surface's grooves as a cost over its edges: each vertex's valley strength in [0, 1], and each
 * edge's length scaled down where both ends lie in a groove, so the cheapest path between two
 * points hugs the groove joining them. Never written after it is built.
 */
public final class SurfaceCreases {

    public static final double SMOOTHING_EDGES = 3.0;

    public static final double SATURATION_QUANTILE = 0.95;

    public static final double GROOVE_COST_OF_LENGTH = 0.05;

    public static final double HALF = 0.5;

    public static final float CREASE_STRENGTH = 0.5f;

    /** Mesh the creases were measured on. */
    public final MeshTopology sourceMesh;

    /** Valley strength in [0, 1] per mesh vertex id: one deep in a groove, zero off any. */
    public final float[] valleyStrength;

    /** Diffused valley signal per mesh vertex id, never negative: the curvature strength ranks. */
    public final float[] valleyCurvature;

    /**
     * Diffused curvature along the groove per mesh vertex id, signed as the valley signal is:
     * negative where the surface bends convex along the groove, so a groove there is saddle shaped;
     * {@code null} when the creases were ranked from a bare signal.
     */
    public final float[] alongCurvature;

    /** Signal at which {@link #valleyStrength} saturates to one. */
    public final double saturation;

    /** Path cost per mesh edge id: its length, scaled down toward the groove fraction. */
    public final double[] edgeCost;

    /** Wall time building the creases took, the signal included, in milliseconds. */
    public double buildMillis;

    /**
     * Ranks a raw valley signal into strengths and edge costs: the signal is diffused over
     * {@link #SMOOTHING_EDGES} mean edges, then divided by its {@link #SATURATION_QUANTILE}, or by
     * the floor when that is larger, so a surface without grooves saturates nowhere.
     *
     * @param mesh            surface the signal lives on
     * @param valleySignal    per mesh vertex id, larger in a groove; negative values count as none
     * @param alongSignal     per mesh vertex id, the other principal curvature in the valley
     *                        signal's sign, diffused the same way with its sign kept; or
     *                        {@code null} for none
     * @param saturationFloor smallest signal a saturated groove may have
     */
    public SurfaceCreases(MeshTopology mesh, float[] valleySignal, float[] alongSignal,
            double saturationFloor) {
        this(mesh, valleySignal, alongSignal, saturationFloor, SemanticPatchDecomposer.positionsById(mesh));
    }

    private SurfaceCreases(MeshTopology mesh, float[] valleySignal, float[] alongSignal,
            double saturationFloor, PackedPoints positions) {
        long start = System.nanoTime();
        this.sourceMesh = mesh;
        int vertexIdBound = valleySignal.length;
        int vertexCount = mesh.vertexCount();
        int[] vertexIds = IntStream.range(0, vertexCount).map(mesh::vertexIdAt).toArray();
        int[] spokeStart;
        int[] spokeVertex;
        if (mesh instanceof HalfEdgeMesh packed && packed.hasPackedTriangles()) {
            spokeStart = packed.vertexOutgoingHalfEdges.packedStart;
            int[] outgoing = packed.vertexOutgoingHalfEdges.packedValues;
            spokeVertex = new int[outgoing.length];
            Platforms.get().parallel(IntStream.range(0, outgoing.length)).forEach(spoke ->
                    spokeVertex[spoke] = packed.halfEdgeVertex[outgoing[spoke] ^ 1]);
        } else {
            spokeStart = new int[vertexCount + 1];
            int spokes = 0;
            int row = 0;
            for (int vertexId : vertexIds) {
                spokes += mesh.vertexEdgeCount(vertexId);
                spokeStart[++row] = spokes;
            }
            spokeVertex = new int[spokes];
            int next = 0;
            for (int vertexId : vertexIds) {
                int degree = mesh.vertexEdgeCount(vertexId);
                for (int index = 0; index < degree; index++) {
                    int edge = mesh.vertexEdgeAt(vertexId, index);
                    spokeVertex[next++] = mesh.edgeOtherVertex(edge, vertexId);
                }
            }
        }
        double[][] fields = diffuse(valleySignal, alongSignal, vertexIds, spokeStart, spokeVertex);
        double[] smoothed = fields[0];
        if (alongSignal == null) {
            alongCurvature = null;
        } else {
            double[] along = fields[1];
            alongCurvature = new float[vertexIdBound];
            for (int vertexId = 0; vertexId < vertexIdBound; vertexId++) {
                alongCurvature[vertexId] = (float) along[vertexId];
            }
        }
        double[] positive = new double[vertexCount];
        int positiveCount = 0;
        for (int vertexId : vertexIds) {
            double value = smoothed[vertexId];
            if (value > 0.0) {
                positive[positiveCount++] = value;
            }
        }
        saturation = Math.max(saturationFloor, positiveCount == 0 ? 0.0
                : smallest(positive, positiveCount, (int) Math.min(positiveCount - 1,
                        Math.floor(SATURATION_QUANTILE * positiveCount))));
        valleyStrength = new float[vertexIdBound];
        valleyCurvature = new float[vertexIdBound];
        double[] signal = smoothed;
        Platforms.get().parallel(IntStream.range(0, vertexCount)).forEach(activeVertex -> {
            int vertexId = vertexIds[activeVertex];
            valleyCurvature[vertexId] = (float) signal[vertexId];
            valleyStrength[vertexId] = (float) Math.min(1.0,
                    saturation > 0.0 ? signal[vertexId] / saturation : 0.0);
        });
        edgeCost = new double[mesh.edgeIdBound()];
        Platforms.get().parallel(IntStream.range(0, mesh.edgeCount())).forEach(activeEdge -> {
            int edgeId = mesh.edgeIdAt(activeEdge);
            int halfEdge = mesh.edgeHalfEdge(edgeId);
            int fromVertexId = mesh.halfEdgeVertex(halfEdge);
            int toVertexId = mesh.halfEdgeEndVertex(halfEdge);
            double length = positions.at(fromVertexId).distance(positions.at(toVertexId));
            double groove = HALF * (valleyStrength[fromVertexId] + valleyStrength[toVertexId]);
            edgeCost[edgeId] = length
                    * (GROOVE_COST_OF_LENGTH + (1.0 - GROOVE_COST_OF_LENGTH) * (1.0 - groove));
        });
        buildMillis = (System.nanoTime() - start) / 1e6;
    }

    /**
     * A per-vertex signal diffused over {@link #SMOOTHING_EDGES} mean edges, so scan noise at the
     * edge scale averages out while a feature a few edges wide survives.
     *
     * @param signal        per mesh vertex id
     * @param alongSignal   optional signed curvature smoothed over the same spokes
     * @param vertexIds     the active vertex ids, in the order the spokes follow
     * @param spokeStart    each active vertex's first spoke, plus a closing total
     * @param spokeVertex   the vertex at the far end of each spoke
     * @return the diffused valley and signed curvature fields in vertex id order
     */
    private static double[][] diffuse(float[] signal, float[] alongSignal, int[] vertexIds,
            int[] spokeStart, int[] spokeVertex) {
        int steps = (int) Math.ceil(SMOOTHING_EDGES * SMOOTHING_EDGES);
        double[] smoothed = new double[signal.length];
        double[] next = new double[signal.length];
        double[] along = alongSignal == null ? null : new double[signal.length];
        double[] nextAlong = alongSignal == null ? null : new double[signal.length];
        for (int vertexId = 0; vertexId < signal.length; vertexId++) {
            smoothed[vertexId] = Math.max(0.0, signal[vertexId]);
            if (along != null) {
                along[vertexId] = alongSignal[vertexId];
            }
        }
        for (int step = 0; step < steps; step++) {
            double[] source = smoothed;
            double[] target = next;
            double[] signed = along;
            double[] signedTarget = nextAlong;
            Platforms.get().parallel(IntStream.range(0, vertexIds.length)).forEach(activeVertex -> {
                int vertexId = vertexIds[activeVertex];
                double sum = source[vertexId];
                double signedSum = signed == null ? 0.0 : signed[vertexId];
                for (int spoke = spokeStart[activeVertex]; spoke < spokeStart[activeVertex + 1];
                        spoke++) {
                    int neighbor = spokeVertex[spoke];
                    sum += source[neighbor];
                    if (signed != null) {
                        signedSum += signed[neighbor];
                    }
                }
                int count = spokeStart[activeVertex + 1] - spokeStart[activeVertex] + 1;
                target[vertexId] = sum / count;
                if (signedTarget != null) {
                    signedTarget[vertexId] = signedSum / count;
                }
            });
            smoothed = target;
            next = source;
            along = signedTarget;
            nextAlong = signed;
        }
        return new double[][] { smoothed, along };
    }

    /**
     * Measures a surface's grooves from its most concave principal curvature, the curvature
     * across a valley, so concave grooves attract and convex ridges do not. Saturation is floored
     * at the median curvature magnitude.
     *
     * @param mesh surface to measure, of any polygon sizes, wound either way
     * @return the creases, with {@link #buildMillis} covering the curvature estimate
     */
    public static SurfaceCreases of(MeshTopology mesh) {
        long start = System.nanoTime();
        int[] triangles = mesh.triangulate(TriangulationRule.FAN, null);
        PackedPoints positions = SemanticPatchDecomposer.positionsById(mesh);
        int[][] neighbours = mesh instanceof HalfEdgeMesh packed && packed.hasPackedTriangles()
                ? null : TriangleSoup.oneRings(triangles, mesh.vertexIdBound());
        PrincipalDirectionField curvature = PrincipalDirectionField.compute(mesh, positions,
                triangles, TriangleGeometry.normals(positions, triangles), neighbours);
        boolean outward = mesh.signedVolume(triangles) >= 0.0;
        float[] signal = new float[mesh.vertexIdBound()];
        float[] along = new float[mesh.vertexIdBound()];
        double[] magnitude = new double[mesh.vertexCount()];
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            int vertexId = mesh.vertexIdAt(activeVertex);
            signal[vertexId] = outward ? curvature.kappaMax(vertexId)
                    : -curvature.kappaMin(vertexId);
            along[vertexId] = outward ? curvature.kappaMin(vertexId)
                    : -curvature.kappaMax(vertexId);
            magnitude[activeVertex] = Math.max(Math.abs(curvature.kappaMax(vertexId)),
                    Math.abs(curvature.kappaMin(vertexId)));
        }
        SurfaceCreases creases = new SurfaceCreases(mesh, signal, along, magnitude.length == 0 ? 0.0
                : smallest(magnitude, magnitude.length, magnitude.length / 2), positions);
        creases.buildMillis = (System.nanoTime() - start) / 1e6;
        return creases;
    }

    /**
     * The value a sort of the first {@code count} values would put at {@code rank}, found by
     * quickselect in linear time; those values are reordered.
     *
     * @param values values to select among, partly reordered on return
     * @param count  how many leading values take part
     * @param rank   index into their ascending order, in {@code [0, count)}
     * @return the value of that rank, in {@link Double#compare} order as a sort orders them
     */
    private static double smallest(double[] values, int count, int rank) {
        int low = 0;
        int high = count - 1;
        while (low < high) {
            double pivot = values[(low + high) >>> 1];
            int left = low;
            int right = high;
            while (left <= right) {
                while (Double.compare(values[left], pivot) < 0) {
                    left++;
                }
                while (Double.compare(values[right], pivot) > 0) {
                    right--;
                }
                if (left <= right) {
                    double swap = values[left];
                    values[left++] = values[right];
                    values[right--] = swap;
                }
            }
            if (rank <= right) {
                high = right;
            } else if (rank >= left) {
                low = left;
            } else {
                return values[rank];
            }
        }
        return values[rank];
    }

    /**
     * The cheapest path over {@link #edgeCost} between two vertices, the one hugging the groove
     * that joins them.
     *
     * @param fromVertexId vertex the path starts on
     * @param toVertexId   vertex the path ends on
     * @return the path's vertex ids from one end to the other, both included, or an empty array
     *         when no path joins them
     */
    public int[] path(int fromVertexId, int toVertexId) {
        ShortestPathForest forest = Dijkstra.forest(sourceMesh, new int[] { fromVertexId }, edgeCost,
                new int[] { toVertexId });
        if (toVertexId >= forest.parent.length || forest.parent[toVertexId] < 0) {
            return new int[0];
        }
        int steps = 1;
        for (int vertexId = toVertexId; vertexId != fromVertexId; vertexId = forest.parent[vertexId]) {
            steps++;
        }
        int[] path = new int[steps];
        int slot = steps;
        for (int vertexId = toVertexId; slot > 0; vertexId = forest.parent[vertexId]) {
            path[--slot] = vertexId;
        }
        return path;
    }

    /**
     * {@link #valleyStrength} as a field look shows it: one value per active vertex of
     * {@link #sourceMesh}, in active order.
     *
     * @return the strength per active vertex
     */
    public float[] strengthField() {
        return activeOrdered(valleyStrength, 1.0);
    }

    /**
     * {@link #alongCurvature} as a field look shows it, in units of {@link #saturation} so minus
     * one is as convex as a saturated groove is concave: one value per active vertex of
     * {@link #sourceMesh}, in active order.
     *
     * @return the bend per active vertex, or {@code null} when the creases carry no along
     *         curvature
     */
    public float[] alongBendField() {
        return alongCurvature == null ? null
                : activeOrdered(alongCurvature, saturation > 0.0 ? saturation : 1.0);
    }

    private float[] activeOrdered(float[] byVertexId, double scale) {
        float[] activeOrdered = new float[sourceMesh.vertexCount()];
        for (int index = 0; index < activeOrdered.length; index++) {
            activeOrdered[index] = (float) (byVertexId[sourceMesh.vertexIdAt(index)] / scale);
        }
        return activeOrdered;
    }
}
