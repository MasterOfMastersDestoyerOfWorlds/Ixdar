package ixdar.geometry.mesh.sweep;

import java.util.HashMap;
import java.util.Map;

import ixdar.geometry.mesh.data.representation.MeshTopology;

/** Classify loft vertices by named radial loops, including mirrored copies and shared edges. */
public final class ProfileRegions {
    public final Map<String, boolean[]> masks = new HashMap<>();

    /**
     * Mark the patches inward of each requested loop before material assignment.
     * @param grid solved network
     * @param mesh dense loft in patch order
     * @param samples intervals along each side
     * @param requested whitespace-separated region names
     * @throws IllegalArgumentException for missing or non-radial loops
     */
    public ProfileRegions(ProfileNetwork grid, MeshTopology mesh, int samples, String requested) {
        if (requested.isBlank()) {
            return;
        }
        for (String tag : requested.split("\\s+")) {
            int separator = tag.lastIndexOf('/');
            if (separator < 0) {
                throw new IllegalArgumentException("Expected a profile loop path: " + tag);
            }
            String prefix = tag.substring(0, separator);
            boolean upper = prefix.endsWith(ProfileNetwork.PAIRED) && tag.endsWith("/upper");
            int level = upper ? 0 : Integer.parseInt(tag.substring(separator + 1));
            boolean[] region = new boolean[grid.layout.nodes.size()];
            var loops = grid.insertLoops.get(prefix + "/" + level);
            if (loops == null || loops.getFirst().length != ProfileNetwork.SPOKES) {
                throw new IllegalArgumentException("Unknown radial region: " + tag);
            }
            while (loops != null) {
                for (var loop : loops) {
                    for (int i = 0; i < loop.length; i++) {
                        region[loop[i]] = !upper || i >= 2 && i < 6;
                    }
                }
                loops = grid.insertLoops.get(prefix + "/" + ++level);
            }
            boolean[] mask = new boolean[mesh.vertexCount()];
            for (var patch : grid.layout.patches) {
                if (region[patch.cornerNodeId(0)]) {
                    int end = (patch.patchId + 1) * samples * samples;
                    for (int face = patch.patchId * samples * samples; face < end; face++) {
                        for (int corner = 0; corner < mesh.faceVertexCount(face); corner++) {
                            mask[mesh.faceVertexAt(face, corner)] = true;
                        }
                    }
                }
            }
            masks.put(tag, mask);
        }
    }
}
