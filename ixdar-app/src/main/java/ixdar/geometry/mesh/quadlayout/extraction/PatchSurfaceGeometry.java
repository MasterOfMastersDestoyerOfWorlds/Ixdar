package ixdar.geometry.mesh.quadlayout.extraction;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.patches.CoonsEvaluator;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.field.IntField;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;
import ixdar.geometry.mesh.quadlayout.gridmap.PeriodicGrid;

/**
 * Builders and readers for the finished layout's render geometry: each live patch's extracted
 * quad grid as quad faces (one component per patch, vertices row-major), the patch id as a
 * per-face {@link #PATCH_ID} attribute; the Coons variant blends each patch's grid borders.
 *
 * <p>See also: LCK21a Section 6
 */
public final class PatchSurfaceGeometry {

    public static final String PATCH_ID = "patch_id";

    private PatchSurfaceGeometry() {
    }

    /**
     * The extracted quad grids on the surface, one quad-grid component per live patch.
     *
     * @param grids the per-patch grids of a conforming layout
     * @return bundle of the grid mesh with the {@link #PATCH_ID} per-face slot
     */
    public static GeometryBundle surfaceBundle(PatchGridExtraction grids) {
        return build(grids, false);
    }

    /**
     * The same grid topology with each patch's interior filled by a Coons blend of its four
     * borders, which the blend reproduces verbatim.
     *
     * @param grids the per-patch grids of a conforming layout
     * @return bundle of the blended grid mesh with the {@link #PATCH_ID} per-face slot
     */
    public static GeometryBundle coonsBundle(PatchGridExtraction grids) {
        return build(grids, true);
    }

    /**
     * The {@link #PATCH_ID} attribute of a patch-surface bundle.
     *
     * @param bundle patch-surface bundle
     * @throws IllegalArgumentException if the slot is missing or its length mismatches the mesh
     * @return per-face patch ids, one per dense face index
     */
    public static IntField patchIds(GeometryBundle bundle) {
        Object slot = bundle.slots().get(PATCH_ID);
        if (!(slot instanceof IntField field)) {
            throw new IllegalArgumentException(
                    "geometry carries no '" + PATCH_ID + "' IntField slot");
        }
        if (field.length() != bundle.mesh().faceCount()) {
            throw new IllegalArgumentException("'" + PATCH_ID + "' length " + field.length()
                    + " != face count " + bundle.mesh().faceCount());
        }
        return field;
    }

    private static GeometryBundle build(PatchGridExtraction grids, boolean coons) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int faceTotal = 0;
        for (EmbeddedPatch patch : grids.tmesh.patches) {
            if (patch.alive) {
                faceTotal += (grids.gridColumns(patch.patchId) - 1)
                        * (grids.gridRows(patch.patchId) - 1);
            }
        }
        for (PeriodicGrid periodic : grids.patchMaps.periodicGrids) {
            faceTotal = Math.addExact(faceTotal, periodic.size());
        }
        int[] patchIds = new int[faceTotal];
        int faceCursor = 0;
        for (EmbeddedPatch patch : grids.tmesh.patches) {
            if (!patch.alive) {
                continue;
            }
            int columns = grids.gridColumns(patch.patchId);
            int rows = grids.gridRows(patch.patchId);
            Vector3f[] grid = grids.gridByPatchId[patch.patchId];
            PackedPoints blend = null;
            if (coons) {
                // The Coons blend of the four grid borders, which reproduces the borders verbatim and
                // fills the interior transfinitely rather than following the surface.
                Vector3f[] sideU0 = new Vector3f[columns];
                Vector3f[] sideU1 = new Vector3f[columns];
                for (int column = 0; column < columns; column++) {
                    sideU0[column] = grid[column];
                    sideU1[column] = grid[(rows - 1) * columns + column];
                }
                Vector3f[] sideV0 = new Vector3f[rows];
                Vector3f[] sideV1 = new Vector3f[rows];
                for (int row = 0; row < rows; row++) {
                    sideV0[row] = grid[row * columns];
                    sideV1[row] = grid[row * columns + columns - 1];
                }
                blend = CoonsEvaluator.blendGrid(sideU0, sideU1, sideV0, sideV1);
            }
            int[] vertexIds = new int[columns * rows];
            for (int index = 0; index < vertexIds.length; index++) {
                vertexIds[index] = mesh.addVertex(coons ? blend.at(index) : grid[index]);
            }
            for (int row = 0; row < rows - 1; row++) {
                for (int column = 0; column < columns - 1; column++) {
                    int corner00 = vertexIds[row * columns + column];
                    int corner10 = vertexIds[row * columns + column + 1];
                    int corner01 = vertexIds[(row + 1) * columns + column];
                    int corner11 = vertexIds[(row + 1) * columns + column + 1];
                    mesh.addFace(corner00, corner10, corner11, corner01);
                    patchIds[faceCursor++] = patch.patchId;
                }
            }
        }
        int periodicId = grids.tmesh.patches.size();
        for (PeriodicGrid periodic : grids.patchMaps.periodicGrids) {
            periodic.appendTo(mesh);
            for (int index = 0; index < periodic.size(); index++) {
                patchIds[faceCursor++] = periodicId;
            }
            periodicId++;
        }
        return GeometryBundle.ofMesh(mesh).withSlot(PATCH_ID, new IntField(patchIds));
    }
}
