package unit.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.ops.MeshTopologyAnalysis;
import ixdar.geometry.mesh.data.paths.query.TriangleBvh;
import ixdar.geometry.mesh.data.patches.BezierFit;
import ixdar.geometry.mesh.sweep.ProfileNetwork;
import ixdar.geometry.mesh.sweep.SurfaceQuality;
import ixdar.geometry.mesh.sweep.SurfaceContinuity;
import ixdar.geometry.mesh.quadlayout.embedding.ArcNetwork;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.nodes.curve.ProfileLoftNode;

/** Check the section landmarks that a sweep must preserve to form a loft. */
class ProfileNetworkTest {
    private static final String GEOMETRY = "geometry";
    private static final Path FIXTURE = Path.of("test/resources/dsl/profile_carrier.dsl");
    private static final String BASE = "base";
    private static final String EQUATOR = "d";
    private static final String BELOW = "c";
    private static final String ABOVE = "e";
    private static final String UPPER = "f";
    private static final String OBLIQUE = "diagonal";
    private static final String SIDE = "side";
    private static final String LAST_ROW = "g";
    private static final String SPLIT = "split";
    private static final String TOP_SPOKE = "4";
    private static final String BOTTOM_SPOKE = "0";
    private static final String GRID = "grid";
    private static final String NETWORK = "network";
    private static final String SEAM_ANGLE = "maxMeshSeamDegrees";
    private static final String SOLVED = "maxSolvedDegrees";
    private static final String CAGE = "cage";
    private static final String FRONT = "front";
    private static final String PLAIN = "plain";
    private static final String FIRST_ROW = "a";
    private static final String PAIRED_ROW = "b";
    private static final String APERTURE = "b/front/paired/1";
    private static final int RESOLUTION = 20;
    private static final String COARSE_SAMPLES = "samples=8";
    private static final String SOURCE_SAMPLES = "samples=20";
    private static final float MIN_NORMAL_DOT = 0.95f;
    private static final String SPHERE = """
                ring = curve_through_points(points="0,0,1; 0.707107,0,0.707107; 1,0,0; 0.707107,0,-0.707107; 0,0,-1", resolution=1)
                rows = merge_curves(a=ring.curve, b=ring.curve, c=ring.curve)
                profile = curve_through_points(points="0,-1,0; 0.707107,-0.707107,0.707107; 1,0,1; 0.707107,0.707107,0.707107; 0,1,0", resolution=1)
                network = profile_network(silhouette=profile.curve, sections=rows.curve, rows="south equator north", landmarks="a b c d e", mirror=true)
                cage = profile_loft(network=network.network, samples=12)
                """;
    private static GeometryBundle displayMesh;
    private static ProfileNetwork displayNetwork;

    @Test
    void countErrorsReportExpectedAndActualControls() {
        String shortRows = SPHERE.replace("south equator north", "south north");
        String sections = assertThrows(IllegalArgumentException.class, () -> network(shortRows, NETWORK)).getMessage();
        assertTrue(sections.contains("sections (one per row): got 3, expected 2"), sections);
        String shortProfile = SPHERE.replace("0,-1,0; ", "");
        String controls = assertThrows(IllegalArgumentException.class, () -> network(shortProfile, NETWORK)).getMessage();
        assertTrue(controls.contains("silhouette controls (rows plus two poles): got 4, expected 5"), controls);
        String shortRails = SPHERE.replace("a b c d e", "a b c d");
        String rails = assertThrows(IllegalArgumentException.class, () -> network(shortRails, NETWORK)).getMessage();
        assertTrue(rails.contains("controls for south: got 5, expected 4"), rails);
    }

    @Test
    void localQuadEditsAreMirroredAndShareTheirPerimeter() throws Exception {
        String source = Files.readString(FIXTURE);
        String edited = source.replace("mirror=true)", """
                mirror=true, replace="c/diagonal", junctions="i c/diagonal d/side .2; j c/side d/diagonal .2; k d/side c/diagonal .2; l d/diagonal c/side .2", patches="c/diagonal c/side j i; c/side d/side k j; d/side d/diagonal l k; d/diagonal c/diagonal i l; i j k l")
                """);
        var base = network(source, BASE);
        var grid = network(edited, BASE);
        var graph = NodeGraphRuntime.fromSource(edited + "\nlocal = profile_loft(network=base.network, samples=8)");
        var bundle = (GeometryBundle) graph.executeGraphResult("local", GEOMETRY);
        var analysis = new MeshTopologyAnalysis();
        analysis.analyze(bundle.mesh());
        assertEquals(1, analysis.shellCount);
        assertEquals(0, analysis.nonManifoldEdgeCount);
        assertEquals(0, analysis.boundaryEdgeCount);
        assertEquals(0, analysis.foldedFaceCount());
        assertEquals(8, grid.layout.nodes.size() - base.layout.nodes.size());
        assertEquals(8, grid.layout.patches.size() - base.layout.patches.size());
        assertEquals(2, grid.layout.nodes.size() - grid.layout.arcs.size() + grid.layout.patches.size());
        assertTrue(grid.layout.arcs.stream().allMatch(a -> a.leftPatchId >= 0 && a.rightPatchId >= 0));
        assertThrows(IllegalArgumentException.class, () -> network(edited.replace("; i j k l", ""), BASE));
        assertThrows(IllegalArgumentException.class, () -> network(edited.replace("i j k l", "i j j l"), BASE));
    }

    @Test
    void branchAssignmentsControlTheActualAttachmentEdges() throws Exception {
        String source = Files.readString(FIXTURE);
        String links = "c/side=A c/far=B d/far=C e/far=C e/side=D e/diagonal=E d/diagonal=E c/diagonal=F";
        String changed = source.replace("sweeps=turns.closure, creases", "branch_links=\"" + links + "\", sweeps=turns.closure, creases");
        var grid = network(changed, GRID);
        var vertex = grid.anchor(EQUATOR, OBLIQUE);
        var junction = grid.layout.nodes.stream().filter(n -> n.position.equals(vertex)).findFirst().orElseThrow();
        var attached = grid.layout.arcEndsByNode.get(junction.nodeId);
        assertTrue(attached.stream().anyMatch(id -> {
            var edge = grid.layout.arcs.get(id);
            return grid.layout.nodes.get(edge.otherNode(junction.nodeId)).position.y > vertex.y
                    && grid.layout.arcEndsByNode.get(edge.otherNode(junction.nodeId)).stream().anyMatch(grid.creaseArcs::contains);
        }));
        assertThrows(IllegalArgumentException.class, () -> network(changed.replace("d/far=C", "d/far=A"), GRID));
    }

    @Test
    void pairedProfilesRejectUnequalStationCounts() throws Exception {
        String fixture = Files.readString(FIXTURE);
        String source = fixture.replace(".25,.2,-.08; ", "");
        network(fixture.replace("0,0,-.12", "0,0,0").replace("-.08; 0,0,0", "-.08; 0,0,-0.0"), GRID);
        assertThrows(IllegalArgumentException.class, () -> network(source, GRID));
    }

    @Test
    void sixPointBranchUsesThreeIndependentCircularGuides() throws Exception {
        String source = Files.readString(FIXTURE);
        String preview = "standalone";
        var branch = network(source, preview);
        assertEquals(6, branch.creaseArcs.size());
        assertEquals(3, branch.guides.size());
        assertEquals(6, branch.guideSplits.size());
        assertEquals(9, branch.layout.arcs.stream().filter(arc -> arc.traceId == ProfileNetwork.CIRCULAR).count());
        var changed = network(source.replace(".75 .8 .82", ".75 .7 .82"), preview);
        assertEquals(branch.guides.getFirst().sweep, changed.guides.getFirst().sweep);
        assertEquals(branch.guides.getLast().sweep, changed.guides.getLast().sweep);
        assertEquals(0.7, changed.guides.get(1).sweep / (2 * Math.PI), 0.00001);
        var attached = displayNetwork;
        assertEquals(6, attached.guides.size());
        assertEquals(12, attached.guideSplits.size());
        for (int i = 0; i < attached.guides.size(); i++) {
            assertEquals(branch.guides.get(i % 3).sweep, attached.guides.get(i).sweep, 0.00001);
            assertEquals(branch.guides.get(i % 3).radius * 2, attached.guides.get(i).radius, 0.00001);
        }
    }

    @Test
    void fullArrangementPrecedesSamplingAndSharesEndpoints() throws Exception {
        var grid = network(Files.readString(FIXTURE).split("carrier =")[0], GRID);
        var layout = grid.layout;
        assertEquals(0, layout.sourceMesh.vertexCount());
        assertTrue(!layout.patches.isEmpty());
        assertEquals(2, layout.nodes.size() - layout.arcs.size() + layout.patches.size());
        assertEquals(layout.arcs.size(), grid.curves.size());
        int rings = 0;
        for (var arc : layout.arcs) {
            var curve = grid.curves.get(arc.arcId);
            assertEquals(layout.nodes.get(arc.startNodeId).position, curve[0]);
            assertEquals(layout.nodes.get(arc.endNodeId).position, curve[curve.length - 1]);
            assertTrue(arc.leftPatchId != arc.rightPatchId);
            if (arc.traceId == ProfileNetwork.RING) {
                rings++;
            }
        }
        assertEquals(2 * 3 * ProfileNetwork.SPOKES + 2 * ProfileNetwork.ROOTS, rings);
    }

    @Test
    void incidentHandlesShareATangentPlane() throws Exception {
        var grid = displayNetwork;
        for (var node : grid.layout.nodes) {
            if (grid.layout.arcEndsByNode.get(node.nodeId).stream().anyMatch(grid.creaseArcs::contains)) {
                continue;
            }
            var handles = new ArrayList<Vector3f>();
            for (int id : grid.layout.arcEndsByNode.get(node.nodeId)) {
                var arc = grid.layout.arcs.get(id);
                var control = grid.curves.get(id);
                int handle = arc.startNodeId == node.nodeId ? 1 : control.length - 2;
                handles.add(new Vector3f(control[handle]).sub(node.position).normalize());
            }
            Vector3f normal = new Vector3f();
            for (Vector3f tangent : handles) {
                Vector3f cross = handles.getFirst().cross(tangent, new Vector3f());
                if (cross.lengthSquared() > normal.lengthSquared()) {
                    normal.set(cross);
                }
            }
            normal.normalize();
            for (Vector3f tangent : handles) {
                assertEquals(0f, normal.dot(tangent), 0.0001f);
            }
        }
    }

    @Test
    void subUlpParametersSampleTheSharedBoundary() throws Exception {
        var carrier = network(Files.readString(FIXTURE), BASE);
        float near = Math.ulp(1f) / 8;
        for (var cell : SurfaceContinuity.connect(carrier)) {
            assertEquals(cell.sample(0, 0.5f), cell.sample(near, 0.5f));
            assertEquals(cell.sample(0.5f, 0), cell.sample(0.5f, near));
        }
    }

    @Test
    void tiltedOppositeBoundaryCannotTiltEitherPole() throws Exception {
        var graph = NodeGraphRuntime.fromSource(SPHERE);
        var grid = (ProfileNetwork) graph.executeGraphResult(NETWORK, NETWORK);
        int poles = 0;
        for (var patch : grid.layout.patches) {
            for (int side : new int[] {0, 2}) {
                if (!patch.sideArcIds.get(side).isEmpty()) {
                    continue;
                }
                var opposite = grid.curves.get(patch.sideArcIds.get(2 - side).getFirst());
                float old = opposite[1].y;
                opposite[1].y += 0.25f;
                var cell = SurfaceContinuity.connect(grid)[patch.patchId];
                float edge = side == 0 ? 0 : 1;
                float inward = side == 0 ? 0.001f : 0.999f;
                for (float u : new float[] {0.25f, 0.5f, 0.75f}) {
                    assertEquals(cell.sample(u, edge).y, cell.sample(u, inward).y, 0.000005f);
                }
                opposite[1].y = old;
                poles++;
            }
        }
        assertEquals(16, poles);
    }

    @Test
    void roundLatitudeSectionsStayNearUnitSphere() throws Exception {
        String sphere = SPHERE;
        var graph = NodeGraphRuntime.fromSource(sphere);
        var creased = NodeGraphRuntime.fromSource(sphere.replace("mirror=true", "mirror=true, creases=\"equator\""));
        var sharp = (GeometryBundle) creased.executeGraphResult(CAGE, GEOMETRY);
        var metrics = (SurfaceQuality) sharp.slots().get(ProfileLoftNode.QUALITY);
        assertEquals(8, metrics.report.get("creaseArcs").intValue());
        assertTrue(metrics.report.get(SEAM_ANGLE).floatValue() > 30);
        var bundle = (GeometryBundle) graph.executeGraphResult(CAGE, GEOMETRY);
        var mesh = bundle.mesh();
        var quality = (SurfaceQuality) bundle.slots().get(ProfileLoftNode.QUALITY);
        assertTrue(quality.report.get(SOLVED).floatValue() < 0.001f);
        for (int i = 0; i < mesh.vertexCount(); i++) {
            assertEquals(1f, mesh.vertexPosition(i).length(), 0.03f);
        }
    }

    @Test
    void continuityIsIndependentOfScaleAndSampling() throws Exception {
        Path file = FIXTURE;
        String source = Files.readString(file);
        String profile = "gain=2";
        float baseline = -1;
        for (float scale : new float[] {1, 0.01f, 100}) {
            String scaled = "gain=" + 2f * scale;
            for (int samples : new int[] {8, 20}) {
                var graph = NodeGraphRuntime.fromSource(source.replace(profile, scaled)
                        .replace(SOURCE_SAMPLES, "samples=" + samples), file);
                var bundle = (GeometryBundle) graph.executeGraphResult(CAGE, GEOMETRY);
                var mesh = bundle.mesh();
                for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
                    if (!mesh.vertexPosition(mesh.vertexIdAt(vertex)).isFinite()) {
                        throw new AssertionError("Invalid vertex " + vertex + " at scale " + scale + " samples " + samples);
                    }
                }
                var quality = (SurfaceQuality) bundle.slots().get(ProfileLoftNode.QUALITY);
                var result = quality.report;
                float initial = result.get("maxCoonsDegrees").floatValue();
                if (baseline < 0) {
                    baseline = initial;
                }
                assertTrue(initial > 1, result::toString);
                assertEquals(baseline, initial, 0.01f);
                assertTrue(result.get(SOLVED).floatValue() < 0.001f, result::toString);
                assertTrue(result.get("maxBoundaryDeviation").floatValue() < 0.00001f);
                if (samples == 20) {
                    assertTrue(result.get("maxBendJumpAtSeam").floatValue() < 150, result::toString);
                    assertTrue(result.get("maxSmoothSeamDegrees").floatValue() < 12, result::toString);
                }
                assertEquals(0, result.get("degenerateFaces").intValue(), result::toString);
                assertEquals(0, result.get("invertedCornersByFace").intValue(), result::toString);
            }
        }
    }

    @Test
    void changingResolutionPreservesAllJunctionsAndCurves() throws Exception {
        Path file = FIXTURE;
        String source = Files.readString(file);
        var a = NodeGraphRuntime.fromSource(source.replace(SOURCE_SAMPLES, "samples=4"), file);
        var b = NodeGraphRuntime.fromSource(source.replace(SOURCE_SAMPLES, COARSE_SAMPLES), file);
        var coarse = (GeometryBundle) a.executeGraphResult(CAGE, GEOMETRY);
        var fine = (GeometryBundle) b.executeGraphResult(CAGE, GEOMETRY);
        int[][] first = (int[][]) coarse.slots().get(ProfileLoftNode.PATHS);
        int[][] second = (int[][]) fine.slots().get(ProfileLoftNode.PATHS);
        assertEquals(first.length, second.length);
        assertEquals(coarse.mesh().faceCount() * 4, fine.mesh().faceCount());
        for (int i = 0; i < first.length; i++) {
            for (int j = 0; j < first[i].length; j++) {
                assertEquals(coarse.mesh().vertexPosition(first[i][j]), fine.mesh().vertexPosition(second[i][2 * j]));
            }
        }
    }

    private static ProfileNetwork network(String source, String output) throws Exception {
        return (ProfileNetwork) NodeGraphRuntime.fromSource(source).executeGraphResult(output, NETWORK);
    }

    @Test
    void attachmentEditsMoveOnlyTheSelectedRootAndDependentSurfaceSamples() throws Exception {
        String source = Files.readString(FIXTURE);
        String radial = "radial";
        var original = network(source, radial);
        var edited = network(source.replace("radius=0.75", "radius=0.65"), radial);
        var dependent = new HashSet<Integer>();
        for (var entry : edited.subdivisions.entrySet()) {
            var patch = edited.layout.patches.get(entry.getKey());
            for (int i = 0; i < 4; i++) {
                int id = patch.cornerNodeId(i);
                var evaluated = entry.getValue().point(i == 1 || i == 2 ? 1 : 0, i < 2 ? 0 : 1);
                assertEquals(0, evaluated.distance(edited.layout.nodes.get(id).position), 0.000001);
                dependent.add(id);
            }
        }
        int moved = 0;
        for (var node : original.layout.nodes) {
            if (!dependent.contains(node.nodeId) && node.position.distance(edited.layout.nodes.get(node.nodeId).position) > 0.00001f) {
                moved++;
            }
        }
        assertEquals(ProfileNetwork.SPOKES, moved);
        assertThrows(IllegalArgumentException.class, () -> network(source.replace("resolution=8", "resolution=6"), radial));
    }

    @Test
    void redistributingIntervalsMovesOnlyTheEnclosedRow() throws Exception {
        String source = Files.readString(FIXTURE);
        var original = network(source, BASE);
        var edited = network(source.replace("2 1 1 1 1 1 1 2", "2 1 1 1.2 .8 1 1 2"), BASE);
        assertEquals(0.04f, edited.anchor(EQUATOR, FRONT).y - original.anchor(EQUATOR, FRONT).y, 0.00001f);
        assertEquals(original.anchor(BELOW, FRONT), edited.anchor(BELOW, FRONT));
        assertEquals(original.anchor(ABOVE, FRONT), edited.anchor(ABOVE, FRONT));
        assertThrows(IllegalArgumentException.class, () -> edited.anchor("unknown", FRONT));
    }

    @Test
    void insertRadiiFollowTheLocalSpanOnUnevenSections() throws Exception {
        var graph = NodeGraphRuntime.fromSource("""
                ring = curve_through_points(points="0,0,1; 0.5,0,1; 1,0,0; 0.5,0,-1; 0,0,-1", resolution=1)
                rows = merge_curves(a=ring.curve, b=ring.curve, c=ring.curve, d=ring.curve, e=ring.curve)
                profile = curve_through_points(points="0,0,0; 1,0.5,1; 1,1,1; 1,2,1; 1,4,1; 1,5,1; 0,6,0", resolution=1)
                detail = curve_through_points(points="0.5,0.5,0; 0,0,0.1", resolution=1)
                grid = profile_network(silhouette=profile.curve, sections=rows.curve, rows="start a b c d", landmarks="p q r s t", mirror=true, inserts="b/p", profiles=detail.curve)
                """);
        var grid = (ProfileNetwork) graph.executeGraphResult(GRID, NETWORK);
        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        for (var arc : grid.layout.arcs) {
            if (arc.traceId == ProfileNetwork.RING) {
                float y = grid.layout.nodes.get(arc.startNodeId).position.y;
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        assertEquals(1.5f, low, 0.00001f);
        assertEquals(3f, high, 0.00001f);
    }

    @Test
    void insertsPreserveEverySurvivingBaseCubic() throws Exception {
        var base = network(Files.readString(FIXTURE), BASE);
        var full = displayNetwork;
        int retained = 0;
        for (var arc : full.layout.arcs) {
            if (Math.max(arc.startNodeId, arc.endNodeId) >= base.layout.nodes.size()
                        || full.layout.arcEndsByNode.get(arc.startNodeId).stream().anyMatch(full.creaseArcs::contains)
                        || full.layout.arcEndsByNode.get(arc.endNodeId).stream().anyMatch(full.creaseArcs::contains)) {
                continue;
            }
            var original = base.layout.arcs.stream().filter(candidate ->
                    candidate.startNodeId == arc.startNodeId && candidate.endNodeId == arc.endNodeId
                    || candidate.startNodeId == arc.endNodeId && candidate.endNodeId == arc.startNodeId).findFirst().orElseThrow();
            var before = base.curves.get(original.arcId);
            var after = full.curves.get(arc.arcId);
            for (int i = 0; i < before.length; i++) {
                int j = original.startNodeId == arc.startNodeId ? i : before.length - 1 - i;
                assertEquals(0f, before[i].distance(after[j]), 0.000001f);
            }
            retained++;
        }
        assertEquals(base.layout.arcs.size() - 4 * 4, retained);
    }

    @Test
    void radialCollarPreservesExposedSurfaceNormals() throws Exception {
        String source = Files.readString(FIXTURE) + """

                intact = profile_loft(network=base.network, samples=20)
                inserted = profile_loft(network=split.network, samples=20)
                """;
        var graph = NodeGraphRuntime.fromSource(source);
        var original = (GeometryBundle) graph.executeGraphResult("intact", GEOMETRY);
        var edited = (GeometryBundle) graph.executeGraphResult("inserted", GEOMETRY);
        checkExposedSurface(original, edited, id -> id < ProfileNetwork.SPOKES, ProfileNetwork.SPOKES);
    }

    @Test
    void insertingARingPreservesTheSurroundingSectionPatches() throws Exception {
        String source = Files.readString(FIXTURE);
        var original = network(source, BASE);
        var edited = network(source, SPLIT);
        var before = SurfaceContinuity.connect(original);
        var after = SurfaceContinuity.connect(edited);
        int retained = 0;
        for (var patch : original.layout.patches) {
            for (var candidate : edited.layout.patches) {
                boolean same = true;
                for (int corner = 0; corner < 4; corner++) {
                    same &= patch.cornerNodeId(corner) == candidate.cornerNodeId(corner);
                }
                if (same) {
                    retained++;
                    for (float u : new float[] {0.1f, 0.5f, 0.9f}) {
                        for (float v : new float[] {0.1f, 0.5f, 0.9f}) {
                            var expected = before[patch.patchId].sample(u, v);
                            var actual = after[candidate.patchId].sample(u, v);
                            assertEquals(0, actual.distance(expected), 0.00001f);
                        }
                    }
                }
            }
        }
        assertEquals(original.layout.patches.size() - 4, retained);
    }

    @Test
    void skewStationsFollowTheAuthoredRail() throws Exception {
        String source = Files.readString(FIXTURE).replace("rows = merge_curves", """
                turned = curve_through_points(points="0,0,1; .88,0,.47; 1,0,0; .707107,0,-.707107; 0,0,-1", resolution=1)
                rows = merge_curves""").replace("g=ring.curve", "g=turned.curve")
                .replace(UPPER + "/" + FRONT, UPPER + "/" + OBLIQUE);
        var grid = network(source, SPLIT);
        var rail = grid.anchor(LAST_ROW, OBLIQUE).sub(grid.anchor(ABOVE, OBLIQUE)).normalize();
        var across = grid.anchor(UPPER, SIDE).sub(grid.anchor(UPPER, FRONT)).normalize();
        assertTrue(Math.abs(rail.dot(across)) > 0.1f);
        String loop = "f/diagonal/1";
        var diameter = grid.anchor(loop, TOP_SPOKE).sub(grid.anchor(loop, BOTTOM_SPOKE)).normalize();
        assertEquals(0, diameter.distance(rail), 0.000001f);
    }

    @Test
    void flatStationsUseTheirOwnPlaneAndSharedCubics() throws Exception {
        var grid = network(Files.readString(FIXTURE), SPLIT);
        assertTrue(grid.subdivisions.isEmpty());
        var centre = grid.anchor(UPPER, FRONT);
        var vertical = grid.anchor(LAST_ROW, FRONT).sub(grid.anchor(ABOVE, FRONT));
        var normal = new Vector3f(1, 0, 0).cross(vertical).normalize();
        var edges = new HashSet<Integer>();
        for (int i = 0; i < ProfileNetwork.SPOKES; i++) {
            var point = grid.anchor("f/front/2", Integer.toString(i));
            assertEquals(0, new Vector3f(point).sub(centre).dot(normal), 0.000001f);
            for (var arc : grid.layout.arcs) {
                var cubic = grid.curves.get(arc.arcId);
                if (arc.traceId == ProfileNetwork.RING && point.equals(cubic[0])) {
                    for (var handle : cubic) {
                        assertEquals(0, new Vector3f(handle).sub(centre).dot(normal), 0.000001f);
                    }
                    edges.add(arc.arcId);
                }
                assertEquals(BezierFit.eval(cubic, 0.37f, new Vector3f()), grid.evaluateArc(arc, 0.37f, new Vector3f()));
            }
        }
        assertEquals(ProfileNetwork.SPOKES, edges.size());
    }

    @BeforeAll
    static void buildDisplayFixture() throws Exception {
        Path file = FIXTURE;
        var graph = NodeGraphRuntime.fromSource(Files.readString(file), file);
        displayNetwork = (ProfileNetwork) graph.executeGraphResult(GRID, NETWORK);
        displayMesh = (GeometryBundle) graph.executeGraphResult(CAGE, GEOMETRY);
    }

    @Test
    void pairedStationsFollowTheSectionAndLiftSymmetrically() throws Exception {
        String source = Files.readString(FIXTURE)
                .replace("b=low.curve, c=high.curve", "b=flat.curve, c=flat.curve")
                .replace("plain = profile_network(", "lift = float_curve(values=\"0 0 0\")\nplain = profile_network(paired_lift=lift.closure, ");
        var reference = network(source, BASE);
        var curved = network(source, PLAIN);
        var raised = network(source.replace("values=\"0 0 0\"", "values=\"0 .2 .4\""), PLAIN);
        String row = PAIRED_ROW;
        var centre = reference.anchor(row, FRONT);
        var right = reference.anchor(row, OBLIQUE);
        var arc = reference.curves.stream().filter(c -> c[0].equals(centre) && c[3].equals(right)
                || c[3].equals(centre) && c[0].equals(right)).findFirst().orElseThrow();
        var midpoint = BezierFit.eval(arc, 0.5f, new Vector3f());
        assertTrue(midpoint.z < centre.z);
        float span = reference.anchor(BELOW, FRONT).distance(reference.anchor(FIRST_ROW, FRONT)) / 2;
        for (String spoke : List.of("2", "6")) {
            String loop = APERTURE;
            var point = curved.anchor(loop, spoke);
            assertEquals(midpoint.x, Math.abs(point.x), 0.00001f);
            assertEquals(midpoint.z, point.z, 0.00001f);
            assertEquals(midpoint.y, point.y, 0.00001f);
            assertEquals(0.2f * span, raised.anchor(loop, spoke).distance(point), 0.00001f);
        }
    }

    @Test
    void radialTagsFollowTheRequestedLoopAcrossResolutions() throws Exception {
        String tag = "b/front/paired/2";
        for (int samples : new int[] {4, 8}) {
            String source = Files.readString(FIXTURE) + "\nregion = profile_loft(network=plain.network, samples=" + samples
                    + ", labels=\"" + tag + "\")";
            var graph = NodeGraphRuntime.fromSource(source);
            var result = (GeometryBundle) graph.executeGraphResult("region", GEOMETRY);
            MeshLabels labels = MeshLabels.of(result);
            int markedFaces = 0;
            for (boolean selected : labels.activeFaceMask(labels.indexOf(tag), result.mesh())) {
                if (selected) {
                    markedFaces++;
                }
            }
            assertEquals(4 * samples * samples, markedFaces);
            var mask = labels.vertexMask(tag, result.mesh());
            int marked = 0;
            for (boolean selected : mask) {
                if (selected) {
                    marked++;
                }
            }
            assertEquals((2 * samples + 1) * (2 * samples + 1), marked);
        }
    }

    @Test
    void pairedProfilesUseDistinctOffsetsAndOneClosingPoint() {
        String aperture = APERTURE;
        String row = PAIRED_ROW;
        var top = displayNetwork.anchor(aperture, TOP_SPOKE);
        var bottom = displayNetwork.anchor(aperture, BOTTOM_SPOKE);
        var centre = displayNetwork.anchor(row, FRONT);
        float span = displayNetwork.anchor(row, OBLIQUE).x;
        var tangent = displayNetwork.anchor(BELOW, FRONT).sub(displayNetwork.anchor(FIRST_ROW, FRONT));
        var normal = new Vector3f(1, 0, 0).cross(tangent).normalize();
        assertEquals(0.08f * span, bottom.sub(centre).dot(normal), 0.00001f);
        assertEquals(0.10f * span, top.sub(centre).dot(normal), 0.00001f);
        assertEquals(4, displayNetwork.layout.nodes.stream().filter(n -> n.position.equals(centre))
                .mapToInt(n -> displayNetwork.layout.arcEndsByNode.get(n.nodeId).size()).sum());
    }

    @Test
    void insertedSurfaceUsesTheTangentPlaneOfTheTrimmedCarrier() throws Exception {
        var grid = network(Files.readString(FIXTURE), SPLIT);
        var cells = SurfaceContinuity.connect(grid);
        int tested = 0;
        for (var patch : grid.layout.patches) {
            var carrier = cells[patch.patchId];
            if (!carrier.trimmed()) {
                continue;
            }
            var arc = grid.layout.arcs.get(patch.sideArcIds.get(2).getFirst());
            int insert = arc.leftPatchId == patch.patchId ? arc.rightPatchId : arc.leftPatchId;
            for (float u : new float[] {0.25f, 0.5f, 0.75f}) {
                var tangent = carrier.sample(u + 0.001f, 1).sub(carrier.sample(u - 0.001f, 1));
                var inward = carrier.inward(u, 1, u, 0);
                var expected = inward.cross(tangent).normalize();
                var solved = new Vector3f();
                cells[insert].correction(0, u, null, new Vector3f(), solved);
                assertTrue(expected.dot(solved) > 0.9999f, "trimmed rim normal dot " + expected.dot(solved));
                tested++;
            }
        }
        assertEquals(3 * ProfileNetwork.SPOKES, tested);
    }

    @Test
    void radialFrameBendingRemainsContinuous() throws Exception {
        String source = Files.readString(FIXTURE).replace(UPPER + "/" + FRONT, UPPER + "/" + OBLIQUE)
                .replace(".3 .23 0", ".26 .22 0")
                .replace("1 1 1 1 1 1 2", "1 1 1 1 .35 1.5 2")
                .replace("radius=0.75,", "radius=0.81,")
                + "\npaired = profile_loft(network=split.network, samples=20)\n";
        var graph = NodeGraphRuntime.fromSource(source);
        for (boolean mirrored : new boolean[] {false, true}) {
            var grid = mirrored ? (ProfileNetwork) graph.executeGraphResult(SPLIT, NETWORK) : displayNetwork;
            var bundle = mirrored ? (GeometryBundle) graph.executeGraphResult("paired", GEOMETRY) : displayMesh;
            int arcs = mirrored ? 14 : 8;
            double limit = 0.15;
            var frame = new HashSet<Vector3f>();
            for (String row : List.of(ABOVE, UPPER, LAST_ROW)) {
                for (String rail : List.of("-side", "-" + OBLIQUE, FRONT, OBLIQUE, SIDE)) {
                    if ((mirrored || !rail.endsWith(SIDE)) && (!row.equals(UPPER) || !rail.endsWith(mirrored ? OBLIQUE : FRONT))) {
                        frame.add(grid.anchor(row, rail));
                    }
                }
            }
            var mesh = bundle.mesh();
            int[][] paths = (int[][]) bundle.slots().get(ProfileLoftNode.PATHS);
            double sum = 0;
            double peak = 0;
            double maxAngle = 0;
            String worst = "";
            int count = 0;
            for (var arc : grid.layout.arcs) {
                int[] path = paths[arc.arcId];
                if (!frame.contains(mesh.vertexPosition(path[0])) || !frame.contains(mesh.vertexPosition(path[path.length - 1]))) {
                    continue;
                }
                float span = mesh.vertexPosition(path[0]).distance(mesh.vertexPosition(path[path.length - 1]));
                for (int i = 1; i < path.length; i++) {
                    int edge = mesh.edgeBetween(path[i - 1], path[i]);
                    float jump = 0;
                    for (int side = 0; side < 2; side++) {
                        int face = mesh.edgeFace(edge, side);
                        int j = 0;
                        while (mesh.faceVertexAt(face, j) != path[i]) {
                            j++;
                        }
                        int step = mesh.faceVertexAt(face, (j + 1) % 4) == path[i - 1] ? 1 : -1;
                        int opposite = mesh.edgeBetween(mesh.faceVertexAt(face, (j + 2) % 4), mesh.faceVertexAt(face, (j - step + 4) % 4));
                        int next = mesh.edgeFace(opposite, 0) == face ? mesh.edgeFace(opposite, 1) : mesh.edgeFace(opposite, 0);
                        var chord = mesh.faceCentroid(next).sub(mesh.faceCentroid(face));
                        float bend = mesh.faceNormal(next).sub(mesh.faceNormal(face)).dot(chord) / chord.lengthSquared();
                        jump += side == 0 ? bend : -bend;
                    }
                    float angle = mesh.faceNormal(mesh.edgeFace(edge, 0)).angle(mesh.faceNormal(mesh.edgeFace(edge, 1)));
                    if (Math.toDegrees(angle) > maxAngle) {
                        maxAngle = Math.toDegrees(angle);
                        worst = mesh.vertexPosition(path[0]) + " to " + mesh.vertexPosition(path[path.length - 1]) + " at " + i;
                    }
                    peak = Math.max(peak, Math.abs(jump * span));
                    sum += jump * jump * span * span;
                    count++;
                }
            }
            assertEquals(arcs * RESOLUTION, count);
            double rms = Math.sqrt(sum / count);
            assertTrue(rms < limit, "radial frame RMS bend jump " + rms);
            if (grid == displayNetwork) {
                assertTrue(maxAngle < 3, "radial frame normal angle " + maxAngle + " on " + worst);
                assertTrue(peak < 0.8, "peak radial frame bend jump " + peak);
            }
        }
    }

    @Test
    void networkFormsOneClosedShellWithSharedPatchEdges() {
        var bundle = displayMesh;
        var surfaceMesh = bundle.mesh();
        MeshTopologyAnalysis analysis = new MeshTopologyAnalysis();
        var layout = (ArcNetwork) bundle.slots().get(ProfileLoftNode.PATCH_NETWORK);
        int[] owners = (int[]) bundle.slots().get(ProfileLoftNode.PATCH_IDS);
        int[][] paths = (int[][]) bundle.slots().get(ProfileLoftNode.PATHS);
        var boundaries = new HashSet<Integer>();
        for (var arc : layout.arcs) {
            int[] path = paths[arc.arcId];
            for (int i = 1; i < path.length; i++) {
                int edge = surfaceMesh.edgeBetween(path[i - 1], path[i]);
                assertTrue(edge >= 0 && boundaries.add(edge));
                int left = owners[surfaceMesh.edgeFace(edge, 0)];
                int right = owners[surfaceMesh.edgeFace(edge, 1)];
                assertTrue(left == arc.leftPatchId && right == arc.rightPatchId || left == arc.rightPatchId && right == arc.leftPatchId);
            }
        }
        for (int edge = 0; edge < surfaceMesh.edgeCount(); edge++) {
            assertEquals(boundaries.contains(edge), owners[surfaceMesh.edgeFace(edge, 0)] != owners[surfaceMesh.edgeFace(edge, 1)]);
        }
        analysis.analyze(surfaceMesh);
        assertEquals(1, analysis.shellCount);
        assertEquals(0, analysis.boundaryEdgeCount);
        assertEquals(0, analysis.nonManifoldEdgeCount);
        assertEquals(0, analysis.inwardShellCount());
        assertEquals(0, analysis.foldedFaceCount());
        assertEquals(2, analysis.shellEulerCharacteristics[0]);
    }

    @Test
    void attachingBranchesPreservesExposedCarrier() throws Exception {
        var graph = NodeGraphRuntime.fromSource(Files.readString(FIXTURE));
        var original = (GeometryBundle) graph.executeGraphResult("carrier", GEOMETRY);
        checkExposedSurface(original, displayMesh, id -> !displayNetwork.circularCells.contains(id),
                displayNetwork.layout.patches.size() - displayNetwork.circularCells.size());
    }

    private static void checkExposedSurface(GeometryBundle baseline, GeometryBundle edited, IntPredicate exposed, int patches) {
        var original = baseline.mesh();
        var surface = TriangleBvh.over(original, new int[original.triangleCount()]);
        int[] stack = new int[surface.nodeCount];
        var mesh = edited.mesh();
        int[] owners = (int[]) edited.slots().get(ProfileLoftNode.PATCH_IDS);
        var closest = new Vector3f();
        float peak = 0;
        double turn = 0;
        double sum = 0;
        int checked = 0;
        for (int face = 0; face < mesh.faceCount(); face++) {
            if (!exposed.test(owners[face])) {
                continue;
            }
            var point = mesh.faceCentroid(face);
            int triangle = surface.nearestSurfacePoint(point, closest, stack);
            peak = Math.max(peak, closest.distance(point));
            var normal = original.faceNormal(surface.faceOfTriangle[triangle]);
            double angle = Math.toDegrees(mesh.faceNormal(face).angle(normal));
            turn = Math.max(turn, angle);
            sum += angle * angle;
            checked++;
        }
        assertEquals(patches * RESOLUTION * RESOLUTION, checked);
        double rms = Math.sqrt(sum / checked);
        assertTrue(peak < 0.001f && turn < 5 && rms < 1.5,
                "grid displacement " + peak + " normal rotation " + turn + " RMS " + rms);
    }

    @Test
    void onlyAuthoredBranchLoopsAreSharpAtDisplayResolution() {
        var bundle = displayMesh;
        var surfaceMesh = bundle.mesh();
        int[][] paths = (int[][]) bundle.slots().get(ProfileLoftNode.PATHS);
        ProfileNetwork network = displayNetwork;
        assertEquals(12, network.creaseArcs.size());
        var hardEdges = new HashSet<Integer>();
        network.creaseArcs.forEach(id -> {
            int[] vertices = paths[id];
            int previous = vertices[0];
            for (int next : vertices) {
                if (previous != next) {
                    hardEdges.add(surfaceMesh.edgeBetween(previous, next));
                }
                previous = next;
            }
        });
        assertEquals(network.creaseArcs.size() * (paths[0].length - 1), hardEdges.size());
        float minimum = 1f;
        int sharpest = 0;
        for (int index = 0; index < surfaceMesh.edgeCount(); index++) {
            int edge = surfaceMesh.edgeIdAt(index);
            Vector3f first = surfaceMesh.faceNormal(surfaceMesh.edgeFace(edge, 0));
            Vector3f second = surfaceMesh.faceNormal(surfaceMesh.edgeFace(edge, 1));
            if (hardEdges.contains(edge)) {
                assertTrue(first.dot(second) < MIN_NORMAL_DOT, "branch attachment must remain sharp at " + surfaceMesh.vertexPosition(surfaceMesh.halfEdgeVertex(surfaceMesh.edgeHalfEdge(edge))) + " dot " + first.dot(second));
                continue;
            }
            if (first.dot(second) < minimum) {
                minimum = first.dot(second);
                sharpest = edge;
            }
        }
        assertTrue(minimum > MIN_NORMAL_DOT, "minimum normal dot " + minimum + " at "
                + surfaceMesh.vertexPosition(surfaceMesh.halfEdgeVertex(surfaceMesh.edgeHalfEdge(sharpest))));
    }

    @Test
    void ruledLoftResamplesUnequalSectionsByDistance() throws Exception {
        var graph = NodeGraphRuntime.fromSource("""
                lower = curve_through_points(points="0,0,0; 1,0,0; 2,0,0", resolution=1)
                upper = curve_through_points(points="0,1,0; 0.5,1,0; 2,1,0", resolution=1)
                band = bi_rail_loft(rail_a=lower.curve, rail_b=upper.curve, x_resolution=3, y_resolution=2, thickness=0)
                """);
        GeometryBundle band = (GeometryBundle) graph.executeGraphResult("band", "mesh");
        var points = band.mesh().packedPositions(null);
        int landmarks = 0;
        for (int vertex = 0; vertex < points.size(); vertex++) {
            if (points.get(vertex, 0) == 0.5f && points.get(vertex, 1) == 1f) {
                landmarks++;
            }
        }
        assertEquals(0, landmarks, "equal spacing loses the upper landmark");
    }
}
