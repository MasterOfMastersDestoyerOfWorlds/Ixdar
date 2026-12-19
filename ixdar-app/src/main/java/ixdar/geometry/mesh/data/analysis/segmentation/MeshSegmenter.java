package ixdar.geometry.mesh.data.analysis.segmentation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.numeric.cluster.EMeans;
import ixdar.numeric.graph.UnionFind;

/**
 * Java ports of the three legacy segmentation methods that used to live in
 * {@code auto_segment.py} (components / curvature / spatial). Output shape
 * matches the existing {@code .tags.json} sidecar: tag name → vertex indices.
 */
public final class MeshSegmenter {
    public static final float EPSILON = 1e-6f;
    public static final int FEATURE_DIM = 4;

    private static final float CURVATURE_WEIGHT = 1.0f;
    private static final float POSITION_WEIGHT = 0.35f;
    private static final long KMEANS_SEED = 0x1ED4CAFEL;

    private MeshSegmenter() {}

    /**
     * Connected-component segmentation via union-find over face edges.
     *
     * @param mesh source mesh
     * @return tag map keyed {@code component_<i>}, each value a sorted vertex-index array
     */
    public static Map<String, int[]> segmentComponents(MeshTopology mesh) {
        int[] faceIdx = mesh.triangulate(TriangulationRule.FAN, null);
        int[] parent = UnionFind.singletons(mesh.vertexIdBound());
        for (int i = 0; i < faceIdx.length; i += 3) {
            UnionFind.union(parent, faceIdx[i], faceIdx[i + 1]);
            UnionFind.union(parent, faceIdx[i + 1], faceIdx[i + 2]);
        }
        Map<Integer, List<Integer>> byRoot = new HashMap<>();
        for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
            int vertexId = mesh.vertexIdAt(activeVertex);
            byRoot.computeIfAbsent(UnionFind.find(parent, vertexId), k -> new ArrayList<>()).add(vertexId);
        }
        Map<String, int[]> out = new LinkedHashMap<>();
        int i = 0;
        for (List<Integer> verts : byRoot.values()) {
            int[] arr = verts.stream().mapToInt(Integer::intValue).toArray();
            Arrays.sort(arr);
            out.put("component_" + i, arr);
            i++;
        }
        return out;
    }

    /**
     * Cluster live vertices using normalized xyz coordinates and optionally curvature.
     * Labels and cluster centroids follow active order while output tags use stable IDs.
     *
     * @param mesh source mesh
     * @param nClusters target cluster count
     * @param useCurvature include curvature and use curvature tags instead of spatial tags
     * @return cluster tags mapped to sorted vertex IDs
     */
    public static Map<String, int[]> segmentClusters(MeshTopology mesh, int nClusters, boolean useCurvature) {
        float[] curvature = useCurvature ? SemanticPatchDecomposer.computeVertexCurvature(mesh) : null;
        int size = mesh.vertexCount();
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f point = new Vector3f();
        float curvMax = 0f;
        for (int active = 0; active < size; active++) {
            int id = mesh.vertexIdAt(active);
            mesh.vertexPosition(id, point);
            min.min(point);
            max.max(point);
            if (useCurvature) {
                curvMax = Math.max(curvMax, curvature[id]);
            }
        }
        int[] labels;
        if (size <= nClusters) {
            labels = IntStream.range(0, size).toArray();
        } else {
            Vector3f extent = new Vector3f(max).sub(min);
            float posScale = 1.0f / Math.max(EPSILON, extent.get(extent.maxComponent()));
            if (curvMax < EPSILON) curvMax = 1f;
            double[] feat = new double[size * FEATURE_DIM];
            for (int active = 0; active < size; active++) {
                int id = mesh.vertexIdAt(active);
                mesh.vertexPosition(id, point);
                if (useCurvature) {
                    feat[active * FEATURE_DIM] = CURVATURE_WEIGHT * (curvature[id] / curvMax);
                }
                for (int axis = 0; axis < 3; axis++) {
                    feat[active * FEATURE_DIM + 1 + axis] =
                            POSITION_WEIGHT * (point.get(axis) - min.get(axis)) * posScale;
                }
            }
            EMeans clustering = new EMeans(FEATURE_DIM, nClusters);
            clustering.seed = KMEANS_SEED ^ mesh.vertexIdAt(0);
            clustering.begin(feat, size, EMeans.sampleCentroids(feat, size, nClusters, FEATURE_DIM, clustering.seed));
            while (clustering.step()) {
                continue;
            }
            labels = clustering.labels;
        }
        Map<Integer, List<Integer>> byLabel = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            byLabel.computeIfAbsent(labels[i], key -> new ArrayList<>()).add(mesh.vertexIdAt(i));
        }
        Map<String, int[]> out = new LinkedHashMap<>();
        if (useCurvature) {
            for (int i = 0; i < nClusters; i++) {
                List<Integer> verts = byLabel.get(i);
                if (verts == null || verts.isEmpty()) continue;
                out.put("curvature_" + i, verts.stream().mapToInt(Integer::intValue).sorted().toArray());
            }
            return out;
        }
        Vector3f center = min.add(max).mul(0.5f);
        String[] axisNames = {"X", "Y", "Z"};
        for (Map.Entry<Integer, List<Integer>> e : byLabel.entrySet()) {
            Vector3f sum = new Vector3f();
            for (int v : e.getValue()) {
                sum.add(mesh.vertexPosition(v, point));
            }
            float n = e.getValue().size();
            Vector3f off = sum.div(n, n, n).sub(center);
            int dominant = new Vector3f(off).absolute().maxComponent();
            String sign = off.get(dominant) > 0 ? "+" : "-";
            int[] arr = e.getValue().stream().mapToInt(Integer::intValue).toArray();
            Arrays.sort(arr);
            out.put("spatial_" + axisNames[dominant] + sign + "_" + e.getKey(), arr);
        }
        return out;
    }
}
