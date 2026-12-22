package ixdar.geometry.mesh.quadlayout.embedding;

/** Mate crosses a port. Turn continues through the disk, or is null at a layout node. */
final class StripCrossing {
    int arc, rank;
    double position;
    CrossingPort p;
    StripCrossing mate, turn;

    StripCrossing(CrossingPort p, int a) {
        this.p = p;
        arc = a;
    }

    /** Create the reverse crossing in the adjacent disk.
     * @return opposite crossing
     */
    public StripCrossing cross() {
        mate = new StripCrossing(p.other, -arc);
        mate.mate = this;
        return mate;
    }

    /** Continue a strip through this disk.
     * @param y outgoing crossing
     */
    public void pair(StripCrossing y) {
        OrderedCrossings.require(p.disk == y.p.disk, "disk mismatch");
        turn = y;
        y.turn = this;
    }
}
