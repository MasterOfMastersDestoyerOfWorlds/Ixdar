package ixdar.geometry.mesh.data.rings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.RingBundle;
import ixdar.geometry.mesh.data.paths.query.SurfaceConnection;
import ixdar.geometry.mesh.data.paths.query.SurfaceCreases;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.RegionColouring;
import ixdar.numeric.graph.UnionFind;
import ixdar.platform.Platforms;


/**
 * The regions closed ring mark loops cut a surface into, each with its bounding rings and its
 * side of every ring; {@link #SIDE_DISTAL} is a ring's smaller side. An open ring walls only as a
 * bisector, its loose ends on other walls.
 * {@link #update} re-floods only the regions a changed ring bounds.
 */
public final class RingRegions {

    public static final String SLOT = "_ring_regions";

    public static final byte SIDE_NONE = -1;

    public static final byte SIDE_DISTAL = 0;

    public static final byte SIDE_PROXIMAL = 1;

    public static final int TRIANGLE_CORNERS = 3;

    public static final int SIDE_MASK_DISTAL = 1;

    public static final int SIDE_MASK_PROXIMAL = 2;

    public static final String[] SIDE_NAMES = { "distal", "proximal" };

    public static final String TERM_SEPARATOR = ";";

    public static final String REGION_TERM = "region";

    public static final String POINT_TERM = "point";

    public static final String LABEL_SEPARATORS = "[,\\s]+";

    public static final int SLIVER_FACES = 100;

    public static final String SPLITS_NOTHING_NOTE = "splits nothing";

    public static final double NEAR_RING_DEPTH_SHARE = 1.0 / 3;

    public static final int NEAR_RING_FACE_STEPS = 6;

    public static final double INTERIOR_JOINT_SHARE = 0.02;

    public static final int FACES_PER_TASK = 8192;

    private static final int PAIR_SHIFT = 32;

    private static final long LOW_HALF = 0xFFFFFFFFL;

    private static final int WALL_SLOT = -2;

    /** Surface the regions partition. */
    public final MeshTopology mesh;

    /** Mark label of each ring, in the order the rings were given. */
    public String[] ringLabels;

    /** Each ring's edge-id-indexed mark mask, as given. */
    public boolean[][] ringMarksByEdgeId;

    /**
     * Whether each ring walls the flood: a closed ring, or a bisector; an empty ring, or an open one with
     * an end off every other wall, does not.
     */
    public boolean[] ringIsWall;

    /** Whether each walling ring splits its shell in two; a ring around a handle does not. */
    public boolean[] ringSeparates;

    /**
     * Whether each walling ring has one region on both sides of every edge, so that with all the
     * rings in place it parts no region from another.
     */
    public boolean[] ringSplitsNothing;

    /**
     * Where each ring that splits nothing stays joined, packed xyz: the middle of the shortest
     * path crossing no ring between the faces either side of one of its edges, a point on the
     * handle the ring cannot cut. NaN for a ring that splits; filled by {@link #measureJoins}.
     */
    public float[] ringJoinPoint = new float[0];

    /** Surface length of the path through each ring's {@link #ringJoinPoint}, 0 where none. */
    public double[] ringJoinPathLength = new double[0];

    /** Marked edge count of each ring on this surface. */
    public int[] ringEdgeCount;

    /** Marked edges of each ring on this surface, ascending edge id. */
    public int[][] ringEdgeIds = new int[0][];

    /**
     * Regions with fewer faces than this are merged into their largest neighbour; 0 keeps every
     * region the flood makes. Takes effect on the next {@link #build} or {@link #update}.
     */
    public int absorbBelowFaces;

    /** Region of each face, by dense face index. */
    public int[] regionByActiveFace = new int[0];

    /** Number of regions. */
    public int regionCount;

    /** Face count of each region. */
    public int[] regionFaceCount = new int[0];

    /** Surface area of each region. */
    public double[] regionArea = new double[0];

    /** Rings whose marked edges border each region, ascending ring index. */
    public int[][] boundingRingsByRegion = new int[0][];

    /** Regions across a walling ring edge from each region, ascending. */
    public int[][] neighboursByRegion = new int[0][];

    /**
     * Side of each separating ring each region lies on, indexed {@code [ring][region]}:
     * {@link #SIDE_DISTAL}, {@link #SIDE_PROXIMAL}, or {@link #SIDE_NONE} for a ring that does not
     * separate or a region on another shell.
     */
    public byte[][] sideByRingRegion = new byte[0][];

    /**
     * Region the previous build or update gave each region's lowest face, or
     * {@link MeshTopology#NONE} after a build.
     */
    public int[] formerRegionByRegion = new int[0];

    /** Whether each region holds exactly the faces of its former region. */
    public boolean[] regionKeptFaces = new boolean[0];

    /** Faces the last build or update flooded: the whole surface on a build. */
    public int refloodedFaces;

    /** Problems found, one line each, naming the ring: open, empty, crossing, non-separating. */
    public final List<String> problems = new ArrayList<>();

    /** Creases {@link #measureFlatness} measured these regions on; {@code null} until it runs. */
    public SurfaceCreases flatnessCreases;

    /** Share of each region's area whose faces lie in a crease. */
    public double[] regionCreaseShare = new double[0];

    /**
     * Share of each region's area in crease faces far from its rings: beyond
     * {@link #NEAR_RING_DEPTH_SHARE} of its depth and {@link #NEAR_RING_FACE_STEPS}. A joint no ring
     * splits.
     */
    public double[] regionInteriorCreaseShare = new double[0];

    /** Highest face valley curvature in each region, in inverse mesh units. */
    public double[] regionPeakCurvature = new double[0];

    /**
     * Each region's crease point, xyz packed: the most curved face of its largest interior crease
     * patch once interior crease reaches {@link #INTERIOR_JOINT_SHARE}, else of its largest crease
     * patch near its rings, else of any crease, else its most curved face.
     */
    public float[] regionCreasePoint = new float[0];

    /**
     * Whether each region's crease point lies far from its rings, as
     * {@link #regionInteriorCreaseShare} counts it.
     */
    public boolean[] regionCreaseInterior = new boolean[0];

    /**
     * Where each region's label sits, xyz packed: the centroid of its face most face steps from
     * its rings, fixed for the region whatever the camera does.
     */
    public float[] regionLabelPoint = new float[0];

    /** Palette colours of the regions, neighbours always apart, kept across {@link #rebuild}s. */
    public final RegionColouring colouring = new RegionColouring();

    /**
     * The note the ring tool draws beside a ring, by label, as of the last {@link #rebuild}:
     * {@link #SPLITS_NOTHING_NOTE} for a ring with one region on both sides of every edge.
     */
    public Map<String, String> noteByRingLabel = Map.of();

    /** How many regions {@link #isSliver} names, as of the last {@link #rebuild}. */
    public int slivers;

    private boolean built;

    private int[] activeFaceByFaceId = new int[0];

    private double[] faceArea = new double[0];

    private PackedPoints faceCentroid = new PackedPoints(0);

    private int[] slotStart = new int[0];

    private boolean packedTriangles;

    private int[] slotNeighbour = new int[0];

    private boolean[] edgeActive = new boolean[0];

    private boolean[] noEdges = new boolean[0];

    private int[] wallsByEdgeId = new int[0];

    private int[] edgeStamp = new int[0];

    private int edgeEpoch;

    private int[] vertexStamp = new int[0];

    private int vertexEpoch;

    private int[] frontier = new int[0];

    private int[] componentByActiveFace = new int[0];

    private int componentCount;

    private int[][] ringVertexIds = new int[0][];

    private int[][] ringLooseEnds = new int[0][];

    private int[] ringJunctions = new int[0];

    private boolean[] regionWallsChanged = new boolean[0];

    private SurfaceCreases formerFlatnessCreases;

    private SurfaceCreases faceCurvatureCreases;

    private float[] faceCurvature = new float[0];

    private boolean[] faceInCrease = new boolean[0];

    private int[] ringSteps = new int[0];

    private boolean[] faceInterior = new boolean[0];

    /**
     * Stores the surface and rings whose regions {@link #build} computes.
     *
     * @param mesh              surface to partition
     * @param ringLabels        one label per ring, used to name it in reports and queries
     * @param ringMarksByEdgeId one edge-id-indexed mask per ring, parallel to {@code ringLabels}
     * @throws IllegalArgumentException when the label and mask counts differ
     */
    public RingRegions(MeshTopology mesh, String[] ringLabels, boolean[][] ringMarksByEdgeId) {
        if (ringLabels.length != ringMarksByEdgeId.length) {
            throw new IllegalArgumentException(ringLabels.length + " ring labels for "
                    + ringMarksByEdgeId.length + " ring masks");
        }
        this.mesh = mesh;
        this.ringLabels = ringLabels;
        this.ringMarksByEdgeId = ringMarksByEdgeId;
        this.ringIsWall = new boolean[ringLabels.length];
        this.ringSeparates = new boolean[ringLabels.length];
        this.ringSplitsNothing = new boolean[ringLabels.length];
        this.ringEdgeCount = new int[ringLabels.length];
    }

    /**
     * The regions of a bundle's surface cut by the boolean edge marks it carries.
     *
     * @param bundle bundle holding the surface and the {@link EdgeMarks#SLOT} masks
     * @param labels comma-separated mark labels to use as rings; blank takes every boolean label
     * @throws IllegalArgumentException when a named label is missing or not a boolean mask
     * @return the built regions
     */
    public static RingRegions ofBundle(GeometryBundle bundle, String labels) {
        List<String> names = new ArrayList<>();
        List<boolean[]> masks = new ArrayList<>();
        if (labels == null || labels.isBlank()) {
            if (bundle.slots().get(EdgeMarks.SLOT) instanceof Map<?, ?> marks) {
                for (Map.Entry<?, ?> entry : marks.entrySet()) {
                    if (entry.getValue() instanceof boolean[] mask) {
                        names.add(String.valueOf(entry.getKey()));
                        masks.add(mask);
                    }
                }
            }
        } else {
            for (String raw : labels.split(LABEL_SEPARATORS)) {
                String label = raw.strip();
                if (label.isEmpty()) {
                    continue;
                }
                boolean[] mask = EdgeMarks.bools(bundle, label);
                if (mask == null) {
                    throw new IllegalArgumentException("ring_regions: the bundle carries no edge "
                            + "marks labelled " + label);
                }
                names.add(label);
                masks.add(mask);
            }
        }
        return new RingRegions(bundle.mesh(), names.toArray(new String[0]),
                masks.toArray(new boolean[0][])).build();
    }

    /**
     * Floods the whole surface between the closed rings, as if no regions had been built before.
     *
     * @return this, populated
     */
    public RingRegions build() {
        built = false;
        return update(ringLabels, ringMarksByEdgeId);
    }

    /**
     * Moves to a new ring set: a ring whose mask is the same array as before, or equal under the
     * same label, keeps its classification, and only regions next to an edge that gained or lost
     * its wall are re-flooded. Masks must not change in place once given.
     *
     * @param labels one label per ring
     * @param masks  one edge-id-indexed mask per ring, parallel to {@code labels}
     * @throws IllegalArgumentException when the label and mask counts differ
     * @return this, holding exactly what a fresh build of the new rings holds
     */
    public RingRegions update(String[] labels, boolean[][] masks) {
        if (labels.length != masks.length) {
            throw new IllegalArgumentException(labels.length + " ring labels for "
                    + masks.length + " ring masks");
        }
        int faceCount = mesh.faceCount();
        int edgeIdCeiling = RingBundle.edgeIdCeiling(mesh);
        if (!built) {
            packedTriangles = mesh.hasDenseTriangleFaces();
            int vertexIdCeiling = mesh.vertexCount();
            if (!packedTriangles) {
                int faceIdCeiling = 0;
                slotStart = new int[faceCount + 1];
                for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                    int faceId = mesh.faceIdAt(activeFace);
                    faceIdCeiling = Math.max(faceIdCeiling, faceId + 1);
                    slotStart[activeFace + 1] = slotStart[activeFace] + mesh.faceHalfEdgeCount(faceId);
                }
                for (int activeVertex = 0; activeVertex < mesh.vertexCount(); activeVertex++) {
                    vertexIdCeiling = Math.max(vertexIdCeiling, mesh.vertexIdAt(activeVertex) + 1);
                }
                activeFaceByFaceId = emptyIds(faceIdCeiling);
                for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                    activeFaceByFaceId[mesh.faceIdAt(activeFace)] = activeFace;
                }
            }
            faceArea = new double[faceCount];
            faceCentroid = mesh.faceCentroids();
            slotNeighbour = new int[firstSlot(faceCount)];
            Platforms.get().parallel(IntStream.range(0, (faceCount + FACES_PER_TASK - 1) / FACES_PER_TASK))
                    .forEach(task -> {
                for (int activeFace = task * FACES_PER_TASK;
                        activeFace < Math.min(faceCount, (task + 1) * FACES_PER_TASK); activeFace++) {
                    int faceId = mesh.faceIdAt(activeFace);
                    faceArea[activeFace] = mesh.faceArea(faceId);
                    int slot = firstSlot(activeFace);
                    for (int side = 0; side < mesh.faceHalfEdgeCount(faceId); side++) {
                        int halfEdge = mesh.faceHalfEdgeAt(faceId, side);
                        int twin = mesh.halfEdgeTwin(halfEdge);
                        slotNeighbour[slot++] = twin == MeshTopology.NONE ? MeshTopology.NONE
                                : activeFaceOf(mesh.halfEdgeFace(twin));
                    }
                }
            });
            noEdges = new boolean[edgeIdCeiling];
            edgeActive = new boolean[edgeIdCeiling];
            for (int activeEdge = 0; activeEdge < mesh.edgeCount(); activeEdge++) {
                edgeActive[mesh.edgeIdAt(activeEdge)] = true;
            }
            wallsByEdgeId = new int[edgeIdCeiling];
            edgeStamp = new int[edgeIdCeiling];
            edgeEpoch = 0;
            vertexStamp = new int[vertexIdCeiling];
            vertexEpoch = 0;
            frontier = new int[faceCount];
            componentByActiveFace = new int[faceCount];
            componentCount = 0;
            regionByActiveFace = new int[0];
        }
        RegionUpdate update = new RegionUpdate(labels, masks, edgeIdCeiling);
        update.updateWalls();
        refloodedFaces = 0;
        if (!built || update.changed > 0) {
            if (!built) {
                Arrays.fill(componentByActiveFace, MeshTopology.NONE);
            } else {
                for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                    if (update.cleared[componentByActiveFace[activeFace]]) {
                        componentByActiveFace[activeFace] = MeshTopology.NONE;
                    }
                }
            }
            int nextComponent = componentCount;
            for (int seed = 0; seed < faceCount; seed++) {
                if (componentByActiveFace[seed] != MeshTopology.NONE) {
                    continue;
                }
                frontier[0] = seed;
                componentByActiveFace[seed] = nextComponent++;
                refloodedFaces += flood(componentByActiveFace, 1, MeshTopology.NONE, 0);
            }
            if (built) {
                int[] canonical = emptyIds(nextComponent);
                componentCount = 0;
                for (int face = 0; face < faceCount; face++) {
                    int component = componentByActiveFace[face];
                    if (canonical[component] < 0) {
                        canonical[component] = componentCount++;
                    }
                    componentByActiveFace[face] = canonical[component];
                }
            } else {
                componentCount = nextComponent;
            }
        }
        update.assembleRegions();
        update.connectRegions();
        update.measureSides();
        update.checkContacts();
        return this;
    }

    /** Temporary ring correspondences and component tables shared across one rebuild. */
    private final class RegionUpdate {

        private final String[] labels;
        private final boolean[][] masks;
        private final int faceCount = mesh.faceCount();
        private final int edgeIdCeiling;
        private final int ringCount;
        private final int formerRings;
        private final int[] formerRingOf;
        private final boolean[] isWall;
        private final int[] edgeCount;
        private final int[][] edgeIds;
        private final int[][] vertexIds;
        private final int[][] looseEnds;
        private final int[] junctions;
        private final int[] ringOfFormer;
        private final boolean[] isBisector;
        private final boolean[] cleared = new boolean[componentCount];
        private int[] changedEdges;
        private int changed;
        private double[] componentArea;
        private int wallEdges;
        private int[] wallEdgeIds;
        private int[] wallLeftComponent;
        private int[] wallRightComponent;
        private int[] regionOfComponent;
        private int[] largestComponent;

        private RegionUpdate(String[] labels, boolean[][] masks, int edgeIdCeiling) {
            this.labels = labels;
            this.masks = masks;
            this.edgeIdCeiling = edgeIdCeiling;
            ringCount = labels.length;
            formerRings = built ? ringLabels.length : 0;
            ringOfFormer = emptyIds(formerRings);
            formerRingOf = emptyIds(ringCount);
            edgeCount = new int[ringCount];
            isWall = new boolean[ringCount];
            isBisector = new boolean[ringCount];
            junctions = new int[ringCount];
            edgeIds = new int[ringCount][];
            vertexIds = new int[ringCount][];
            looseEnds = new int[ringCount][];
            for (int ring = 0; ring < ringCount; ring++) {
                for (int former = 0; former < formerRings && formerRingOf[ring] < 0; former++) {
                    if (ringOfFormer[former] < 0 && (ringMarksByEdgeId[former] == masks[ring]
                            || ringLabels[former].equals(labels[ring])
                                    && Arrays.equals(ringMarksByEdgeId[former], masks[ring]))) {
                        formerRingOf[ring] = former;
                        ringOfFormer[former] = ring;
                    }
                }
                int former = formerRingOf[ring];
                if (former != MeshTopology.NONE) {
                    edgeCount[ring] = ringEdgeCount[former];
                    edgeIds[ring] = ringEdgeIds[former];
                    vertexIds[ring] = ringVertexIds[former];
                    looseEnds[ring] = ringLooseEnds[former];
                    junctions[ring] = ringJunctions[former];
                }
            }
            Platforms.get().parallel(IntStream.range(0, ringCount)).forEach(ring -> {
                if (formerRingOf[ring] != MeshTopology.NONE) {
                    return;
                }
                boolean[] marks = masks[ring];
                int scanned = Math.min(marks.length, edgeIdCeiling);
                int[] ringEdges = new int[0];
                int edges = 0;
                for (int from = 0; from < scanned;) {
                    int clearRun = Arrays.mismatch(marks, from, scanned, noEdges, from, scanned);
                    if (clearRun < 0) {
                        break;
                    }
                    int edgeId = from + clearRun;
                    from = edgeId + 1;
                    if (!edgeActive[edgeId]) {
                        continue;
                    }
                    if (edges == ringEdges.length) {
                        ringEdges = Arrays.copyOf(ringEdges, Math.max(1, 2 * edges));
                    }
                    ringEdges[edges++] = edgeId;
                }
                ringEdges = Arrays.copyOf(ringEdges, edges);
                int[] ends = new int[2 * edges];
                for (int edge = 0; edge < edges; edge++) {
                    int halfEdge = mesh.edgeHalfEdge(ringEdges[edge]);
                    ends[2 * edge] = mesh.halfEdgeVertex(halfEdge);
                    ends[2 * edge + 1] = mesh.halfEdgeEndVertex(halfEdge);
                }
                Arrays.sort(ends);
                int[] ringVertices = new int[ends.length];
                int[] loose = new int[ends.length];
                int vertices = 0;
                int looseCount = 0;
                for (int run = 0; run < ends.length;) {
                    int next = run + 1;
                    while (next < ends.length && ends[next] == ends[run]) {
                        next++;
                    }
                    ringVertices[vertices++] = ends[run];
                    if (next - run == 1) {
                        loose[looseCount++] = ends[run];
                    } else if (next - run > 2) {
                        junctions[ring]++;
                    }
                    run = next;
                }
                looseEnds[ring] = Arrays.copyOf(loose, looseCount);
                edgeCount[ring] = edges;
                edgeIds[ring] = ringEdges;
                vertexIds[ring] = Arrays.copyOf(ringVertices, vertices);
            });
        }

        /** Resolve bisectors and restore or block the slots touched by wall transitions. */
        private void updateWalls() {
            int wallStamp = ++vertexEpoch;
            for (boolean grew = true; grew;) {
                grew = false;
                for (int ring = 0; ring < ringCount; ring++) {
                    boolean closed = edgeCount[ring] > 0 && looseEnds[ring].length == 0;
                    boolean landed = !closed && edgeCount[ring] > 0;
                    for (int vertexId : landed ? looseEnds[ring] : new int[0]) {
                        landed &= vertexStamp[vertexId] == wallStamp;
                    }
                    if (isWall[ring] || !closed && !landed) {
                        continue;
                    }
                    isWall[ring] = true;
                    isBisector[ring] = !closed;
                    grew = true;
                    for (int vertexId : vertexIds[ring]) {
                        vertexStamp[vertexId] = wallStamp;
                    }
                }
            }

            changedEdges = new int[0];
            changed = 0;
            for (int pass = 0; pass < 2; pass++) {
                int rings = pass == 0 ? formerRings : ringCount;
                for (int ring = 0; ring < rings; ring++) {
                    boolean leaving = pass == 0 && ringIsWall[ring]
                            && (ringOfFormer[ring] < 0 || !isWall[ringOfFormer[ring]]);
                    boolean arriving = pass == 1 && isWall[ring]
                            && (formerRingOf[ring] == MeshTopology.NONE
                                    || !ringIsWall[formerRingOf[ring]]);
                    if (!leaving && !arriving) {
                        continue;
                    }
                    int[] walls = leaving ? ringEdgeIds[ring] : edgeIds[ring];
                    if (changedEdges.length < changed + walls.length) {
                        changedEdges = Arrays.copyOf(changedEdges,
                                Math.max(2 * changedEdges.length, changed + walls.length));
                    }
                    for (int edgeId : walls) {
                        wallsByEdgeId[edgeId] += leaving ? -1 : 1;
                        if (wallsByEdgeId[edgeId] == (leaving ? 0 : 1)) {
                            changedEdges[changed++] = edgeId;
                        }
                    }
                }
            }
            for (int index = 0; index < changed; index++) {
                int edge = changedEdges[index];
                for (int side = 0; side < 2; side++) {
                    int face = mesh.edgeFace(edge, side);
                    int active = activeFaceOf(face);
                    if (active == MeshTopology.NONE) {
                        continue;
                    }
                    if (built) {
                        cleared[componentByActiveFace[active]] = true;
                    }
                    for (int i = 0; i < mesh.faceHalfEdgeCount(face); i++) {
                        if (mesh.halfEdgeEdge(mesh.faceHalfEdgeAt(face, i)) == edge) {
                            slotNeighbour[firstSlot(active) + i] = wallsByEdgeId[edge] > 0 ? WALL_SLOT
                                    : activeFaceOf(mesh.edgeFace(edge, 1 - side));
                        }
                    }
                }
            }
        }

        /** Merge small components and track regions preserved from the previous build. */
        private void assembleRegions() {
            int[] formerRegionByActiveFace = regionByActiveFace;
            int[] formerRegionFaceCount = regionFaceCount;
            int[] componentFaces = new int[componentCount];
            componentArea = new double[componentCount];
            for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                componentFaces[componentByActiveFace[activeFace]]++;
                componentArea[componentByActiveFace[activeFace]] += faceArea[activeFace];
            }

            int capacity = 0;
            for (int ring = 0; ring < ringCount; ring++) {
                if (isWall[ring]) {
                    capacity += edgeIds[ring].length;
                }
            }
            wallEdgeIds = new int[capacity];
            edgeEpoch++;
            for (int ring = 0; ring < ringCount; ring++) {
                if (!isWall[ring]) {
                    continue;
                }
                for (int edgeId : edgeIds[ring]) {
                    if (edgeStamp[edgeId] != edgeEpoch) {
                        edgeStamp[edgeId] = edgeEpoch;
                        wallEdgeIds[wallEdges++] = edgeId;
                    }
                }
            }
            wallLeftComponent = new int[wallEdges];
            wallRightComponent = new int[wallEdges];
            for (int wall = 0; wall < wallEdges; wall++) {
                int left = faceAcross(wallEdgeIds[wall], 0);
                int right = faceAcross(wallEdgeIds[wall], 1);
                wallLeftComponent[wall] = left < 0 ? MeshTopology.NONE : componentByActiveFace[left];
                wallRightComponent[wall] = right < 0 ? MeshTopology.NONE : componentByActiveFace[right];
            }

            int[] parent = UnionFind.singletons(componentCount);
            if (absorbBelowFaces > 0) {
                int[] largestNeighbour = emptyIds(componentCount);
                for (int wall = 0; wall < wallEdges; wall++) {
                    for (int side = 0; side < 2; side++) {
                        int sliver = side == 0 ? wallLeftComponent[wall] : wallRightComponent[wall];
                        int across = side == 0 ? wallRightComponent[wall] : wallLeftComponent[wall];
                        if (sliver == MeshTopology.NONE || across == MeshTopology.NONE
                                || sliver == across || componentFaces[sliver] >= absorbBelowFaces) {
                            continue;
                        }
                        int best = largestNeighbour[sliver];
                        if (best == MeshTopology.NONE || componentFaces[across] > componentFaces[best]
                                || componentFaces[across] == componentFaces[best] && across < best) {
                            largestNeighbour[sliver] = across;
                        }
                    }
                }
                for (int component = 0; component < componentCount; component++) {
                    if (largestNeighbour[component] != MeshTopology.NONE) {
                        UnionFind.union(parent, largestNeighbour[component], component);
                    }
                }
            }
            regionOfComponent = new int[componentCount];
            int[] regionOfRoot = emptyIds(componentCount);
            regionCount = 0;
            for (int component = 0; component < componentCount; component++) {
                int root = UnionFind.find(parent, component);
                if (regionOfRoot[root] == MeshTopology.NONE) {
                    regionOfRoot[root] = regionCount++;
                }
                regionOfComponent[component] = regionOfRoot[root];
            }
            regionByActiveFace = new int[faceCount];
            for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                regionByActiveFace[activeFace] = regionOfComponent[componentByActiveFace[activeFace]];
            }
            regionFaceCount = new int[regionCount];
            regionArea = new double[regionCount];
            largestComponent = emptyIds(regionCount);
            for (int component = 0; component < componentCount; component++) {
                int region = regionOfComponent[component];
                regionFaceCount[region] += componentFaces[component];
                regionArea[region] += componentArea[component];
                if (largestComponent[region] == MeshTopology.NONE
                        || componentFaces[component] > componentFaces[largestComponent[region]]) {
                    largestComponent[region] = component;
                }
            }

            formerRegionByRegion = emptyIds(regionCount);
            regionKeptFaces = new boolean[regionCount];
            if (formerRegionByActiveFace.length == faceCount) {
                boolean[] mixed = new boolean[regionCount];
                boolean[] seen = new boolean[regionCount];
                for (int activeFace = 0; activeFace < faceCount; activeFace++) {
                    int region = regionByActiveFace[activeFace];
                    if (!seen[region]) {
                        seen[region] = true;
                        formerRegionByRegion[region] = formerRegionByActiveFace[activeFace];
                    }
                    mixed[region] |= formerRegionByActiveFace[activeFace]
                            != formerRegionByRegion[region];
                }
                for (int region = 0; region < regionCount; region++) {
                    regionKeptFaces[region] = !mixed[region] && regionFaceCount[region]
                            == formerRegionFaceCount[formerRegionByRegion[region]];
                }
            }
        }

        /** Build the region adjacency and bounding ring lists. */
        private void connectRegions() {
            long[] pairs = new long[wallEdges];
            int pairCount = 0;
            for (int wall = 0; wall < wallEdges; wall++) {
                if (wallLeftComponent[wall] == MeshTopology.NONE
                        || wallRightComponent[wall] == MeshTopology.NONE) {
                    continue;
                }
                int left = regionOfComponent[wallLeftComponent[wall]];
                int right = regionOfComponent[wallRightComponent[wall]];
                if (left != right) {
                    pairs[pairCount++] = (long) Math.min(left, right) << PAIR_SHIFT
                            | Math.max(left, right);
                }
            }
            Arrays.sort(pairs, 0, pairCount);
            int[] neighbourTotal = new int[regionCount];
            int unique = 0;
            for (int pair = 0; pair < pairCount; pair++) {
                if (pair == 0 || pairs[pair] != pairs[pair - 1]) {
                    pairs[unique++] = pairs[pair];
                    neighbourTotal[(int) (pairs[pair] >>> PAIR_SHIFT)]++;
                    neighbourTotal[(int) (pairs[pair] & LOW_HALF)]++;
                }
            }
            neighboursByRegion = new int[regionCount][];
            for (int region = 0; region < regionCount; region++) {
                neighboursByRegion[region] = new int[neighbourTotal[region]];
                neighbourTotal[region] = 0;
            }
            for (int pair = 0; pair < unique; pair++) {
                int low = (int) (pairs[pair] >>> PAIR_SHIFT);
                int high = (int) (pairs[pair] & LOW_HALF);
                neighboursByRegion[low][neighbourTotal[low]++] = high;
                neighboursByRegion[high][neighbourTotal[high]++] = low;
            }
            for (int[] neighbours : neighboursByRegion) {
                Arrays.sort(neighbours);
            }
            boolean[][] boundedByRegionRing = new boolean[regionCount][ringCount];
            boolean[] splitsNothing = new boolean[ringCount];
            for (int ring = 0; ring < ringCount; ring++) {
                int twoSided = 0;
                int oneRegion = 0;
                for (int edgeId : isWall[ring] ? edgeIds[ring] : new int[0]) {
                    int leftFace = faceAcross(edgeId, 0);
                    int rightFace = faceAcross(edgeId, 1);
                    if (leftFace >= 0) {
                        boundedByRegionRing[regionByActiveFace[leftFace]][ring] = true;
                    }
                    if (rightFace >= 0) {
                        boundedByRegionRing[regionByActiveFace[rightFace]][ring] = true;
                    }
                    if (leftFace != MeshTopology.NONE && rightFace != MeshTopology.NONE) {
                        twoSided++;
                        oneRegion += regionByActiveFace[leftFace] == regionByActiveFace[rightFace]
                                ? 1 : 0;
                    }
                }
                splitsNothing[ring] = isWall[ring] && twoSided > 0 && oneRegion == twoSided;
            }
            boundingRingsByRegion = new int[regionCount][];
            for (int region = 0; region < regionCount; region++) {
                int bounding = 0;
                for (int ring = 0; ring < ringCount; ring++) {
                    bounding += boundedByRegionRing[region][ring] ? 1 : 0;
                }
                boundingRingsByRegion[region] = new int[bounding];
                int cursor = 0;
                for (int ring = 0; ring < ringCount; ring++) {
                    if (boundedByRegionRing[region][ring]) {
                        boundingRingsByRegion[region][cursor++] = ring;
                    }
                }
            }

            ringLabels = labels;
            ringMarksByEdgeId = masks;
            ringIsWall = isWall;
            ringEdgeCount = edgeCount;
            ringEdgeIds = edgeIds;
            ringVertexIds = vertexIds;
            ringLooseEnds = looseEnds;
            ringJunctions = junctions;
            ringSplitsNothing = splitsNothing;
            ringSeparates = new boolean[ringCount];
            built = true;
            formerFlatnessCreases = flatnessCreases;
            flatnessCreases = null;
            regionWallsChanged = new boolean[regionCount];
            for (int index = 0; index < changed; index++) {
                for (int side = 0; side < 2; side++) {
                    int activeFace = activeFaceOf(mesh.edgeFace(changedEdges[index], side));
                    if (activeFace != MeshTopology.NONE) {
                        regionWallsChanged[regionByActiveFace[activeFace]] = true;
                    }
                }
            }
        }

        /** Classify the pieces on either side of each closed wall. */
        private void measureSides() {
            problems.clear();
            Vector3f position = new Vector3f();
            for (int ring = 0; ring < ringCount; ring++) {
                if (edgeCount[ring] == 0) {
                    problems.add(labels[ring] + " marks no edge of this surface");
                } else if (!isWall[ring]) {
                    mesh.vertexPosition(looseEnds[ring][0], position);
                    problems.add(String.format(Locale.ROOT,
                            "%s is open: %d loose end(s), the first at %.4f,%.4f,%.4f, not all on "
                                    + "another wall; it walls nothing",
                            labels[ring], looseEnds[ring].length, position.x, position.y,
                            position.z));
                } else if (junctions[ring] > 0) {
                    problems.add(labels[ring] + " meets itself at " + junctions[ring]
                            + " vertex(es); it still walls, but is not one simple loop");
                }
            }

            sideByRingRegion = new byte[ringCount][regionCount];
            int[] pieceOf = new int[componentCount];
            double[] pieceArea = new double[componentCount];
            boolean[] adjacent = new boolean[componentCount];
            for (int ring = 0; ring < ringCount; ring++) {
                Arrays.fill(sideByRingRegion[ring], SIDE_NONE);
                if (!isWall[ring] || isBisector[ring]) {
                    continue;
                }
                boolean[] marks = masks[ring];
                for (int component = 0; component < componentCount; component++) {
                    pieceOf[component] = component;
                }
                for (int wall = 0; wall < wallEdges; wall++) {
                    int edgeId = wallEdgeIds[wall];
                    if (edgeId < marks.length && marks[edgeId]
                            || wallLeftComponent[wall] == MeshTopology.NONE
                            || wallRightComponent[wall] == MeshTopology.NONE) {
                        continue;
                    }
                    UnionFind.union(pieceOf, wallRightComponent[wall], wallLeftComponent[wall]);
                }
                Arrays.fill(pieceArea, 0.0);
                Arrays.fill(adjacent, false);
                for (int component = 0; component < componentCount; component++) {
                    pieceOf[component] = UnionFind.find(pieceOf, component);
                    pieceArea[pieceOf[component]] += componentArea[component];
                }
                int sameSideEdges = 0;
                for (int edgeId : edgeIds[ring]) {
                    int leftFace = faceAcross(edgeId, 0);
                    int rightFace = faceAcross(edgeId, 1);
                    for (int activeFace : new int[] { leftFace, rightFace }) {
                        if (activeFace != MeshTopology.NONE) {
                            adjacent[pieceOf[componentByActiveFace[activeFace]]] = true;
                        }
                    }
                    if (leftFace != MeshTopology.NONE && rightFace != MeshTopology.NONE
                            && pieceOf[componentByActiveFace[leftFace]]
                                    == pieceOf[componentByActiveFace[rightFace]]) {
                        sameSideEdges++;
                    }
                }
                int firstSide = MeshTopology.NONE;
                int secondSide = MeshTopology.NONE;
                int pockets = 0;
                for (int component = 0; component < componentCount; component++) {
                    int piece = pieceOf[component];
                    if (!adjacent[piece]) {
                        continue;
                    }
                    adjacent[piece] = false;
                    pockets++;
                    if (firstSide == MeshTopology.NONE || pieceArea[piece] > pieceArea[firstSide]) {
                        secondSide = firstSide;
                        firstSide = piece;
                    } else if (secondSide == MeshTopology.NONE
                            || pieceArea[piece] > pieceArea[secondSide]) {
                        secondSide = piece;
                    }
                }
                pockets = Math.max(0, pockets - 2);
                boolean separates = sameSideEdges == 0 && secondSide != MeshTopology.NONE;
                ringSeparates[ring] = separates;
                if (!separates) {
                    continue;
                }
                if (pockets > 0) {
                    problems.add(labels[ring] + " also walls off " + pockets + " stray pocket(s) "
                            + "beside its loop; their faces lie on neither side");
                }
                int distal = pieceArea[firstSide] <= pieceArea[secondSide] ? firstSide : secondSide;
                int proximal = distal == firstSide ? secondSide : firstSide;
                for (int region = 0; region < regionCount; region++) {
                    int piece = pieceOf[largestComponent[region]];
                    sideByRingRegion[ring][region] = piece == distal ? SIDE_DISTAL
                            : piece == proximal ? SIDE_PROXIMAL : SIDE_NONE;
                }
            }
        }

        /** Report intersecting walls and shared vertices. */
        private void checkContacts() {
            boolean[][] crossed = new boolean[ringCount][ringCount];
            for (int ring = 0; ring < ringCount; ring++) {
                for (int other = 0; ringSeparates[ring] && other < ringCount; other++) {
                    if (other == ring || !isWall[other] || isBisector[other]
                            || ringSeparates[other] && other < ring) {
                        continue;
                    }
                    if (sidesReached(other, ring) == (SIDE_MASK_DISTAL | SIDE_MASK_PROXIMAL)) {
                        problems.add(labels[ring] + " and " + labels[other] + " cross");
                        crossed[ring][other] = true;
                        crossed[other][ring] = true;
                    }
                }
            }
            int[] bisectorEdge = new int[2];
            for (int ring = 0; ring < ringCount; ring++) {
                int stamp = ++vertexEpoch;
                for (int vertexId : isWall[ring] ? vertexIds[ring] : new int[0]) {
                    vertexStamp[vertexId] = stamp;
                }
                for (int other = ring + 1; isWall[ring] && other < ringCount; other++) {
                    if (!isWall[other] || crossed[ring][other]) {
                        continue;
                    }
                    boolean[] marks = ringMarksByEdgeId[ring];
                    boolean[] otherMarks = ringMarksByEdgeId[other];
                    int shared = 0;
                    for (int vertexId : vertexIds[other]) {
                        boolean pinchesNothing = isBisector[ring]
                                && Arrays.binarySearch(looseEnds[ring], vertexId) >= 0
                                || isBisector[other] && Arrays.binarySearch(looseEnds[other], vertexId) >= 0;
                        pinchesNothing |= vertexStamp[vertexId] == stamp
                                && EdgeMarks.markedAt(mesh, vertexId, marks, otherMarks) > 0;
                        boolean[] bisectorMarks = isBisector[ring] ? marks : otherMarks;
                        int bisectorEdges = 0;
                        for (int slot = 0; vertexStamp[vertexId] == stamp && !pinchesNothing
                                && (isBisector[ring] || isBisector[other])
                                && slot < mesh.vertexEdgeCount(vertexId); slot++) {
                            int edgeId = mesh.vertexEdgeAt(vertexId, slot);
                            if (edgeId < bisectorMarks.length && bisectorMarks[edgeId]) {
                                bisectorEdge[Math.min(1, bisectorEdges++)] = edgeId;
                            }
                        }
                        pinchesNothing |= bisectorEdges == 2 && RingAttachment.crossesAt(mesh,
                                vertexId, bisectorEdge[0], bisectorEdge[1],
                                isBisector[ring] ? otherMarks : marks);
                        shared += vertexStamp[vertexId] == stamp && !pinchesNothing ? 1 : 0;
                    }
                    if (shared > 0) {
                        problems.add(labels[ring] + " and " + labels[other]
                                + " touch or cross at " + shared + " vertex(es); slivers between "
                                + "them are regions of their own");
                    }
                }
            }
        }
    }

    /**
     * Read an edge side in active face order.
     * @param edgeId mesh edge
     * @param side incident side
     * @return active face or NONE
     */
    private int faceAcross(int edgeId, int side) {
        return activeFaceOf(mesh.edgeFace(edgeId, side));
    }

    /**
     * Allocate a table of unassigned mesh IDs.
     * @param size entry count
     * @return table filled with NONE
     */
    private static int[] emptyIds(int size) {
        int[] ids = new int[size];
        Arrays.fill(ids, MeshTopology.NONE);
        return ids;
    }

    /**
     * Spread component IDs or distances from the seeded frontier across open slots.
     * @param values face labels
     * @param tail number of seeds
     * @param unseen unvisited label
     * @param step increment per crossing
     * @return number of faces reached
     */
    private int flood(int[] values, int tail, int unseen, int step) {
        for (int head = 0; head < tail; head++) {
            int face = frontier[head];
            int next = values[face] + step;
            for (int slot = firstSlot(face), end = firstSlot(face + 1); slot < end; slot++) {
                int neighbour = slotNeighbour[slot];
                if (neighbour >= 0 && values[neighbour] == unseen) {
                    values[neighbour] = next;
                    frontier[tail++] = neighbour;
                }
            }
        }
        return tail;
    }

    /**
     * The sides of a separating ring another ring's own edges reach; edges the two share do not
     * count, so a ring that only touches reaches one side.
     *
     * @param ring    ring whose edges are walked
     * @param sidesOf separating ring whose sides are asked
     * @return {@link #SIDE_MASK_DISTAL} and {@link #SIDE_MASK_PROXIMAL} or-ed, 0 for neither
     */
    public int sidesReached(int ring, int sidesOf) {
        boolean[] cutting = ringMarksByEdgeId[sidesOf];
        int reached = 0;
        for (int edgeId : ringEdgeIds[ring]) {
            if (edgeId < cutting.length && cutting[edgeId]) {
                continue;
            }
            int activeFace = activeFaceOf(mesh.edgeFace(edgeId, 0));
            if (activeFace == MeshTopology.NONE) {
                continue;
            }
            byte side = sideByRingRegion[sidesOf][regionByActiveFace[activeFace]];
            reached |= side == SIDE_DISTAL ? SIDE_MASK_DISTAL
                    : side == SIDE_PROXIMAL ? SIDE_MASK_PROXIMAL : 0;
        }
        return reached;
    }

    /**
     * Move to the rings as they stand: re-flood what changed rings bound, then measure flatness,
     * recolour, note rings splitting nothing and count slivers.
     *
     * @param labels           one label per ring
     * @param masks            one edge-id-indexed mask per ring, parallel to {@code labels}
     * @param creases          creases of {@link #mesh} flatness is measured on
     * @param cycle            the palette cycle whose entries {@link #colouring} hands out
     * @return this, rebuilt
     */
    public RingRegions rebuild(String[] labels, boolean[][] masks, SurfaceCreases creases,
            Color[] cycle) {
        update(labels, masks);
        measureFlatness(creases);
        colouring.colour(neighboursByRegion, regionFaceCount, formerRegionByRegion, regionKeptFaces,
                cycle);
        Map<String, String> notes = new TreeMap<>();
        for (int ring = 0; ring < ringLabels.length; ring++) {
            if (ringSplitsNothing[ring]) {
                notes.put(ringLabels[ring], SPLITS_NOTHING_NOTE);
            }
        }
        noteByRingLabel = notes;
        slivers = 0;
        for (int region = 0; region < regionCount; region++) {
            slivers += isSliver(region) ? 1 : 0;
        }
        return this;
    }

    /**
     * The rings no shown region borders, which are left undrawn while their regions are hidden.
     *
     * @param hiddenByActiveFace hidden faces by dense face index; a mask of another length hides none
     * @return labels of the rings every region they bound is hidden from
     */
    public Set<String> hiddenRingLabels(boolean[] hiddenByActiveFace) {
        boolean hiding = hiddenByActiveFace.length == regionByActiveFace.length;
        boolean[] regionShown = new boolean[regionCount];
        for (int activeFace = 0; activeFace < regionByActiveFace.length; activeFace++) {
            regionShown[regionByActiveFace[activeFace]] |= !hiding || !hiddenByActiveFace[activeFace];
        }
        boolean[] ringShown = new boolean[ringLabels.length];
        for (int region = 0; region < regionCount; region++) {
            for (int ring : boundingRingsByRegion[region]) {
                ringShown[ring] |= regionShown[region];
            }
        }
        Set<String> hidden = new TreeSet<>();
        for (int ring = 0; ring < ringShown.length; ring++) {
            if (!ringShown[ring]) {
                hidden.add(ringLabels[ring]);
            }
        }
        return hidden;
    }

    /**
     * Whether a region is a sliver: fewer than {@link #SLIVER_FACES} faces, which near-parallel
     * or touching rings pinch off.
     *
     * @param region region index
     * @return true for a sliver
     */
    public boolean isSliver(int region) {
        return regionFaceCount[region] < SLIVER_FACES;
    }

    /**
     * The face whose centroid lies nearest a point, the region a surface point names.
     *
     * @param point point
     * @return dense index of the nearest face, or {@link MeshTopology#NONE} on an empty surface
     */
    public int nearestActiveFace(Vector3f point) {
        int faceCount = faceCentroid.size();
        int tasks = (faceCount + FACES_PER_TASK - 1) / FACES_PER_TASK;
        int[] nearestOfTask = new int[tasks];
        double[] distanceOfTask = new double[tasks];
        Platforms.get().parallel(IntStream.range(0, tasks)).forEach(task -> {
            nearestOfTask[task] = faceCentroid.nearest(point, task * FACES_PER_TASK,
                    Math.min(faceCount, (task + 1) * FACES_PER_TASK));
            distanceOfTask[task] = faceCentroid.distanceSquared(nearestOfTask[task], point);
        });
        int nearest = MeshTopology.NONE;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int task = 0; task < tasks; task++) {
            if (distanceOfTask[task] < nearestDistance) {
                nearestDistance = distanceOfTask[task];
                nearest = nearestOfTask[task];
            }
        }
        return nearest;
    }

    /**
     * The regions a selection query names, the union of its {@code ;}-separated terms:
     * {@code region N} and {@code point x,y,z} (the region holding the nearest face).
     *
     * @param query selection query; blank selects nothing
     * @throws IllegalArgumentException on an unknown term or a region out of range
     * @return one flag per region
     */
    public boolean[] select(String query) {
        boolean[] selected = new boolean[regionCount];
        if (query == null || query.isBlank()) {
            return selected;
        }
        for (String rawTerm : query.split(TERM_SEPARATOR)) {
            String term = rawTerm.strip();
            if (term.isEmpty()) {
                continue;
            }
            int space = term.indexOf(' ');
            String verb = space < 0 ? term : term.substring(0, space);
            String argument = space < 0 ? "" : term.substring(space + 1).strip();
            if (REGION_TERM.equals(verb)) {
                int region = Integer.parseInt(argument);
                if (region < 0 || region >= regionCount) {
                    throw new IllegalArgumentException("ring_regions: region " + region
                            + " is out of range; the rings make " + regionCount);
                }
                selected[region] = true;
            } else if (POINT_TERM.equals(verb)) {
                String[] coordinates = argument.split(LABEL_SEPARATORS);
                if (coordinates.length != 2 + 1) {
                    throw new IllegalArgumentException("ring_regions: point takes x,y,z, not "
                            + argument);
                }
                Vector3f coords = new Vector3f(Float.parseFloat(coordinates[0]),
                        Float.parseFloat(coordinates[1]), Float.parseFloat(coordinates[2]));
                int activeFace = nearestActiveFace(coords);
                if (activeFace != MeshTopology.NONE) {
                    selected[regionByActiveFace[activeFace]] = true;
                }
            } else {
                throw new IllegalArgumentException("ring_regions: unknown selection term '"
                        + term + "'; use region N or point x,y,z");
            }
        }
        return selected;
    }

    /**
     * Per-face form of a region selection, the mask a face-domain selection input takes.
     *
     * @param selectedRegions one flag per region
     * @return one flag per dense face index
     */
    public boolean[] selectionByActiveFace(boolean[] selectedRegions) {
        boolean[] selection = new boolean[regionByActiveFace.length];
        for (int activeFace = 0; activeFace < selection.length; activeFace++) {
            selection[activeFace] = selectedRegions[regionByActiveFace[activeFace]];
        }
        return selection;
    }

    /**
     * Region of a face given by sparse id.
     *
     * @param faceId face handle
     * @return the region, or {@link MeshTopology#NONE} for a face not on the surface
     */
    public int regionOfFace(int faceId) {
        int activeFace = activeFaceOf(faceId);
        return activeFace == MeshTopology.NONE ? MeshTopology.NONE
                : regionByActiveFace[activeFace];
    }

    /**
     * One region's bounding rings with the side it lies on, e.g.
     * {@code ring_06 (distal), ring_15 (proximal)}.
     *
     * @param region region index
     * @return the rings, comma-separated, or {@code none} for a region no ring bounds
     */
    public String boundingRingText(int region) {
        if (boundingRingsByRegion[region].length == 0) {
            return "none";
        }
        StringBuilder text = new StringBuilder();
        for (int ring : boundingRingsByRegion[region]) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(ringLabels[ring]);
            byte side = sideByRingRegion[ring][region];
            text.append(side == SIDE_NONE ? " (both sides)" : " (" + SIDE_NAMES[side] + ")");
        }
        return text.toString();
    }

    /**
     * Fills {@link #ringJoinPoint} and {@link #ringJoinPathLength} after a {@link #build} or
     * {@link #update}: for each ring that splits nothing, the connection's shortest path round it,
     * every walling ring a wall.
     *
     * @param connection face graph of {@link #mesh}, whose walls and path this replaces
     * @throws IllegalArgumentException when the connection runs over another mesh
     */
    public void measureJoins(SurfaceConnection connection) {
        if (connection.mesh != mesh) {
            throw new IllegalArgumentException("the connection runs over another mesh than the regions");
        }
        int ringCount = ringLabels.length;
        ringJoinPoint = new float[TRIANGLE_CORNERS * ringCount];
        Arrays.fill(ringJoinPoint, Float.NaN);
        ringJoinPathLength = new double[ringCount];
        boolean[] walls = new boolean[RingBundle.edgeIdCeiling(mesh)];
        for (int ring = 0; ring < ringCount; ring++) {
            for (int edgeId : ringIsWall[ring] ? ringEdgeIds[ring] : new int[0]) {
                walls[edgeId] = true;
            }
        }
        connection.wallByEdgeId = walls;
        for (int ring = 0; ring < ringCount; ring++) {
            int[] sides = { MeshTopology.NONE, MeshTopology.NONE };
            for (int edgeId : ringSplitsNothing[ring] ? ringEdgeIds[ring] : new int[0]) {
                int left = activeFaceOf(mesh.edgeFace(edgeId, 0));
                int right = activeFaceOf(mesh.edgeFace(edgeId, 1));
                if (sides[0] == MeshTopology.NONE && left != MeshTopology.NONE
                        && right != MeshTopology.NONE) {
                    sides[0] = left;
                    sides[1] = right;
                }
            }
            if (sides[0] == MeshTopology.NONE || !connection.findPath(sides[0], sides[1])) {
                continue;
            }
            int middle = connection.pathPolyline.size() / 2;
            for (int axis = 0; axis < TRIANGLE_CORNERS; axis++) {
                ringJoinPoint[TRIANGLE_CORNERS * ring + axis] = connection.pathPolyline.get(middle,
                        axis);
            }
            ringJoinPathLength[ring] = connection.pathLength;
        }
    }

    /**
     * Fills the per-region flatness arrays from the surface's creases, after every {@link #build}
     * or {@link #update}; only regions whose faces or walls changed since the last measure are
     * re-measured.
     *
     * @param creases creases measured on {@link #mesh}
     * @throws IllegalArgumentException when the creases lie on another mesh
     */
    public void measureFlatness(SurfaceCreases creases) {
        if (creases.sourceMesh != mesh) {
            throw new IllegalArgumentException("ring_regions: the creases lie on another mesh");
        }
        int faceCount = regionByActiveFace.length;
        if (faceCurvatureCreases != creases) {
            faceCurvature = new float[faceCount];
            faceInCrease = new boolean[faceCount];
            Platforms.get().parallel(IntStream.range(0, faceCount)).forEach(activeFace -> {
                int faceId = mesh.faceIdAt(activeFace);
                int corners = mesh.faceVertexCount(faceId);
                float strength = 0f;
                float curvature = 0f;
                for (int slot = 0; slot < corners; slot++) {
                    int vertexId = mesh.faceVertexAt(faceId, slot);
                    strength += creases.valleyStrength[vertexId];
                    curvature += creases.valleyCurvature[vertexId];
                }
                faceCurvature[activeFace] = curvature / corners;
                faceInCrease[activeFace] = strength / corners >= SurfaceCreases.CREASE_STRENGTH;
            });
            faceCurvatureCreases = creases;
        }
        boolean reusing = formerFlatnessCreases == creases;
        boolean[] measured = new boolean[regionCount];
        for (int region = 0; region < regionCount; region++) {
            measured[region] = !reusing || !regionKeptFaces[region] || regionWallsChanged[region];
        }
        if (ringSteps.length != faceCount) {
            ringSteps = new int[faceCount];
            faceInterior = new boolean[faceCount];
        }
        Arrays.fill(ringSteps, Integer.MAX_VALUE);
        int tail = 0;
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            if (!measured[regionByActiveFace[activeFace]]) {
                continue;
            }
            for (int slot = firstSlot(activeFace); slot < firstSlot(activeFace + 1); slot++) {
                if (slotNeighbour[slot] == WALL_SLOT) {
                    ringSteps[activeFace] = 0;
                    frontier[tail++] = activeFace;
                    break;
                }
            }
        }
        flood(ringSteps, tail, Integer.MAX_VALUE, 1);
        int[] regionDepth = new int[regionCount];
        int[] deepestFace = emptyIds(regionCount);
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int region = regionByActiveFace[activeFace];
            if (ringSteps[activeFace] != Integer.MAX_VALUE) {
                if (deepestFace[region] == MeshTopology.NONE || ringSteps[activeFace] > regionDepth[region]
                        || ringSteps[deepestFace[region]] == Integer.MAX_VALUE) {
                    deepestFace[region] = activeFace;
                }
                regionDepth[region] = Math.max(regionDepth[region], ringSteps[activeFace]);
            } else if (deepestFace[region] == MeshTopology.NONE) {
                deepestFace[region] = activeFace;
            }
        }
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            faceInterior[activeFace] = ringSteps[activeFace] > Math.max(NEAR_RING_FACE_STEPS,
                    NEAR_RING_DEPTH_SHARE * regionDepth[regionByActiveFace[activeFace]]);
            ringSteps[activeFace] = faceInCrease[activeFace] ? (faceInterior[activeFace] ? 1 : 0)
                    : MeshTopology.NONE;
        }
        double[] creaseArea = new double[regionCount];
        double[] interiorArea = new double[regionCount];
        double[][] largestArea = new double[2][regionCount];
        int[][] largestFace = { emptyIds(regionCount), emptyIds(regionCount) };
        int[] peakFace = emptyIds(regionCount);
        for (int seed = 0; seed < faceCount; seed++) {
            int region = regionByActiveFace[seed];
            if (!measured[region]) {
                continue;
            }
            if (peakFace[region] == MeshTopology.NONE
                    || faceCurvature[seed] > faceCurvature[peakFace[region]]) {
                peakFace[region] = seed;
            }
            int band = ringSteps[seed];
            if (band < 0) {
                continue;
            }
            ringSteps[seed] = MeshTopology.NONE;
            frontier[0] = seed;
            int reached = flood(ringSteps, 1, band, 0);
            double area = 0.0;
            int steepest = seed;
            for (int head = 0; head < reached; head++) {
                int activeFace = frontier[head];
                area += faceArea[activeFace];
                steepest = faceCurvature[activeFace] > faceCurvature[steepest] ? activeFace
                        : steepest;
            }
            creaseArea[region] += area;
            if (band == 1) {
                interiorArea[region] += area;
            }
            if (area > largestArea[band][region]) {
                largestArea[band][region] = area;
                largestFace[band][region] = steepest;
            }
        }
        double[] formerCreaseShare = regionCreaseShare;
        double[] formerInteriorCreaseShare = regionInteriorCreaseShare;
        double[] formerPeakCurvature = regionPeakCurvature;
        float[] formerCreasePoint = regionCreasePoint;
        boolean[] formerCreaseInterior = regionCreaseInterior;
        float[] formerLabelPoint = regionLabelPoint;
        regionLabelPoint = new float[TRIANGLE_CORNERS * regionCount];
        regionCreaseShare = new double[regionCount];
        regionInteriorCreaseShare = new double[regionCount];
        regionPeakCurvature = new double[regionCount];
        regionCreasePoint = new float[TRIANGLE_CORNERS * regionCount];
        regionCreaseInterior = new boolean[regionCount];
        PackedPoints labelPoints = PackedPoints.view(regionLabelPoint, 0, TRIANGLE_CORNERS);
        PackedPoints creasePoints = PackedPoints.view(regionCreasePoint, 0, TRIANGLE_CORNERS);
        for (int region = 0; region < regionCount; region++) {
            if (!measured[region]) {
                int former = formerRegionByRegion[region];
                regionCreaseShare[region] = formerCreaseShare[former];
                regionInteriorCreaseShare[region] = formerInteriorCreaseShare[former];
                regionPeakCurvature[region] = formerPeakCurvature[former];
                regionCreaseInterior[region] = formerCreaseInterior[former];
                System.arraycopy(formerCreasePoint, TRIANGLE_CORNERS * former, regionCreasePoint,
                        TRIANGLE_CORNERS * region, TRIANGLE_CORNERS);
                System.arraycopy(formerLabelPoint, TRIANGLE_CORNERS * former, regionLabelPoint,
                        TRIANGLE_CORNERS * region, TRIANGLE_CORNERS);
                continue;
            }
            labelPoints.set(region, mesh.faceCentroid(mesh.faceIdAt(deepestFace[region])));
            double area = regionArea[region];
            regionCreaseShare[region] = area > 0.0 ? creaseArea[region] / area : 0.0;
            regionInteriorCreaseShare[region] = area > 0.0 ? interiorArea[region] / area : 0.0;
            boolean joint = regionInteriorCreaseShare[region] >= INTERIOR_JOINT_SHARE;
            int pointFace = joint ? largestFace[1][region]
                    : largestFace[0][region] != MeshTopology.NONE ? largestFace[0][region]
                            : largestFace[1][region] != MeshTopology.NONE
                                    ? largestFace[1][region] : peakFace[region];
            if (pointFace == MeshTopology.NONE) {
                continue;
            }
            regionPeakCurvature[region] = faceCurvature[peakFace[region]];
            regionCreaseInterior[region] = faceInterior[pointFace];
            creasePoints.set(region, mesh.faceCentroid(mesh.faceIdAt(pointFace)));
        }
        flatnessCreases = creases;
    }

    /**
     * The report a reader checks: the region count, one line per region with its face count, area
     * share and bounding rings, then one line per problem.
     *
     * @return the report lines
     */
    public List<String> reportLines() {
        List<String> lines = new ArrayList<>();
        int walls = 0;
        for (boolean wall : ringIsWall) {
            walls += wall ? 1 : 0;
        }
        lines.add(regionCount + " region(s) from " + walls + " closed ring(s) of "
                + ringLabels.length);
        double total = 0;
        for (double area : regionArea) {
            total += area;
        }
        for (int region = 0; region < regionCount; region++) {
            lines.add(String.format(Locale.ROOT, "region %d: %d faces, %.1f%% of the area, "
                    + "bounded by %s", region, regionFaceCount[region],
                    total <= 0 ? 0 : 100.0 * regionArea[region] / total,
                    boundingRingText(region)));
        }
        for (String problem : problems) {
            lines.add("problem: " + problem);
        }
        return lines;
    }

    private int activeFaceOf(int faceId) {
        if (packedTriangles) {
            return faceId >= 0 && faceId < mesh.faceCount() ? faceId : MeshTopology.NONE;
        }
        return faceId < 0 || faceId >= activeFaceByFaceId.length ? MeshTopology.NONE
                : activeFaceByFaceId[faceId];
    }

    /**
     * Locate a face in the flattened neighbour array.
     * @param activeFace dense face index or the end of the face range
     * @return start of its neighbours in face winding order
     */
    private int firstSlot(int activeFace) {
        return packedTriangles ? 3 * activeFace : slotStart[activeFace];
    }

    /**
     * The regions a bundle's labels resolve against: the ring regions it holds for its own mesh,
     * else those its edge marks cut.
     *
     * @param bundle bundle carrying labels
     * @return the regions of the bundle's mesh
     */
    public static RingRegions regionsOf(GeometryBundle bundle) {
        return bundle.slots().get(RingRegions.SLOT) instanceof RingRegions held
                && held.mesh == bundle.mesh() ? held : RingRegions.ofBundle(bundle, "");
    }

    /**
     * Find the region selected by a saved point.
     *
     * @param point selector in mesh coordinates
     * @return region index or -1 on an empty mesh
     */
    public int regionAt(Vector3f point) {
        int face = nearestActiveFace(point);
        return face == MeshTopology.NONE ? MeshTopology.NONE : regionByActiveFace[face];
    }

    /**
     * Resolve named surface points using the same centroid rule as ring selection.
     *
     * @param pointsByLabel editable selectors, null for a direct face assignment
     * @return the last label selecting each region, or -1
     */
    public int[] labelsFromPoints(List<PackedPoints> pointsByLabel) {
        int[] labelOf = new int[regionCount];
        Arrays.fill(labelOf, MeshTopology.NONE);
        for (int label = 0; label < pointsByLabel.size(); label++) {
            PackedPoints points = pointsByLabel.get(label);
            for (int point = 0; points != null && point < points.size(); point++) {
                int region = regionAt(points.at(point));
                if (region != MeshTopology.NONE) {
                    labelOf[region] = label;
                }
            }
        }
        return labelOf;
    }

    /**
     * Collect adjacent labels from the existing region graph.
     *
     * @param labelOf label per region
     * @param count number of labels
     * @return sorted neighbours of each label
     */
    public int[][] labelNeighbours(int[] labelOf, int count) {
        List<TreeSet<Integer>> touching = new ArrayList<>();
        for (int label = 0; label < count; label++) {
            touching.add(new TreeSet<>());
        }
        for (int region = 0; region < regionCount; region++) {
            int label = labelOf[region];
            if (label == MeshTopology.NONE) {
                continue;
            }
            for (int neighbour : neighboursByRegion[region]) {
                if (labelOf[neighbour] != MeshTopology.NONE && labelOf[neighbour] != label) {
                    touching.get(label).add(labelOf[neighbour]);
                }
            }
        }
        int[][] neighbours = new int[count][];
        for (int label = 0; label < count; label++) {
            neighbours[label] = touching.get(label).stream().mapToInt(Integer::intValue).toArray();
        }
        return neighbours;
    }
}
