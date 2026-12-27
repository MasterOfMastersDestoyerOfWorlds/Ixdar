package ixdar.graphics.render.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import ixdar.geometry.mesh.data.bundle.CornerUvField;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.bundle.CornerUvSplit;
import ixdar.geometry.mesh.data.representation.EdgeKey;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.geometry.mesh.data.ops.MeshSharpEdgeSplit;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.TriangulationRule;
import ixdar.nodegraph.field.IntField;
import ixdar.graphics.cameras.Camera3D;
import ixdar.graphics.cameras.PointVisibility;
import ixdar.graphics.render.Texture;
import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.color.Palette;
import ixdar.graphics.render.shaders.MeshLineShader;
import ixdar.graphics.render.shaders.ShaderProgram;
import ixdar.graphics.render.shaders.SurfaceShader;
import ixdar.platform.Platforms;
import ixdar.platform.gl.DecodedImage;
import ixdar.platform.gl.GL;
import ixdar.geometry.mesh.data.paths.query.SurfaceFaceLocator;
import ixdar.scenes.Scene;

public class HalfEdgeMeshRuntime implements PointVisibility {
    public static final String MODEL = "model";
    public static final String VIEW = "view";
    public static final String PROJECTION = "projection";
    public static final String SOLIDCOLOR = "solidColor";
    public static final String RAMP_COLORS = "rampColors";
    public static final float FRAME_DISTANCE_FLOOR = 1.5f;
    public static final float FRAME_DISTANCE_MULTIPLIER = 2.5f;
    public static final float FEATURE_EDGE_LINE_WIDTH = 2.5f;
    public static final float DEFAULT_FOV = 45f;
    public static final float EMISSIVE_STRENGTH = 0.08f;
    public static final float RIM_STRENGTH = 0.16f;
    public static final float CHANNEL_NORMALIZE = 255f;
    public static final double DISPLAY_GAMMA = 2.2;
    public static final int VEC3_SIZE = 3;
    public static final int VERTEX_STRIDE = 8;
    public static final int UV_OFFSET = 6;
    public static final int SCALAR_ATTRIB_LOCATION = 3;
    public static final float EDGE_LINE_WIDTH = 2.0f;
    public static final int HASH_PRIME = 31;
    public static final String COLOUR_SOURCE = "colourSource";
    public static final String LIGHTING = "lighting";
    public static final float CLAY_RED = 0.80f;
    public static final float CLAY_GREEN = 0.78f;
    public static final float CLAY_BLUE = 0.74f;
    public static final int PICK_FACES_PER_TASK = 8192;

    public static final float SMOOTH_SHADING_ANGLE_DEGREES = 30f;

    public static final float NEAR_PLANE_DISTANCE_FRACTION = 0.01f;

    public static final float NEAR_PLANE_FLOOR = 1e-4f;

    public static final float FAR_PLANE_EXTENT_MUL = 3f;

    public static final String USE_TEXTURE_UNIFORM = "useTexture";

    public static final int COORDINATES_PER_VERTEX = 3;

    public static final int PICK_CHANNEL_MAX = 255;

    public static final int PICK_CHANNEL_BITS = 8;

    public static final int PICK_ID_MASK = 0xFFFFFF;

    public static final VertexLayout FACE_PICK_LAYOUT =
            new VertexLayout(new int[] {0, 1}, new int[] {COORDINATES_PER_VERTEX, COORDINATES_PER_VERTEX});

    private static final String LIGHTING_BACKGROUND = "lightingBackground";

    private static final float DEPTH_LIFT_TIE = 0.25f;

    private static final float ON_SURFACE_LIFTS = 2f;

    /** Draws every overlay line: discards fragments on surface facing away from the camera. */
    public final MeshLineShader lineShader;

    /** The mesh last uploaded, whose edges and faces the overlay lines are drawn on. */
    public MeshTopology surfaceMesh;

    /** Finds the faces under free-form lines on {@link #surfaceMesh}; built on first use. */
    public SurfaceFaceLocator surfaceFaceLocator;

    /** The welded surface: position, normal and two pads per vertex, fan-triangulated faces. */
    public final VertexBuffer surface = new VertexBuffer();

    /** The textured draw's UV-split vertices, faces grouped into one index range per material. */
    public final VertexBuffer textured = new VertexBuffer();

    /** The face-id draw: every shown face's corners with its id as a colour, unindexed. */
    public final VertexBuffer facePick = new VertexBuffer();

    /** The mesh whose active face indices the face-id draw holds; {@code null} before one. */
    public MeshTopology pickMesh;

    /** Every mesh edge as a surface line, for the wireframe. */
    public final VertexBuffer edgeLines = new VertexBuffer();

    /** The feature-edge categories' edges as surface lines, one vertex range per category. */
    public final VertexBuffer featureEdgeLines = new VertexBuffer();

    /**
     * Model-space translation each tag's triangles are drawn with, by tag name; a tag without one
     * draws in place. A view offset only: the uploaded geometry and the picking pass ignore it.
     */
    public final Map<String, Vector3f> tagOffsets = new HashMap<>();

    /**
     * Colour of an untagged draw, the surface's own colour; {@link #setSolidColor} sets it, and a
     * model scene re-applies its palette's surface every frame.
     */
    public final Vector4f solidColor = Scene.activePalette().surface.toVector4f();

    /**
     * How the surface is drawn; the owning scene sets it every frame from its {@link SurfaceLooks},
     * and {@code null} draws the surface colour under the view light.
     */
    public SurfaceLook look;

    /** The key light shines straight from the camera instead of from its upper left. */
    public boolean headlight;

    /** The uploaded bundle's materials, none for a bare mesh. */
    public MeshMaterials materials = new MeshMaterials(null, null);

    private final ShaderProgram meshShader;
    private final Matrix4f modelMatrix = new Matrix4f();
    private final Matrix4f tagModelMatrix = new Matrix4f();
    private final Vector3f lightDir = new Vector3f(0.4f, -1.0f, 0.25f);
    private final Vector3f minBounds = new Vector3f();
    private final Vector3f maxBounds = new Vector3f();
    private final Vector3f center = new Vector3f();

    private HalfEdgeCompiledMeshData compiledMesh;
    private List<FeatureEdgeRange> featureEdgeRanges = List.of();
    private int scalarVbo;
    private boolean scalarUploaded = false;
    private float scalarMin = 0f;
    private float scalarMax = 1f;
    private boolean wireframe = false;
    private volatile boolean orthographic = false;
    private boolean xray = true;
    private final Map<String, Vector4f> tagColorOverrides = new HashMap<>();
    private List<TagRange> tagRanges = List.of();
    /** Whether {@link #tagRanges} are the bundle's materials rather than a tool's regions or tags. */
    private boolean rangesAreMaterials;
    private int[] materialRangeStart = new int[0];
    private int[] materialRangeCount = new int[0];

    private final ShaderProgram meshPickShader;
    private int pickFaceCount;

    private final Vector3f liftedPoint = new Vector3f();
    private final Vector3f towardEye = new Vector3f();
    private final Matrix4f inverseProjection = new Matrix4f();
    private float[] depthSnapshot = new float[0];
    private boolean depthSnapshotTaken;
    private Texture shadowDepth;
    private final Matrix4f shadowKey = new Matrix4f();
    private final Matrix4f shadowSky = new Matrix4f();
    private final Vector4f surfaceAtPixel = new Vector4f();
    private final Vector4f pointInView = new Vector4f();

    /**
     * Build the runtime: allocate the mesh shader programs (surface, line, pick) and the buffer
     * name for the per-vertex field. No mesh is uploaded yet — call {@link #upload(MeshTopology)}.
     */
    public HalfEdgeMeshRuntime() {
        this.meshShader = ShaderProgram.ShaderType.Mesh.getShader();
        this.lineShader = (MeshLineShader) ShaderProgram.ShaderType.MeshLine.getShader();
        this.meshShader.init();
        this.lineShader.init();
        this.scalarVbo = Platforms.gl().genBuffers();
        this.meshPickShader = ShaderProgram.ShaderType.MeshPick.getShader();
        this.meshPickShader.init();
    }

    /**
     * Compile {@code mesh} and upload it as static GPU geometry, replacing
     * any previous mesh. Clears tag partitioning and the per-vertex scalar.
     * Passing {@code null} clears all GPU state without uploading.
     *
     * @param mesh source mesh, or {@code null} to clear
     */
    public void upload(MeshTopology mesh) {
        clearTexturedDraw();
        if (mesh == null) {
            compiledMesh = null;
            resetEdgeData(null);
            tagRanges = List.of();
            scalarUploaded = false;
            return;
        }
        compiledMesh = compileSurface(mesh);
        tagRanges = List.of();  // new mesh, any prior tag partitioning is invalid
        scalarUploaded = false; // per-vertex scalar is size-coupled to vertex count
        uploadCompiledMesh(Platforms.gl().STATIC_DRAW());
        resetEdgeData(mesh);
    }

    /**
     * Upload a whole bundle: the mesh as {@link #upload(MeshTopology)} does, plus a second set of
     * buffers for the textured draw and the base-color texture, when the bundle carries both. The
     * surface look shows each material's base colour on its own faces.
     *
     * @param bundle source bundle, or {@code null} to clear
     */
    public void uploadBundle(GeometryBundle bundle) {
        clearTexturedDraw();
        if (bundle == null || bundle.mesh() == null) {
            upload(null);
            return;
        }
        compiledMesh = compileSurface(bundle.mesh());
        tagRanges = List.of();
        scalarUploaded = false;
        uploadCompiledMesh(Platforms.gl().STATIC_DRAW());
        resetEdgeData(bundle.mesh());

        CornerUvField uv = CornerUvField.of(bundle);
        int faceCount = bundle.mesh().faceCount();
        boolean uvCoversMesh = uv != null && uv.faceCount() == faceCount
                && compiledMesh.indices.length == faceCount * CornerUvField.CORNERS_PER_FACE;
        materials = new MeshMaterials(bundle, uvCoversMesh ? uv : null);
        if (uvCoversMesh) {
            uploadTexturedGeometry(bundle);
        }
        if (materials.authored) {
            int count = materials.materialOfGroup.size();
            Vector4f[] colourOfGroup = new Vector4f[count];
            String[] nameOfGroup = new String[count];
            for (int group = 0; group < count; group++) {
                int index = materials.materialOfGroup.get(group);
                MaterialData material = index < 0 ? null : materials.materials[index];
                colourOfGroup[group] = material == null ? new Vector4f(solidColor)
                        : MeshMaterials.displayColour(material.baseColorFactor);
                nameOfGroup[group] = material == null || material.name == null ? "" : material.name;
            }
            setFaceGroups(bundle.mesh(), materials.groupOfActiveFace, colourOfGroup, nameOfGroup);
            rangesAreMaterials = true;
        }
    }

    /**
     * Build the textured draw's own vertex buffers, faces grouped into one index range per
     * material. UVs are per corner, so {@link CornerUvSplit} gives every distinct corner UV its own
     * GPU vertex, uploaded beside the welded buffers the other modes keep drawing from.
     *
     * @param bundle source bundle, whose UVs must cover its mesh, one triangle per face
     */
    private void uploadTexturedGeometry(GeometryBundle bundle) {
        CornerUvField uv = CornerUvField.of(bundle);
        int[] triangleCorners = compiledMesh.indices;
        int faceCount = bundle.mesh().faceCount();
        int rangeCount = materials.materialOfGroup.size();
        materialRangeStart = new int[rangeCount];
        materialRangeCount = new int[rangeCount];
        int[] rangeOf = materials.groupOfActiveFace;
        for (int range : rangeOf) {
            materialRangeCount[range]++;
        }
        int start = 0;
        for (int range = 0; range < rangeCount; range++) {
            materialRangeStart[range] = start;
            start += materialRangeCount[range] * CornerUvField.CORNERS_PER_FACE;
        }
        int[] fill = new int[rangeCount];
        int[] faceOrder = new int[faceCount];
        for (int face = 0; face < faceCount; face++) {
            int range = rangeOf[face];
            faceOrder[materialRangeStart[range] / CornerUvField.CORNERS_PER_FACE
                    + fill[range]++] = face;
        }
        for (int range = 0; range < rangeCount; range++) {
            materialRangeCount[range] *= CornerUvField.CORNERS_PER_FACE;
        }

        float[] splitUv = new float[CornerUvSplit.maxSplitUvLength(faceCount)];
        int[] indices = new int[triangleCorners.length];
        int[] weldedOfSplit = new int[triangleCorners.length];
        int splitCount = CornerUvSplit.split(triangleCorners, uv, faceOrder, splitUv, indices, weldedOfSplit);
        float[] welded = compiledMesh.vertices;
        float[] interleaved = new float[splitCount * VERTEX_STRIDE];
        for (int vertex = 0; vertex < splitCount; vertex++) {
            int target = vertex * VERTEX_STRIDE;
            System.arraycopy(welded, weldedOfSplit[vertex] * VERTEX_STRIDE, interleaved, target, UV_OFFSET);
            interleaved[target + UV_OFFSET] = splitUv[vertex * CornerUvSplit.COMPONENTS_PER_VERTEX];
            interleaved[target + 7] = splitUv[vertex * CornerUvSplit.COMPONENTS_PER_VERTEX + 1];
        }

        textured.upload(VertexLayout.POSITION_NORMAL_UV, interleaved, indices);
        Platforms.gl().bindVertexArray(surface.vao);
    }

    /** Release the materials' maps and the split geometry the textured draw uses. */
    public void clearTexturedDraw() {
        if (shadowDepth != null) {
            shadowDepth.delete();
            shadowDepth = null;
        }
        materials.delete();
        materials = new MeshMaterials(null, null);
        rangesAreMaterials = false;
        materialRangeStart = new int[0];
        materialRangeCount = new int[0];
        textured.delete();
    }

    /**
     * Whether the textured draw is ready: a base-color texture and the UV-split geometry both
     * uploaded.
     *
     * @return true once {@link #uploadBundle(GeometryBundle)} found a material and a UV field
     */
    public boolean hasTexturedDraw() {
        if (textured.indexCount == 0) {
            return false;
        }
        for (Texture[] maps : materials.maps) {
            if (maps[0] != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * Like {@link #upload(MeshTopology)} but flagged as dynamic GPU usage,
     * for meshes whose geometry changes frame-to-frame.
     *
     * @param mesh source mesh, or {@code null} to clear
     */
    public void reupload(MeshTopology mesh) {
        clearTexturedDraw();
        if (mesh == null) {
            compiledMesh = null;
            resetEdgeData(null);
            tagRanges = List.of();
            scalarUploaded = false;
            return;
        }
        compiledMesh = compileSurface(mesh);
        tagRanges = List.of();
        scalarUploaded = false;
        uploadCompiledMesh(Platforms.gl().DYNAMIC_DRAW());
        resetEdgeData(mesh);
    }

    /**
     * The render buffer of {@code mesh}, faces fanned from their first corner: one vertex per
     * vertex and smooth group, normal the corner-angle-weighted mean of the group's faces, so a
     * flat face shades flat beside a sharp edge.
     *
     * @param mesh source mesh
     * @return compiled vertices, triangle indices, the welded vertex of each, bounds and sphere
     */
    public static HalfEdgeCompiledMeshData compileSurface(MeshTopology mesh) {
        int[] activeIndexOfVertex = new int[mesh.vertexIdBound()];
        PackedPoints positions = mesh.packedPositions(activeIndexOfVertex);
        int[][] buffers = mesh.faceCornerBuffers(activeIndexOfVertex);
        int[] faceSizes = buffers[0];
        int[] corner = buffers[1];
        int[] faceStart = new int[faceSizes.length + 1];
        int triangleCorners = 0;
        boolean trianglesOnly = true;
        for (int face = 0; face < faceSizes.length; face++) {
            int size = faceSizes[face];
            faceStart[face + 1] = faceStart[face] + size;
            triangleCorners += 3 * Math.max(0, size - 2);
            trianglesOnly &= size == 3;
        }
        PackedPoints faceNormal = MeshSharpEdgeSplit.faceNormalsAtOffsets(positions, faceStart, corner);
        int[] renderVertexOfCorner = MeshSharpEdgeSplit.splitAtOffsets(faceStart, corner, faceNormal,
                SMOOTH_SHADING_ANGLE_DEGREES);
        int renderVertexCount = 0;
        for (int renderVertex : renderVertexOfCorner) {
            renderVertexCount = Math.max(renderVertexCount, renderVertex + 1);
        }
        float[] vertices = new float[renderVertexCount * VERTEX_STRIDE];
        PackedPoints renderPositions = PackedPoints.view(vertices, 0, VERTEX_STRIDE);
        PackedPoints normals = PackedPoints.view(vertices, VEC3_SIZE, VERTEX_STRIDE);
        int[] weldedVertexOfRender = new int[renderVertexCount];
        int[] indices = trianglesOnly ? renderVertexOfCorner : new int[triangleCorners];
        float[] cornerAngle = new float[corner.length];
        Platforms.get().parallel(IntStream.range(0, faceSizes.length)).forEach(face -> {
            int start = faceStart[face];
            int end = faceStart[face + 1];
            for (int slot = start; slot < end; slot++) {
                int apex = corner[slot];
                int ahead = corner[slot + 1 < end ? slot + 1 : start];
                int behind = corner[slot > start ? slot - 1 : end - 1];
                double dot = 0.0;
                double aheadSquared = 0.0;
                double behindSquared = 0.0;
                for (int axis = 0; axis < VEC3_SIZE; axis++) {
                    double toAhead = positions.get(ahead, axis) - positions.get(apex, axis);
                    double toBehind = positions.get(behind, axis) - positions.get(apex, axis);
                    dot += toAhead * toBehind;
                    aheadSquared += toAhead * toAhead;
                    behindSquared += toBehind * toBehind;
                }
                double lengths = Math.sqrt(aheadSquared * behindSquared);
                cornerAngle[slot] = lengths > 0.0 ? (float) Math.acos(Math.max(-1.0, Math.min(1.0, dot / lengths))) : 0f;
            }
        });
        int[] fan = new int[3 * MeshTopology.QUAD_CORNERS];
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        int written = 0;
        int nextVertex = 0;
        for (int face = 0, start = 0; face < faceSizes.length; start += faceSizes[face++]) {
            int size = faceSizes[face];
            faceNormal.get(face, normal);
            for (int slot = start; slot < start + size; slot++) {
                int renderVertex = renderVertexOfCorner[slot];
                if (renderVertex == nextVertex) {
                    weldedVertexOfRender[renderVertex] = corner[slot];
                    renderPositions.set(renderVertex, positions.get(corner[slot], position));
                    nextVertex++;
                }
                normals.add(renderVertex, normal, cornerAngle[slot]);
            }
            if (trianglesOnly) {
                continue;
            }
            if (fan.length < 3 * size) {
                fan = new int[3 * size];
            }
            int triangles = MeshTopology.triangleCorners(TriangulationRule.FAN, size, true, fan);
            for (int at = 0; at < 3 * triangles; at++) {
                indices[written++] = renderVertexOfCorner[start + fan[at]];
            }
        }
        normals.normalizeEach();
        return new HalfEdgeCompiledMeshData(vertices, indices, weldedVertexOfRender, mesh.vertexCount(),
                mesh.faceCount(), mesh.boundsMin(new Vector3f()), mesh.boundsMax(new Vector3f()),
                mesh.center(new Vector3f()), mesh.radius());
    }

    /**
     * Position {@code camera} so the current mesh fills the view: targeted
     * on the bounding-sphere center, pulled back along +Z by 2.5x the
     * radius (with a 1.5-unit floor), with a 45-degree field of view. Does
     * nothing if no mesh has been uploaded.
     *
     * @param camera 3D camera to reposition
     */
    public void frameCamera(Camera3D camera) {
        if (compiledMesh == null) {
            return;
        }
        float distance = Math.max(FRAME_DISTANCE_FLOOR, compiledMesh.radius * FRAME_DISTANCE_MULTIPLIER);
        camera.position.set(compiledMesh.center.x, compiledMesh.center.y, compiledMesh.center.z + distance);
        camera.target.set(compiledMesh.center);
        camera.fov = DEFAULT_FOV;
        camera.updateViewFirstPerson();
    }

    /**
     * Render the current mesh: builds the projection matrix
     * (perspective or orthographic per {@link #isOrthographic()}), sets the
     * surface shader up for {@link #look}, draws either as a single
     * call or per tag range, then layers the wireframe and feature-edge
     * overlay passes when enabled. No-op when no mesh is uploaded.
     *
     * @param camera 3D camera supplying the view matrix and FOV
     */
    public void render(Camera3D camera) {
        depthSnapshotTaken = false;
        if (compiledMesh == null || compiledMesh.indices.length == 0) {
            return;
        }
        if (meshShader.ID < 0) {
            return;
        }

        updateProjection(camera);

        SurfaceLook.Colour colour = look == null ? SurfaceLook.Colour.SURFACE : look.colour;
        if (colour == SurfaceLook.Colour.FIELD && !scalarUploaded
                || colour == SurfaceLook.Colour.TEXTURE && !hasTexturedDraw()) {
            colour = SurfaceLook.Colour.SURFACE;
        }
        SurfaceLook.Light light = look == null ? SurfaceLook.Light.VIEW : look.light;
        boolean materialLight = light.readsMaterial();
        boolean singleMaterial = light != SurfaceLook.Light.STUDIO && !materials.authored && tagRanges.isEmpty();
        boolean sampleTexture = colour == SurfaceLook.Colour.TEXTURE;
        camera.view.positiveZ(lightDir).negate();
        for (ShaderProgram active : materialLight ? materials.programs(meshShader) : List.of(meshShader)) {
            active.use();
            active.setInt(COLOUR_SOURCE, colour.ordinal());
            active.setInt(LIGHTING, light.ordinal());
            if (light == SurfaceLook.Light.STUDIO && active instanceof SurfaceShader) {
                if (Platforms.gl().getUniformLocation(active.ID, LIGHTING_BACKGROUND) >= 0) {
                    active.setVec3(LIGHTING_BACKGROUND, Scene.activePalette().background.toVector3f());
                }
                if (compiledMesh.radius > 0 && Platforms.gl().getUniformLocation(active.ID, MeshShadows.SAMPLER) >= 0) {
                    if (shadowDepth == null) {
                        MeshShadows shadows = new MeshShadows(compiledMesh, MeshShadows.SIZE);
                        shadowKey.set(shadows.key);
                        shadowSky.set(shadows.sky);
                        shadowDepth = new Texture(MeshShadows.SAMPLER, shadows.image);
                    }
                    int unit = MeshMaterials.MAP_SAMPLERS.length;
                    active.setTexture(MeshShadows.SAMPLER, shadowDepth, Platforms.gl().TEXTURE0() + unit, unit);
                    active.setMat4("shadowKey", shadowKey);
                    active.setMat4("shadowSky", shadowSky);
                    Platforms.gl().activeTexture(Platforms.gl().TEXTURE0());
                }
            }
            active.setVec3("clayColor", CLAY_RED, CLAY_GREEN, CLAY_BLUE);
            active.setBool("headlight", headlight);
            active.setFloat("meshRadius", compiledMesh.radius);
            if (colour == SurfaceLook.Colour.FIELD) {
                active.setFloat("scalarMin", scalarMin);
                active.setFloat("scalarMax", scalarMax);
                Color[] ramp = Scene.activePalette().scalar;
                for (int stop = 0; stop < ramp.length; stop++) {
                    active.setVec4(RAMP_COLORS + "[" + stop + "]", ramp[stop]);
                }
            }
            active.setMat4(MODEL, modelMatrix);
            active.setMat4(VIEW, camera.view);
            active.setMat4(PROJECTION, camera.projection);
            active.setVec4(SOLIDCOLOR, solidColor);
            active.setVec3("lightDir", lightDir);
            active.setBool(USE_TEXTURE_UNIFORM, sampleTexture);
            active.setVec3("emissiveColor", Scene.activePalette().line.toVector3f());
            active.setFloat("emissiveStrength", EMISSIVE_STRENGTH);
            active.setFloat("rimStrength", RIM_STRENGTH);
        }
        ShaderProgram active = meshShader;
        active.use();
        if (sampleTexture || materialLight && textured.indexCount > 0 && (rangesAreMaterials || singleMaterial)) {
            Platforms.gl().bindVertexArray(textured.vao);
            for (int range = 0; range < materialRangeCount.length; range++) {
                if (materialRangeCount[range] == 0) {
                    continue;
                }
                int material = materials.materialOfGroup.get(range);
                meshShader.use();
                meshShader.setBool(USE_TEXTURE_UNIFORM, material >= 0 && materials.maps[material][0] != null);
                materials.bind(meshShader, materialLight, range, solidColor);
                Platforms.gl().drawElements(
                        Platforms.gl().TRIANGLES(),
                        materialRangeCount[range],
                        Platforms.gl().UNSIGNED_INT(),
                        materialRangeStart[range] * Integer.BYTES);
            }
            renderEdges(camera);
            return;
        }

        Platforms.gl().bindVertexArray(surface.vao);

        if (tagRanges.isEmpty()) {
            if (materialLight) {
                materials.bind(meshShader, true, singleMaterial ? 0 : MaterialSet.NO_MATERIAL, solidColor);
            }
            Platforms.gl().drawElements(
                    Platforms.gl().TRIANGLES(),
                    compiledMesh.indices.length,
                    Platforms.gl().UNSIGNED_INT(),
                    0);
        } else {
            for (TagRange range : tagRanges) {
                if (materialLight) {
                    active = materials.bind(meshShader, true,
                            rangesAreMaterials ? range.group : MaterialSet.NO_MATERIAL, range.color);
                } else {
                    active.setVec4(SOLIDCOLOR, range.color);
                }
                Vector3f offset = tagOffsets.get(range.tagName);
                active.setMat4(MODEL, offset == null ? modelMatrix
                        : tagModelMatrix.set(modelMatrix).translate(offset));
                Platforms.gl().drawElements(
                        Platforms.gl().TRIANGLES(),
                        range.indexCount,
                        Platforms.gl().UNSIGNED_INT(),
                        range.indexStart * Integer.BYTES);
            }
        }
        renderEdges(camera);
        renderFeatureEdgeOverlay(camera);
    }

    /**
     * Rebuild the camera's projection for the surface pass, its far plane fitted to the mesh's
     * bounding-sphere diameter.
     *
     * @param camera active camera
     */
    public void updateProjection(Camera3D camera) {
        updateProjection(camera, compiledMesh == null ? 1f : compiledMesh.radius * 2f);
    }

    /**
     * Rebuild the camera's projection, perspective or orthographic per {@link #isOrthographic()}.
     * The near plane scales with the camera's distance, since a fixed one leaves the model's depth
     * in a sliver of the depth range when zoomed out; the far plane lies just past the model.
     *
     * @param camera active camera
     * @param extent the model's full extent the far plane clears
     */
    public void updateProjection(Camera3D camera, float extent) {
        float distance = camera.position.distance(camera.target);
        camera.updateProjection(orthographic,
                Math.max(NEAR_PLANE_FLOOR, distance * NEAR_PLANE_DISTANCE_FRACTION),
                distance + Math.max(extent, NEAR_PLANE_FLOOR) * FAR_PLANE_EXTENT_MUL);
    }

    /**
     * Release every GPU buffer owned by this runtime (surface, textured, face-pick, edge and
     * feature-edge buffers and the scalar VBO). Safe to call once after the last render pass;
     * subsequent draw calls are no-ops.
     */
    public void dispose() {
        resetEdgeData(null);
        featureEdgeLines.delete();
        if (scalarVbo != 0) {
            Platforms.gl().deleteBuffers(scalarVbo);
            scalarVbo = 0;
        }
        clearTexturedDraw();
        facePick.delete();
        surface.delete();
    }

    /**
     * Invalidate the locator and wireframe on every upload, including edits to the same mesh.
     * Feature lines can use the new surface without building the full wireframe.
     *
     * @param mesh the mesh just uploaded, or {@code null}
     */
    private void resetEdgeData(MeshTopology mesh) {
        surfaceMesh = mesh;
        surfaceFaceLocator = null;
        edgeLines.delete();
    }

    /**
     * The locator for free-form lines on {@link #surfaceMesh}, built on first use after an upload.
     *
     * @return the locator, or {@code null} when no mesh is uploaded
     */
    public SurfaceFaceLocator surfaceFaceLocator() {
        if (surfaceFaceLocator == null && surfaceMesh != null) {
            surfaceFaceLocator = new SurfaceFaceLocator(surfaceMesh);
        }
        return surfaceFaceLocator;
    }

    /**
     * Upload a feature-edge overlay to be drawn in STAGES or CREST_VS_BOUNDARY modes. Categories
     * draw in the order given, so later ones overpaint earlier ones on shared edges. The palette is
     * the {@code FEATURE_EDGE_*} constants of {@link Color}.
     *
     * @param categories ordered list of overlay categories, each pairing a
     *                   color with the edge keys to draw in that color;
     *                   {@code null} or empty clears the overlay
     */
    public void setFeatureEdgeOverlay(List<FeatureEdgeCategory> categories) {
        if (categories == null || categories.isEmpty() || surfaceMesh == null) {
            featureEdgeRanges = List.of();
            return;
        }
        int totalEdges = 0;
        for (FeatureEdgeCategory cat : categories) {
            totalEdges += cat.edgeKeys().size();
        }
        if (totalEdges == 0) {
            featureEdgeRanges = List.of();
            return;
        }
        LineSet lines = new LineSet(totalEdges);
        List<FeatureEdgeRange> ranges = new ArrayList<>(categories.size());
        for (FeatureEdgeCategory cat : categories) {
            int start = lines.vertexCount();
            for (long key : cat.edgeKeys()) {
                lines.vertexStep(surfaceMesh, EdgeKey.minVertex(key), EdgeKey.maxVertex(key));
            }
            int count = lines.vertexCount() - start;
            if (count > 0) {
                ranges.add(new FeatureEdgeRange(cat.color().toVector4f(), start, count));
            }
        }
        featureEdgeLines.upload(LineSet.LAYOUT, lines.vertices, null);
        featureEdgeRanges = List.copyOf(ranges);
    }

    /** Clear the feature-edge overlay (nothing drawn until setFeatureEdgeOverlay called again). */
    public void clearFeatureEdgeOverlay() {
        featureEdgeRanges = List.of();
    }

    /**
     * Upload the per-vertex field a {@link SurfaceLook.Colour#FIELD} look shows, normalized to the
     * color ramp by {@code min} and {@code max}; passing {@code Float.NaN} for {@code min}
     * autoscales from the array.
     *
     * <p>The call is a no-op when {@code values} is shorter than the current vertex count.
     *
     * @param values per-vertex scalar values; length must be at least the
     *               current vertex count, or the call is a no-op
     * @param min lower bound of the color ramp; pass {@code Float.NaN} to
     *            autoscale from {@code values}
     * @param max upper bound of the color ramp; pass {@code Float.NaN} to
     *            autoscale from {@code values}
     */
    public void setPerVertexScalar(float[] values, float min, float max) {
        if (values == null || compiledMesh == null || values.length < compiledMesh.vertexCount) {
            scalarUploaded = false;
            return;
        }
        if (Float.isNaN(min) || Float.isNaN(max)) {
            float lo = Float.POSITIVE_INFINITY, hi = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < compiledMesh.vertexCount; i++) {
                float v = values[i];
                if (v < lo) lo = v;
                if (v > hi) hi = v;
            }
            this.scalarMin = lo;
            this.scalarMax = hi;
        } else {
            this.scalarMin = min;
            this.scalarMax = max;
        }
        GL gl = Platforms.gl();
        gl.bindVertexArray(surface.vao);
        gl.bindBuffer(gl.ARRAY_BUFFER(), scalarVbo);
        int[] weldedOf = compiledMesh.weldedVertexOfRender;
        float[] perRenderVertex = new float[weldedOf.length];
        for (int renderVertex = 0; renderVertex < weldedOf.length; renderVertex++) {
            perRenderVertex[renderVertex] = values[weldedOf[renderVertex]];
        }
        gl.bufferData(gl.ARRAY_BUFFER(), perRenderVertex, gl.STATIC_DRAW());
        gl.vertexAttribPointer(SCALAR_ATTRIB_LOCATION, 1, gl.FLOAT(), false, Float.BYTES, 0);
        gl.enableVertexAttribArray(SCALAR_ATTRIB_LOCATION);
        scalarUploaded = true;
    }

    /** Clear the per-vertex field; a field look draws the surface's own colour until another upload. */
    public void clearPerVertexScalar() {
        scalarUploaded = false;
    }

    /**
     * Whether a usable per-vertex scalar buffer has been uploaded.
     *
     * @return {@code true} when a per-vertex scalar buffer is currently
     *         uploaded and large enough for the live mesh
     */
    public boolean hasPerVertexScalar() { return scalarUploaded; }
    /**
     * Lower bound of a field look's colour ramp.
     *
     * @return lower bound of the field's color ramp, in field units
     */
    public float getScalarMin() { return scalarMin; }
    /**
     * Upper bound of a field look's colour ramp.
     *
     * @return upper bound of the field's color ramp, in field units
     */
    public float getScalarMax() { return scalarMax; }

    /**
     * Build the face-id draw, each shown face's corners coloured by its index, so one pixel of
     * {@link #faceIndexAtPixel} names the face under the cursor; a pick sees through hidden faces.
     *
     * @param mesh               surface to pick on, or {@code null} to release the copy
     * @param hiddenByActiveFace faces to leave out, by dense index; a mask of another length than
     *                           the face count leaves out none
     */
    public void uploadFacePickBuffer(MeshTopology mesh, boolean[] hiddenByActiveFace) {
        pickFaceCount = 0;
        pickMesh = mesh;
        if (mesh == null || mesh.faceCount() == 0) {
            facePick.delete();
            return;
        }
        int faceCount = mesh.faceCount();
        boolean[] hidden = hiddenByActiveFace.length == faceCount ? hiddenByActiveFace
                : new boolean[faceCount];
        int[] triangleStart = new int[faceCount + 1];
        for (int index = 0; index < faceCount; index++) {
            triangleStart[index + 1] = triangleStart[index] + (hidden[index] ? 0
                    : Math.max(0, mesh.faceVertexCount(mesh.faceIdAt(index)) - 2));
        }
        int floatsPerTriangle = FACE_PICK_LAYOUT.floatsPerVertex * 3;
        float[] corners = new float[floatsPerTriangle * triangleStart[faceCount]];
        pickFaceCount = faceCount;
        Platforms.get().parallel(IntStream.range(0, (faceCount + PICK_FACES_PER_TASK - 1) / PICK_FACES_PER_TASK))
                .forEach(task -> {
            Vector3f corner = new Vector3f();
            int[] faceCorners = new int[0];
            for (int index = task * PICK_FACES_PER_TASK;
                    index < Math.min(faceCount, (task + 1) * PICK_FACES_PER_TASK); index++) {
                if (hidden[index]) {
                    continue;
                }
                int faceId = mesh.faceIdAt(index);
                int code = index + 1;
                float red = ((code >> (2 * PICK_CHANNEL_BITS)) & PICK_CHANNEL_MAX) / CHANNEL_NORMALIZE;
                float green = ((code >> PICK_CHANNEL_BITS) & PICK_CHANNEL_MAX) / CHANNEL_NORMALIZE;
                float blue = (code & PICK_CHANNEL_MAX) / CHANNEL_NORMALIZE;
                if (faceCorners.length < 3 * mesh.faceVertexCount(faceId)) {
                    faceCorners = new int[3 * mesh.faceVertexCount(faceId)];
                }
                int faceTriangles = mesh.faceTriangleCorners(faceId, TriangulationRule.FAN,
                        faceCorners);
                int cursor = floatsPerTriangle * triangleStart[index];
                for (int slot = 0; slot < 3 * faceTriangles; slot++) {
                    mesh.vertexPosition(mesh.faceVertexAt(faceId, faceCorners[slot]), corner);
                    corners[cursor++] = corner.x;
                    corners[cursor++] = corner.y;
                    corners[cursor++] = corner.z;
                    corners[cursor++] = red;
                    corners[cursor++] = green;
                    corners[cursor++] = blue;
                }
            }
        });
        facePick.upload(FACE_PICK_LAYOUT, corners, null);
        Platforms.gl().bindVertexArray(surface.vao);
    }

    /**
     * Whether a face-id draw is uploaded and can answer a pick.
     *
     * @return true when {@link #uploadFacePickBuffer} has built a buffer for the live mesh, even
     *         one whose faces are all hidden
     */
    public boolean facePickReady() {
        return pickFaceCount > 0;
    }

    /**
     * The face under a framebuffer pixel: renders the id pass into the back buffer, reads that
     * one pixel, then restores the cleared frame the scene is about to draw into.
     *
     * @param camera        active camera
     * @param framebufferX  pixel x, measured from the left
     * @param framebufferY  pixel y, measured from the top
     * @return the face's active index, or {@code -1} when the pixel shows no surface
     */
    public int faceIndexAtPixel(Camera3D camera, int framebufferX, int framebufferY) {
        if (facePick.vertexCount == 0 || meshPickShader.ID < 0) {
            return -1;
        }
        int height = Platforms.get().getFrameBufferHeight();
        int width = Platforms.get().getFrameBufferWidth();
        if (framebufferX < 0 || framebufferY < 0 || framebufferX >= width
                || framebufferY >= height) {
            return -1;
        }
        updateProjection(camera);
        int bottomY = height - 1 - framebufferY;
        float cursorNdcX = 2f * (framebufferX + 0.5f) / width - 1f;
        float cursorNdcY = 2f * (bottomY + 0.5f) / height - 1f;
        Matrix4f pickProjection = new Matrix4f()
                .scaling(width, height, 1f)
                .translate(-cursorNdcX, -cursorNdcY, 0f)
                .mul(camera.projection);
        return faceIndices(camera, pickProjection, framebufferX, bottomY, 1, 1)[0];
    }

    /**
     * The face under every framebuffer pixel, drawn through the camera's own projection as the
     * surface pass draws it; call it on a cleared frame, which it leaves cleared.
     *
     * @param camera active camera, its view already reset for this frame
     * @return active face index per pixel, rows from the bottom, {@code -1} where no face shows;
     *         empty when no face-id draw is uploaded
     */
    public int[] faceIndexImage(Camera3D camera) {
        if (facePick.vertexCount == 0 || meshPickShader.ID < 0) {
            return new int[0];
        }
        updateProjection(camera);
        return faceIndices(camera, camera.projection, 0, 0, Platforms.get().getFrameBufferWidth(),
                Platforms.get().getFrameBufferHeight());
    }


    /**
     * Draw the face-id pass through {@code projection} into a viewport, read it back and restore
     * the cleared full-frame viewport the scene is about to draw into.
     *
     * @param camera     active camera, whose view places the surface
     * @param projection the projection the pass draws through
     * @param left       viewport left, in framebuffer pixels
     * @param bottom     viewport bottom, in framebuffer pixels
     * @param width      viewport width
     * @param height     viewport height
     * @return active face index per viewport pixel, row-major from the bottom row, {@code -1}
     *         where no shown face covers it
     */
    private int[] faceIndices(Camera3D camera, Matrix4f projection, int left, int bottom, int width,
            int height) {
        GL gl = Platforms.gl();
        gl.clearColor(Color.TRANSPARENT);
        gl.clear(gl.COLOR_BUFFER_BIT() | gl.DEPTH_BUFFER_BIT());
        gl.viewport(left, bottom, width, height);
        meshPickShader.use();
        meshPickShader.setMat4(MODEL, modelMatrix);
        meshPickShader.setMat4(VIEW, camera.view);
        meshPickShader.setMat4(PROJECTION, projection);
        gl.bindVertexArray(facePick.vao);
        gl.drawArrays(gl.TRIANGLES(), 0, facePick.vertexCount);
        int[] pixels = gl.readPixels(left, bottom, width, height, gl.RGBA(), gl.UNSIGNED_BYTE(), 0);
        gl.viewport(0, 0, Platforms.get().getFrameBufferWidth(), Platforms.get().getFrameBufferHeight());
        gl.clearColor(Scene.activePalette().background);
        gl.clear(gl.COLOR_BUFFER_BIT() | gl.DEPTH_BUFFER_BIT());
        gl.bindVertexArray(surface.vao);
        int[] faceIndexByPixel = new int[width * height];
        for (int pixel = 0; pixel < faceIndexByPixel.length; pixel++) {
            int faceIndex = (pixel < pixels.length ? pixels[pixel] & PICK_ID_MASK : 0) - 1;
            faceIndexByPixel[pixel] = faceIndex < pickFaceCount ? faceIndex : -1;
        }
        return faceIndexByPixel;
    }

    /**
     * Whether a surface point, pulled {@code depthLift} toward the eye, is what the frame shows at
     * its pixel: within a few lifts of the drawn depth there, by eye distance. Reads the depth
     * buffer once per frame, so ask after the surface is drawn.
     *
     * @param camera    active camera, whose matrices drew the surface
     * @param point     world point
     * @param depthLift world distance toward the eye; a quarter of it is the depth tie allowed
     * @return framebuffer x from the left, y from the top and the window depth, or null when the
     *         point is off screen or a nearer surface hides it
     */
    @Override
    public Vector3f visiblePixel(Camera3D camera, Vector3f point, float depthLift) {
        int width = Platforms.get().getFrameBufferWidth();
        int height = Platforms.get().getFrameBufferHeight();
        updateProjection(camera);
        inverseProjection.set(camera.projection).invert();
        liftedPoint.set(point);
        if (depthLift > 0f) {
            liftedPoint.add(towardEye.set(camera.position).sub(liftedPoint).normalize(depthLift));
        }
        Vector3f pixel = projectToPixels(camera, liftedPoint);
        if (pixel == null) {
            return null;
        }
        int pixelX = Math.round(pixel.x);
        int pixelFromBottom = height - 1 - Math.round(pixel.y);
        if (pixelX < 0 || pixelX >= width || pixelFromBottom < 0 || pixelFromBottom >= height) {
            return null;
        }
        if (!depthSnapshotTaken || depthSnapshot.length != width * height) {
            depthSnapshot = Platforms.gl().readDepths(0, 0, width, height);
            depthSnapshotTaken = true;
        }
        surfaceAtPixel.set(0f, 0f, 2f * depthSnapshot[pixelFromBottom * width + pixelX] - 1f, 1f);
        inverseProjection.transform(surfaceAtPixel);
        pointInView.set(liftedPoint, 1f);
        camera.view.transform(pointInView);
        float surfaceDistance = -surfaceAtPixel.z / surfaceAtPixel.w;
        return -pointInView.z <= surfaceDistance + DEPTH_LIFT_TIE * depthLift
                && -pointInView.z >= surfaceDistance - ON_SURFACE_LIFTS * depthLift ? pixel : null;
    }

    /**
     * Rebuild the camera's projection for the overlay passes, its far plane clearing the
     * bounding-box diagonal rather than the surface pass's sphere diameter: the farther plane
     * draws the same point nearer, which keeps lines lying on the surface in front of it.
     *
     * @param camera active camera
     */
    public void updateOverlayProjection(Camera3D camera) {
        updateProjection(camera, getBoundingBoxMax().distance(getBoundingBoxMin()));
    }

    /**
     * The world-space ray a framebuffer pixel looks along, from the near plane to the far plane,
     * for the exact barycentric hit inside the face the id pass named.
     *
     * @param camera       active camera
     * @param framebufferX pixel x, measured from the left, a whole number the pixel's centre
     * @param framebufferY pixel y, measured from the top, a whole number the pixel's centre
     * @param origin       receives the ray origin
     * @param direction    receives the ray direction, not normalised
     * @return true when the framebuffer has a size
     */
    public boolean rayThroughPixel(Camera3D camera, float framebufferX, float framebufferY,
            Vector3f origin, Vector3f direction) {
        updateProjection(camera);
        return camera.rayThroughPixel(modelMatrix, framebufferX, framebufferY, origin, direction);
    }

    /**
     * Project a world point through the model, view and projection the surface draws with, so an
     * overlay can place a 2D mark where a 3D point landed and test it against the depth buffer.
     *
     * @param camera active camera
     * @param point  world point
     * @return framebuffer x from the left, y from the top and the window-space depth in
     *         {@code [0, 1]}, or null when the point does not project in front of the camera
     */
    public Vector3f projectToPixels(Camera3D camera, Vector3f point) {
        updateProjection(camera);
        return camera.projectToPixels(modelMatrix, point);
    }

    private void renderFeatureEdgeOverlay(Camera3D camera) {
        if (featureEdgeRanges.isEmpty() || lineShader.ID < 0 || featureEdgeLines.vao == 0) {
            return;
        }
        lineShader.use(camera.view, camera.projection, modelMatrix);
        GL gl = Platforms.gl();
        gl.bindVertexArray(featureEdgeLines.vao);
        gl.lineWidth(FEATURE_EDGE_LINE_WIDTH);
        for (FeatureEdgeRange r : featureEdgeRanges) {
            lineShader.setVec4(SOLIDCOLOR, r.color());
            gl.drawArrays(gl.LINES(), r.indexStart(), r.indexCount());
        }
        gl.bindVertexArray(surface.vao);
    }

    /**
     * Wireframe overlay: every mesh edge, dropped where both faces beside it turn away from the
     * camera and otherwise hidden only by nearer surface. Build the buffer on the first enabled
     * draw and reuse it across toggles until the next mesh upload.
     *
     * @param camera 3D camera supplying the view matrix
     */
    public void renderEdges(Camera3D camera) {
        if (!wireframe || lineShader.ID < 0 || surfaceMesh == null || surfaceMesh.edgeCount() == 0) {
            return;
        }
        if (edgeLines.vao == 0) {
            LineSet lines = new LineSet(surfaceMesh.edgeCount());
            for (int edge = 0; edge < surfaceMesh.edgeCount(); edge++) {
                lines.edge(surfaceMesh, surfaceMesh.edgeIdAt(edge));
            }
            edgeLines.upload(LineSet.LAYOUT, lines.vertices, null);
        }
        lineShader.use(camera.view, camera.projection, modelMatrix);
        lineShader.setVec4(SOLIDCOLOR, Scene.activePalette().line);
        GL gl = Platforms.gl();
        gl.bindVertexArray(edgeLines.vao);
        gl.lineWidth(EDGE_LINE_WIDTH);
        gl.drawArrays(gl.LINES(), 0, edgeLines.vertexCount);
        gl.bindVertexArray(surface.vao);
    }

    /**
     * Vertex count of the currently uploaded mesh.
     *
     * @return number of unique vertices in the currently uploaded mesh, or 0 if none
     */
    public int getVertexCount() {
        return compiledMesh == null ? 0 : compiledMesh.vertexCount;
    }

    /**
     * Triangle count of the currently uploaded mesh.
     *
     * @return number of triangle faces in the currently uploaded mesh, or 0 if none
     */
    public int getFaceCount() {
        return compiledMesh == null ? 0 : compiledMesh.faceCount;
    }

    /**
     * AABB minimum corner of the uploaded mesh.
     *
     * @return defensive copy of the AABB minimum corner, or the zero vector
     *         if no mesh is uploaded
     */
    public Vector3f getBoundingBoxMin() {
        return compiledMesh == null ? new Vector3f() : new Vector3f(minBounds);
    }

    /**
     * AABB maximum corner of the uploaded mesh.
     *
     * @return defensive copy of the AABB maximum corner, or the zero vector
     *         if no mesh is uploaded
     */
    public Vector3f getBoundingBoxMax() {
        return compiledMesh == null ? new Vector3f() : new Vector3f(maxBounds);
    }

    /**
     * Bounding-sphere center of the uploaded mesh.
     *
     * @return defensive copy of the bounding-sphere center, or the zero
     *         vector if no mesh is uploaded
     */
    public Vector3f getCenter() {
        return compiledMesh == null ? new Vector3f() : new Vector3f(center);
    }

    /**
     * Set the fallback face color used when no tag partitioning is active.
     *
     * @param color RGBA channels, each in [0, 1]; copied into the runtime's
     *              internal {@code solidColor}
     */
    public void setSolidColor(Vector4f color) {
        solidColor.set(color);
    }

    /**
     * Per-instance world transform applied to mesh vertices. Defaults to identity.
     *
     * @param m model matrix; copied into the runtime's internal matrix
     */
    public void setModelMatrix(Matrix4f m) {
        modelMatrix.set(m);
    }

    /**
     * Reset the per-instance model matrix to the identity transform.
     */
    public void setModelIdentity() {
        modelMatrix.identity();
    }

    /**
     * Install per-tag vertex memberships on the current mesh. Triangles are
     * partitioned so all triangles belonging to the same winning tag render
     * consecutively with that tag's colour. Must be called after
     * {@link #upload(MeshTopology)} — it rewrites the EBO.
     *
     * @param tags tag name → per-vertex boolean mask (length = vertex count).
     *             A triangle belongs to tag T when all three of its vertices
     *             have {@code tags[T][v] == true}. If multiple tags qualify
     *             for a triangle, the lowest-hash name wins (deterministic).
     */
    public void setTags(Map<String, boolean[]> tags) {
        rangesAreMaterials = false;
        if (compiledMesh == null || compiledMesh.indices.length == 0) {
            tagRanges = List.of();
            return;
        }
        if (tags == null || tags.isEmpty()) {
            clearTags();
            return;
        }
        int[] originalIndices = compiledMesh.indices;
        int triCount = originalIndices.length / 3;
        int vertexCount = compiledMesh.vertexCount;
        List<String> tagNames = new ArrayList<>(tags.keySet());
        tagNames.sort((a, b) -> {
            int ha = stableHash(a);
            int hb = stableHash(b);
            if (ha != hb) return Integer.compare(ha, hb);
            return a.compareTo(b);
        });
        Map<String, boolean[]> maskByTag = new HashMap<>();
        for (String name : tagNames) {
            boolean[] mask = tags.get(name);
            if (mask == null || mask.length < vertexCount) continue;
            maskByTag.put(name, mask);
        }
        String[] triTag = new String[triCount];
        int[] weldedOf = compiledMesh.weldedVertexOfRender;
        for (int t = 0; t < triCount; t++) {
            int v0 = weldedOf[originalIndices[t * 3]];
            int v1 = weldedOf[originalIndices[t * 3 + 1]];
            int v2 = weldedOf[originalIndices[t * 3 + 2]];
            for (String name : tagNames) {
                boolean[] mask = maskByTag.get(name);
                if (mask == null) continue;
                if (mask[v0] && mask[v1] && mask[v2]) {
                    triTag[t] = name;
                    break;
                }
            }
        }
        Map<String, List<Integer>> trisByTag = new HashMap<>();
        List<Integer> untagged = new ArrayList<>();
        for (int t = 0; t < triCount; t++) {
            String name = triTag[t];
            if (name == null) {
                untagged.add(t);
            } else {
                trisByTag.computeIfAbsent(name, k -> new ArrayList<>()).add(t);
            }
        }
        int[] newIndices = new int[originalIndices.length];
        List<TagRange> ranges = new ArrayList<>();
        int cursor = 0;
        for (String name : tagNames) {
            List<Integer> tris = trisByTag.get(name);
            if (tris == null || tris.isEmpty()) continue;
            int start = cursor;
            for (int t : tris) {
                newIndices[cursor++] = originalIndices[t * 3];
                newIndices[cursor++] = originalIndices[t * 3 + 1];
                newIndices[cursor++] = originalIndices[t * 3 + 2];
            }
            int count = cursor - start;
            ranges.add(new TagRange(name, -1, resolveColor(name), start, count));
        }
        if (!untagged.isEmpty()) {
            int start = cursor;
            for (int t : untagged) {
                newIndices[cursor++] = originalIndices[t * 3];
                newIndices[cursor++] = originalIndices[t * 3 + 1];
                newIndices[cursor++] = originalIndices[t * 3 + 2];
            }
            int count = cursor - start;
            Vector4f untaggedColor = new Vector4f(solidColor);
            ranges.add(new TagRange("", -1, untaggedColor, start, count));
        }
        tagRanges = List.copyOf(ranges);
        surface.uploadIndices(newIndices, Platforms.gl().DYNAMIC_DRAW());
    }

    /**
     * Tag the uploaded mesh by face: each face draws in its group's colour, one draw call per
     * group under the group's tag name, the triangles bucketed in one pass; a face in a negative
     * group is not drawn. Call after {@link #upload}.
     *
     * @param mesh              the uploaded surface, whose face order the triangles follow
     * @param groupByActiveFace group of each face, by dense face index, in {@code [0, groups)},
     *                          or negative for a hidden face
     * @param colourByGroup     colour of each group
     * @param tagByGroup        tag name of each group's draw range
     * @throws IllegalArgumentException when {@code mesh} is not the surface uploaded
     */
    public void setFaceGroups(MeshTopology mesh, int[] groupByActiveFace,
            Vector4f[] colourByGroup, String[] tagByGroup) {
        rangesAreMaterials = false;
        if (compiledMesh == null || compiledMesh.indices.length == 0) {
            tagRanges = List.of();
            return;
        }
        int[] originalIndices = compiledMesh.indices;
        int faceCount = mesh.faceCount();
        int[] triangleStart = new int[faceCount + 1];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            triangleStart[activeFace + 1] = triangleStart[activeFace]
                    + Math.max(0, mesh.faceVertexCount(mesh.faceIdAt(activeFace)) - 2);
        }
        if (3 * triangleStart[faceCount] != originalIndices.length) {
            throw new IllegalArgumentException(faceCount + " faces make " + triangleStart[faceCount]
                    + " triangles, but the uploaded mesh has " + originalIndices.length / 3);
        }
        int groups = colourByGroup.length;
        int[] groupIndexStart = new int[groups + 1];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            if (groupByActiveFace[activeFace] >= 0) {
                groupIndexStart[groupByActiveFace[activeFace] + 1] +=
                        3 * (triangleStart[activeFace + 1] - triangleStart[activeFace]);
            }
        }
        for (int group = 0; group < groups; group++) {
            groupIndexStart[group + 1] += groupIndexStart[group];
        }
        int[] cursor = Arrays.copyOf(groupIndexStart, groups);
        int[] newIndices = new int[groupIndexStart[groups]];
        for (int activeFace = 0; activeFace < faceCount; activeFace++) {
            int from = 3 * triangleStart[activeFace];
            int length = 3 * triangleStart[activeFace + 1] - from;
            int group = groupByActiveFace[activeFace];
            if (group < 0) {
                continue;
            }
            System.arraycopy(originalIndices, from, newIndices, cursor[group], length);
            cursor[group] += length;
        }
        List<TagRange> ranges = new ArrayList<>();
        for (int group = 0; group < groups; group++) {
            int count = groupIndexStart[group + 1] - groupIndexStart[group];
            if (count > 0 || group == groups - 1 && ranges.isEmpty()) {
                ranges.add(new TagRange(tagByGroup[group], group, new Vector4f(colourByGroup[group]),
                        groupIndexStart[group], count));
            }
        }
        tagRanges = List.copyOf(ranges);
        surface.uploadIndices(newIndices, Platforms.gl().DYNAMIC_DRAW());
    }

    /**
     * Explicit colour override for a tag. Takes precedence over the
     * stable-hash fallback in {@link #resolveColor(String)}, and re-colours the tag's range at
     * once when {@link #setTags(Map)} already ran, so a palette swap can re-apply it every frame.
     *
     * @param tag tag name to override
     * @param rgba color the tag should render with; copied
     */
    public void setTagColor(String tag, Vector4f rgba) {
        tagColorOverrides.put(tag, new Vector4f(rgba));
        for (TagRange range : tagRanges) {
            if (range.tagName().equals(tag)) {
                range.color().set(rgba);
            }
        }
    }

    /** Remove all tag colour overrides. */
    public void clearTagColors() {
        tagColorOverrides.clear();
    }

    /** Restore the untagged single-draw-call rendering. */
    public void clearTags() {
        tagRanges = List.of();
        if (compiledMesh != null && compiledMesh.indices.length > 0) {
            surface.uploadIndices(compiledMesh.indices, Platforms.gl().DYNAMIC_DRAW());
        }
    }

    private Vector4f resolveColor(String tag) {
        Vector4f override = tagColorOverrides.get(tag);
        if (override != null) return new Vector4f(override);
        return Palette.entry(Scene.activePalette().patch, stableHash(tag)).toVector4f();
    }

    private static int stableHash(String s) {
        int h = 0;
        for (int i = 0; i < s.length(); i++) {
            h = HASH_PRIME * h + s.charAt(i);
        }
        return h;
    }

    /**
     * Whether the wireframe overlay pass is enabled.
     *
     * @return {@code true} when {@link #render(Camera3D)} should layer the
     *         wireframe edge overlay on top of the filled mesh
     */
    public boolean isWireframe() {
        return wireframe;
    }

    /**
     * Toggle the wireframe edge overlay drawn after the filled mesh.
     *
     * @param wireframe {@code true} to enable the overlay
     */
    public void setWireframe(boolean wireframe) {
        this.wireframe = wireframe;
    }

    /**
     * Whether the renderer uses an orthographic projection.
     *
     * @return {@code true} when the projection matrix is built as an
     *         orthographic view instead of a perspective one
     */
    public boolean isOrthographic() {
        return orthographic;
    }

    /**
     * Switch between perspective and orthographic projection. The half-height
     * of the orthographic frustum tracks the distance from the camera to its
     * target, so it visually matches the perspective FOV.
     *
     * @param orthographic {@code true} to render with an orthographic projection
     */
    public void setOrthographic(boolean orthographic) {
        this.orthographic = orthographic;
    }

    private void uploadCompiledMesh(int usage) {
        if (compiledMesh == null) {
            return;
        }

        surface.upload(VertexLayout.POSITION_NORMAL_UV, compiledMesh.vertices, compiledMesh.indices,
                usage);

        minBounds.set(compiledMesh.minBounds);
        maxBounds.set(compiledMesh.maxBounds);
        center.set(compiledMesh.center);
    }

    /**
     * A contiguous range inside the current EBO that all belongs to one tag.
     * The render loop iterates these, setting {@code solidColor} per range; {@code group} is the
     * face group {@link #setFaceGroups} drew it from, -1 for a tag.
     */
    public record TagRange(String tagName, int group, Vector4f color, int indexStart, int indexCount) {}

    /** One overlay line-draw pass: color + contiguous range in the feature-edge EBO. */
    public record FeatureEdgeRange(Vector4f color, int indexStart, int indexCount) {}

    /**
     * One category of overlay edges: a color and the edge keys (packed {@code
     * u<<32 | v}, low-endpoint in high bits) that should draw in that color.
     * Categories are drawn in the order supplied, so later ones overpaint
     * earlier ones where they share edges.
     */
    public record FeatureEdgeCategory(Color color, Collection<Long> edgeKeys) {}

    /**
     * Centre and reach of point clouds: fills {@code centroidDest} with the mean point and returns
     * the farthest point's distance from it, 0 for empty clouds.
     *
     * @param clouds point clouds measured together
     * @param centroidDest scratch vector filled with the centroid
     * @return radius around the centroid containing every point
     */
    public static float cloudRadius(List<PackedPoints> clouds, Vector3f centroidDest) {
        PackedPoints joined = PackedPoints.concat(clouds.toArray(PackedPoints[]::new));
        centroidDest.set(joined.centroid());
        return (float) joined.maxDistance(centroidDest);
    }
}
