package ixdar.geometry.mesh.data.fields.crossfield;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.paths.geodesic.SurfaceMetric;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh.EdgeFaceIds;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.quadlayout.FeatureCornerSplit;
import ixdar.numeric.sparse.AdaptiveSolver;
import ixdar.numeric.sparse.DirectSolver;
import ixdar.numeric.sparse.Preconditioner;
import ixdar.numeric.sparse.matrix.NormalMatrix;
import ixdar.numeric.sparse.ordering.OrderingMethod;
import ixdar.numeric.sparse.ordering.SolverPermutation;
import ixdar.numeric.sparse.system.DofSystem;
import ixdar.numeric.sparse.system.PowerIteration;
import ixdar.platform.Platforms;

/**
 * Builds the quad-layout cross field over a triangle mesh: the Knöppel
 * n-direction field with curvature alignment and soft feature/boundary
 * guidance, with its cf.singularities extracted.
 *
 * <p>
 * See also: LCK21a stages 1-2
 */
public class NDirectionField {

    public static final double DEFAULT_SHIFT = 1e-8;
    public static final int DEFAULT_POWER_ITERATIONS = 20;

    public static final double NANOS_PER_SECOND = 1.0e9;

    public static final float HALF_PI = (float) (Math.PI / 2.0);
    public static final double EPS = 1e-12;

    public static final String PCG_CONVERGED_SUFFIX = " converged=";

    public static final int ALIGNED_CONJUGATE_GRADIENT_ITERATIONS = 5000;

    public static final double ALIGNED_CONJUGATE_GRADIENT_TOLERANCE = 1e-8;

    public static final int STIFFNESS_SERIES_COUNT = 4;

    public static final int FACES_PER_TASK = 2048;

    private static final int NOT_ALIGNMENT = 0;

    private static final int ALIGNMENT = 1;

    public HalfEdgeMesh mesh;

    /**
     * The alignment edges by edge id, chosen before the build (the quad layout's
     * feature-corner split); null detects them from the mesh with
     * {@link #isAlignmentEdge}.
     */
    public boolean[] alignmentByEdgeId;

    /**
     * Alignment edges by edge id on the output {@link CrossField#mesh} after any
     * singular-triangle barycentric splits.
     */
    public boolean[] outputAlignmentByEdgeId;

    /** Dense active edge index per edge id on {@link #mesh}, -1 where retired. */
    public int[] solveEdgeIdToActive;

    /** Alignment-edge selection on {@link #mesh}, indexed by active edge. */
    public boolean[] solveAlignmentEdges;

    public int vertexCount;

    /** The degree of the direction field. */
    public final int n = 4;

    /**
     * Smoothness parameter of where to put cf.singularities in [-1, 1]; 0 =
     * Dirichlet. -1 = anti-holomorphic (at points of high Gaussian curvature), 1 =
     * holomorphic (at points of low Gaussian curvature). Set by the owner before
     * the solve (KCP13 §4 Eq. 7).
     */
    public double curvatureBias;

    /**
     * Metric and connection the field is expressed in: vertex frames are its
     * reference half-edges, transport its rescaled signpost angles.
     */
    public SurfaceMetric metric;

    /** The canonical solve state: the raw DOF vector of the last field solve. */
    public DofSystem system;

    public double[] uReal;
    public double[] uImaginary;
    /** Representative direction angle in the vertex frame: arg(u)/n. */
    public double[] fieldAngle;

    public NormalMatrix energyMatrix;
    public NormalMatrix massSystemMatrix;
    /**
     * Degree-2 PL mass matrix for the Hopf differential solve (KCP13 §6.1.2, Eq.
     * 17).
     */
    public NormalMatrix hopfMassMatrix;
    public double[] loadVector;
    public double[] hopfField;
    public double[] crossFieldGuidance;

    /**
     * Dual-form (already paired with the PL basis sections) alignment load from
     * feature and boundary edges, added verbatim to the aligned solve's right-hand
     * side; null when the mesh has no alignment edges.
     */
    public double[] featureAlignmentLoad;

    /**
     * Soft alignment strength for feature/boundary edges (KCP13 §5: the pointwise
     * guidance magnitude weights alignment against smoothness). Scaled by edge
     * length per contribution; raise it when separatrices must hug features harder.
     */
    public float featureAlignmentWeight = 1.0f;

    /**
     * Active vertex index per vertex id, -1 where no live vertex carries that id.
     */
    public int[] activeOfVertexId;

    /**
     * Rescaled angle of each half-edge in its start vertex's frame (paper Eq.
     * 11/12): the metric's signpost angle scaled to a {@code 2*pi} sum at interior
     * vertices. Indexed by half-edge id, NaN where unassigned.
     */
    public double[] angleInFrame;

    /**
     * Raw per-face triangle index of the solved field (KCP13 §6.1.3), set by
     * {@link #populate}.
     */
    public int[] triangleIndex;

    /**
     * Connection transport angle on each face corner's CCW half-edge, row
     * {@code 3 * activeFace + corner}, set by {@link #assemble} and read again by
     * the triangle indices.
     */
    public double[] transportAngle;

    /** Cosine of {@link #transportAngle}, row for row. */
    public double[] transportCosine;

    /** Sine of {@link #transportAngle}, row for row. */
    public double[] transportSine;

    /**
     * True when the mesh has a boundary edge; with a curvature bias the aligned
     * solve then runs conjugate gradients instead of Cholesky.
     */
    public boolean openMesh;

    /**
     * AMD ordering of the energy matrix's pattern, computed off the solving thread
     * from {@link #assemble}; null when the aligned solve will not factor.
     */
    public CompletableFuture<int[]> pendingOrdering;

    /**
     * Frozen-DOF mask {@link #pendingOrdering} was computed for; another mask
     * reorders.
     */
    public boolean[] orderingFrozen;

    /**
     * Cholesky factorization of the energy matrix, run off the solving thread while
     * the guidance is built; taken and cleared by the aligned solve.
     */
    public CompletableFuture<DirectSolver.CholeskyHandle> pendingFactorization;

    /**
     * The curvature load vector being built during assembly; taken by the first
     * solve.
     */
    public CompletableFuture<Void> pendingLoadVector;

    /** The field being built; every durable product lands here. */
    private CrossField cf;

    /**
     * Builds the cross field over a triangle mesh in the metric's connection: face
     * frames, alignment edges, the connection Laplacian solve, and the field
     * conversion with singularity extraction. Durable products land on the returned
     * {@link CrossField}.
     *
     * <p>
     * Refuses a mesh that is not n-smooth, where KCP13 Appendix B's index theorem
     * fails.
     *
     * @param buildMesh     half-edge mesh providing geometry, topology, and
     *                      active-id mapping
     * @param surfaceMetric metric measured on {@code buildMesh}, read and never
     *                      written
     * @throws IllegalStateException when a triangle breaks {@code |n κ_t| < π}, or
     *                               the indices break Poincaré-Hopf on a closed
     *                               mesh
     * @return the built cross field
     */
    public CrossField build(HalfEdgeMesh buildMesh, SurfaceMetric surfaceMetric) {
        TriangleCurvature.requireNSmooth(buildMesh, n);
        this.mesh = buildMesh;
        this.metric = surfaceMetric;
        this.cf = null;
        this.vertexCount = buildMesh.vertexCount();
        this.system = new DofSystem(2 * vertexCount);
        this.system.assembler = x -> massSystemMatrix;
        this.system.energy = x -> energyMatrix.quadraticEnergy(x);
        this.system.solve = this::solveField;
        this.system.writeBack = this::populate;
        this.activeOfVertexId = activeIndexById(vertexCount, buildMesh::vertexIdAt);
        this.solveEdgeIdToActive = activeIndexById(buildMesh.edgeCount(), buildMesh::edgeIdAt);
        this.solveAlignmentEdges = new boolean[buildMesh.edgeCount()];
        this.angleInFrame = new double[idSpace(buildMesh.halfEdgeCount(), buildMesh::halfEdgeIdAt)];
        Arrays.fill(this.angleInFrame, Double.NaN);
        this.loadVector = new double[2 * vertexCount];
        this.crossFieldGuidance = new double[2 * vertexCount];

        long sectionStart = System.nanoTime();
        int edgeCount = buildMesh.edgeCount();
        for (int halfEdge = 0; halfEdge < 2 * edgeCount; halfEdge++) {
            int edgeHalfEdge = buildMesh.edgeHalfEdge(metric.sourceEdgeId[halfEdge >> 1]);
            int halfEdgeId = (halfEdge & 1) == 0 ? edgeHalfEdge : buildMesh.halfEdgeTwin(edgeHalfEdge);
            int tail = metric.halfEdgeTail[halfEdge];
            double angleSum = metric.vertexAngleSum[tail];
            if (halfEdgeId >= 0) {
                angleInFrame[halfEdgeId] = metric.vertexIsBoundary[tail] || angleSum < EPS
                        ? metric.signpostAngle[halfEdge]
                        : metric.signpostAngle[halfEdge] * (2.0 * Math.PI / angleSum);
            }
        }
        Platforms.log("[cross-field timing] compute angle rescaling %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
        sectionStart = System.nanoTime();
        openMesh = false;
        for (int activeEdge = 0; activeEdge < edgeCount && !openMesh; activeEdge++) {
            openMesh = buildMesh.isBoundaryEdge(buildMesh.edgeIdAt(activeEdge));
        }
        detectAlignmentEdges();
        pendingLoadVector = CompletableFuture.runAsync(this::buildLoadVector);
        assemble();
        Platforms.log("[cross-field timing] assemble %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
        solveField();
        return cf;
    }

    /**
     * Populates BZK09 local face frames, id-to-active tables, and Levi-Civita edge
     * transport angles {@link CrossField#kappa} on {@code target}.
     *
     * @param target cross field to fill on its mesh
     */
    public static void populateFramesAndTransport(CrossField target) {
        HalfEdgeMesh targetMesh = target.mesh;
        target.faceIdToActive = activeIndexById(targetMesh.faceCount(), targetMesh::faceIdAt);
        target.edgeIdToActive = activeIndexById(targetMesh.edgeCount(), targetMesh::edgeIdAt);

        long sectionStart = System.nanoTime();
        int faceCount = targetMesh.faceCount();
        Platforms.get().parallel(IntStream.range(0, (faceCount + FACES_PER_TASK - 1) / FACES_PER_TASK))
                .forEach(task -> {
                    Vector3f position1 = new Vector3f();
                    Vector3f position2 = new Vector3f();
                    Vector3f normal = new Vector3f();
                    int end = Math.min(faceCount, (task + 1) * FACES_PER_TASK);
                    for (int faceIndex = task * FACES_PER_TASK; faceIndex < end; faceIndex++) {
                        int faceId = targetMesh.faceIdAt(faceIndex);
                        int halfEdge = targetMesh.faceHalfEdge(faceId);
                        targetMesh.vertexPosition(targetMesh.halfEdgeVertex(halfEdge), position1);
                        targetMesh.vertexPosition(targetMesh.halfEdgeEndVertex(halfEdge), position2);
                        Vector3f xAxis = new Vector3f(position2).sub(position1);
                        targetMesh.faceNormal(faceId, normal);

                        xAxis.fma(-xAxis.dot(normal), normal);
                        float xLen = xAxis.length();
                        if (xLen < CrossField.EPSILON) {
                            MeshTopology.tangentFrame(normal).getColumn(0, xAxis);
                        } else {
                            xAxis.div(xLen);
                        }
                        Vector3f yAxis = new Vector3f();
                        normal.cross(xAxis, yAxis).normalize();

                        target.faceX[faceIndex] = xAxis;
                        target.faceY[faceIndex] = yAxis;
                    }
                });
        Platforms.log("[cross-field timing] local face frames %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
        sectionStart = System.nanoTime();

        int edgeCount = targetMesh.edgeCount();
        Platforms.get().parallel(IntStream.range(0, (edgeCount + FACES_PER_TASK - 1) / FACES_PER_TASK))
                .forEach(task -> {
                    Vector3f start = new Vector3f();
                    Vector3f endPos = new Vector3f();
                    Vector3f edge = new Vector3f();
                    int end = Math.min(edgeCount, (task + 1) * FACES_PER_TASK);
                    for (int activeEdge = task * FACES_PER_TASK; activeEdge < end; activeEdge++) {
                        EdgeFaceIds edgeFaceIds = targetMesh.edgeFaceIds(activeEdge);
                        if (targetMesh.isBoundaryEdge(edgeFaceIds.edgeId)) {
                            target.kappa[activeEdge] = 0f;
                            continue;
                        }
                        targetMesh.vertexPosition(edgeFaceIds.edgeStartVertex, start);
                        targetMesh.vertexPosition(edgeFaceIds.edgeEndVertex, endPos);
                        edge.set(endPos).sub(start);
                        int activeA = target.faceIdToActive[edgeFaceIds.faceA];
                        int activeB = target.faceIdToActive[edgeFaceIds.faceB];
                        double angleA = Math.atan2(edge.dot(target.faceY[activeA]),
                                edge.dot(target.faceX[activeA]));
                        double angleB = Math.atan2(edge.dot(target.faceY[activeB]),
                                edge.dot(target.faceX[activeB]));
                        target.kappa[activeEdge] = (float) principal(angleB - angleA);
                    }
                });
        Platforms.log("[cross-field timing] edge transport angles kappa %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
    }

    private static double angleInFace(CrossField target, int faceId, int activeFace,
            int halfEdgeId, Vector3f start, Vector3f end, Vector3f edge) {
        HalfEdgeMesh targetMesh = target.mesh;
        if (halfEdgeId == targetMesh.faceHalfEdge(faceId)) {
            return 0.0;
        }
        targetMesh.vertexPosition(targetMesh.halfEdgeVertex(halfEdgeId), start);
        targetMesh.vertexPosition(targetMesh.halfEdgeEndVertex(halfEdgeId), end);
        edge.set(end).sub(start);
        return Math.atan2(edge.dot(target.faceY[activeFace]), edge.dot(target.faceX[activeFace]));
    }

    private static int metricHalfEdge(HalfEdgeMesh targetMesh, int[] edgeIdToActive, int halfEdgeId) {
        int edgeId = targetMesh.halfEdgeEdge(halfEdgeId);
        return edgeIdToActive[edgeId] << 1
                | (targetMesh.edgeHalfEdge(edgeId) == halfEdgeId ? 0 : 1);
    }

    private static int[] activeIndexById(int activeCount, IntUnaryOperator idAt) {
        int[] activeById = new int[idSpace(activeCount, idAt)];
        Arrays.fill(activeById, -1);
        for (int activeIndex = 0; activeIndex < activeCount; activeIndex++) {
            activeById[idAt.applyAsInt(activeIndex)] = activeIndex;
        }
        return activeById;
    }

    private static int idSpace(int activeCount, IntUnaryOperator idAt) {
        int maxId = -1;
        for (int activeIndex = 0; activeIndex < activeCount; activeIndex++) {
            maxId = Math.max(maxId, idAt.applyAsInt(activeIndex));
        }
        return maxId + 1;
    }

    private void detectAlignmentEdges() {
        for (int activeEdge = 0; activeEdge < solveAlignmentEdges.length; activeEdge++) {
            solveAlignmentEdges[activeEdge] = alignmentByEdgeId != null
                    ? alignmentByEdgeId[mesh.edgeIdAt(activeEdge)]
                    : isAlignmentEdge(mesh, mesh.edgeFaceIds(activeEdge),
                            CrossField.DEFAULT_FEATURE_DIHEDRAL_COS);
        }
    }

    /**
     * Whether an edge is a BZK09 §5.2 alignment edge: a boundary, or a crease
     * sharper than the dihedral threshold; shared with the feature-corner split.
     *
     * @param mesh               the surface, its normals computed
     * @param edgeFaceIds        the edge and its incident faces
     * @param featureDihedralCos cosine below which two face normals make a feature
     *                           edge
     * @return true for an alignment edge
     */
    public static boolean isAlignmentEdge(HalfEdgeMesh mesh, EdgeFaceIds edgeFaceIds,
            float featureDihedralCos) {
        if (mesh.isBoundaryEdge(edgeFaceIds.edgeId)) {
            return true;
        }
        Vector3f faceANormal = mesh.faceNormal(edgeFaceIds.faceA);
        Vector3f faceBNormal = mesh.faceNormal(edgeFaceIds.faceB);
        return faceANormal.dot(faceBNormal) < featureDihedralCos;
    }

    /**
     * BZK09/Ray08 per-vertex singularity index from the angle defect plus signed
     * kappa- and period-walks around the 1-ring; fills {@code target}'s per-vertex
     * index4 attribute, leaving boundary and zero-index vertices at 0.
     *
     * @param target                cross field whose {@code kappa} and
     *                              {@code periodJump} are already populated
     * @param originalVertexCount   number of original vertices before any centroid
     *                              splits; vertices at or above it lie flat on their
     *                              parent triangle (zero defect)
     * @param originalAngleSum      per-active-vertex angle sum of the unsplit mesh
     */
    private static void extractSingularities(CrossField target, int originalVertexCount,
            double[] originalAngleSum) {
        HalfEdgeMesh targetMesh = target.mesh;
        int count = targetMesh.vertexCount();
        Arrays.fill(target.singularityIndex4.data(), 0);

        Platforms.get().parallel(IntStream.range(0, count)).forEach(vAi -> {
            int vId = targetMesh.vertexIdAt(vAi);
            if (targetMesh.isBoundaryVertex(vId)) {
                return;
            }
            double defect = vAi < originalVertexCount ? 2.0 * Math.PI - originalAngleSum[vAi] : 0.0;

            float signedKappaSum = 0f;
            int signedPeriodSum = 0;
            int outCount = targetMesh.vertexOutgoingHalfEdgeCount(vId);
            for (int i = 0; i < outCount; i++) {
                int he = targetMesh.vertexOutgoingHalfEdgeAt(vId, i);
                int eId = targetMesh.halfEdgeEdge(he);
                if (targetMesh.isBoundaryEdge(eId)) {
                    continue;
                }
                int eAi = target.edgeIdToActive[eId];
                int sign = (he == targetMesh.edgeHalfEdge(eId)) ? 1 : -1;
                signedKappaSum += sign * target.kappa[eAi];
                signedPeriodSum += sign * target.periodJump[eAi];
            }

            float iTimes4 = (float) (((defect + signedKappaSum) * 2.0) / Math.PI) + signedPeriodSum;
            int iQuarter = Math.round(iTimes4);
            if (iQuarter != 0) {
                target.singularityIndex4.data()[vAi] = iQuarter;
            }
        });
    }

    /**
     * Runs the aligned field solve over the assembled system (Hopf curvature
     * alignment plus soft feature/boundary alignment when present), then populates
     * the field. Re-solving skips frames and assembly.
     */
    public void solveField() {
        long sectionStart = System.nanoTime();
        boolean hasAlignmentEdges = false;
        for (boolean aligned : solveAlignmentEdges) {
            if (aligned) {
                hasAlignmentEdges = true;
                break;
            }
        }
        if (!(openMesh && curvatureBias != 0.0)) {
            NormalMatrix energy = energyMatrix;
            boolean[] frozen = system.frozen.clone();
            pendingFactorization = pendingOrdering != null
                    && Arrays.equals(orderingFrozen, frozen)
                            ? pendingOrdering.thenApplyAsync(
                                    permutation -> DirectSolver.factorizeWithPerm(energy, frozen,
                                            permutation))
                            : CompletableFuture.supplyAsync(
                                    () -> DirectSolver.factorize(energy, frozen, OrderingMethod.AMD));
        }
        if (pendingLoadVector != null) {
            pendingLoadVector.join();
            pendingLoadVector = null;
        } else {
            buildLoadVector();
        }

        Platforms.log("[cross-field timing] build load vector %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
        sectionStart = System.nanoTime();
        solveForHopfField();
        Platforms.log("[cross-field timing] solve for hopf field %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
        sectionStart = System.nanoTime();
        if (hasAlignmentEdges) {
            buildFeatureAlignmentLoad();
            Platforms.log("[cross-field timing] build feature alignment load %.3fs%n",
                    (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
            sectionStart = System.nanoTime();
        }
        solveAligned(0.0);
        Platforms.log("[cross-field timing] solve aligned %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
        sectionStart = System.nanoTime();
        populate();
        Platforms.log("[cross-field timing] populate %.3fs%n",
                (System.nanoTime() - sectionStart) / NANOS_PER_SECOND);
    }

    private void buildLoadVector() {
        Vector3f start = new Vector3f();
        Vector3f end = new Vector3f();
        for (int activeEdge = 0; activeEdge < mesh.edgeCount(); activeEdge++) {
            EdgeFaceIds edge = mesh.edgeFaceIds(activeEdge);
            int edgeId = edge.edgeId;
            int startVertexId = edge.edgeStartVertex;
            int endVertexId = edge.edgeEndVertex;
            if (mesh.isBoundaryEdge(edgeId)) {
                continue;
            }
            mesh.vertexPosition(edge.edgeStartVertex, start);
            mesh.vertexPosition(edge.edgeEndVertex, end);
            Vector3f along = end.sub(start);
            float edgeLength = along.length();
            if (edgeLength < CrossField.EPSILON) {
                continue;
            }
            Vector3f leftNormal = mesh.faceNormal(edge.faceA);
            Vector3f rightNormal = mesh.faceNormal(edge.faceB);
            float cosDihedral = Math.max(-1f, Math.min(1f, leftNormal.dot(rightNormal)));
            float sinDihedral = leftNormal.cross(rightNormal).dot(along) / edgeLength;
            float dihedralAngle = (float) Math.atan2(sinDihedral, cosDihedral);
            double edgeWeight = (dihedralAngle * edgeLength) / 4.0;
            double phase = 2.0 * getAngle(edge.edgeStartVertex, edge.halfEdge);
            double cosPhase = Math.cos(phase);
            double sinPhase = Math.sin(phase);
            int activeStartVertex = activeOfVertexId[startVertexId];
            int activeEndVertex = activeOfVertexId[endVertexId];
            loadVector[2 * activeStartVertex] += edgeWeight * cosPhase;
            loadVector[2 * activeStartVertex + 1] += edgeWeight * sinPhase;
            phase = 2.0 * getAngle(edge.edgeEndVertex, edge.twin);
            cosPhase = Math.cos(phase);
            sinPhase = Math.sin(phase);
            loadVector[2 * activeEndVertex] += edgeWeight * cosPhase;
            loadVector[2 * activeEndVertex + 1] += edgeWeight * sinPhase;
        }
    }

    /**
     * Soft alignment load for feature and boundary edges, contributing
     * {@code featureAlignmentWeight · |e| · e^{i·n·θ}} at both endpoints of each
     * edge selected in {@link CrossField#alignmentEdges}. The result is dual-form,
     * so it adds straight onto the aligned solve's right-hand side.
     *
     * <p>
     * See also: KCP*13 Section 5
     */
    private void buildFeatureAlignmentLoad() {
        featureAlignmentLoad = new double[2 * vertexCount];
        List<Integer> sortedAlignmentEdgeIds = new ArrayList<>();
        for (int activeEdge = 0; activeEdge < solveAlignmentEdges.length; activeEdge++) {
            if (solveAlignmentEdges[activeEdge]) {
                sortedAlignmentEdgeIds.add(mesh.edgeIdAt(activeEdge));
            }
        }
        Collections.sort(sortedAlignmentEdgeIds);
        Vector3f start = new Vector3f();
        Vector3f end = new Vector3f();
        for (int edgeId : sortedAlignmentEdgeIds) {
            int halfEdge = mesh.edgeHalfEdge(edgeId);
            int twin = mesh.halfEdgeTwin(halfEdge);
            int startVertexId = mesh.halfEdgeVertex(halfEdge);
            int endVertexId = mesh.halfEdgeEndVertex(halfEdge);
            mesh.vertexPosition(startVertexId, start);
            mesh.vertexPosition(endVertexId, end);
            float edgeLength = end.distance(start);
            if (edgeLength < CrossField.EPSILON) {
                continue;
            }
            double contribution = featureAlignmentWeight * edgeLength;
            double phase = n * angleOfEdgeAtVertex(startVertexId, halfEdge, edgeId);
            int activeStartVertex = activeOfVertexId[startVertexId];
            featureAlignmentLoad[2 * activeStartVertex] += contribution * Math.cos(phase);
            featureAlignmentLoad[2 * activeStartVertex + 1] += contribution * Math.sin(phase);
            phase = n * angleOfEdgeAtVertex(endVertexId, twin, edgeId);
            int activeEndVertex = activeOfVertexId[endVertexId];
            featureAlignmentLoad[2 * activeEndVertex] += contribution * Math.cos(phase);
            featureAlignmentLoad[2 * activeEndVertex + 1] += contribution * Math.sin(phase);
        }
        double loadNormSquared = 0.0;
        for (double value : featureAlignmentLoad) {
            loadNormSquared += value * value;
        }
        Platforms.log("[n-field] feature alignment edges=%d load norm=%.6e%n",
                sortedAlignmentEdgeIds.size(), Math.sqrt(loadNormSquared));
    }

    /**
     * Rescaled tangent-frame angle of {@code edgeId} at {@code vertexId}. Prefers
     * the angle cached for {@code preferredHalfEdge}, falling back to the vertex's
     * own outgoing half-edge along the same edge; the fallback is only valid at
     * even n, where the n-fold phase is direction-insensitive.
     *
     * @param vertexId          vertex whose tangent frame the angle is measured in
     * @param preferredHalfEdge half-edge handle expected to originate at the vertex
     * @param edgeId            edge whose direction is being measured
     * @return rescaled angle in radians, or 0 if the edge is not incident
     */
    private double angleOfEdgeAtVertex(int vertexId, int preferredHalfEdge, int edgeId) {
        if (mesh.halfEdgeVertex(preferredHalfEdge) == vertexId
                && !Double.isNaN(angleInFrame[preferredHalfEdge])) {
            return angleInFrame[preferredHalfEdge];
        }
        int outgoingCount = mesh.vertexOutgoingHalfEdgeCount(vertexId);
        for (int i = 0; i < outgoingCount; i++) {
            int outgoingHalfEdge = mesh.vertexOutgoingHalfEdgeAt(vertexId, i);
            if (mesh.halfEdgeEdge(outgoingHalfEdge) == edgeId) {
                return getAngle(vertexId, outgoingHalfEdge);
            }
        }
        return 0.0;
    }

    /**
     * Solves {@code M^(2) q = q_tilde} for the PL 2-vector Hopf differential (KCP13
     * §6.1.2, Appendix D.5) and squares {@code q} into the degree-4 curvature
     * guidance field.
     */
    private void solveForHopfField() {
        int N = 2 * vertexCount;

        double loadNormSquared = 0.0;
        for (int i = 0; i < N; i++) {
            loadNormSquared += loadVector[i] * loadVector[i];
        }
        Platforms.log("[hopf]    load norm=%.6e%n", Math.sqrt(loadNormSquared));

        System.arraycopy(loadVector, 0, hopfMassMatrix.rightHandSide, 0, N);

        this.hopfField = new double[N]; // warm start 0; mutated in place into q
        AdaptiveSolver.PcgResult result = AdaptiveSolver.preconditionedConjugateGradient(
                hopfMassMatrix,
                this.hopfField,
                null, // no pinned DOFs: include all in the norms
                jacobi(hopfMassMatrix), // M^(2) is well-conditioned; Jacobi suffices
                10000,
                1e-8);
        System.out.println("[hopf]    PCG iters=" + result.iterations() + PCG_CONVERGED_SUFFIX + result.converged());

        for (int v = 0; v < vertexCount; v++) {
            double realCurvature = hopfField[2 * v];
            double imaginaryCurvature = hopfField[2 * v + 1];
            crossFieldGuidance[2 * v] = realCurvature * realCurvature - imaginaryCurvature * imaginaryCurvature;
            crossFieldGuidance[2 * v + 1] = 2.0 * realCurvature * imaginaryCurvature;
        }
    }

    /** Jacobi (diagonal) preconditioner: z = D^{-1} r, with D = diag(a). */
    private static Preconditioner jacobi(NormalMatrix a) {
        int n = a.size();
        double[] invDiag = new double[n];
        for (int i = 0; i < n; i++) {
            double d = a.diag(i);
            invDiag[i] = (d != 0.0) ? 1.0 / d : 0.0;
        }
        return (r, z) -> {
            for (int i = 0; i < n; i++) {
                z[i] = invDiag[i] * r[i];
            }
        };
    }

    /**
     * Assembles the complex Hermitian connection Laplacian and mass matrix,
     * realified, straight into CSR arrays over the vertex adjacency of the edge
     * graph. Both matrices share one sparsity structure, whose AMD ordering starts
     * on another thread before any value is integrated; no entry is boxed.
     */
    private void assemble() {
        int edgeCount = mesh.edgeCount();
        int[] edgeLowVertex = new int[edgeCount];
        int[] edgeHighVertex = new int[edgeCount];
        int[] incidenceStart = new int[vertexCount + 1];
        for (int activeEdge = 0; activeEdge < edgeCount; activeEdge++) {
            int edgeHalfEdge = mesh.edgeHalfEdge(mesh.edgeIdAt(activeEdge));
            int startVertex = activeOfVertexId[mesh.halfEdgeVertex(edgeHalfEdge)];
            int endVertex = activeOfVertexId[mesh.halfEdgeEndVertex(edgeHalfEdge)];
            edgeLowVertex[activeEdge] = Math.min(startVertex, endVertex);
            edgeHighVertex[activeEdge] = Math.max(startVertex, endVertex);
            if (startVertex != endVertex) {
                incidenceStart[startVertex + 1]++;
                incidenceStart[endVertex + 1]++;
            }
        }
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            incidenceStart[activeVertex + 1] += incidenceStart[activeVertex];
        }
        int[] incidentEdge = new int[incidenceStart[vertexCount]];
        int[] incidenceCursor = Arrays.copyOf(incidenceStart, vertexCount);
        for (int activeEdge = 0; activeEdge < edgeCount; activeEdge++) {
            if (edgeLowVertex[activeEdge] != edgeHighVertex[activeEdge]) {
                incidentEdge[incidenceCursor[edgeLowVertex[activeEdge]]++] = activeEdge;
                incidentEdge[incidenceCursor[edgeHighVertex[activeEdge]]++] = activeEdge;
            }
        }

        int[] neighborStart = new int[vertexCount + 1];
        int[] neighbor = new int[incidentEdge.length];
        int[] slotInLowRow = new int[edgeCount];
        int[] slotInHighRow = new int[edgeCount];
        int[] slotOfNeighbor = new int[vertexCount];
        int[] rowOfNeighborSlot = new int[vertexCount];
        Arrays.fill(rowOfNeighborSlot, -1);
        int slotCount = 0;
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            neighborStart[activeVertex] = slotCount;
            for (int incidence = incidenceStart[activeVertex]; incidence < incidenceStart[activeVertex
                    + 1]; incidence++) {
                int activeEdge = incidentEdge[incidence];
                boolean lowEnd = edgeLowVertex[activeEdge] == activeVertex;
                int other = lowEnd ? edgeHighVertex[activeEdge] : edgeLowVertex[activeEdge];
                if (rowOfNeighborSlot[other] != activeVertex) {
                    rowOfNeighborSlot[other] = activeVertex;
                    slotOfNeighbor[other] = slotCount;
                    neighbor[slotCount++] = other;
                }
                if (lowEnd) {
                    slotInLowRow[activeEdge] = slotOfNeighbor[other];
                } else {
                    slotInHighRow[activeEdge] = slotOfNeighbor[other];
                }
            }
        }
        neighborStart[vertexCount] = slotCount;

        int dofCount = 2 * vertexCount;
        int[] rowStart = new int[dofCount + 1];
        int[] rowColumn = new int[4 * slotCount];
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            int degree = neighborStart[activeVertex + 1] - neighborStart[activeVertex];
            int realRow = 4 * neighborStart[activeVertex];
            int imaginaryRow = realRow + 2 * degree;
            rowStart[2 * activeVertex] = realRow;
            rowStart[2 * activeVertex + 1] = imaginaryRow;
            for (int offset = 0; offset < degree; offset++) {
                int other = neighbor[neighborStart[activeVertex] + offset];
                rowColumn[realRow + 2 * offset] = 2 * other;
                rowColumn[realRow + 2 * offset + 1] = 2 * other + 1;
                rowColumn[imaginaryRow + 2 * offset] = 2 * other;
                rowColumn[imaginaryRow + 2 * offset + 1] = 2 * other + 1;
            }
        }
        rowStart[dofCount] = 4 * slotCount;

        if (!(openMesh && curvatureBias != 0.0)) {
            boolean[] frozen = system.frozen.clone();
            NormalMatrix pattern = new NormalMatrix(dofCount, rowStart, rowColumn,
                    new double[rowColumn.length], new double[dofCount], new double[dofCount]);
            orderingFrozen = frozen;
            pendingOrdering = CompletableFuture.supplyAsync(() -> {
                int[] compactOf = new int[dofCount];
                int freeCount = 0;
                for (int dof = 0; dof < dofCount; dof++) {
                    compactOf[dof] = frozen[dof] ? -1 : freeCount++;
                }
                return freeCount == 0 ? new int[0]
                        : SolverPermutation.computePermutation(pattern, frozen, compactOf,
                                freeCount, OrderingMethod.AMD);
            });
        }

        double[] diag = new double[vertexCount];
        double[] entryReal = new double[slotCount];
        double[] entryImaginary = new double[slotCount];
        double[] diagMass = new double[vertexCount];
        double[] massReal = new double[slotCount];
        double[] massImaginary = new double[slotCount];
        double[] hopfMassReal = new double[slotCount];
        double[] hopfMassImaginary = new double[slotCount];

        int faceCount = mesh.faceCount();
        double[] faceArea = new double[faceCount];
        int[] cornerActive = new int[3 * faceCount];
        int[] cornerFromSlot = new int[3 * faceCount];
        int[] cornerToSlot = new int[3 * faceCount];
        double[] cornerDiagonal = new double[3 * faceCount];
        double[] cornerEntryReal = new double[3 * faceCount];
        double[] cornerEntryImaginary = new double[3 * faceCount];
        double[] cornerMassReal = new double[3 * faceCount];
        double[] cornerMassImaginary = new double[3 * faceCount];
        double[] cornerHopfMassReal = new double[3 * faceCount];
        double[] cornerHopfMassImaginary = new double[3 * faceCount];
        transportAngle = new double[3 * faceCount];
        transportCosine = new double[3 * faceCount];
        transportSine = new double[3 * faceCount];
        IntStream.range(0, (faceCount + FACES_PER_TASK - 1) / FACES_PER_TASK).parallel()
                .forEach(task -> {
                    int[] halfEdge = new int[3];
                    int[] vertexId = new int[3];
                    int[] active = new int[3];
                    double[] edgeAngleDelta = new double[3];
                    Vector3f[] position = { new Vector3f(), new Vector3f(), new Vector3f() };
                    Vector3f edge0 = new Vector3f();
                    Vector3f edge1 = new Vector3f();
                    double[] stiffnessSeries = new double[STIFFNESS_SERIES_COUNT];
                    double[] stiff = new double[2];
                    for (int f = task * FACES_PER_TASK; f < Math.min(faceCount, (task + 1) * FACES_PER_TASK); f++) {
                        int fId = mesh.faceIdAt(f);
                        for (int corner = 0; corner < 3; corner++) {
                            halfEdge[corner] = mesh.faceHalfEdgeAt(fId, corner); // CCW: v0->v1->v2->v0
                            vertexId[corner] = mesh.halfEdgeVertex(halfEdge[corner]);
                            active[corner] = activeOfVertexId[vertexId[corner]];
                            mesh.vertexPosition(vertexId[corner], position[corner]);
                        }

                        for (int corner = 0; corner < 3; corner++) {
                            int twin = mesh.halfEdgeTwin(halfEdge[corner]);
                            double delta = getAngle(vertexId[(corner + 1) % 3], twin)
                                    - getAngle(vertexId[corner], halfEdge[corner]);
                            edgeAngleDelta[corner] = delta;
                            double angle = n * delta;
                            transportAngle[3 * f + corner] = angle;
                            transportCosine[3 * f + corner] = Math.cos(angle);
                            transportSine[3 * f + corner] = Math.sin(angle);
                        }
                        double holonomy = principal(transportAngle[3 * f] + transportAngle[3 * f + 1]
                                + transportAngle[3 * f + 2]);

                        edge0.set(position[1]).sub(position[0]);
                        edge1.set(position[2]).sub(position[0]);
                        double area = 0.5 * edge0.cross(edge1).length();
                        faceArea[f] = area;
                        if (area < EPS) {
                            continue;
                        }

                        for (int corner = 0; corner < 3; corner++) {
                            Vector3f toNext = edge0.set(position[(corner + 1) % 3]).sub(position[corner]);
                            Vector3f toPrev = edge1.set(position[(corner + 2) % 3]).sub(position[corner]);
                            double diagStiff = SectionIntegrals.stiffnessDiagonal(holonomy,
                                    toNext.lengthSquared(), toNext.dot(toPrev), toPrev.lengthSquared());
                            cornerActive[3 * f + corner] = active[corner];
                            cornerDiagonal[3 * f + corner] = diagStiff / area
                                    - curvatureBias * holonomy / 6.0;
                        }

                        double[] massOff = SectionIntegrals.massOffDiagonal(holonomy);
                        double[] hopfMassOff = SectionIntegrals.massOffDiagonal(principal(2.0
                                * (edgeAngleDelta[0] + edgeAngleDelta[1] + edgeAngleDelta[2])));
                        SectionIntegrals.stiffnessSeries(holonomy, stiffnessSeries);
                        for (int corner = 0; corner < 3; corner++) {
                            int from = active[corner];
                            int to = active[(corner + 1) % 3];
                            int opposite = (corner + 2) % 3;
                            Vector3f oppToFrom = edge0.set(position[corner]).sub(position[opposite]);
                            Vector3f oppToTo = edge1.set(position[(corner + 1) % 3])
                                    .sub(position[opposite]);

                            SectionIntegrals.stiffnessOffDiagonal(holonomy, stiffnessSeries,
                                    oppToFrom.lengthSquared(), oppToFrom.dot(oppToTo),
                                    oppToTo.lengthSquared(), stiff);

                            double entryRe = stiff[0] / area - curvatureBias * holonomy * massOff[0];
                            double entryIm = stiff[1] / area
                                    - curvatureBias * (holonomy * massOff[1] - 0.5);

                            int row = 3 * f + corner;
                            double cosRho = transportCosine[row];
                            double sinRho = transportSine[row];
                            cornerEntryReal[row] = entryRe * cosRho + entryIm * sinRho;
                            cornerEntryImaginary[row] = entryIm * cosRho - entryRe * sinRho;

                            int activeEdge = solveEdgeIdToActive[mesh.halfEdgeEdge(halfEdge[corner])];
                            cornerFromSlot[row] = from < to ? slotInLowRow[activeEdge]
                                    : slotInHighRow[activeEdge];
                            cornerToSlot[row] = from < to ? slotInHighRow[activeEdge]
                                    : slotInLowRow[activeEdge];

                            double massRe0 = area * massOff[0];
                            double massIm0 = area * massOff[1];
                            cornerMassReal[row] = massRe0 * cosRho + massIm0 * sinRho;
                            cornerMassImaginary[row] = massIm0 * cosRho - massRe0 * sinRho;
                            double hopfAngle = 2.0 * edgeAngleDelta[corner];
                            double cosHopf = Math.cos(hopfAngle);
                            double sinHopf = Math.sin(hopfAngle);
                            double hopfMassRe0 = area * hopfMassOff[0];
                            double hopfMassIm0 = area * hopfMassOff[1];
                            cornerHopfMassReal[row] = hopfMassRe0 * cosHopf + hopfMassIm0 * sinHopf;
                            cornerHopfMassImaginary[row] = hopfMassIm0 * cosHopf - hopfMassRe0 * sinHopf;
                        }
                    }
                });
        for (int f = 0; f < faceCount; f++) {
            double area = faceArea[f];
            if (area < EPS) {
                continue;
            }
            for (int row = 3 * f; row < 3 * f + 3; row++) {
                diag[cornerActive[row]] += cornerDiagonal[row];
                diagMass[cornerActive[row]] += area / 6.0;
            }
            for (int row = 3 * f; row < 3 * f + 3; row++) {
                int fromSlot = cornerFromSlot[row];
                int toSlot = cornerToSlot[row];
                entryReal[fromSlot] += cornerEntryReal[row];
                entryImaginary[fromSlot] += cornerEntryImaginary[row];
                entryReal[toSlot] += cornerEntryReal[row];
                entryImaginary[toSlot] -= cornerEntryImaginary[row];
                massReal[fromSlot] += cornerMassReal[row];
                massImaginary[fromSlot] += cornerMassImaginary[row];
                massReal[toSlot] += cornerMassReal[row];
                massImaginary[toSlot] -= cornerMassImaginary[row];
                hopfMassReal[fromSlot] += cornerHopfMassReal[row];
                hopfMassImaginary[fromSlot] += cornerHopfMassImaginary[row];
                hopfMassReal[toSlot] += cornerHopfMassReal[row];
                hopfMassImaginary[toSlot] -= cornerHopfMassImaginary[row];
            }
        }

        for (int v = 0; v < vertexCount; v++) {
            diag[v] += DEFAULT_SHIFT * diagMass[v];
        }

        this.energyMatrix = realify(diag, entryReal, entryImaginary, rowStart, rowColumn);
        this.massSystemMatrix = realify(diagMass, massReal, massImaginary, rowStart, rowColumn);
        this.hopfMassMatrix = realify(diagMass, hopfMassReal, hopfMassImaginary, rowStart, rowColumn);
    }

    /**
     * Realifies a Hermitian matrix held as a real diagonal and one complex entry
     * per neighbour slot: each entry c + id becomes the 2x2 block [[c, -d], [d,
     * c]].
     *
     * @param complexDiagonal real diagonal per active vertex
     * @param slotReal        real part of H[row][neighbour] per slot, in row order
     * @param slotImaginary   imaginary part of H[row][neighbour] per slot
     * @param rowStart        realified row starts, four values per slot
     * @param rowColumn       realified columns, shared by every matrix on this
     *                        pattern
     * @return the realified matrix, sharing {@code rowStart} and {@code rowColumn}
     */
    private NormalMatrix realify(double[] complexDiagonal, double[] slotReal,
            double[] slotImaginary, int[] rowStart, int[] rowColumn) {
        int dofCount = 2 * vertexCount;
        double[] realDiagonal = new double[dofCount];
        double[] rowValue = new double[rowColumn.length];
        for (int activeVertex = 0; activeVertex < vertexCount; activeVertex++) {
            realDiagonal[2 * activeVertex] = complexDiagonal[activeVertex];
            realDiagonal[2 * activeVertex + 1] = complexDiagonal[activeVertex];
            int realRow = rowStart[2 * activeVertex];
            int imaginaryRow = rowStart[2 * activeVertex + 1];
            int firstSlot = realRow / 4;
            for (int offset = 0; offset < (imaginaryRow - realRow) / 2; offset++) {
                double real = slotReal[firstSlot + offset];
                double imaginary = slotImaginary[firstSlot + offset];
                rowValue[realRow + 2 * offset] = real;
                rowValue[realRow + 2 * offset + 1] = -imaginary;
                rowValue[imaginaryRow + 2 * offset] = imaginary;
                rowValue[imaginaryRow + 2 * offset + 1] = real;
            }
        }
        return new NormalMatrix(dofCount, rowStart, rowColumn, rowValue, realDiagonal,
                new double[dofCount]);
    }

    /**
     * Solve for the globally smoothest direction field via inverse power iteration
     * on the generalized eigenproblem {@code A u = lambda M u} (KCP13 Algorithm 2).
     */
    public void solveSmoothest() {
        PowerIteration iteration = new PowerIteration(system, energyMatrix, massSystemMatrix,
                DEFAULT_POWER_ITERATIONS);
        iteration.run();
        uReal = new double[vertexCount];
        uImaginary = new double[vertexCount];
        if (!iteration.factored) {
            return;
        }
        double[] u = system.solution;
        for (int v = 0; v < vertexCount; v++) {
            uReal[v] = u[2 * v];
            uImaginary[v] = u[2 * v + 1];
        }
        fieldAngle = new double[vertexCount];
        for (int v = 0; v < vertexCount; v++) {
            fieldAngle[v] = Math.atan2(uImaginary[v], uReal[v]) / n;
        }
    }

    /**
     * Solves {@code (A - tM) u = M g (+ feature load)} by one sparse Cholesky
     * factorization and back-substitution (KCP13 Sec. 7), then mass-normalizes u
     * into the field angles. At {@code t = 0} it takes
     * {@link #pendingFactorization} when {@link #solveField} started one.
     *
     * @param t eigenvalue shift; 0 factors the energy matrix itself
     */
    private void solveAligned(double t) {
        int N = 2 * vertexCount;

        NormalMatrix shifted = (t == 0.0)
                ? energyMatrix
                : energyMatrix.subtract(massSystemMatrix.scale(t));

        DirectSolver.CholeskyHandle handle = null;
        CompletableFuture<DirectSolver.CholeskyHandle> factoring = pendingFactorization;
        pendingFactorization = null;
        if (factoring != null) {
            try {
                handle = factoring.join();
            } catch (CompletionException failure) {
                if (failure.getCause() instanceof RuntimeException cause) {
                    throw cause;
                }
                throw failure;
            }
            if (t != 0.0) {
                DirectSolver.releaseHandle(handle);
                handle = null;
            }
        }

        for (int i = 0; i < N; i++) {
            shifted.rightHandSide[i] = massSystemMatrix.rowDot(i, crossFieldGuidance);
        }
        if (featureAlignmentLoad != null) {
            for (int i = 0; i < N; i++) {
                shifted.rightHandSide[i] += featureAlignmentLoad[i];
            }
        }

        double[] x = system.solution;
        Arrays.fill(x, 0.0);
        if (openMesh && curvatureBias != 0.0) {
            AdaptiveSolver.preconditionedConjugateGradient(shifted, x, null, jacobi(shifted),
                    ALIGNED_CONJUGATE_GRADIENT_ITERATIONS, ALIGNED_CONJUGATE_GRADIENT_TOLERANCE);
        } else {
            if (handle == null) {
                handle = DirectSolver.factorize(shifted, system.frozen, OrderingMethod.AMD);
            }
            DirectSolver.solveCompact(handle, shifted, shifted.rightHandSide, x, x, system.frozen);
            DirectSolver.releaseHandle(handle);
        }

        massNormalize(x, massSystemMatrix);

        uReal = new double[vertexCount];
        uImaginary = new double[vertexCount];
        for (int v = 0; v < vertexCount; v++) {
            uReal[v] = x[2 * v];
            uImaginary[v] = x[2 * v + 1];
        }
        fieldAngle = new double[vertexCount];
        for (int v = 0; v < vertexCount; v++) {
            fieldAngle[v] = Math.atan2(uImaginary[v], uReal[v]) / n;
        }
    }

    private static void massNormalize(double[] v, NormalMatrix mass) {
        double quadratic = 0.0;
        for (int i = 0; i < v.length; i++) {
            quadratic += v[i] * mass.rowDot(i, v); // v^T M v
        }
        double scale = Math.sqrt(Math.max(quadratic, EPS));
        for (int i = 0; i < v.length; i++) {
            v[i] /= scale;
        }
    }

    private int[] computeTriangleIndices(double[] edgeOmega) {
        int count = mesh.faceCount();
        int[] index = new int[count];
        Platforms.get().parallel(IntStream.range(0, (count + FACES_PER_TASK - 1) / FACES_PER_TASK))
                .forEach(task -> {
                    for (int f = task * FACES_PER_TASK; f < Math.min(count, (task + 1) * FACES_PER_TASK); f++) {
                        int fId = mesh.faceIdAt(f);
                        double sumOmega = 0.0;
                        double rhoProd = 0.0;
                        int corners = mesh.faceHalfEdgeCount(fId);
                        for (int c = 0; c < corners; c++) {
                            int he = mesh.faceHalfEdgeAt(fId, c);
                            int twin = mesh.halfEdgeTwin(he);
                            int aId = mesh.halfEdgeVertex(he);
                            int bId = mesh.halfEdgeEndVertex(he);
                            rhoProd += n * (getAngle(bId, twin) - getAngle(aId, he));
                            int edgeId = mesh.halfEdgeEdge(he);
                            double omega = edgeOmega[solveEdgeIdToActive[edgeId]];
                            sumOmega += he == mesh.edgeHalfEdge(edgeId) ? omega : -omega;
                        }
                        double holonomy = principal(rhoProd);
                        index[f] = (int) Math.round((sumOmega + holonomy) / (2.0 * Math.PI));
                    }
                });
        return index;
    }

    /**
     * Compute the cotangent of the opposite angle of a face.
     *
     * @param faceId the id of the face
     * @param pId    the id of the first vertex
     * @param qId    the id of the second vertex
     * @return the cotangent of the opposite angle of the face
     */
    public double coTangentOpposite(int faceId, int pId, int qId) {
        int[] faceVertices = faceVertices(faceId);
        int oppId = -1;
        for (int id : faceVertices) {
            if (id != pId && id != qId) {
                oppId = id;
            }
        }
        Vector3f o = mesh.vertexPosition(oppId);
        Vector3f a = new Vector3f(mesh.vertexPosition(pId)).sub(o);
        Vector3f b = new Vector3f(mesh.vertexPosition(qId)).sub(o);
        double dot = a.dot(b);
        double cross = new Vector3f(a).cross(b).length();
        return dot / Math.max(cross, EPS);
    }

    private int[] faceVertices(int fId) {
        int[] hes = orderedFaceHalfEdges(fId);
        return new int[] {
                mesh.halfEdgeVertex(hes[0]),
                mesh.halfEdgeVertex(hes[1]),
                mesh.halfEdgeVertex(hes[2])
        };
    }

    private int[] orderedFaceHalfEdges(int fId) {
        int count = mesh.faceHalfEdgeCount(fId);
        int[] hes = new int[count];
        for (int i = 0; i < count; i++) {
            hes[i] = mesh.faceHalfEdgeAt(fId, i);
        }
        return hes;
    }

    private static double principal(double a) {
        double r = a > -2.0 * Math.PI && a < 2.0 * Math.PI ? a : a % (2.0 * Math.PI);
        if (r <= -Math.PI)
            r += 2.0 * Math.PI;
        if (r > Math.PI)
            r -= 2.0 * Math.PI;
        return r;
    }

    private double getAngle(int vId, int he) {
        double angle = angleInFrame[he];
        return mesh.halfEdgeVertex(he) == vId && !Double.isNaN(angle) ? angle : 0.0;
    }

    /**
     * Converts the vertex solution into a per-face {@link CrossField} with exact
     * KCP13 holonomy. Every singular triangle ({@code triangleIndex != 0}) is split
     * 1-to-3 at its barycenter so each singularity owns its own valence-3/5 vertex
     * (KCP13 §6.1.3, BZK09 §3).
     *
     * @return the populated cross field on the original or barycentrically split mesh
     */
    public CrossField populate() {
        int edgeCount = mesh.edgeCount();
        double[] edgeOmega1 = new double[edgeCount];
        for (int activeEdge1 = 0; activeEdge1 < edgeCount; activeEdge1++) {
            int edgeId1 = mesh.edgeIdAt(activeEdge1);
            int halfEdge1 = mesh.edgeHalfEdge(edgeId1);
            int twin1 = mesh.halfEdgeTwin(halfEdge1);
            int startId = mesh.halfEdgeVertex(halfEdge1);
            int endId = mesh.halfEdgeEndVertex(halfEdge1);
            double psiStart1 = fieldAngle[activeOfVertexId[startId]] - getAngle(startId, halfEdge1);
            double psiEnd = fieldAngle[activeOfVertexId[endId]] - getAngle(endId, twin1);
            edgeOmega1[activeEdge1] = principal(n * (psiEnd - psiStart1));
        }
        double[] edgeOmega = edgeOmega1;
        triangleIndex = computeTriangleIndices(edgeOmega);

        int singularFaceCount = 0;
        int triangleSum = 0;
        for (int face = 0; face < triangleIndex.length; face++) {
            if (triangleIndex[face] != 0) {
                singularFaceCount++;
                triangleSum += triangleIndex[face];
            }
        }

        HalfEdgeMesh outMesh;
        CrossField outField;
        int[] splitChildFirstFace = null;
        if (singularFaceCount == 0) {
            outMesh = mesh;
            outField = new CrossField(mesh);
            System.arraycopy(solveAlignmentEdges, 0, outField.alignmentEdges.data(), 0,
                    solveAlignmentEdges.length);
            outputAlignmentByEdgeId = alignmentByEdgeId;
        } else {
            HalfEdgeMesh copy = FeatureCornerSplit.copyOf(mesh);
            int alignLayer = copy.declareEdgeLayer(NOT_ALIGNMENT);
            for (int activeEdge = 0; activeEdge < solveAlignmentEdges.length; activeEdge++) {
                if (!solveAlignmentEdges[activeEdge]) {
                    continue;
                }
                int halfEdge = mesh.edgeHalfEdge(mesh.edgeIdAt(activeEdge));
                int copyEdge = copy.edgeBetween(
                        activeOfVertexId[mesh.halfEdgeVertex(halfEdge)],
                        activeOfVertexId[mesh.halfEdgeEndVertex(halfEdge)]);
                copy.edgeLayers[alignLayer][copyEdge] = ALIGNMENT;
            }
            splitChildFirstFace = new int[triangleIndex.length];
            Arrays.fill(splitChildFirstFace, -1);
            Vector3f p0 = new Vector3f();
            Vector3f p1 = new Vector3f();
            Vector3f p2 = new Vector3f();
            Vector3f centroid = new Vector3f();
            Vector3f parentNormal = new Vector3f();
            for (int activeFace = 0; activeFace < triangleIndex.length; activeFace++) {
                if (triangleIndex[activeFace] == 0) {
                    continue;
                }
                copy.vertexPosition(copy.faceVertexAt(activeFace, 0), p0);
                copy.vertexPosition(copy.faceVertexAt(activeFace, 1), p1);
                copy.vertexPosition(copy.faceVertexAt(activeFace, 2), p2);
                copy.faceNormal(activeFace, parentNormal);
                centroid.set(p0).add(p1).add(p2).div(HalfEdgeMesh.TRIANGLE_CORNERS);
                int firstChild = copy.faceIdBound();
                splitChildFirstFace[activeFace] = firstChild;
                int centerVertex = copy.splitFace(activeFace, centroid);
                copy.vertexNormals.set(centerVertex, parentNormal);
                for (int corner = 0; corner < HalfEdgeMesh.TRIANGLE_CORNERS; corner++) {
                    copy.faceNormals.set(firstChild + corner, parentNormal);
                }
            }
            outMesh = copy;
            outField = new CrossField(copy);
            int[] alignmentLayer = copy.edgeLayers[alignLayer];
            outputAlignmentByEdgeId = new boolean[copy.edgeIdBound()];
            for (int activeEdge = 0; activeEdge < outField.edgeCount; activeEdge++) {
                int edgeId = copy.edgeIdAt(activeEdge);
                boolean aligned = alignmentLayer[edgeId] == ALIGNMENT;
                outField.alignmentEdges.data()[activeEdge] = aligned;
                outputAlignmentByEdgeId[edgeId] = aligned;
            }
        }

        populateFramesAndTransport(outField);
        double[] halfEdgeMidAngle = new double[idSpace(outMesh.halfEdgeCount(),
                outMesh::halfEdgeIdAt)];
        int[] splitChildren = splitChildFirstFace;
        int origFaceCount = mesh.faceCount();
        IntStream.range(0, (origFaceCount + FACES_PER_TASK - 1) / FACES_PER_TASK).parallel()
                .forEach(task -> {
                    double[] psiStart = new double[HalfEdgeMesh.TRIANGLE_CORNERS];
                    double[] omega = new double[HalfEdgeMesh.TRIANGLE_CORNERS];
                    double[] gamma = new double[HalfEdgeMesh.TRIANGLE_CORNERS];
                    double[] deltaTheta = new double[HalfEdgeMesh.TRIANGLE_CORNERS];
                    Vector3f startPos = new Vector3f();
                    Vector3f endPos = new Vector3f();
                    Vector3f edgeVec = new Vector3f();
                    int end = Math.min(origFaceCount, (task + 1) * FACES_PER_TASK);
                    for (int origFace = task * FACES_PER_TASK; origFace < end; origFace++) {
                        int origFaceId = mesh.faceIdAt(origFace);
                        for (int corner = 0; corner < HalfEdgeMesh.TRIANGLE_CORNERS; corner++) {
                            int he = mesh.faceHalfEdgeAt(origFaceId, corner);
                            int vertexId = mesh.halfEdgeVertex(he);
                            psiStart[corner] = fieldAngle[activeOfVertexId[vertexId]]
                                    - getAngle(vertexId, he);
                            int edgeId = mesh.halfEdgeEdge(he);
                            double edgeTurn = edgeOmega[solveEdgeIdToActive[edgeId]];
                            omega[corner] = he == mesh.edgeHalfEdge(edgeId) ? edgeTurn : -edgeTurn;
                            int solveMetricHe = metricHalfEdge(mesh, solveEdgeIdToActive, he);
                            int tail = metric.halfEdgeTail[solveMetricHe];
                            double angleSum = metric.vertexAngleSum[tail];
                            gamma[corner] = metric.vertexIsBoundary[tail] || angleSum < EPS
                                    ? 0.0
                                    : metric.cornerAngle(solveMetricHe)
                                            * (2.0 * Math.PI / angleSum - 1.0);
                        }
                        for (int corner = 0; corner < HalfEdgeMesh.TRIANGLE_CORNERS; corner++) {
                            int prev = (corner + 2) % HalfEdgeMesh.TRIANGLE_CORNERS;
                            deltaTheta[corner] = gamma[corner]
                                    + (omega[prev] + omega[corner]) / (2.0 * n);
                        }
                        if (splitChildren == null || splitChildren[origFace] < 0) {
                            int outFaceId = splitChildren == null ? origFaceId : origFace;
                            int outFaceActive = outField.faceIdToActive[outFaceId];
                            int outHe0 = outMesh.faceHalfEdgeAt(outFaceId, 0);
                            double baseAngle = angleInFace(outField, outFaceId, outFaceActive,
                                    outHe0, startPos, endPos, edgeVec);
                            double m0 = principal(baseAngle + psiStart[0] + omega[0] / (2.0 * n));
                            double m1 = m0 + deltaTheta[1];
                            double m2 = m1 + deltaTheta[2];
                            outField.theta[outFaceActive] = (float) ((m0 + m1 + m2)
                                    / HalfEdgeMesh.TRIANGLE_CORNERS);
                            halfEdgeMidAngle[outHe0] = m0;
                            halfEdgeMidAngle[outMesh.faceHalfEdgeAt(outFaceId, 1)] = m1;
                            halfEdgeMidAngle[outMesh.faceHalfEdgeAt(outFaceId, 2)] = m2;
                        } else {
                            int firstChild = splitChildren[origFace];
                            for (int corner = 0; corner < HalfEdgeMesh.TRIANGLE_CORNERS; corner++) {
                                int childFaceId = firstChild + corner;
                                int childActive = outField.faceIdToActive[childFaceId];
                                int outerHe = outMesh.faceHalfEdgeAt(childFaceId, 0);
                                double baseAngle = angleInFace(outField, childFaceId, childActive,
                                        outerHe, startPos, endPos, edgeVec);
                                double midOuter = principal(baseAngle + psiStart[corner]
                                        + omega[corner] / (2.0 * n));
                                int nextCorner = (corner + 1) % HalfEdgeMesh.TRIANGLE_CORNERS;
                                outField.theta[childActive] = (float) midOuter;
                                halfEdgeMidAngle[outerHe] = midOuter;
                                halfEdgeMidAngle[outMesh.faceHalfEdgeAt(childFaceId, 1)] = midOuter
                                        + 0.5 * deltaTheta[nextCorner];
                                halfEdgeMidAngle[outMesh.faceHalfEdgeAt(childFaceId, 2)] = midOuter
                                        - 0.5 * deltaTheta[corner];
                            }
                        }
                    }
                });

        for (int eAi = 0; eAi < outField.edgeCount; eAi++) {
            int eId = outMesh.edgeIdAt(eAi);
            if (outMesh.isBoundaryEdge(eId)) {
                outField.periodJump[eAi] = 0;
                continue;
            }
            int he = outMesh.edgeHalfEdge(eId);
            int twin = outMesh.halfEdgeTwin(he);
            double resid = halfEdgeMidAngle[twin] - halfEdgeMidAngle[he] - outField.kappa[eAi];
            outField.periodJump[eAi] = (int) Math.round(resid / (Math.PI / 2.0));
        }
        extractSingularities(outField, vertexCount, metric.vertexAngleSum);

        int indexSum4 = 0;
        for (int v = 0; v < outField.singularityIndex4.length(); v++) {
            indexSum4 += outField.singularityIndex4.get(v);
        }
        int singularityCount = outField.singularityCount();
        int eulerCharacteristic = outMesh.vertexCount() - outField.edgeCount + outField.faceCount;
        Platforms.log("[n-field] singularities=%d indexSum4=%d fourChi=%d%n",
                singularityCount, indexSum4, 4 * eulerCharacteristic);
        Platforms.log("[n-field] raw triangle indices: nonzero=%d sum=%d%n",
                singularFaceCount, triangleSum);
        requirePoincareHopf(indexSum4, triangleSum, eulerCharacteristic);
        outField.system = system;
        this.cf = outField;
        return outField;
    }

    /**
     * Refuses indices that break the discrete Poincaré-Hopf theorem on a closed
     * mesh: KCP13's triangle indices and the vertex cones must each sum to
     * {@code nχ}. KCP13 states it for closed meshes only, so a mesh with boundary
     * is not checked. See also: KCP13 Appendix B
     *
     * @param coneIndexSum        sum of the vertex cones' index times {@code n}
     * @param triangleIndexSum    sum of KCP13's per-triangle indices
     * @param eulerCharacteristic the mesh's {@code χ}
     * @throws IllegalStateException when either sum differs from {@code nχ}
     */
    private void requirePoincareHopf(int coneIndexSum, int triangleIndexSum, int eulerCharacteristic) {
        if (openMesh) {
            return;
        }
        int expected = n * eulerCharacteristic;
        if (coneIndexSum != expected || triangleIndexSum != expected) {
            throw new IllegalStateException("cross field breaks KCP13 Appendix B's discrete"
                    + " Poincare-Hopf theorem: triangle indices sum to " + triangleIndexSum
                    + " and vertex cones to " + coneIndexSum + ", but n*chi = " + expected);
        }
    }
}
