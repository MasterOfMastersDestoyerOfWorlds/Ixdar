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

        int channels = operandA.cornerU != null || operandB.cornerU != null
                ? BooleanVertexProperties.POSITION_AND_UV_CHANNELS
                : THREE;

        QuadTriangulation[] operands = {operandA, operandB};
        ManifoldMeshExport[][] originals = new ManifoldMeshExport[operands.length][];
        int[][] originalIds = new int[operands.length][];
        ManifoldMeshExport solved;
        try (Arena arena = Arena.ofConfined()) {
            List<MemorySegment> owned = new ArrayList<>();
            MemorySegment[] solids = new MemorySegment[operands.length];
            try {
                for (int operand = 0; operand < operands.length; operand++) {
                    BooleanVertexProperties properties = new BooleanVertexProperties(operands[operand], channels).build();
                    long[][] layers = new OperandShellOverlap(operands[operand])
                            .layeredCorners(properties.triangleCorners);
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
                MemorySegment result = BINDINGS.booleanOp(solids[0], solids[1], operationType);
                try {
                    ManifoldBindings.ManifoldError status = BINDINGS.status(result);
                    if (status != ManifoldBindings.ManifoldError.NO_ERROR) {
                        throw new IllegalStateException("Manifold boolean failed with status "
                                + status);
                    }
                    solved = PROVENANCE.export(result);
                } finally {
                    BINDINGS.delete(result);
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

        FlatTriangleFlips cleanup = new FlatTriangleFlips(solved);
        boolean[] collapsed = cleanup.weld();
        cleanup.flip(collapsed);
        int vertexCount = solved.vertexCount();
        int stride = solved.propertiesPerVertex;
        int[] weldTarget = new int[vertexCount];
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            weldTarget[vertex] = vertex;
        }
        if (channels > THREE) {
            for (int merge = 0; merge < solved.mergeFromVertex.length; merge++) {
                weldTarget[(int) solved.mergeFromVertex[merge]] = (int) solved.mergeToVertex[merge];
            }
        }
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int[] meshVertex = new int[vertexCount];
        Arrays.fill(meshVertex, -1);
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            int root = vertex;
            while (weldTarget[root] != root) {
                root = weldTarget[root];
            }
            weldTarget[vertex] = root;
        }
        int triangleCount = solved.triangleCount();
        int[] keptTriangles = IntStream.range(0, triangleCount).filter(triangle -> !collapsed[triangle]).toArray();
        for (int triangle : keptTriangles) {
            int[] face = new int[THREE];
            for (int corner = 0; corner < THREE; corner++) {
                int root = weldTarget[(int) solved.triangleCorners[triangle * THREE + corner]];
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
            cornerU = new double[triangleCount * THREE];
            cornerV = new double[triangleCount * THREE];
            for (int triangle = 0; triangle < triangleCount; triangle++) {
                for (int corner = 0; corner < THREE; corner++) {
                    int index = triangle * THREE + corner;
                    cornerU[index] = solved.cornerCoordinate(triangle, corner, THREE);
                    cornerV[index] = solved.cornerCoordinate(triangle, corner, THREE + 1);
                }
            }
        }

        BooleanFaceProvenance provenance = new BooleanFaceProvenance(operandA, originals[0],
                originalIds[0], operandB, originals[1], originalIds[1], solved).build();
        if (cornerU != null) {
            clearUntexturedCorners(cornerU, cornerV, provenance,
                    new QuadTriangulation[] {operandA, operandB});
        }
        mesh.recordSources(null, null, Arrays.stream(keptTriangles).map(t -> provenance.faceSourceQuad[t]).toArray());
        mesh.recordOperands(null, Arrays.stream(keptTriangles).map(t -> provenance.faceSourceOperand[t]).toArray());
        mesh.writeFaceLayer(MeshBooleanResult.FACE_ORIGIN_LAYER,
                Arrays.stream(keptTriangles).map(t -> provenance.faceOrigin[t]).toArray());
        if (cornerU != null) {
            double[] keptU = new double[keptTriangles.length * THREE];
            double[] keptV = new double[keptTriangles.length * THREE];
            for (int kept = 0; kept < keptTriangles.length; kept++) {
                System.arraycopy(cornerU, keptTriangles[kept] * THREE, keptU, kept * THREE, THREE);
                System.arraycopy(cornerV, keptTriangles[kept] * THREE, keptV, kept * THREE, THREE);
            }
            cornerU = keptU;
            cornerV = keptV;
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
     * @param operands the operands, indexed by {@link MeshBooleanResult#ORIGIN_A} and
     *     {@link MeshBooleanResult#ORIGIN_B}
     */
    private static void clearUntexturedCorners(double[] cornerU, double[] cornerV,
            BooleanFaceProvenance provenance, QuadTriangulation[] operands) {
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
        for (int face = 0; face < provenance.faceSourceOperand.length; face++) {
            int operand = provenance.faceSourceOperand[face];
            int sourceFace = provenance.faceSourceQuad[face];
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
