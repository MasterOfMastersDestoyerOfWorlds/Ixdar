package ixdar.nodegraph.nodes.quadlayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ixdar.annotations.meshnode.MeshNodeAnnotation;
import ixdar.annotations.meshnode.NodeCategory;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.ops.MeshFolds;
import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.GroupBuilder;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.runtime.NodeGroup;
import ixdar.nodegraph.api.InputPort;
import ixdar.nodegraph.api.NodeContext;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.nodes.control.BreakpointNode;
import ixdar.nodegraph.nodes.data.SceneModelNode;
import ixdar.geometry.mesh.quadlayout.QuadLayout;
import ixdar.geometry.mesh.data.fields.crossfield.CrossField;
import ixdar.geometry.mesh.quadlayout.embedding.ArcNetwork;
import ixdar.geometry.mesh.quadlayout.gridmap.GlobalGridMap;
import ixdar.geometry.mesh.quadlayout.motorcycle.MotorcycleGraph;
import ixdar.geometry.mesh.quadlayout.seamless.SeamlessUv;

/**
 * The quad-layout pipeline (LCK21a, LCBK19) as a compiled group of its stage nodes:
 * each stage a named output, {@link #LAYOUT} all of them as a {@link QuadLayout}.
 *
 * <p>
 * Pulling one output runs only its stages. Stages work in place, so {@link #MOTORCYCLE} ends
 * quantized and {@link #EMBEDDED} contracted.
 */
@MeshNodeAnnotation(id = QuadLayoutNode.TYPE, desktopOnly = true, category = NodeCategory.QUAD_LAYOUT)
public class QuadLayoutNode extends NodeGroup {

    public static final String TYPE = "quad_layout";

    public static final float DEFAULT_TARGET_EDGE_LENGTH = 1.0f;

    public static final float DEFAULT_CURVATURE_BIAS = -1.0f;

    public static final String MODEL_CALL = "model";

    public static final String LAYOUT_CALL = "layout";

    public static final String QUANTIZE_NODE = "quantize";

    public static final String CORNERS_NODE = "corners";

    public static final String SMOOTH_NODE = "smooth";

    public static final int FOLDED_FACE_IDS_NAMED = 8;

    public static final InputPort GEOMETRY = new InputPort("geometry", PortType.GEOMETRY_BUNDLE, null);
    public static final InputPort ALPHA_DEGREES = new InputPort("alpha_degrees", PortType.FLOAT,
            MotorcycleGraph.DEFAULT_ALPHA_DEGREES);
    public static final InputPort TARGET_EDGE_LENGTH = new InputPort("target_edge_length",
            PortType.FLOAT, DEFAULT_TARGET_EDGE_LENGTH);
    public static final InputPort CURVATURE_BIAS = new InputPort("curvature_bias", PortType.FLOAT,
            DEFAULT_CURVATURE_BIAS);
    public static final InputPort FEATURE_DIHEDRAL_COS = SplitFeatureCornersNode.FEATURE_DIHEDRAL_COS;
    public static final InputPort RELATIVE_GAP = QuantizedMeshGridNode.RELATIVE_GAP;

    public static final OutputPort QUADS = new OutputPort("mesh", PortType.GEOMETRY_BUNDLE);
    public static final OutputPort UV = new OutputPort("uv", PortType.UV_FIELD);
    public static final OutputPort TMESH = new OutputPort("tmesh", PortType.ARC_NETWORK);
    public static final OutputPort FIELD = new OutputPort("field", PortType.CROSS_FIELD);
    public static final OutputPort SINGULARITIES = new OutputPort("singularities", PortType.INT);
    public static final OutputPort SEAMLESS = new OutputPort("seamless", PortType.UV_FIELD);
    public static final OutputPort MOTORCYCLE = new OutputPort("motorcycle", PortType.ARC_NETWORK);
    public static final OutputPort SKELETON = new OutputPort("skeleton", PortType.ARC_NETWORK);
    public static final OutputPort EMBEDDED = new OutputPort("embedded", PortType.ARC_NETWORK);
    public static final OutputPort SURFACES = new OutputPort("surfaces", PortType.GEOMETRY_BUNDLE);
    public static final OutputPort COONS = new OutputPort("coons", PortType.GEOMETRY_BUNDLE);
    public static final OutputPort LAYOUT = new OutputPort(LAYOUT_CALL, PortType.QUAD_LAYOUT);

    public static final String ALPHA_DEGREES_OVERRIDE = LAYOUT_CALL
            + NodeGraphRuntime.PORT_SEPARATOR + ALPHA_DEGREES.name;

    public static final String FEATURE_DIHEDRAL_COS_OVERRIDE = LAYOUT_CALL
            + NodeGraphRuntime.PORT_SEPARATOR + FEATURE_DIHEDRAL_COS.name;

    /**
     * The reference a scene pulls one output of the layout call in {@link #overSceneModel} by.
     *
     * @param port one of this group's output ports
     * @return {@code layout.<port>}
     */
    public static String sceneOutput(OutputPort port) {
        return LAYOUT_CALL + NodeGraphRuntime.PORT_SEPARATOR + port.name;
    }

    /**
     * The graph every quad-layout scene runs: the scene's model through one layout call, as
     * {@code model = scene_model()} then {@code layout = quad_layout(geometry=model.geometry)}.
     *
     * @return the graph, whose build fails in a build without the desktop-only nodes
     */
    public static NodeGroup overSceneModel() {
        return new NodeGroup() {
            @Override
            public void build(GroupBuilder graph) {
                GraphNodeContext model = graph.node(MODEL_CALL, SceneModelNode::new);
                graph.node(LAYOUT_CALL, TYPE)
                        .input(GEOMETRY.name, model, SceneModelNode.GEOMETRY.name);
            }
        };
    }

    @Override
    public List<InputPort> inputs() {
        return List.of(GEOMETRY, ALPHA_DEGREES, TARGET_EDGE_LENGTH, CURVATURE_BIAS, FEATURE_DIHEDRAL_COS,
                RELATIVE_GAP);
    }

    @Override
    public List<OutputPort> outputs() {
        return List.of(QUADS, UV, TMESH, FIELD, SINGULARITIES, SEAMLESS, MOTORCYCLE, SKELETON,
                EMBEDDED, SURFACES, COONS, LAYOUT);
    }

    /**
     * The stage outputs {@link #evaluate} bundles into {@link #LAYOUT}; {@link #EMBEDDED} and
     * {@link #SINGULARITIES} are computed only when read.
     *
     * @return the outputs {@link #evaluate} reads
     */
    @Override
    public List<OutputPort> evaluateReads() {
        return List.of(FIELD, SEAMLESS, MOTORCYCLE, SKELETON, TMESH, UV, QUADS, SURFACES, COONS);
    }

    @Override
    public String description() {
        return "Runs the quad-layout pipeline over a triangle mesh as a group of its stage nodes:"
                + " cross field, seamless parametrization, motorcycle graph, quantization,"
                + " embedding, contraction, integer grid map, relaxation, quad extraction and patch"
                + " surfaces.";
    }

    @Override
    public Map<String, String> socketDocs() {
        return Map.ofEntries(
                Map.entry(GEOMETRY.name, "Input triangle mesh."),
                Map.entry(QUADS.name, "Extracted pure quad mesh."),
                Map.entry(ALPHA_DEGREES.name, "Maximum separatrix deviation in degrees, the quality"
                        + " knob."),
                Map.entry(TARGET_EDGE_LENGTH.name, "Parametric length one quad edge spans."),
                Map.entry(CURVATURE_BIAS.name, "Cross-field curvature alignment bias."),
                Map.entry(FEATURE_DIHEDRAL_COS.name, "Crease threshold for alignment edges, as the"
                        + " cosine between the two face normals. The default aligns boundaries only;"
                        + " 0.2 (about 78 degrees) aligns sharp creases too."),
                Map.entry(RELATIVE_GAP.name, "Quantization stops once its layout is within this"
                        + " fraction of the lower bound; 0 proves the layout optimal."),
                Map.entry(UV.name, "The relaxed integer grid map the quads were extracted from."),
                Map.entry(TMESH.name, "The contracted embedded T-mesh, one patch per quad grid."),
                Map.entry(FIELD.name, "The cross field the layout follows."),
                Map.entry(SINGULARITIES.name, "Per-vertex index4 of the field's cone points"
                        + " (0 = not singular)."),
                Map.entry(SEAMLESS.name, "The seamless parametrization."),
                Map.entry(MOTORCYCLE.name, "The motorcycle-graph arrangement, quantized in place"
                        + " once the quantization ran."),
                Map.entry(SKELETON.name, "The quantized separatrix skeleton."),
                Map.entry(EMBEDDED.name, "The embedded T-mesh, contracted in place once the"
                        + " contraction ran."),
                Map.entry(SURFACES.name, "Every live patch's quad grid on the surface."),
                Map.entry(COONS.name, "The patch grids as Coons blends of their boundaries."),
                Map.entry(LAYOUT.name, "Every stage product as one quad layout.")
        );
    }

    @Override
    public void build(GroupBuilder group) {
        GraphNodeContext parameters = group.scope;
        GraphNodeContext corners = group.node(CORNERS_NODE, SplitFeatureCornersNode::new)
                .input(SplitFeatureCornersNode.GEOMETRY.name, parameters, GEOMETRY.name)
                .input(SplitFeatureCornersNode.FEATURE_DIHEDRAL_COS.name, parameters,
                        FEATURE_DIHEDRAL_COS.name);
        GraphNodeContext smooth = group.node(SMOOTH_NODE, RefineNSmoothNode::new)
                .input(RefineNSmoothNode.GEOMETRY.name, corners, SplitFeatureCornersNode.GEOMETRY_OUT.name);
        GraphNodeContext field = group.node(FIELD.name, NDirectionFieldNode::new)
                .input(NDirectionFieldNode.GEOMETRY.name, smooth, RefineNSmoothNode.GEOMETRY_OUT.name)
                .input(NDirectionFieldNode.CURVATURE_BIAS.name, parameters, CURVATURE_BIAS.name);
        GraphNodeContext seamless = group.node(SEAMLESS.name, SeamlessParameterizationNode::new)
                .input(SeamlessParameterizationNode.FIELD.name, field,
                        NDirectionFieldNode.FIELD.name);
        GraphNodeContext motorcycle = group.node(MOTORCYCLE.name, MotorcycleGraphNode::new)
                .input(MotorcycleGraphNode.GEOMETRY.name, field, NDirectionFieldNode.GEOMETRY_OUT.name)
                .input(MotorcycleGraphNode.UV.name, seamless, SeamlessParameterizationNode.UV.name)
                .input(MotorcycleGraphNode.CHARTS.name, seamless,
                        SeamlessParameterizationNode.CHARTS.name)
                .input(MotorcycleGraphNode.SINGULARITIES.name, field,
                        NDirectionFieldNode.SINGULARITIES.name)
                .input(MotorcycleGraphNode.FEATURE_EDGES.name, field,
                        NDirectionFieldNode.FEATURE_EDGES.name)
                .input(MotorcycleGraphNode.ALPHA_DEGREES.name, parameters, ALPHA_DEGREES.name);
        GraphNodeContext quantize = group.node(QUANTIZE_NODE, QuantizedMeshGridNode::new)
                .input(QuantizedMeshGridNode.GRAPH.name, motorcycle, MotorcycleGraphNode.GRAPH.name)
                .input(QuantizedMeshGridNode.ALPHA_DEGREES.name, parameters, ALPHA_DEGREES.name)
                .input(QuantizedMeshGridNode.RELATIVE_GAP.name, parameters, RELATIVE_GAP.name);
        GraphNodeContext embed = group.node("embed", LayoutEmbeddingNode::new)
                .input(LayoutEmbeddingNode.SKELETON.name, quantize,
                        QuantizedMeshGridNode.SKELETON.name)
                .input(LayoutEmbeddingNode.UV.name, seamless, SeamlessParameterizationNode.UV.name);
        group.node("before_contract", BreakpointNode::new);
        GraphNodeContext contract = group.node("contract", NetworkContractionNode::new)
                .input(NetworkContractionNode.TMESH.name, embed, LayoutEmbeddingNode.TMESH.name)
                .input(NetworkContractionNode.CONFORM.name, Boolean.FALSE);
        GraphNodeContext assembly = group.node("assembly", GridMapAssemblyNode::new)
                .input(GridMapAssemblyNode.TMESH.name, contract,
                        NetworkContractionNode.TMESH_OUT.name)
                .input(GridMapAssemblyNode.UV.name, seamless, SeamlessParameterizationNode.UV.name)
                .input(GridMapAssemblyNode.TARGET_EDGE_LENGTH.name, parameters,
                        TARGET_EDGE_LENGTH.name);
        GraphNodeContext relax = group.node("relax", NewtonSolverNode::new)
                .input(NewtonSolverNode.UV.name, assembly, GridMapAssemblyNode.UV_OUT.name)
                .input(NewtonSolverNode.DOFS.name, assembly, GridMapAssemblyNode.DOFS.name);
        GraphNodeContext quads = group.node("quads", GridMapQuadsNode::new)
                .input(GridMapQuadsNode.UV.name, relax, NewtonSolverNode.UV_OUT.name);
        GraphNodeContext surfaces = group.node(SURFACES.name, PatchSurfacesNode::new)
                .input(PatchSurfacesNode.UV.name, quads, GridMapQuadsNode.UV_OUT.name);

        group.output(QUADS.name, quads, GridMapQuadsNode.MESH.name);
        group.output(UV.name, quads, GridMapQuadsNode.UV_OUT.name);
        group.output(TMESH.name, contract, NetworkContractionNode.TMESH_OUT.name);
        group.output(FIELD.name, field, NDirectionFieldNode.FIELD.name);
        group.output(SINGULARITIES.name, field, NDirectionFieldNode.SINGULARITIES.name);
        group.output(SEAMLESS.name, seamless, SeamlessParameterizationNode.UV.name);
        group.output(MOTORCYCLE.name, motorcycle, MotorcycleGraphNode.GRAPH.name);
        group.output(SKELETON.name, quantize, QuantizedMeshGridNode.SKELETON.name);
        group.output(EMBEDDED.name, embed, LayoutEmbeddingNode.TMESH.name);
        group.output(SURFACES.name, surfaces, PatchSurfacesNode.MESH.name);
        group.output(COONS.name, surfaces, PatchSurfacesNode.COONS.name);
    }

    /**
     * Refuses a pleated surface before any stage runs, since a locally injective seamless map
     * (LCK21a §4.1, BCE13 §3.1) cannot exist: a face whose unit normal opposes the summed unit
     * normals around its corners.
     *
     * @param ctx the call's record, its geometry bound
     * @throws IllegalArgumentException naming the folded faces' count and first ids
     */
    @Override
    public void requireParameters(NodeContext ctx) {
        if (!(ctx.getInput(GEOMETRY.name, GeometryBundle.class) instanceof GeometryBundle bundle)
                || !(bundle.mesh() instanceof HalfEdgeMesh surface)) {
            return;
        }
        int[] activeVertexById = new int[surface.vertexIdBound()];
        boolean[] folded = new MeshFolds(surface, activeVertexById, surface.packedPositions(activeVertexById))
                .foldedAtStart;
        List<Integer> foldedFaceIds = new ArrayList<>();
        for (int activeFace = 0; activeFace < surface.faceCount(); activeFace++) {
            if (folded[surface.faceIdAt(activeFace)]) {
                foldedFaceIds.add(surface.faceIdAt(activeFace));
            }
        }
        if (!foldedFaceIds.isEmpty()) {
            throw new IllegalArgumentException(TYPE + ": " + foldedFaceIds.size()
                    + " faces fold back against the faces around their corners (face ids "
                    + foldedFaceIds.subList(0, Math.min(foldedFaceIds.size(),
                            FOLDED_FACE_IDS_NAMED))
                    + "); a pleated surface has no locally injective seamless parametrization"
                    + " (LCK21a §4.1, BCE13 §3.1), so fix the mesh where it is produced");
        }
    }

    /**
     * Gathers the wired stage outputs into the {@link #LAYOUT} output.
     *
     * @param ctx the call's record, every stage output set
     */
    @Override
    public void evaluate(NodeContext ctx) {
        QuadLayout layout = new QuadLayout();
        layout.crossField = ctx.getOutput(FIELD.name, CrossField.class);
        layout.seamless = ctx.getOutput(SEAMLESS.name, SeamlessUv.class);
        layout.motorcycle = ctx.getOutput(MOTORCYCLE.name, ArcNetwork.class);
        layout.skeleton = ctx.getOutput(SKELETON.name, ArcNetwork.class);
        layout.tmesh = ctx.getOutput(TMESH.name, ArcNetwork.class);
        layout.globalGrid = ctx.getOutput(UV.name, GlobalGridMap.class);
        layout.quads = ctx.getOutput(QUADS.name, GeometryBundle.class);
        layout.patchSurfaces = ctx.getOutput(SURFACES.name, GeometryBundle.class);
        layout.patchCoons = ctx.getOutput(COONS.name, GeometryBundle.class);
        ctx.setOutput(LAYOUT.name, layout);
    }
}
