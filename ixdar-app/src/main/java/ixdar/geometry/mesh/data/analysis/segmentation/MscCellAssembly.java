package ixdar.geometry.mesh.data.analysis.segmentation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleView;
import ixdar.geometry.mesh.data.representation.VertexAdjacency;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.color.Palettes;

/**
 * Ascending-manifold segmentation from a Morse-Smale critical-point set: each face is labelled by
 * the retained maximum that steepest ascent through the smoothed Morse function reaches, giving one
 * cell per maximum with boundaries on the ridge curves. These are not formal MSC 2-cells.
 */
public final class MscCellAssembly {
    private static final int MAX_WALK_STEPS = 256;

    private MscCellAssembly() {}

    /**
     * Labels each face with the maximum it ascends to, falling back to the nearest max when the
     * step cap is hit. {@code scalar} must be the smoothed field that produced {@code msc}.
     *
     * @param mesh input mesh
     * @param scalar smoothed Morse scalar that produced {@code msc} (must match)
     * @param msc Morse-Smale critical-point set
     * @return per-face labels indexed in {@code [0, faceCount)}
     */
    public static int[] ascendingManifold(MeshTopology mesh, float[] scalar,
                                          MorseSmaleComplex.Result msc) {
        TriangleView fan = mesh.readTriangles(null);
        return ascendingManifold(mesh, scalar, msc, Collections.emptySet(), fan, fan.vertexAdjacency());
    }

    /**
     * Feature-aware variant: an uphill step that would cross a high-confidence edge instead takes
     * the best non-crossing candidate, bounding cells by those edges. A vertex with no non-crossing
     * option crosses rather than stalling.
     *
     * @param mesh input mesh
     * @param scalar smoothed Morse scalar that produced {@code msc} (must match)
     * @param msc Morse-Smale critical-point set
     * @param faceIdx fan triangles in active face order
     * @param ring packed neighbours of those triangles
     * @param highConfidenceEdges packed (lo,hi) edge keys the walker should avoid crossing when possible
     * @return per-face labels indexed in {@code [0, faceCount)}
     */
    public static int[] ascendingManifold(MeshTopology mesh, float[] scalar,
                                          MorseSmaleComplex.Result msc,
                                          Set<Long> highConfidenceEdges, TriangleView faceIdx, VertexAdjacency ring) {
        int faceCount = faceIdx.cornerCount() / 3;
        int nv = mesh.vertexIdBound();

        int[] vertexLabel = new int[nv];
        Arrays.fill(vertexLabel, -1);

        Map<Integer, Integer> maxIndex = new HashMap<>();
        List<Integer> maxVerts = new ArrayList<>();
        boolean[] isMax = new boolean[nv];
        for (MorseSmaleComplex.CriticalPoint c : msc.critical()) {
            if (c.type() == MorseSmaleComplex.CriticalType.MAX) {
                isMax[c.vertex()] = true;
                maxIndex.put(c.vertex(), maxVerts.size());
                maxVerts.add(c.vertex());
            }
        }
        if (maxVerts.isEmpty()) {
            int[] all = new int[faceCount];
            return all;
        }

        Vector3f at = new Vector3f();
        Vector3f peak = new Vector3f();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            int v = mesh.vertexIdAt(activeVertex);
            if (vertexLabel[v] >= 0) continue;
            int reached = -1;
            int cur = v;
            for (int step = 0; step < MAX_WALK_STEPS; step++) {
                if (isMax[cur]) {
                    reached = cur;
                    break;
                }
                int bestNonCross = -1;
                float bestNonCrossVal = scalar[cur];
                int bestCross = -1;
                float bestCrossVal = scalar[cur];
                for (int uSlot = ring.start(cur); uSlot < ring.end(cur); uSlot++) {
                    int u = ring.vertexAt(uSlot);
                    if (scalar[u] <= scalar[cur]) continue;
                    if (highConfidenceEdges.contains(EdgeKey.undirected(u, cur))) {
                        if (scalar[u] > bestCrossVal) { bestCrossVal = scalar[u]; bestCross = u; }
                    } else {
                        if (scalar[u] > bestNonCrossVal) { bestNonCrossVal = scalar[u]; bestNonCross = u; }
                    }
                }
                int next = bestNonCross >= 0 ? bestNonCross : bestCross;
                if (next < 0) break;
                cur = next;
            }
            int label;
            if (reached >= 0) {
                label = maxIndex.get(reached);
            } else {
                mesh.vertexPosition(v, at);
                float nearest = Float.MAX_VALUE;
                label = 0;
                for (int i = 0; i < maxVerts.size(); i++) {
                    float d = mesh.vertexPosition(maxVerts.get(i), peak).distanceSquared(at);
                    if (d < nearest) { nearest = d; label = i; }
                }
            }
            vertexLabel[v] = label;
        }

        int[] faceLabels = new int[faceCount];
        for (int f = 0; f < faceCount; f++) {
            int va = faceIdx.vertexId(f * 3);
            int vb = faceIdx.vertexId(f * 3 + 1);
            int vc = faceIdx.vertexId(f * 3 + 2);
            int a = vertexLabel[va];
            int b = vertexLabel[vb];
            int c = vertexLabel[vc];
            if (a == b || a == c) {
                faceLabels[f] = a;
            } else if (b == c) {
                faceLabels[f] = b;
            } else if (scalar[va] >= scalar[vb] && scalar[va] >= scalar[vc]) {
                faceLabels[f] = a;
            } else {
                faceLabels[f] = scalar[vb] >= scalar[va] && scalar[vb] >= scalar[vc] ? b : c;
            }
        }
        return faceLabels;
    }

    /**
     * Collect ascending-manifold labels into a {@link PatchDecomposition}.
     * Each unique label becomes one Patch. Patch palette is the standard
     * golden-ratio-hue progression used elsewhere in the renderer.
     *
     * @param mesh input mesh
     * @param faceLabels ascending-manifold labels, one per fan triangle
     * @param positions positions by vertex id
     * @return decomposition with one {@link Patch} per non-empty label
     */
    public static PatchDecomposition toPatchDecomposition(MeshTopology mesh,
                                                           int[] faceLabels,
                                                           PackedPoints positions) {
        int[] triangleFaces = new int[mesh.triangleCount()];
        int[] faceIdx = mesh.triangulate(TriangulationRule.FAN, triangleFaces);
        int faceCount = faceIdx.length / 3;
        int nv = mesh.vertexIdBound();
        int maxLabel = 0;
        for (int l : faceLabels) if (l + 1 > maxLabel) maxLabel = l + 1;
        List<List<Integer>> facesByLabel = new ArrayList<>();
        for (int i = 0; i < maxLabel; i++) facesByLabel.add(new ArrayList<>());
        for (int f = 0; f < faceCount; f++) {
            int l = faceLabels[f];
            if (l >= 0) facesByLabel.get(l).add(f);
        }
        List<Patch> patches = new ArrayList<>();
        int patchId = 0;
        for (int label = 0; label < maxLabel; label++) {
            List<Integer> faceList = facesByLabel.get(label);
            if (faceList.isEmpty()) continue;
            boolean[] seen = new boolean[nv];
            int[] faces = SemanticPatchDecomposer.patchFaceIds(faceList, triangleFaces, faceLabels);
            Vector3f centroid = new Vector3f();
            int vertCount = 0;
            for (int i = 0; i < faceList.size(); i++) {
                int f = faceList.get(i);
                for (int k = 0; k < 3; k++) {
                    int v = faceIdx[f * 3 + k];
                    if (!seen[v]) {
                        seen[v] = true;
                        centroid.add(positions.at(v));
                        vertCount++;
                    }
                }
            }
            if (vertCount == 0) continue;
            int[] verts = new int[vertCount];
            int idx = 0;
            for (int v = 0; v < nv; v++) if (seen[v]) verts[idx++] = v;
            centroid.set(centroid.x / vertCount, centroid.y / vertCount, centroid.z / vertCount);
            Color color = Palette.shadedEntry(Palettes.DARK.patch, patchId);
            patches.add(new Patch(patchId++, verts, faces, /*branch=*/-1,
                    centroid, /*meanCurvature=*/0f, color));
        }
        return new PatchDecomposition(mesh.vertexCount(), patches);
    }
}
