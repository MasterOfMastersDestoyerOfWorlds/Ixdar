package ixdar.geometry.mesh.data.labels;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.RegionColouring;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.SlotCarry;
import ixdar.geometry.mesh.data.rings.RingRegions;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.graphics.render.color.Palettes;

/**
 * Named face sets in the {@link #SLOT} slot: per label, one bit per face id over the span of its faces,
 * none when the span is whole. Vertex masks are derived, so seam vertices keep both sides.
 */
public final class MeshLabels {

    public static final String SLOT = "_labels";

    public static final int UNLABELLED = -1;

    public static final int WORD_SHIFT = 6;

    public static final int WORD_BITS = 1 << WORD_SHIFT;

    public static final int BIT_MASK = WORD_BITS - 1;

    public static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    /** Editable XYZ selectors parallel to {@link #names}, null for direct face sets. */
    public final List<PackedPoints> pointsByLabel = new ArrayList<>();

    /**
     * Label of each ring region as last {@link #resolve resolved},
     * {@link MeshLabels#UNLABELLED} where no point falls; empty before.
     */
    public int[] labelByRegion = new int[0];

    /**
     * Labels whose regions touch each label's regions, ascending, as last resolved.
     */
    public int[][] neighboursByLabel = new int[0][];

    /**
     * Palette colour of each label as last resolved: touching labels never share
     * one.
     */
    public final RegionColouring colouring = new RegionColouring();

    /** Label names; every array below is parallel to it. */
    public final List<String> names = new ArrayList<>();

    /** First face id of each label's span. */
    public int[] spanStart = new int[0];

    /** One past the last face id of each label's span; equal to the start for an empty label. */
    public int[] spanEnd = new int[0];

    /**
     * Each label's bits, word {@code k} holding face ids {@code 64 * (spanStart >>> 6) + 64k} onward,
     * or {@code null} when every face of the span carries the label.
     */
    public long[][] spanWords = new long[0][];

    /** Face id bound of the mesh the labels were made for. */
    public final int faceIdBound;

    /** Editable selectors before binding them to a mesh. */
    public MeshLabels() {
        this(0);
    }

    /**
     * No labels, for a mesh with the given face id bound.
     *
     * @param faceIdBound the mesh's {@link MeshTopology#faceIdBound()}
     */
    public MeshLabels(int faceIdBound) {
        this.faceIdBound = faceIdBound;
    }

    /**
     * A copy to add to or remove from, sharing the immutable bit arrays; a larger bound leaves faces
     * an op appended unlabelled.
     *
     * @param other       labels to copy
     * @param faceIdBound face id bound of the copy, at least the other's
     */
    public MeshLabels(MeshLabels other, int faceIdBound) {
        this.faceIdBound = faceIdBound;
        for (PackedPoints points : other.pointsByLabel) {
            pointsByLabel.add(points == null ? null : points.copy());
        }
        names.addAll(other.names);
        spanStart = other.spanStart.clone();
        spanEnd = other.spanEnd.clone();
        spanWords = other.spanWords.clone();
    }

    /**
     * The labels a bundle carries.
     *
     * @param bundle bundle to read; may be null
     * @return its labels, or null when it has none
     */
    public static MeshLabels stored(GeometryBundle bundle) {
        return bundle != null && bundle.slots().get(SLOT) instanceof MeshLabels labels ? labels : null;
    }

    /**
     * Resolve point selectors into the same packed sets as direct face assignments.
     * Never write the derived bits back into the editable input when rings change.
     *
     * @param bundle geometry to query
     * @return packed membership, or null for an unlabelled bundle
     */
    public static MeshLabels of(GeometryBundle bundle) {
        MeshLabels stored = stored(bundle);
        if (stored == null || !stored.hasPoints() || bundle.mesh() == null) {
            return stored;
        }
        MeshTopology mesh = bundle.mesh();
        MeshLabels result = editable(bundle);
        RingRegions regions = RingRegions.regionsOf(bundle);
        result.resolve(regions, Palettes.DARK.categories);
        int[] byFace = result.labelByActiveFace(regions);
        for (int label = 0; label < result.names.size(); label++) {
            if (result.pointsByLabel.get(label) == null) {
                continue;
            }
            String name = result.names.get(label);
            long[] bits = result.bits(label);
            for (int face = 0; face < byFace.length; face++) {
                if (byFace[face] == label) {
                    set(bits, mesh.faceIdAt(face));
                }
            }
            result.put(name, bits);
        }
        return result;
    }

    /**
     * Order labels by increasing active face count, breaking ties by name.
     *
     * @param mesh labelled mesh
     * @return indices into the packed sets
     */
    public List<Integer> bySize(MeshTopology mesh) {
        int[] counts = new int[names.size()];
        List<Integer> order = new ArrayList<>();
        for (int label = 0; label < names.size(); label++) {
            order.add(label);
            for (int face = 0; face < mesh.faceCount(); face++) {
                if (contains(label, mesh.faceIdAt(face))) {
                    counts[label]++;
                }
            }
        }
        order.sort(Comparator.<Integer>comparingInt(label -> counts[label]).thenComparing(names::get));
        return order;
    }

    /**
     * Pick the smallest covering label for each active face.
     *
     * @param mesh labelled mesh
     * @param exported names in export order, excluding empty sets
     * @return indices into exported names or {@link #UNLABELLED}
     */
    public int[] mostSpecific(MeshTopology mesh, List<String> exported) {
        int[] result = new int[mesh.faceCount()];
        Arrays.fill(result, UNLABELLED);
        for (int label : bySize(mesh)) {
            int exportIndex = exported.indexOf(names.get(label));
            if (exportIndex >= 0) {
                for (int face = 0; face < result.length; face++) {
                    if (result[face] == UNLABELLED && contains(label, mesh.faceIdAt(face))) {
                        result[face] = exportIndex;
                    }
                }
            }
        }
        return result;
    }

    /**
     * A copy of a bundle's labels to edit, or empty labels when it has none or they were made for
     * another mesh (a node upstream changed the faces without carrying them).
     *
     * @param bundle bundle whose labels are edited
     * @return labels that fit the bundle's mesh
     */
    public static MeshLabels editable(GeometryBundle bundle) {
        MeshLabels labels = stored(bundle);
        MeshTopology mesh = bundle == null ? null : bundle.mesh();
        if (labels != null && labels.fits(mesh)) {
            return new MeshLabels(labels, labels.faceIdBound);
        }
        MeshLabels result = new MeshLabels(mesh == null ? 0 : mesh.faceIdBound());
        if (labels != null) {
            result.addPoints(labels);
        }
        return result;
    }

    /**
     * Whether these labels index the given mesh's faces.
     *
     * @param mesh mesh to check; may be null
     * @return true when the face id bounds agree
     */
    public boolean fits(MeshTopology mesh) {
        return mesh != null && mesh.faceIdBound() == faceIdBound;
    }

    /**
     * The index of a label.
     *
     * @param name label name
     * @return its index into {@link #names}, or -1
     */
    public int indexOf(String name) {
        return names.indexOf(name);
    }

    /**
     * Whether a face carries a label.
     *
     * @param label    index into {@link #names}
     * @param faceId face id of the mesh the labels were made for
     * @return true when the face is in the label
     */
    public boolean contains(int label, int faceId) {
        if (faceId < spanStart[label] || faceId >= spanEnd[label]) {
            return false;
        }
        long[] words = spanWords[label];
        return words == null
                || (words[(faceId >>> WORD_SHIFT) - (spanStart[label] >>> WORD_SHIFT)] >>> faceId & 1L) != 0;
    }

    /**
     * Zeroed bits for every face id below a bound, to fill with {@link #set} and hand to
     * {@link #put}.
     *
     * @param faceIdBound face id bound
     * @return one bit per face id
     */
    public static long[] bitsFor(int faceIdBound) {
        return new long[(faceIdBound + BIT_MASK) >>> WORD_SHIFT];
    }

    /**
     * Set one face's bit.
     *
     * @param bits   bits from {@link #bitsFor}
     * @param faceId face id to set
     */
    public static void set(long[] bits, int faceId) {
        bits[faceId >>> WORD_SHIFT] |= 1L << faceId;
    }

    /**
     * Add or replace a label from one bit per face id, kept as the span its set bits cover, without
     * bits when the span is whole.
     *
     * @param name         label name
     * @param bitsByFaceId bits from {@link #bitsFor}; not kept
     */
    public void put(String name, long[] bitsByFaceId) {
        int firstWord = 0;
        while (firstWord < bitsByFaceId.length && bitsByFaceId[firstWord] == 0) {
            firstWord++;
        }
        int lastWord = bitsByFaceId.length - 1;
        while (lastWord >= firstWord && bitsByFaceId[lastWord] == 0) {
            lastWord--;
        }
        if (lastWord < firstWord) {
            store(name, 0, 0, null);
            return;
        }
        int start = firstWord * WORD_BITS + Long.numberOfTrailingZeros(bitsByFaceId[firstWord]);
        int end = lastWord * WORD_BITS + WORD_BITS - Long.numberOfLeadingZeros(bitsByFaceId[lastWord]);
        long setBits = 0;
        for (int word = firstWord; word <= lastWord; word++) {
            setBits += Long.bitCount(bitsByFaceId[word]);
        }
        store(name, start, end, setBits == end - start ? null
                : Arrays.copyOfRange(bitsByFaceId, firstWord, lastWord + 1));
    }

    /**
     * Add or replace a label from a mask over the mesh's active faces.
     *
     * @param name         label name
     * @param mesh         the mesh the labels are for
     * @param byActiveFace true on each labelled face, by dense face index
     */
    public void putActiveFaces(String name, MeshTopology mesh, boolean[] byActiveFace) {
        long[] bits = bitsFor(faceIdBound);
        for (int activeFace = 0; activeFace < Math.min(byActiveFace.length, mesh.faceCount()); activeFace++) {
            if (byActiveFace[activeFace]) {
                set(bits, mesh.faceIdAt(activeFace));
            }
        }
        put(name, bits);
    }

    /**
     * Add or replace a label holding every face, which costs no bits.
     *
     * @param name label name
     */
    public void putEveryFace(String name) {
        store(name, 0, faceIdBound, null);
    }

    /**
     * Clear direct face membership while keeping any editable selectors of the same name.
     *
     * @param name label name
     */
    public void remove(String name) {
        int label = indexOf(name);
        if (label < 0) {
            return;
        }
        if (pointsByLabel.get(label) != null) {
            store(name, 0, 0, null);
            return;
        }
        names.remove(label);
        pointsByLabel.remove(label);
        int count = names.size();
        System.arraycopy(spanStart, label + 1, spanStart, label, count - label);
        System.arraycopy(spanEnd, label + 1, spanEnd, label, count - label);
        System.arraycopy(spanWords, label + 1, spanWords, label, count - label);
        spanStart = Arrays.copyOf(spanStart, count);
        spanEnd = Arrays.copyOf(spanEnd, count);
        spanWords = Arrays.copyOf(spanWords, count);
    }

    /**
     * One label as one bit per face id, for a union with {@link #put}.
     *
     * @param label index into {@link #names}
     * @return bits over {@link #faceIdBound}, a fresh array
     */
    public long[] bits(int label) {
        long[] bits = bitsFor(Math.max(faceIdBound, spanEnd[label]));
        for (int faceId = spanStart[label]; faceId < spanEnd[label]; faceId++) {
            if (contains(label, faceId)) {
                set(bits, faceId);
            }
        }
        return bits;
    }

    /**
     * These labels on a mesh an op built face by face from this one's: each new face takes the labels
     * of the face it came from.
     *
     * @param target                   the built mesh
     * @param sourceFaceIdByActiveFace per active face of the target, the face id it came from, or
     *                                 {@link MeshTopology#NONE} for a face with no source
     * @return labels that fit the target
     */
    public MeshLabels carriedTo(MeshTopology target, int[] sourceFaceIdByActiveFace) {
        MeshLabels carried = new MeshLabels(target.faceIdBound());
        for (int label = 0; label < names.size(); label++) {
            long[] targetBits = bitsFor(target.faceIdBound());
            for (int activeFace = 0; activeFace < target.faceCount(); activeFace++) {
                int source = sourceFaceIdByActiveFace[activeFace];
                if (source != MeshTopology.NONE && contains(label, source)) {
                    set(targetBits, target.faceIdAt(activeFace));
                }
            }
            carried.put(names.get(label), targetBits);
        }
        return carried;
    }

    /**
     * The inputs' labels on an op's output: a face takes the labels of its source face; a face the op
     * minted takes the labels around every one of its corners' source vertices.
     *
     * @param trace    the op's provenance, read from its output mesh
     * @param labelNames every label any input carries
     * @return labels that fit the output mesh
     */
    public static MeshLabels carriedThrough(SlotCarry trace, List<String> labelNames) {
        List<GeometryBundle> inputs = trace.inputs;
        MeshTopology mesh = trace.mesh;
        MeshLabels[] labelsOfOperand = new MeshLabels[inputs.size()];
        int[][] labelIndexOfOperand = new int[inputs.size()][labelNames.size()];
        boolean[][][] vertexMaskOfOperand = new boolean[inputs.size()][labelNames.size()][];
        for (int operand = 0; operand < inputs.size(); operand++) {
            MeshLabels labels = stored(inputs.get(operand));
            labelsOfOperand[operand] = labels != null && labels.fits(inputs.get(operand).mesh()) ? labels : null;
            for (int label = 0; label < labelNames.size(); label++) {
                labelIndexOfOperand[operand][label] = labelsOfOperand[operand] == null ? -1
                        : labels.indexOf(labelNames.get(label));
            }
        }
        long[][] targets = new long[labelNames.size()][];
        for (int label = 0; label < labelNames.size(); label++) {
            targets[label] = bitsFor(mesh.faceIdBound());
        }
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            int source = trace.sources.sourceFace == null && trace.sources.faceStarts == null
                    ? MeshTopology.NONE : trace.sources.faceSource(faceId);
            int operand = trace.sources.faceInput(faceId);
            for (int label = 0; source != MeshTopology.NONE && label < labelNames.size(); label++) {
                int index = operand < 0 ? -1 : labelIndexOfOperand[operand][label];
                if (index >= 0 && labelsOfOperand[operand].contains(index, source)) {
                    set(targets[label], faceId);
                }
            }
            for (int label = 0; source == MeshTopology.NONE && trace.sources.sourceVertex != null
                    && label < labelNames.size(); label++) {
                boolean everyCorner = mesh.faceVertexCount(faceId) > 0;
                for (int corner = 0; everyCorner && corner < mesh.faceVertexCount(faceId); corner++) {
                    int vertexId = mesh.faceVertexAt(faceId, corner);
                    int vertexOperand = trace.sources.vertexInput(vertexId);
                    int index = vertexOperand < 0 ? -1 : labelIndexOfOperand[vertexOperand][label];
                    int sourceVertex = trace.sources.vertexSource(vertexId);
                    if (index >= 0 && vertexMaskOfOperand[vertexOperand][label] == null) {
                        vertexMaskOfOperand[vertexOperand][label] = labelsOfOperand[vertexOperand]
                                .vertexMask(index, inputs.get(vertexOperand).mesh());
                    }
                    everyCorner = index >= 0 && sourceVertex != MeshTopology.NONE
                            && vertexMaskOfOperand[vertexOperand][label][sourceVertex];
                }
                if (everyCorner) {
                    set(targets[label], faceId);
                }
            }
        }
        MeshLabels carried = new MeshLabels(mesh.faceIdBound());
        for (int label = 0; label < labelNames.size(); label++) {
            carried.put(labelNames.get(label), targets[label]);
        }
        return carried;
    }

    /**
     * One label over the mesh's active faces.
     *
     * @param label  index into {@link #names}
     * @param mesh the mesh the labels were made for
     * @return true on each labelled face, by dense face index
     */
    public boolean[] activeFaceMask(int label, MeshTopology mesh) {
        boolean[] mask = new boolean[mesh.faceCount()];
        for (int activeFace = 0; activeFace < mask.length; activeFace++) {
            mask[activeFace] = contains(label, mesh.faceIdAt(activeFace));
        }
        return mask;
    }

    /**
     * Look up a required selection by its input name.
     *
     * @param name label input, possibly padded with whitespace
     * @param mesh mesh carrying the selection
     * @param failure the caller's error for a missing label
     * @return membership by vertex ID
     * @throws IllegalArgumentException when the label is missing
     */
    public boolean[] requireVertexMask(String name, MeshTopology mesh, String failure) {
        boolean[] mask = vertexMask(name.strip(), mesh);
        if (mask == null) {
            throw new IllegalArgumentException(failure);
        }
        return mask;
    }

    /**
     * One label, by name, as a vertex mask, as {@link #vertexMask(int, MeshTopology)}.
     *
     * @param name label name
     * @param mesh the mesh the labels were made for
     * @return the mask by vertex id, or null when no label has the name
     */
    public boolean[] vertexMask(String name, MeshTopology mesh) {
        int label = indexOf(name);
        return label < 0 ? null : vertexMask(label, mesh);
    }

    /**
     * One label as a vertex mask: a vertex carries it when any face around it does, so a seam vertex
     * carries the labels of both sides.
     *
     * @param label  index into {@link #names}
     * @param mesh the mesh the labels were made for
     * @return true on each labelled vertex, by vertex id over the mesh's vertex id bound
     */
    public boolean[] vertexMask(int label, MeshTopology mesh) {
        boolean[] mask = new boolean[mesh.vertexIdBound()];
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            int faceId = mesh.faceIdAt(activeFace);
            if (!contains(label, faceId)) {
                continue;
            }
            for (int corner = 0; corner < mesh.faceVertexCount(faceId); corner++) {
                mask[mesh.faceVertexAt(faceId, corner)] = true;
            }
        }
        return mask;
    }

    /**
     * Write one label's span and bits, replacing a label of the same name.
     *
     * @param name  label name
     * @param start first face id
     * @param end   one past the last face id
     * @param words the span's bits, or null when the span is whole
     */
    private void store(String name, int start, int end, long[] words) {
        int label = indexOf(name);
        if (label < 0) {
            label = names.size();
            names.add(name);
            pointsByLabel.add(null);
            spanStart = Arrays.copyOf(spanStart, label + 1);
            spanEnd = Arrays.copyOf(spanEnd, label + 1);
            spanWords = Arrays.copyOf(spanWords, label + 1);
        }
        spanStart[label] = start;
        spanEnd[label] = end;
        spanWords[label] = words;
    }

    /**
     * Whether any label has editable point selectors.
     *
     * @return true when ring resolution is needed
     */
    public boolean hasPoints() {
        for (PackedPoints points : pointsByLabel) {
            if (points != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * Append editable selectors without replacing direct face assignments.
     *
     * @param other source labels
     */
    public void addPoints(MeshLabels other) {
        for (int label = 0; label < other.names.size(); label++) {
            PackedPoints points = other.pointsByLabel.get(label);
            if (points != null) {
                add(other.names.get(label), points.copy());
            }
        }
    }

    /**
     * Make an independent copy of just the labels the ring editor can save.
     *
     * @param bundle source geometry
     * @return editable point labels in declaration order
     */
    public static MeshLabels inBundle(GeometryBundle bundle) {
        MeshLabels labels = new MeshLabels();
        MeshLabels stored = stored(bundle);
        if (stored != null) {
            labels.addPoints(stored);
        }
        return labels;
    }

    /**
     * Each face's label as last {@link #resolve resolved} against {@code regions}.
     *
     * @param regions the regions the labels were resolved against
     * @return label per active face, {@link MeshLabels#UNLABELLED} where none covers it
     */
    public int[] labelByActiveFace(RingRegions regions) {
        int[] labelOf = new int[regions.regionByActiveFace.length];
        for (int activeFace = 0; activeFace < labelOf.length; activeFace++) {
            int region = regions.regionByActiveFace[activeFace];
            labelOf[activeFace] = region >= 0 && region < labelByRegion.length ? labelByRegion[region]
                    : MeshLabels.UNLABELLED;
        }
        return labelOf;
    }

    /**
     * Why a name cannot be a label: it must be one identifier, a letter then
     * letters, digits and underscores, since a saved label statement is bound under
     * it.
     *
     * @param name candidate name
     * @return the refusal, or empty when the name is fine
     */
    public static String nameRefusal(String name) {
        if (name == null || !NAME_PATTERN.matcher(name).matches()) {
            return "a label name is a letter followed by letters, digits and underscores, such as "
                    + "claw_left, not '" + name + "'";
        }
        return "";
    }

    /**
     * Add surface points to a label, creating it after the others when it is new.
     *
     * @param name   label name
     * @param points the points, a growable buffer the labels keep as a new label's own
     * @throws IllegalArgumentException when the name is refused
     */
    public void add(String name, PackedPoints points) {
        String refusal = nameRefusal(name);
        if (!refusal.isEmpty()) {
            throw new IllegalArgumentException(refusal);
        }
        int label = names.indexOf(name);
        if (label < 0) {
            store(name, 0, 0, null);
            label = names.size() - 1;
        }
        if (pointsByLabel.get(label) == null) {
            pointsByLabel.set(label, points);
            return;
        }
        for (int point = 0; point < points.size(); point++) {
            pointsByLabel.get(label).append(points.at(point));
        }
    }

    /**
     * Add one surface point to a label, creating it after the others when it is new.
     *
     * @param name  label name
     * @param point the point
     * @throws IllegalArgumentException when the name is refused
     */
    public void add(String name, Vector3f point) {
        PackedPoints one = new PackedPoints(1);
        one.set(0, point);
        add(name, one);
    }

    /**
     * Resolve the labels against ring regions and colour them: each region takes
     * the last label with a point whose nearest face lies in it, labels touch where
     * their regions do, and touching labels take different palette entries, each
     * keeping its colour while no neighbour takes it.
     *
     * @param regions the regions the points are resolved against
     * @param cycle   the palette cycle whose entries {@link #colouring} hands out
     */
    public void resolve(RingRegions regions, Color[] cycle) {
        labelByRegion = regions.labelsFromPoints(pointsByLabel);
        neighboursByLabel = regions.labelNeighbours(labelByRegion, names.size());
        recolour(cycle);
    }

    /**
     * Colour the labels as last resolved from another palette cycle, without
     * resolving their points again: touching labels take different entries, each
     * keeping its colour while no neighbour takes it.
     *
     * @param cycle the palette cycle whose entries {@link #colouring} hands out
     */
    public void recolour(Color[] cycle) {
        colouring.colourLabels(neighboursByLabel, labelByRegion, cycle);
    }

    /**
     * Drop every point that selects one ring region, from whichever labels hold
     * one, and the labels left with no point.
     *
     * @param regions the regions the points are resolved against
     * @param region  the region to clear
     * @return how many points were dropped
     */
    public int unlabel(RingRegions regions, int region) {
        int dropped = 0;
        for (int label = names.size() - 1; label >= 0; label--) {
            PackedPoints points = pointsByLabel.get(label);
            if (points == null) {
                continue;
            }
            PackedPoints kept = new PackedPoints();
            for (int point = 0; point < points.size(); point++) {
                if (regions.regionAt(points.at(point)) == region) {
                    dropped++;
                    continue;
                }
                kept.append(points.at(point));
            }
            if (kept.size() == 0) {
                pointsByLabel.set(label, null);
                if (spanStart[label] == spanEnd[label]) {
                    remove(names.get(label));
                }
            } else {
                pointsByLabel.set(label, kept);
            }
        }
        return dropped;
    }
}
