package ixdar.geometry.mesh.data.analysis.segmentation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.analysis.segmentation.SemanticPatchDecomposer.EdgeDihedrals;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.color.Palettes;
import ixdar.numeric.graph.UnionFind;

public record PatchDecomposition(int vertexCount, List<Patch> patches) {

    /**
     * Grow patches from connected concavities and branch labels, then merge small regions.
     *
     * @param concavityFaceCC connected component per triangle, negative outside concavities
     * @param faceBranches skeleton branch per triangle
     * @param adjCut neighbours across non-feature edges
     * @param adjCrestOnly neighbours allowed in the second merge pass
     * @param minimumFaces merge smaller patches into neighbours where possible
     * @return compact patch ids in triangle order
     */
    public static int[] growRegions(int[] concavityFaceCC, int[] faceBranches, int[][] adjCut, int[][] adjCrestOnly,
            int minimumFaces) {
        int faceCount = faceBranches.length;
        int[] facePatchId = new int[faceCount];
        Arrays.fill(facePatchId, -1);
        int nextPatchId = 0;
        Map<Integer, Integer> ccToPatch = new HashMap<>();
        for (int f = 0; f < faceCount; f++) {
            int cc = concavityFaceCC[f];
            if (cc < 0) continue;
            Integer pid = ccToPatch.get(cc);
            if (pid == null) {
                pid = nextPatchId++;
                ccToPatch.put(cc, pid);
            }
            facePatchId[f] = pid;
        }

        int[] queue = new int[faceCount];
        for (int start = 0; start < faceCount; start++) {
            if (facePatchId[start] != -1) continue;
            int startBranch = faceBranches[start];
            int head = 0, tail = 0;
            queue[tail++] = start;
            int pid = nextPatchId++;
            facePatchId[start] = pid;
            while (head < tail) {
                int f = queue[head++];
                for (int nb : adjCut[f]) {
                    if (nb < 0) continue;
                    if (facePatchId[nb] != -1) continue;
                    if (faceBranches[nb] != startBranch) continue;
                    facePatchId[nb] = pid;
                    queue[tail++] = nb;
                }
            }
        }

        int[] patchFaceCount = new int[nextPatchId];
        int[] firstFace = new int[nextPatchId];
        int[] nextFace = new int[faceCount];
        Arrays.fill(firstFace, -1);
        for (int f = faceCount - 1; f >= 0; f--) {
            int pid = facePatchId[f];
            patchFaceCount[pid]++;
            nextFace[f] = firstFace[pid];
            firstFace[pid] = f;
        }

        int[] remap = UnionFind.singletons(nextPatchId);

        for (int pass = 0; pass < 2; pass++) {
            int[][] walkAdj = pass == 0 ? adjCut : adjCrestOnly;
            for (int pid = 0; pid < nextPatchId; pid++) {
                if (UnionFind.find(remap, pid) != pid) continue;
                if (patchFaceCount[pid] >= minimumFaces) continue;
                Map<Integer, Integer> votes = new HashMap<>();
                for (int f = firstFace[pid]; f >= 0; f = nextFace[f]) {
                    for (int nb : walkAdj[f]) {
                        if (nb < 0) continue;
                        int nbPid = UnionFind.find(remap, facePatchId[nb]);
                        if (nbPid == pid) continue;
                        votes.merge(nbPid, 1, Integer::sum);
                    }
                }
                int best = -1, bestVotes = 0;
                for (Map.Entry<Integer, Integer> e : votes.entrySet()) {
                    if (e.getValue() > bestVotes) {
                        bestVotes = e.getValue();
                        best = e.getKey();
                    }
                }
                if (best != -1) {
                    UnionFind.union(remap, best, pid);
                    patchFaceCount[UnionFind.find(remap, pid)] += patchFaceCount[pid];
                    patchFaceCount[pid] = 0;
                }
            }
        }

        for (int pid = 0; pid < nextPatchId; pid++) {
            remap[pid] = UnionFind.find(remap, pid);
        }
        int[] finalId = compactLabels(remap);
        for (int f = 0; f < faceCount; f++) facePatchId[f] = finalId[facePatchId[f]];
        return facePatchId;
    }

    /**
     * Renumber labels in encounter order.
     *
     * @param labels nonnegative labels
     * @return compact labels starting at zero
     */
    public static int[] compactLabels(int[] labels) {
        int[] map = new int[Arrays.stream(labels).max().orElse(-1) + 1];
        Arrays.fill(map, -1);
        int next = 0;
        int[] out = new int[labels.length];
        for (int index = 0; index < labels.length; index++) {
            int label = labels[index];
            if (map[label] < 0) map[label] = next++;
            out[index] = map[label];
        }
        return out;
    }

    /**
     * Gather the original faces and vertices of each nonempty patch.
     *
     * @param vertexCount active vertex count
     * @param ed prepared geometry with original face ids
     * @param labels compact labels per fan triangle
     * @param groups triangle ids per label
     * @param branches skeleton branch per triangle, or null for ascending cells
     * @param curvature vertex curvature, or null for ascending cells
     * @param paletteIndices palette indices, or null for shaded ascending cells
     * @return patches in label order
     */
    public static PatchDecomposition assemble(int vertexCount, EdgeDihedrals ed, int[] labels,
            List<List<Integer>> groups, int[] branches, float[] curvature, int[] paletteIndices) {
        List<Patch> patches = new ArrayList<>();
        int[] seen = new int[ed.positions().size()];
        int[] vertices = new int[seen.length];
        Vector3f point = new Vector3f();
        for (int pid = 0; pid < groups.size(); pid++) {
            List<Integer> group = groups.get(pid);
            if (group.isEmpty()) continue;
            int[] faces = SemanticPatchDecomposer.patchFaceIds(group, ed.triangleFaces(), labels);
            Vector3f centroid = new Vector3f();
            float sum = 0f;
            int count = 0;
            int branch = -1;
            for (int triangle : group) {
                if (branches != null && branch == -1) branch = branches[triangle];
                for (int k = 0; k < 3; k++) {
                    int vertex = ed.triangles()[triangle * 3 + k];
                    if (seen[vertex] == pid + 1) continue;
                    seen[vertex] = pid + 1;
                    vertices[count++] = vertex;
                    if (curvature != null) sum += curvature[vertex];
                    else centroid.add(ed.positions().get(vertex, point));
                }
            }
            int[] verts = Arrays.copyOf(vertices, count);
            Arrays.sort(verts);
            if (curvature != null) centroid = ed.positions().gather(verts).centroid();
            else centroid.set(centroid.x / count, centroid.y / count, centroid.z / count);
            Color color = paletteIndices == null ? Palette.shadedEntry(Palettes.DARK.patch, pid)
                    : Palette.entry(Palettes.DARK.patch, paletteIndices[pid]);
            patches.add(new Patch(pid, verts, faces, branch, centroid, sum / count, color));
        }
        return new PatchDecomposition(vertexCount, patches);
    }

    /**
     * Find internal edges separating distinct patches.
     *
     * @param ed prepared edge incidence
     * @param labels patch ids per fan triangle
     * @return undirected boundary edge keys
     */
    public static Set<Long> boundaryEdges(EdgeDihedrals ed, int[] labels) {
        Set<Long> boundary = new HashSet<>();
        for (Map.Entry<Long, int[]> entry : ed.edgeFaces().entrySet()) {
            int[] faces = entry.getValue();
            if (faces[0] >= 0 && faces[1] >= 0 && labels[faces[0]] != labels[faces[1]]) {
                boundary.add(entry.getKey());
            }
        }
        return boundary;
    }
}
