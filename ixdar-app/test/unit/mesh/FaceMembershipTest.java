package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.io.LabelExport;
import ixdar.geometry.mesh.data.io.MeshExport;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.nodegraph.nodes.geometry.DeleteGeometryNode;
import ixdar.nodegraph.nodes.geometry.SeparateGeometryNode;
import ixdar.nodegraph.api.Domain;
import ixdar.nodegraph.api.MapNodeContext;
import ixdar.nodegraph.field.BoolField;
import ixdar.nodegraph.nodes.data.LabelRegionNode;
import ixdar.nodegraph.nodes.data.InputLabelNode;
import ixdar.nodegraph.nodes.data.SetMaterialNode;
import ixdar.nodegraph.nodes.data.LabelGeometryNode;
import ixdar.nodegraph.nodes.geometry.MeshBooleanNode;
import ixdar.nodegraph.nodes.modifier.InstanceOnPointsNode;
import ixdar.nodegraph.nodes.modifier.RealizeInstancesNode;
import ixdar.nodegraph.nodes.primitives.CubeMeshNode;
import ixdar.nodegraph.nodes.primitives.CylinderMeshNode;

/**
 * Face labels held as bits per face: the seam between two labels on one surface, the
 * {@code input_label} domains, the export's nested-label rule, and the carry through a boolean and
 * through instancing, on the capped cylinder of {@link RingRegionsTest} and the primitive nodes.
 */
class FaceMembershipTest {

    private static final String FOOT = "foot";

    private static final String LEG = "leg";

    private static final String GLASS = "glass";

    private static final String QUARRY = "quarry";

    private static final String LEAD = "lead";

    private static final String BLOCK = "block";

    private static final String POST = "post";

    private static final String TOP = "top";

    private static final int SEGMENTS = RingRegionsTest.SEGMENTS_AROUND;

    private static final int CUBE_FACES = 6;

    private static final int CUBE_CORNERS = 8;

    private static final int TOP_FACE = 1;

    private static final float CUBE_HALF = 0.5f;

    private static final float POST_RADIUS = 0.25f;

    private static final float POST_HEIGHT = 2f;

    private static final float EPSILON = 1e-4f;

    @Test
    void defaultFaceSelectionDeletesOnlyThePickedFaceAndCarriesLabels() {
        GeometryBundle base = cube();
        MeshLabels labels = MeshLabels.editable(base);
        labels.putActiveFaces(TOP, base.mesh(), firstFaces(base.mesh(), 1));
        labels.putEveryFace(GLASS);
        GeometryBundle marked = base.withSlot(MeshLabels.SLOT, labels);
        BoolField pick = new BoolField(inputLabel(marked, TOP, null));
        assertEquals(CUBE_FACES, pick.length());
        MapNodeContext delete = new MapNodeContext(new DeleteGeometryNode());
        delete.with(DeleteGeometryNode.DOMAIN, Domain.FACE.name());
        delete.with(DeleteGeometryNode.GEOMETRY, marked).with(DeleteGeometryNode.SELECTION, pick);
        GeometryBundle kept = delete.eval().output(DeleteGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
        assertEquals(CUBE_CORNERS, kept.mesh().vertexCount(), "each corner still belongs to a surviving face");
        assertEquals(CUBE_FACES - 1, kept.mesh().faceCount());
        assertArrayEquals(new boolean[CUBE_FACES - 1], inputLabel(kept, TOP, Domain.FACE.name()));
        assertArrayEquals(firstFaces(kept.mesh(), CUBE_FACES - 1), inputLabel(kept, GLASS, Domain.FACE.name()));
        MapNodeContext split = new MapNodeContext(new SeparateGeometryNode())
                .with(SeparateGeometryNode.GEOMETRY, marked)
                .with(SeparateGeometryNode.SELECTION, pick)
                .eval();
        GeometryBundle selected = split.output(SeparateGeometryNode.SELECTED, GeometryBundle.class);
        assertEquals(kept.mesh().faceCount(), split.output(SeparateGeometryNode.INVERTED, GeometryBundle.class).mesh().faceCount());
        assertArrayEquals(new boolean[] {true}, inputLabel(selected, TOP, Domain.FACE.name()));
    }

    @Test
    void editableLabelsSelectShadeAndExportThroughTheSamePackedSet() {
        GeometryBundle base = cube();
        MapNodeContext add = new MapNodeContext(new LabelRegionNode());
        GeometryBundle labelled = add
                .with(LabelRegionNode.GEOMETRY, base)
                .with(LabelRegionNode.LABEL, GLASS)
                .with(LabelRegionNode.POINTS, "0,0,0.5").eval().output(LabelRegionNode.GEOMETRY_OUT, GeometryBundle.class);
        assertNull(MeshLabels.of(base));
        boolean[] all = new boolean[CUBE_FACES];
        Arrays.fill(all, true);
        assertArrayEquals(all, inputLabel(labelled, GLASS, Domain.FACE.name()));
        boolean[] points = new boolean[CUBE_CORNERS];
        Arrays.fill(points, true);
        assertArrayEquals(points, inputLabel(labelled, GLASS, Domain.POINT.name()));
        GeometryBundle shaded = new MapNodeContext(new SetMaterialNode())
                .with(SetMaterialNode.GEOMETRY, labelled)
                .with(SetMaterialNode.LABEL, GLASS)
                .eval().output(SetMaterialNode.GEOMETRY_OUT, GeometryBundle.class);
        assertArrayEquals(new int[CUBE_FACES], MaterialSet.materialOfActiveFace(shaded));
        GeometryBundle both = labelled(labelled, GLASS);
        assertEquals(List.of(GLASS), MeshLabels.of(both).names);
        assertArrayEquals(new String[] {GLASS}, export(both).names);
        assertArrayEquals(new String[] {GLASS}, export(labelled).names);
    }

    @Test
    void seamVerticesBelongToBothSidesWhileEachFaceKeepsOneLabel() {
        MeshTopology cylinder = RingRegionsTest.cappedCylinder();
        boolean[] foot = firstFaces(cylinder, 2 * SEGMENTS);
        boolean[] leg = new boolean[foot.length];
        for (int activeFace = 0; activeFace < foot.length; activeFace++) {
            leg[activeFace] = !foot[activeFace];
        }
        MeshLabels labels = new MeshLabels(cylinder.faceIdBound());
        labels.putActiveFaces(FOOT, cylinder, foot);
        labels.putActiveFaces(LEG, cylinder, leg);
        GeometryBundle bundle = GeometryBundle.ofMesh(cylinder).withSlot(MeshLabels.SLOT, labels);
        assertEquals(List.of(FOOT, LEG), carriedLabels(bundle).names);

        assertArrayEquals(foot, inputLabel(bundle, FOOT, Domain.FACE.name()), "the face domain is the label itself");
        boolean[] footVertices = inputLabel(bundle, FOOT, Domain.POINT.name());
        boolean[] legVertices = inputLabel(bundle, LEG, Domain.POINT.name());
        int both = 0;
        for (int activeVertex = 0; activeVertex < cylinder.vertexCount(); activeVertex++) {
            assertTrue(footVertices[activeVertex] || legVertices[activeVertex], "every vertex has a side");
            both += footVertices[activeVertex] && legVertices[activeVertex] ? 1 : 0;
        }
        assertEquals(2 * SEGMENTS, both,
                "the vertex row between the two bands is in both, and so is the bottom rim the leg's cap fan touches");

        LabelExport exported = export(bundle);
        assertArrayEquals(new String[] { FOOT, LEG }, exported.names);
        assertArrayEquals(new int[] { 2 * SEGMENTS, foot.length - 2 * SEGMENTS }, trianglesByLabel(exported),
                "one primitive per label, each triangle in its own face's");
    }

    @Test
    void aLabelNestedInAnotherWinsItsFacesAndOneNameIsOneSet() {
        GeometryBundle glass = labelled(cube(), GLASS);
        MeshTopology mesh = glass.mesh();
        MeshLabels labels = MeshLabels.editable(glass);
        labels.putActiveFaces(QUARRY, mesh, firstFaces(mesh, 2));
        labels.putActiveFaces(LEAD, mesh, new boolean[] { false, false, true, true, false, false });

        LabelExport exported = export(glass.withSlot(MeshLabels.SLOT, labels));

        assertArrayEquals(new String[] { GLASS, LEAD, QUARRY }, exported.names);
        assertArrayEquals(new int[] { 2 * 2, 2 * 2, 2 * 2 }, trianglesByLabel(exported),
                "the quarries and the came take their quads out of the glass around them");
        assertTrue(MeshLabels.editable(glass).names.equals(List.of(GLASS)), "the upstream labels are untouched");
    }

    @Test
    void aBooleanUnionKeepsEachOperandsLabelOnTheFacesItGave() {
        GeometryBundle post = labelled(new MapNodeContext(new CylinderMeshNode())
                .with(CylinderMeshNode.RADIUS, POST_RADIUS)
                .with(CylinderMeshNode.HEIGHT, POST_HEIGHT)
                .eval().output(CylinderMeshNode.MESH, GeometryBundle.class), POST);

        GeometryBundle out = new MapNodeContext(new MeshBooleanNode())
                .with(MeshBooleanNode.OPERATION, MeshBooleanNode.UNION)
                .with(MeshBooleanNode.MESH_A, labelled(cube(), BLOCK))
                .with(MeshBooleanNode.MESH_B, post)
                .eval().output(MeshBooleanNode.GEOMETRY, GeometryBundle.class);

        MeshTopology mesh = out.mesh();
        MeshLabels labels = carriedLabels(out);
        boolean[] blockFaces = labels.activeFaceMask(labels.indexOf(BLOCK), mesh);
        boolean[] postFaces = labels.activeFaceMask(labels.indexOf(POST), mesh);
        for (int activeFace = 0; activeFace < mesh.faceCount(); activeFace++) {
            assertTrue(blockFaces[activeFace] ^ postFaces[activeFace], "each face came from one operand");
            boolean onBlock = blockFaces[activeFace];
            assertTrue(SlotCarryTest.everyCorner(mesh, activeFace, at -> onBlock
                    ? Math.max(Math.abs(at.x), Math.max(Math.abs(at.y), Math.abs(at.z))) > CUBE_HALF - EPSILON
                    : at.x * at.x + at.z * at.z < POST_RADIUS * POST_RADIUS + EPSILON),
                    "a block face lies on the cube's surface, a post face within the post's radius");
        }
        LabelExport exported = export(out);
        assertArrayEquals(new String[] { BLOCK, POST }, exported.names);
        assertTrue(Arrays.stream(trianglesByLabel(exported)).allMatch(triangles -> triangles > 0),
                "both operands gave faces");
    }

    @Test
    void instancesCarryTheLabelsOfTheFacesTheyCopy() {
        GeometryBundle points = cube();
        GeometryBundle instance = cube();
        MeshLabels instanceLabels = new MeshLabels(instance.mesh().faceIdBound());
        boolean[] top = new boolean[CUBE_FACES];
        top[TOP_FACE] = true;
        instanceLabels.putActiveFaces(TOP, instance.mesh(), top);

        GeometryBundle placed = new MapNodeContext(new InstanceOnPointsNode())
                .with(InstanceOnPointsNode.POINTS, points)
                .with(InstanceOnPointsNode.INSTANCE, instance.withSlot(MeshLabels.SLOT, instanceLabels))
                .eval().output(InstanceOnPointsNode.INSTANCES, GeometryBundle.class);
        GeometryBundle realized = new MapNodeContext(new RealizeInstancesNode())
                .with(RealizeInstancesNode.GEOMETRY, placed)
                .eval().output(RealizeInstancesNode.MESH, GeometryBundle.class);

        boolean[] expected = new boolean[CUBE_CORNERS * CUBE_FACES];
        for (int copy = 0; copy < CUBE_CORNERS; copy++) {
            System.arraycopy(top, 0, expected, copy * CUBE_FACES, CUBE_FACES);
        }
        MeshLabels labels = carriedLabels(realized);
        assertEquals(List.of(TOP), labels.names);
        assertArrayEquals(expected, labels.activeFaceMask(0, realized.mesh()), "the same face of every copy");
        assertNull(MeshLabels.of(points), "the points' own bundle is not written");
    }

    @Test
    void labelsOfAnotherMeshReadAsNoLabel() {
        GeometryBundle cube = cube();
        MeshLabels stale = new MeshLabels(CUBE_FACES + 1);
        stale.putEveryFace(GLASS);

        assertFalse(stale.fits(cube.mesh()));
        assertArrayEquals(new boolean[CUBE_FACES], inputLabel(cube.withSlot(MeshLabels.SLOT, stale), GLASS,
                Domain.FACE.name()), "input_label reads stale labels as unset");
        assertFalse(MeshLabels.editable(cube.withSlot(MeshLabels.SLOT, stale)).names.contains(GLASS),
                "a node adding a label starts over rather than extend another mesh's labels");
    }

    /**
     * The first faces of a mesh, in active order.
     *
     * @param mesh  mesh whose faces are picked
     * @param count how many to pick
     * @return a selection by active face
     */
    static boolean[] firstFaces(MeshTopology mesh, int count) {
        boolean[] picked = new boolean[mesh.faceCount()];
        for (int activeFace = 0; activeFace < count; activeFace++) {
            picked[activeFace] = true;
        }
        return picked;
    }

    /**
     * The face labels a node's output carries, checked to fit its mesh.
     *
     * @param out the node's output
     * @return its labels
     */
    private static MeshLabels carriedLabels(GeometryBundle out) {
        MeshLabels labels = MeshLabels.of(out);
        assertNotNull(labels, "the labels survive the node");
        assertTrue(labels.fits(out.mesh()), "and describe its mesh");
        return labels;
    }

    /**
     * Run {@code input_label} over a bundle.
     *
     * @param bundle labelled geometry
     * @param label    label to read
     * @param domain {@code POINT} or {@code FACE}
     * @return the selection, by active element
     */
    private static boolean[] inputLabel(GeometryBundle bundle, String label, String domain) {
        MapNodeContext read = new MapNodeContext(new InputLabelNode())
                .with(InputLabelNode.GEOMETRY, bundle)
                .with(InputLabelNode.LABEL, label);
        if (domain != null) {
            read.with(InputLabelNode.DOMAIN, domain);
        }
        return read.eval().output(InputLabelNode.SELECTION, BoolField.class).data();
    }

    /**
     * Build a bundle's export and the labels resolved onto it.
     *
     * @param bundle geometry to export
     * @return the export's labels
     */
    private static LabelExport export(GeometryBundle bundle) {
        MeshExport export = new MeshExport(bundle);
        export.build();
        return export.labels;
    }

    /**
     * Triangles each label's primitives hold.
     *
     * @param labels resolved labels
     * @return triangle count by label
     */
    private static int[] trianglesByLabel(LabelExport labels) {
        int[] triangles = new int[labels.names.length];
        for (int primitive = 0; primitive < labels.primitiveIndices.length; primitive++) {
            triangles[labels.primitiveLabel[primitive]] += labels.primitiveIndices[primitive].length
                    / MeshExport.CORNERS_PER_TRIANGLE;
        }
        return triangles;
    }

    /**
     * The unit {@code cube} primitive, six quads.
     *
     * @return the cube's bundle
     */
    private static GeometryBundle cube() {
        return new MapNodeContext(new CubeMeshNode()).eval().output(CubeMeshNode.MESH, GeometryBundle.class);
    }

    /**
     * Run {@code label_geometry} over a bundle.
     *
     * @param bundle geometry to label
     * @param label    label name
     * @return the bundle with every face labelled
     */
    private static GeometryBundle labelled(GeometryBundle bundle, String label) {
        return new MapNodeContext(new LabelGeometryNode())
                .with(LabelGeometryNode.GEOMETRY, bundle)
                .with(LabelGeometryNode.LABELS, label)
                .eval().output(LabelGeometryNode.GEOMETRY_OUT, GeometryBundle.class);
    }
}
