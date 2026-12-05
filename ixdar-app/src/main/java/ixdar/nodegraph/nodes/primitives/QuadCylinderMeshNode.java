package ixdar.nodegraph.nodes.primitives;

import java.util.List;
import java.util.Map;

import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.MeshNode;
import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;

/**
 * All-quad cylinder for Catmull-Clark subdivision: a barrel of quad rings, and caps of concentric
 * quad rings closed by a center fan of quads.
 */
@MeshNodeAnnotation(id = "quad_cylinder", category = NodeCategory.PRIMITIVES)
public class QuadCylinderMeshNode implements MeshNode {
    public static final int MIN_SEGMENTS = 3;

    public static final InputPort RADIUS = new InputPort("radius", PortType.FLOAT, 0.5f, 0.001f, 100f);
    public static final InputPort HEIGHT = new InputPort("height", PortType.FLOAT, 2.0f, 0.001f, 100f);
    public static final InputPort SEGMENTS = new InputPort("segments", PortType.INT, 8, (float) 3, (float) 128);
    public static final InputPort RINGS = new InputPort("rings", PortType.INT, 1, (float) 1, (float) 64);
    public static final InputPort CAP_RINGS = new InputPort("cap_rings", PortType.INT, 2, (float) 0, (float) 16);
    public static final OutputPort GEOMETRY = new OutputPort("geometry", PortType.GEOMETRY_BUNDLE);

    @Override
    public List<InputPort> inputs() {
        return List.of(RADIUS, HEIGHT, SEGMENTS, RINGS, CAP_RINGS);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(GEOMETRY);
    }

    @Override
    public String description() {
        return "Generates an all-quad cylinder with concentric quad-ring caps suitable for Catmull-Clark subdivision, controlled by radius, height, barrel segments/rings, and cap_rings for cap density. With caps, segments must be even, because an all-quad cap needs an even boundary; an open barrel takes any count.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.of(
                RADIUS.name, "Distance from the central Y-axis to the side surface. Default 0.5 (diameter 1).",
                HEIGHT.name, "Total Y-axis extent. quad_cylinder(height=h) spans y=±h/2.",
                SEGMENTS.name, "Divisions around the circumference. Higher = smoother barrel. Default 8, minimum 3."
                        + " Must be even when cap_rings > 0: each cap is a disk bounded by the barrel's end"
                        + " ring of this many edges, and an all-quad disk has 4F = 2E_interior + E_boundary,"
                        + " so an even boundary. An open barrel (cap_rings=0) takes any count.",
                RINGS.name, "Number of quad rings along the barrel length (between the two caps). Default 1.",
                CAP_RINGS.name, "Concentric quad rings per cap, evenly spaced toward the center, which a fan of quads round one center vertex closes. 0 leaves the cap open; higher values give cleaner subdivision at the cap. Default 2.",
                GEOMETRY.name, "All-quad cylinder, Y-aligned, centered at origin; closed unless cap_rings is 0."
        );
    }

    @Override
    public void evaluate(NodeContext ctx) {
        Number rIn = ctx.getInput(RADIUS.name, Number.class);
        float radius = rIn == null ? 0.5f : rIn.floatValue();

        Number hIn = ctx.getInput(HEIGHT.name, Number.class);
        float height = hIn == null ? 2.0f : hIn.floatValue();

        Number sIn = ctx.getInput(SEGMENTS.name, Number.class);
        int segments = Math.max(MIN_SEGMENTS, sIn == null ? 8 : sIn.intValue());

        Number ringsIn = ctx.getInput(RINGS.name, Number.class);
        int rings = Math.max(1, ringsIn == null ? 1 : ringsIn.intValue());

        Number capIn = ctx.getInput(CAP_RINGS.name, Number.class);
        int capRings = Math.max(0, capIn == null ? 2 : capIn.intValue());
        if (capRings > 0 && segments % 2 != 0) {
            throw new IllegalArgumentException("quad_cylinder: segments=" + segments + " is odd, but each cap"
                    + " is a disk whose boundary is the barrel's end ring of " + segments + " edges, and an"
                    + " all-quad disk has an even boundary (4F = 2E_interior + E_boundary); use an even count,"
                    + " or cap_rings=0 for an open barrel");
        }

        HalfEdgeMesh mesh = buildQuadCylinder(radius, height, segments, rings, capRings);
        mesh.computeNormals();
        ctx.setOutput(GEOMETRY.name, GeometryBundle.ofMesh(mesh));
    }

    private static HalfEdgeMesh buildQuadCylinder(float radius, float height, int segments, int rings, int capRings) {
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        float halfH = height * 0.5f;

        int barrelRows = rings + 1;
        int[][] barrelVerts = new int[barrelRows][segments];

        for (int row = 0; row < barrelRows; row++) {
            float y = -halfH + height * ((float) row / rings);
            for (int seg = 0; seg < segments; seg++) {
                float angle = (float) (2.0 * Math.PI * seg / segments);
                float x = radius * (float) Math.cos(angle);
                float z = radius * (float) Math.sin(angle);
                barrelVerts[row][seg] = mesh.addVertex(x, y, z);
            }
        }

        for (int row = 0; row < rings; row++) {
            for (int seg = 0; seg < segments; seg++) {
                int nextSeg = (seg + 1) % segments;
                int a = barrelVerts[row][seg];
                int b = barrelVerts[row][nextSeg];
                int c = barrelVerts[row + 1][nextSeg];
                int d = barrelVerts[row + 1][seg];
                mesh.addFace(a, d, c, b);
            }
        }

        buildQuadCap(mesh, barrelVerts[0], segments, capRings, radius, -halfH, false);
        buildQuadCap(mesh, barrelVerts[barrelRows - 1], segments, capRings, radius, halfH, true);

        return mesh;
    }

    /**
     * Build a quad cap from the boundary ring inward: concentric rings of quads, evenly spaced, then
     * a fan of quads round one center vertex, each spanning two segments of the innermost ring (a
     * valence-4 center at the default 8 segments). The segment count is even, so no triangle remains.
     *
     * @param outerRing  vertex IDs of the outermost ring (from barrel)
     * @param segments   number of vertices around the ring
     * @param capRings   number of concentric quad rings; 0 leaves the cap open
     * @param radius     radius of the outermost ring
     * @param y          y coordinate of the cap
     * @param flipWinding true for the top cap, whose quads run against the ring's turn to face +Y
     */
    private static void buildQuadCap(HalfEdgeMesh mesh, int[] outerRing, int segments,
                                      int capRings, float radius, float y, boolean flipWinding) {
        if (capRings == 0) {
            return;
        }
        int[] prevRing = outerRing;

        for (int ring = 1; ring <= capRings; ring++) {
            float r = radius * (1.0f - (float) ring / (capRings + 1));

            int[] currentRing = new int[segments];
            for (int seg = 0; seg < segments; seg++) {
                float angle = (float) (2.0 * Math.PI * seg / segments);
                float x = r * (float) Math.cos(angle);
                float z = r * (float) Math.sin(angle);
                currentRing[seg] = mesh.addVertex(x, y, z);
            }

            for (int seg = 0; seg < segments; seg++) {
                int nextSeg = (seg + 1) % segments;
                if (flipWinding) {
                    mesh.addFace(prevRing[nextSeg], prevRing[seg], currentRing[seg], currentRing[nextSeg]);
                } else {
                    mesh.addFace(prevRing[seg], prevRing[nextSeg], currentRing[nextSeg], currentRing[seg]);
                }
            }
            prevRing = currentRing;
        }

        int center = mesh.addVertex(0f, y, 0f);
        for (int seg = 0; seg < segments; seg += 2) {
            int third = prevRing[(seg + 2) % segments];
            if (flipWinding) {
                mesh.addFace(third, prevRing[seg + 1], prevRing[seg], center);
            } else {
                mesh.addFace(prevRing[seg], prevRing[seg + 1], third, center);
            }
        }
    }
}
