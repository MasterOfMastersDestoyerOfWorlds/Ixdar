// A repeatable random number from 0 to 255 for each whole-number cell of space. PERMUTATION is the
// material's seed shuffled into a table, the one GradientNoise uses; Ixdar writes it above this file.
int shuffled(ivec3 cell) {
    return PERMUTATION[(PERMUTATION[(PERMUTATION[cell.x & 255] + cell.y) & 255] + cell.z) & 255];
}
