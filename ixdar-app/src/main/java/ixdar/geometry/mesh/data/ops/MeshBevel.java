package ixdar.geometry.mesh.data.ops;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.CornerTopology;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;

/**
 * Bevels sharp edges with quad strips. Three rounded strips bound a cubic triangular patch because fanning their
 * nonplanar boundary can invert triangles.
 */
public final class MeshBevel {
    public static final int PAIR_SHIFT = 32;

    /** Output vertex positions. Filled by {@link #bevel}. */
    public PackedPoints positions = new PackedPoints(0);

    /** Corner count of each output face. Filled by {@link #bevel}. */
    public int[] faceSizes = new int[0];

    /** Output faces' corners end to end, as output vertex indices. Filled by {@link #bevel}. */
    public int[] faceCorners = new int[0];

    /** Input vertex each output vertex came from; a rounded bevel's in-between points take the vertex they round. */
    public int[] sourceVertex = new int[0];

    /** Input face each output face came from; a strip or cap takes the face its edge was read from. Filled by {@link #bevel}. */
    public int[] sourceFace = new int[0];

    /** Number of edges the last call bevelled. */
    public int bevelledEdges;

    /** Optional operand per active face. Only edges between different operands may be rounded. */
    public int[] faceOperand;

    private final Map<Long, int[]> curveInterior = new HashMap<>();

    private int faceTotal;

    private int cornerTotal;

    /**
     * Bevels every qualifying edge of the mesh and fills this object's output arrays.
     *
     * @param in input vertex positions
     * @param inSizes corner count of each input face
     * @param inCorners input faces' corners end to end, as vertex indices, wound counter-clockwise from outside
     * @param faceSelected per input face, whether its edges may be bevelled; an edge qualifies when either of its faces is selected
     * @param width how far each bevelled edge's faces pull back from it, in mesh units
     * @param segments quads across each bevel; 1 is a flat chamfer, more round it
     * @param angleDegrees an edge is bevelled when its two faces turn away from each other by at least this many degrees
     */
    public void bevel(PackedPoints in, int[] inSizes, int[] inCorners, boolean[] faceSelected, float width, int segments,
            float angleDegrees) {
        int faceCount = inSizes.length;
        int vertexCount = in.size();
        CornerTopology topology = CornerTopology.mixed(inCorners, inSizes, vertexCount);
        int corners = inCorners.length;
        int[] twin = topology.halfEdgeTwin.clone();
        boolean[] crowded = topology.nonManifoldCorners();
        for (int corner = 0; corner < corners; corner++) {
            twin[corner] = crowded[corner] ? MeshTopology.NONE : twin[corner];
        }
        boolean[] selected = new boolean[corners];
        BevelFans fans = new BevelFans(in, inCorners, topology, twin, selected, faceSelected, faceOperand,
                (float) Math.cos(Math.toRadians(angleDegrees)));
        bevelledEdges = 0;
        for (int corner = 0; corner < corners; corner++) {
            if (selected[corner] && corner < twin[corner]) {
                bevelledEdges++;
            }
        }
        positions = new PackedPoints(0);
        sourceVertex = new int[vertexCount + fans.count];
        faceSizes = new int[faceCount * 2];
        sourceFace = new int[faceCount * 2];
        faceCorners = new int[corners * 2];
        faceTotal = 0;
        cornerTotal = 0;
        curveInterior.clear();
        int[] keptVertex = new int[vertexCount];
        Arrays.fill(keptVertex, -1);
        int[] fanVertex = new int[fans.count];
        Arrays.fill(fanVertex, -1);
        int[] cornerVertex = new int[corners];
        for (int corner = 0; corner < corners; corner++) {
            int fan = fans.cornerFan[corner];
            int vertex = inCorners[corner];
            if (fanVertex[fan] < 0 && fans.openSides[fan] == 0) {
                if (keptVertex[vertex] < 0) {
                    keptVertex[vertex] = positions.append(in.at(vertex));
                    setSource(keptVertex[vertex], vertex);
                }
                fanVertex[fan] = keptVertex[vertex];
            } else if (fanVertex[fan] < 0) {
                fanVertex[fan] = positions.append(in.at(vertex).fma(Math.min(width, fans.limit[fan]), fans.offset[fan]));
                setSource(fanVertex[fan], vertex);
            }
            cornerVertex[corner] = fanVertex[fan];
        }
        for (int face = 0; face < faceCount; face++) {
            addFace(Arrays.copyOfRange(cornerVertex, topology.faceStart[face], topology.faceStart[face + 1]), face);
        }
        int pathStride = segments + 1;
        int[] pathOrigin = new int[bevelledEdges * 2];
        int[] vertexFace = new int[vertexCount];
        Arrays.fill(vertexFace, -1);
        int[] pathData = new int[bevelledEdges * 2 * pathStride];
        int paths = 0;
        for (int corner = 0; corner < corners; corner++) {
            int other = twin[corner];
            if (!selected[corner] || other < corner) {
                continue;
            }
            int[][] curves = new int[2][pathStride];
            int[] curveStart = {cornerVertex[corner], cornerVertex[topology.next(corner)]};
            int[] curveEnd = {cornerVertex[topology.next(other)], cornerVertex[other]};
            int[] curveCorner = {corner, topology.next(corner)};
            for (int side = 0; side < 2; side++) {
                int low = Math.min(curveStart[side], curveEnd[side]);
                int high = Math.max(curveStart[side], curveEnd[side]);
                long key = ((long) low << PAIR_SHIFT) | high;
                int[] shared = curveInterior.get(key);
                if (shared == null && segments > 1) {
                    Vector3f control = in.at(inCorners[curveCorner[side]]);
                    Vector3f edge = in.at(inCorners[curveCorner[1 - side]]).sub(control);
                    if (edge.lengthSquared() > 0f) {
                        Vector3f middle = positions.at(low).lerp(positions.at(high), 0.5f);
                        control.fma(middle.sub(control).dot(edge) / edge.lengthSquared(), edge);
                    }
                    shared = new int[segments - 1];
                    for (int step = 1; step < segments; step++) {
                        float t = (float) step / segments;
                        Vector3f at = positions.at(low).mul((1f - t) * (1f - t))
                                .fma(2f * t * (1f - t), control).fma(t * t, positions.at(high));
                        shared[step - 1] = positions.append(at);
                        setSource(shared[step - 1], sourceVertex[low]);
                    }
                    curveInterior.put(key, shared);
                }
                curves[side][0] = curveStart[side];
                curves[side][segments] = curveEnd[side];
                for (int step = 1; step < segments; step++) {
                    curves[side][step] = curveStart[side] == low ? shared[step - 1] : shared[segments - 1 - step];
                }
            }
            for (int step = 0; step < segments; step++) {
                addFace(new int[] {curves[1][step], curves[0][step], curves[0][step + 1], curves[1][step + 1]}, topology.face(corner));
            }
            for (int step = 0; step <= segments; step++) {
                pathData[paths * pathStride + step] = curves[0][segments - step];
                pathData[(paths + 1) * pathStride + step] = curves[1][step];
            }
            pathOrigin[paths] = inCorners[corner];
            pathOrigin[paths + 1] = inCorners[topology.next(corner)];
            for (int end = 0; end < 2; end++) {
                if (vertexFace[pathOrigin[paths + end]] < 0) {
                    vertexFace[pathOrigin[paths + end]] = topology.face(corner);
                }
            }
            paths += 2;
        }
        int[][] caps = BevelCaps.rings(pathOrigin, pathData, paths, pathStride, vertexCount);
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            if (segments > 1 && caps[vertex] != null && caps[vertex].length == 3 * segments) {
                int[] ring = caps[vertex];
                int[] previous = Arrays.copyOf(ring, segments + 1);
                int middle = segments / 2;
                float t = (float) middle / segments;
                Vector3f chord = positions.at(ring[0]).lerp(positions.at(ring[segments]), t);
                Vector3f bend = positions.at(ring[middle]).sub(chord).div(middle * (segments - middle));
                Vector3f lift = in.at(vertex).mul(3f).sub(positions.at(ring[0])).sub(positions.at(ring[segments]))
                        .sub(positions.at(ring[2 * segments])).div(segments * segments * segments);
                for (int row = 1; row <= segments; row++) {
                    int rowWidth = segments - row;
                    int[] current = new int[rowWidth + 1];
                    current[0] = ring[ring.length - row];
                    current[rowWidth] = ring[segments + row];
                    for (int column = 1; column < rowWidth; column++) {
                        Vector3f point = positions.at(current[0]).lerp(positions.at(current[rowWidth]), (float) column / rowWidth);
                        int product = column * (rowWidth - column);
                        current[column] = positions.append(point.fma(product, bend).fma(product * row, lift));
                        setSource(current[column], vertex);
                    }
                    for (int column = 0; column <= rowWidth; column++) {
                        addFace(new int[] {previous[column], previous[column + 1], current[column]}, vertexFace[vertex]);
                        if (column < rowWidth) {
                            addFace(new int[] {previous[column + 1], current[column + 1], current[column]}, vertexFace[vertex]);
                        }
                    }
                    previous = current;
                }
            } else if (caps[vertex] != null) {
                addFace(caps[vertex], vertexFace[vertex]);
            }
        }
        sourceVertex = Arrays.copyOf(sourceVertex, positions.size());
        faceSizes = Arrays.copyOf(faceSizes, faceTotal);
        sourceFace = Arrays.copyOf(sourceFace, faceTotal);
        faceCorners = Arrays.copyOf(faceCorners, cornerTotal);
    }

    /**
     * Records the input vertex an output vertex derives from.
     *
     * @param outputVertex the output vertex
     * @param source the input vertex
     */
    private void setSource(int outputVertex, int source) {
        if (outputVertex >= sourceVertex.length) {
            sourceVertex = Arrays.copyOf(sourceVertex, sourceVertex.length * 2 + 1);
        }
        sourceVertex[outputVertex] = source;
    }

    /**
     * Appends one output face, dropping consecutive repeated corners and the face itself when fewer than three remain.
     *
     * @param ring the face's corners, as output vertex indices
     * @param source input face it derives from
     */
    private void addFace(int[] ring, int source) {
        int[] kept = new int[ring.length];
        int count = 0;
        for (int slot = 0; slot < ring.length; slot++) {
            if (count == 0 || kept[count - 1] != ring[slot]) {
                kept[count++] = ring[slot];
            }
        }
        while (count > 1 && kept[0] == kept[count - 1]) {
            count--;
        }
        if (count < BevelCaps.MIN_FACE_CORNERS) {
            return;
        }
        if (faceTotal + 1 > faceSizes.length) {
            faceSizes = Arrays.copyOf(faceSizes, faceSizes.length * 2 + 1);
            sourceFace = Arrays.copyOf(sourceFace, sourceFace.length * 2 + 1);
        }
        if (cornerTotal + count > faceCorners.length) {
            faceCorners = Arrays.copyOf(faceCorners, faceCorners.length * 2 + count);
        }
        System.arraycopy(kept, 0, faceCorners, cornerTotal, count);
        faceSizes[faceTotal] = count;
        sourceFace[faceTotal] = source;
        cornerTotal += count;
        faceTotal++;
    }

}
