package ixdar.geometry.mesh.data.analysis.segmentation;

import java.util.HashSet;
import java.util.Set;

import ixdar.geometry.mesh.data.analysis.segmentation.SemanticPatchDecomposer.EdgeDihedrals;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.TriangleView;

/**
 * Patch decomposer driven by Morse-Smale topology: it takes feature edges and the MSC result from
 * {@link SemanticPatchDecomposer}, labels each face by the maximum it ascends to, snaps boundaries
 * to features, and returns the same {@code DecompositionDiagnostics} shape as
 * {@link SemanticPatchDecomposer} so renderers and overlays are interchangeable.
 */
public final class MorseSmaleDecomposer {
    private static final float T_COONS_ERROR_FRAC = 0.025f;

    private MorseSmaleDecomposer() {}

    /**
     * Run the MSC-driven decomposition: borrow feature edges and the MSC result
     * from {@link SemanticPatchDecomposer}, label every face with its
     * ascending-manifold cell, snap boundaries onto the high-confidence feature
     * graph, and repackage as {@link SemanticPatchDecomposer.DecompositionDiagnostics}.
     *
     * @param mesh input mesh
     * @param resolution voxel resolution forwarded to the borrowed semantic decomposer
     * @return diagnostics whose patches/labels come from the MSC pipeline (other fields preserved from the borrow)
     */
    public static SemanticPatchDecomposer.DecompositionDiagnostics decomposeWithDiagnostics(
            MeshTopology mesh, int resolution) {
        if (mesh.vertexCount() == 0) {
            return SemanticPatchDecomposer.decomposeWithDiagnostics(mesh, resolution);
        }
        EdgeDihedrals ed = SemanticPatchDecomposer.computeEdgeDihedrals(mesh);
        SemanticPatchDecomposer.DecompositionDiagnostics borrowed =
                SemanticPatchDecomposer.decomposeWithDiagnostics(mesh, resolution, ed);
        MorseSmaleComplex.Result msc = borrowed.morseSmale();
        if (msc == null || msc.smoothedScalar() == null) {
            return borrowed;
        }

        Set<Long> highConf = new HashSet<>(borrowed.unionFeatureEdges());
        highConf.addAll(borrowed.crestEdges());

        TriangleView view = new TriangleView(ed.positions(), ed.triangles());
        int[] faceLabels = MscCellAssembly.ascendingManifold(
                mesh, msc.smoothedScalar(), msc, highConf, view, ed.rings());

        int[] snappedLabels = BoundarySnap.snap(ed, faceLabels, highConf,
                borrowed.dihedralFeatureEdges(),
                borrowed.principalFeatureEdges(),
                borrowed.crestEdges());

        float meshExtent = mesh.boundsDiagonal();

        int[] compacted = PatchDecomposition.compactLabels(snappedLabels);
        PatchDecomposition decomposition = MscCellAssembly.toPatchDecomposition(
                mesh, compacted, ed);

        Set<Long> patchBoundary = PatchDecomposition.boundaryEdges(ed, compacted);
        float[] coonsError = borrowed.coonsError();

        return new SemanticPatchDecomposer.DecompositionDiagnostics(
                decomposition,
                compacted,
                borrowed.dihedralFeatureEdges(),
                borrowed.principalFeatureEdges(),
                borrowed.crestEdges(),
                borrowed.saddleSeparatorEdges(),
                borrowed.unionFeatureEdges(),
                patchBoundary,
                coonsError,
                T_COONS_ERROR_FRAC * meshExtent,
                msc);
    }
}
