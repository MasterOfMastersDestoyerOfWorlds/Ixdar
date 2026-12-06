package ixdar.geometry.polygon2d;

import java.util.ArrayList;
import java.util.List;

/**
 * Folds planar pieces that are too thin into the piece they share the longest boundary with. A piece is a solid loop with its holes.
 */
public final class SmallFaces {

    private static final double SHARED_EDGE_TOLERANCE = 1e-7;

    private static final int MAX_PASSES = 8;

    private SmallFaces() {
    }

    /**
     * Merges the thin pieces of a set of loops lying in one plane. Only a piece without holes is merged away; it joins the piece
     * whose solid loop it shares the most boundary with, which keeps its own holes.
     *
     * @param loops    packed xy loops, solids counter-clockwise and holes clockwise
     * @param minWidth pieces thinner than this, across their narrowest direction, are merged away
     * @return the loops that remain, each piece's solid followed by its holes; a thin piece no other piece touches stays
     */
    public static List<double[]> merge(List<double[]> loops, double minWidth) {
        List<List<double[]>> pieces = PolygonRegions.group(loops);
        int count = pieces.size();
        double[][] solids = new double[count][];
        double[][] boxes = new double[count][];
        boolean[] alive = new boolean[count];
        boolean[] joined = new boolean[count];
        for (int piece = 0; piece < count; piece++) {
            solids[piece] = pieces.get(piece).get(0);
            boxes[piece] = Polygons.bounds(solids[piece]);
            alive[piece] = true;
        }
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            boolean merged = false;
            for (int thin = 0; thin < count; thin++) {
                if (!alive[thin] || pieces.get(thin).size() > 1 || Polygons.minimumWidth(solids[thin]) >= minWidth) {
                    continue;
                }
                int best = -1;
                double bestShared = SHARED_EDGE_TOLERANCE;
                for (int other = 0; other < count; other++) {
                    boolean near = alive[other] && other != thin && boxes[other][0] <= boxes[thin][2] + SHARED_EDGE_TOLERANCE
                            && boxes[thin][0] <= boxes[other][2] + SHARED_EDGE_TOLERANCE
                            && boxes[other][1] <= boxes[thin][3] + SHARED_EDGE_TOLERANCE
                            && boxes[thin][1] <= boxes[other][3] + SHARED_EDGE_TOLERANCE;
                    double shared = 0;
                    for (int edge = 0; near && edge < Polygons.size(solids[thin]); edge++) {
                        for (int side = 0; side < Polygons.size(solids[other]); side++) {
                            shared += Polygons.facingOverlap(solids[thin], edge, solids[other], side, SHARED_EDGE_TOLERANCE);
                        }
                    }
                    if (shared > bestShared) {
                        best = other;
                        bestShared = shared;
                    }
                }
                List<double[]> union = best < 0 ? List.of() : PolygonBoolean.union(List.of(solids[thin]), List.of(solids[best]));
                if (union.size() == 1) {
                    solids[best] = union.get(0);
                    boxes[best] = Polygons.bounds(solids[best]);
                    joined[best] = true;
                    alive[thin] = false;
                    merged = true;
                }
            }
            if (!merged) {
                break;
            }
        }
        List<double[]> kept = new ArrayList<>();
        for (int piece = 0; piece < count; piece++) {
            if (alive[piece]) {
                kept.add(joined[piece] ? Polygons.simplify(solids[piece]) : solids[piece]);
                kept.addAll(pieces.get(piece).subList(1, pieces.get(piece).size()));
            }
        }
        return kept;
    }
}
