package ixdar.geometry.mesh.quadlayout.embedding;

import java.util.ArrayList;

/** Alternating corner and edge slots on triangles, one slot per incident face at a vertex. */
final class CrossingPort {
    int disk, slot;
    CrossingPort other;
    ArrayList<StripCrossing> lanes = new ArrayList<>();

    CrossingPort(int disk, int slot) {
        this.disk = disk;
        this.slot = slot;
    }

    /** Connect both sides of a common port.
     * @param b opposite side
     */
    public void link(CrossingPort b) {
        other = b;
        b.other = this;
    }
}
