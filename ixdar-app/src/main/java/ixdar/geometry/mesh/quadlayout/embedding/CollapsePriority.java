package ixdar.geometry.mesh.quadlayout.embedding;

/** Lower valence wins, then shorter paths, with the original arc id breaking ties. */
record CollapsePriority(long cost, int id, int signed) {
}
