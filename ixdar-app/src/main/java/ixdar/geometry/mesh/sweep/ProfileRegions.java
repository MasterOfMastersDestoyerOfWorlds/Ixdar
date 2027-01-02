package ixdar.geometry.mesh.sweep;

import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.representation.MeshTopology;

/** Label loft faces inside named radial loops, including mirrored copies. */
public final class ProfileRegions {
    public final MeshLabels labels;

    /**
     * Mark the patches inward of each requested loop before material assignment.
     * @param grid solved network
     * @param mesh dense loft in patch order
     * @param samples intervals along each side
     * @param requested whitespace-separated region names
     * @throws IllegalArgumentException for missing or non-radial loops
     */
    public ProfileRegions(ProfileNetwork grid, MeshTopology mesh, int samples, String requested) {
        labels = new MeshLabels(mesh.faceIdBound());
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
            long[] bits = MeshLabels.bitsFor(mesh.faceIdBound());
            for (var patch : grid.layout.patches) {
                if (region[patch.cornerNodeId(0)]) {
                    int end = (patch.patchId + 1) * samples * samples;
                    for (int face = patch.patchId * samples * samples; face < end; face++) {
                        MeshLabels.set(bits, mesh.faceIdAt(face));
                    }
                }
            }
            labels.put(tag, bits);
        }
    }
}
