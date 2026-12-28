package ixdar.geometry.mesh.data.labels;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.nodes.data.TagGeometryNode;

/**
 * The faces each name of a bundle covers, its labels and its vertex tags together, and which of
 * the names over a face is its most specific. Names are sorted, so their numbers depend on the
 * geometry alone.
 */
public final class FaceLabels {

    public static final int NO_LABEL = -1;

    /** The bundle's labels resolved onto its faces. */
    public final MeshLabels resolved;

    /** Per name, whether each active face is covered; a name given by a label and a tag is both. */
    public final TreeMap<String, boolean[]> maskByName = new TreeMap<>();

    /** The bundle's tags that fit its vertices, name to the vertices each covers. */
    public final TreeMap<String, boolean[]> vertexTags = new TreeMap<>();

    /** The tags left out because their vertex count is not the mesh's. */
    public final List<String> misfitTags = new ArrayList<>();

    private final int faceCount;

    /**
     * Resolve a bundle's labels and tags onto its faces; a tag that does not fit the vertex count
     * is left out.
     *
     * @param bundle bundle with a mesh
     */
    public FaceLabels(GeometryBundle bundle) {
        MeshTopology mesh = bundle.mesh();
        faceCount = mesh.faceCount();
        resolved = MeshLabels.resolvedIn(bundle);
        for (String name : resolved.names) {
            maskByName.put(name, new boolean[faceCount]);
        }
        for (int activeFace = 0; activeFace < resolved.faceLabels.length; activeFace++) {
            if (resolved.faceLabels[activeFace] >= 0) {
                maskByName.get(resolved.names.get(resolved.faceLabels[activeFace]))[activeFace] = true;
            }
        }
        Map<String, boolean[]> tags = TagGeometryNode.getTags(bundle);
        if (tags != null) {
            vertexTags.putAll(tags);
        }
        for (String tag : new ArrayList<>(vertexTags.keySet())) {
            boolean[] maskByVertex = vertexTags.get(tag);
            if (maskByVertex.length != mesh.vertexCount() && maskByVertex.length == mesh.vertexIdBound()) {
                boolean[] dense = new boolean[mesh.vertexCount()];
                for (int index = 0; index < dense.length; index++) {
                    dense[index] = maskByVertex[mesh.vertexIdAt(index)];
                }
                vertexTags.put(tag, dense);
            } else if (maskByVertex.length != mesh.vertexCount()) {
                vertexTags.remove(tag);
                misfitTags.add(tag);
                continue;
            }
            boolean[] tagged = mesh.facesCoveredBy(vertexTags.get(tag));
            boolean[] mask = maskByName.computeIfAbsent(tag, name -> new boolean[faceCount]);
            for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                mask[activeFace] |= tagged[activeFace];
            }
        }
    }

    /**
     * The names in the order {@link #mostSpecific} numbers them.
     *
     * @return every name, sorted
     */
    public List<String> names() {
        return new ArrayList<>(maskByName.keySet());
    }

    /**
     * The names from the most specific to the least.
     *
     * @return every name, the one covering the fewest faces first, equal ones by name
     */
    public List<String> bySize() {
        Map<String, Integer> sizeByName = new HashMap<>();
        for (Map.Entry<String, boolean[]> entry : maskByName.entrySet()) {
            int size = 0;
            for (boolean covered : entry.getValue()) {
                size += covered ? 1 : 0;
            }
            sizeByName.put(entry.getKey(), size);
        }
        List<String> sorted = names();
        sorted.sort(Comparator.comparing(sizeByName::get));
        return sorted;
    }

    /**
     * Each face's most specific name, the first in {@link #bySize} that covers it.
     *
     * @return index into {@link #names} per active face, {@link #NO_LABEL} where none covers it
     */
    public int[] mostSpecific() {
        int[] labelOfFace = new int[faceCount];
        Arrays.fill(labelOfFace, NO_LABEL);
        List<String> names = names();
        for (String name : bySize()) {
            boolean[] mask = maskByName.get(name);
            int label = names.indexOf(name);
            for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                if (mask[activeFace] && labelOfFace[activeFace] == NO_LABEL) {
                    labelOfFace[activeFace] = label;
                }
            }
        }
        return labelOfFace;
    }
}
