package ixdar.geometry.mesh.csg;

import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import com.cadoodlecad.manifold.ManifoldBindings;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.numeric.graph.UnionFind;

/**
 * {@link MeshBooleanBackend} backed by the Manifold CSG kernel, whose exact predicates guarantee a
 * closed two-manifold result. The only class that names {@code manifold3d}.
 *
 * <p>Each operand is stamped as an original before the boolean so the output's run table names
 * it; the run and face tables then drive {@link BooleanFaceProvenance}.
 */
public final class ManifoldMeshBooleanBackend implements MeshBooleanBackend {

    public static final int THREE = 3;

    public static final ManifoldBindings BINDINGS;

    public static final ManifoldProvenanceBindings PROVENANCE;

    static {
        PrintStream console = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));
        try {
            BINDINGS = new ManifoldBindings();
            PROVENANCE = new ManifoldProvenanceBindings(BINDINGS);
        } catch (Throwable failure) {
            throw new IllegalStateException("Manifold natives failed to load", failure);
        } finally {
            System.setOut(console);
        }
    }

    /** {@inheritDoc}. */
    @Override
    public MeshBooleanResult compute(QuadTriangulation operandA, QuadTriangulation operandB,
            BooleanOperation operation) {
        int operationType = switch (operation) {
            case UNION -> ManifoldBindings.OPTYPE_UNION;
            case DIFFERENCE -> ManifoldBindings.OPTYPE_DIFFERENCE;
            case INTERSECTION -> ManifoldBindings.OPTYPE_INTERSECTION;
        };

        boolean batch = operandB == null && operation == BooleanOperation.UNION;
        int channels = operandA.cornerU != null || !batch && operandB.cornerU != null
                ? BooleanVertexProperties.POSITION_AND_UV_CHANNELS
                : THREE;

        QuadTriangulation[] operands = batch ? new QuadTriangulation[] {operandA}
                : new QuadTriangulation[] {operandA, operandB};
        OperandShellOverlap first = new OperandShellOverlap(operandA);
        first.separateMeetingBoxes = batch;
        ManifoldMeshExport[][] originals = new ManifoldMeshExport[operands.length][];
        int[][] originalIds = new int[operands.length][];
        ManifoldMeshExport solved;
        try (Arena arena = Arena.ofConfined()) {
            List<MemorySegment> owned = new ArrayList<>();
            MemorySegment[] solids = new MemorySegment[operands.length];
            try {
                for (int operand = 0; operand < operands.length; operand++) {
                    BooleanVertexProperties properties = new BooleanVertexProperties(operands[operand], channels).build();
                    OperandShellOverlap overlap = operand == 0 ? first : new OperandShellOverlap(operands[operand]);
                    long[][] layers = overlap.layeredCorners(properties.triangleCorners);
                    MemorySegment[] stamped = new MemorySegment[layers.length];
                    originals[operand] = new ManifoldMeshExport[layers.length];
                    originalIds[operand] = new int[layers.length];
                    for (int layer = 0; layer < layers.length; layer++) {
                        MemorySegment imported = PROVENANCE.importProperties(properties.vertexProperties,
                                layers[layer], channels, arena);
                        try {
                            ManifoldBindings.ManifoldError status = BINDINGS.status(imported);
                            if (status != ManifoldBindings.ManifoldError.NO_ERROR) {
                                throw new IllegalStateException("Manifold rejected a boolean operand with status "
                                        + status);
                            }
                            stamped[layer] = PROVENANCE.asOriginal(imported, arena);
                            owned.add(stamped[layer]);
                        } finally {
                            PROVENANCE.destructSolid(imported);
                        }
                        originalIds[operand][layer] = PROVENANCE.originalId(stamped[layer]);
                        originals[operand][layer] = PROVENANCE.export(stamped[layer]);
                    }
                    solids[operand] = layers.length == 1 ? stamped[0] : PROVENANCE.union(stamped, arena);
                    if (layers.length > 1) {
                        owned.add(solids[operand]);
                    }
                }
                MemorySegment result = batch ? solids[0] : BINDINGS.booleanOp(solids[0], solids[1], operationType);
                try {
                    ManifoldBindings.ManifoldError status = BINDINGS.status(result);
                    if (status != ManifoldBindings.ManifoldError.NO_ERROR) {
                        throw new IllegalStateException("Manifold boolean failed with status "
                                + status);
                    }
                    solved = PROVENANCE.export(result);
                } finally {
                    if (!batch) {
                        BINDINGS.delete(result);
                    }
                }
            } finally {
                for (MemorySegment solid : owned) {
                    PROVENANCE.destructSolid(solid);
                }
            }
        } catch (IllegalStateException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Manifold boolean failed", failure);
        }

        BooleanFaceProvenance provenance = new BooleanFaceProvenance(operandA, originals[0],
                originalIds[0], operandB, batch ? new ManifoldMeshExport[0] : originals[1],
                batch ? new int[0] : originalIds[1], solved).build();
        FlatTriangleFlips cleanup = new FlatTriangleFlips(solved);
        boolean[] collapsed = cleanup.weld();
        cleanup.flip(collapsed, provenance);
        int vertexCount = solved.vertexCount();
        int stride = solved.propertiesPerVertex;
        int[] weldTarget = UnionFind.singletons(vertexCount);
        if (channels > THREE) {
            for (int merge = 0; merge < solved.mergeFromVertex.length; merge++) {
                weldTarget[(int) solved.mergeFromVertex[merge]] = (int) solved.mergeToVertex[merge];
            }
        }
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int[] meshVertex = new int[vertexCount];
        Arrays.fill(meshVertex, -1);
        int triangleCount = solved.triangleCount();
        int[] keptTriangles = IntStream.range(0, triangleCount).filter(triangle -> !collapsed[triangle]).toArray();
        for (int triangle : keptTriangles) {
            int[] face = new int[THREE];
            for (int corner = 0; corner < THREE; corner++) {
                int root = UnionFind.find(weldTarget, (int) solved.triangleCorners[triangle * THREE + corner]);
                if (meshVertex[root] < 0) {
                    meshVertex[root] = mesh.addVertex((float) solved.vertexProperties[root * stride],
                            (float) solved.vertexProperties[root * stride + 1],
                            (float) solved.vertexProperties[root * stride + 2]);
                }
                face[corner] = meshVertex[root];
            }
            mesh.addFace(face[0], face[1], face[2]);
        }
        mesh.computeNormals();

        double[] cornerU = null;
        double[] cornerV = null;
        if (channels > THREE && stride >= channels) {
            cornerU = new double[keptTriangles.length * THREE];
            cornerV = new double[keptTriangles.length * THREE];
            for (int kept = 0; kept < keptTriangles.length; kept++) {
                int triangle = keptTriangles[kept];
                for (int corner = 0; corner < THREE; corner++) {
                    int index = kept * THREE + corner;
                    cornerU[index] = solved.cornerCoordinate(triangle, corner, THREE);
                    cornerV[index] = solved.cornerCoordinate(triangle, corner, THREE + 1);
                }
            }
        }

        if (cornerU != null) {
            clearUntexturedCorners(cornerU, cornerV, provenance, operands, keptTriangles);
        }
        mesh.recordSources(null, null, Arrays.stream(keptTriangles).map(t -> provenance.faceSourceQuad[t]).toArray());
        mesh.recordOperands(null, Arrays.stream(keptTriangles).map(t -> provenance.faceSourceOperand[t]).toArray());
        mesh.writeFaceLayer(MeshBooleanResult.FACE_ORIGIN_LAYER,
                Arrays.stream(keptTriangles).map(t -> provenance.faceOrigin[t]).toArray());
        if (batch) {
            int[] shellByFace = new int[operandA.mesh.faceIdBound()];
            for (int triangle = 0; triangle < operandA.triangleSourceFace.length; triangle++) {
                shellByFace[operandA.triangleSourceFace[triangle]] = first.shellOfVertex[operandA.triangles[triangle * THREE]];
            }
            mesh.writeFaceLayer(MeshBooleanResult.SOURCE_SHELL, Arrays.stream(keptTriangles)
                    .map(index -> provenance.faceSourceQuad[index])
                    .map(face -> face < 0 ? -1 : shellByFace[face]).toArray());
        }
        return new MeshBooleanResult(mesh, cornerU, cornerV);
    }

    /** {@inheritDoc}. */
    @Override
    public String solidStatus(QuadTriangulation operand) {
        try (Arena arena = Arena.ofConfined()) {
            BooleanVertexProperties properties = new BooleanVertexProperties(operand, THREE).build();
            MemorySegment imported = PROVENANCE.importProperties(properties.vertexProperties,
                    properties.triangleCorners, THREE, arena);
            try {
                return BINDINGS.status(imported).name();
            } finally {
                PROVENANCE.destructSolid(imported);
            }
        } catch (Throwable failure) {
            throw new IllegalStateException("Manifold could not import the mesh", failure);
        }
    }

    /**
     * Put NaN back on every output face whose source face had no texture coordinates, an
     * untextured operand's or a hole-fill triangle's: the kernel interpolated only the finite
     * stand-in {@link BooleanVertexProperties} gave those corners.
     *
     * @param cornerU interpolated {@code u} per output corner, cleared in place
     * @param cornerV interpolated {@code v} per output corner, cleared in place
     * @param provenance source operand and source face of every output face
     * @param keptTriangles kernel triangle per surviving face
     * @param operands the operands, indexed by {@link MeshBooleanResult#ORIGIN_A} and
     *     {@link MeshBooleanResult#ORIGIN_B}
     */
    private static void clearUntexturedCorners(double[] cornerU, double[] cornerV,
            BooleanFaceProvenance provenance, QuadTriangulation[] operands, int[] keptTriangles) {
        boolean[][] untexturedFace = new boolean[operands.length][];
        for (int operand = 0; operand < operands.length; operand++) {
            QuadTriangulation source = operands[operand];
            if (source.cornerU == null) {
                continue;
            }
            int maximumFaceId = -1;
            for (int faceId : source.triangleSourceFace) {
                maximumFaceId = Math.max(maximumFaceId, faceId);
            }
            untexturedFace[operand] = new boolean[maximumFaceId + 1];
            for (int corner = 0; corner < source.cornerU.length; corner++) {
                if (!Double.isFinite(source.cornerU[corner])
                        || !Double.isFinite(source.cornerV[corner])) {
                    untexturedFace[operand][source.triangleSourceFace[corner / THREE]] = true;
                }
            }
        }
        for (int face = 0; face < keptTriangles.length; face++) {
            int operand = provenance.faceSourceOperand[keptTriangles[face]];
            int sourceFace = provenance.faceSourceQuad[keptTriangles[face]];
            if (operand < 0 || sourceFace < 0) {
                continue;
            }
            boolean[] untextured = untexturedFace[operand];
            if (untextured == null || untextured[sourceFace]) {
                Arrays.fill(cornerU, face * THREE, face * THREE + THREE, Double.NaN);
                Arrays.fill(cornerV, face * THREE, face * THREE + THREE, Double.NaN);
            }
        }
    }
}
