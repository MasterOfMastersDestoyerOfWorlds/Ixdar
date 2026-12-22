package ixdar.geometry.mesh.quadlayout.embedding;

import ixdar.nodegraph.field.UvField;
import ixdar.platform.Platforms;

/** Places the skeleton, contracts zero arcs in crossing order and carves the surviving strips. */
public final class LayoutEmbedding {

    private static final double NANOS_PER_SECOND = 1.0e9;

    /**
     * Embed a copy of the quantized arrangement without modifying the upstream skeleton.
     *
     * @param skeleton quantized motorcycle graph
     * @param seamlessUv parametrization of the source mesh
     * @return validated embedding after ordered zero-arc contraction
     */
    public ArcNetwork build(ArcNetwork skeleton, UvField seamlessUv) {
        long started = System.nanoTime();
        SnappingCarve carve = new SnappingCarve(skeleton.copyArrangement(), seamlessUv).placeNodes().sliceArcs();
        ArcNetwork result = new OrderedCrossings().embed(carve);
        Platforms.log("[embed] ordered arcs=%d remaining=%d faces=%d %.2fs%n",
                skeleton.arcs.size(), result.arcs.size(), result.topology.copy.faceCount(),
                (System.nanoTime() - started) / NANOS_PER_SECOND);
        return result;
    }
}
