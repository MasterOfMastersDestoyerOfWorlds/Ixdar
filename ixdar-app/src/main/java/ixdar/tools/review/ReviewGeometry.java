package ixdar.tools.review;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.paths.query.SurfacePicker;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.graphics.cameras.Camera3D;
import ixdar.graphics.render.model.HalfEdgeMeshRuntime;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.paths.SurfaceAnchors;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.scenes.model.ModelScene;

/** Index only tags that survive to the visible surface. */
final class ReviewGeometry {
    public final ModelScene scene;
    public final Map<String, int[]> vertices = new LinkedHashMap<>();
    public final Map<String, BitSet> faceMasks = new LinkedHashMap<>();
    public final MeshTopology mesh;
    public final MeshLabels labels;
    public final Map<Integer, List<String>> objects = new LinkedHashMap<>();
    private final Map<Integer, Integer> coverageByLine = new LinkedHashMap<>();

    ReviewGeometry(ModelScene scene) {
        this.scene = scene;
        mesh = scene.halfEdgeSurface();
        var bundle = scene.shownBundle();
        MeshLabels membership = bundle != null && bundle.mesh() == mesh ? MeshLabels.of(bundle) : null;
        labels = membership != null && membership.fits(mesh) ? membership : null;
        var coverage = scene.graph.faceContributions(mesh);
        if (!coverage.isEmpty()) {
            coverage.forEach((statement, faces) -> {
                if (statement.sourceLine <= 0 || faces.isEmpty()) {
                    return;
                }
                String name = "source/" + statement.path;
                BitSet selected = new BitSet();
                for (int face = faces.nextSetBit(0); face >= 0; face = faces.nextSetBit(face + 1)) {
                    for (int corner = 0; corner < mesh.faceVertexCount(face); corner++) {
                        selected.set(mesh.faceVertexAt(face, corner));
                    }
                }
                vertices.put(name, selected.stream().toArray());
                faceMasks.put(name, faces);
                objects.computeIfAbsent(statement.sourceLine, key -> new ArrayList<>()).add(name);
            });
            if (!faceMasks.isEmpty()) {
                return;
            }
        }
        Map<String, GraphNodeContext> visible = new LinkedHashMap<>();
        if (labels != null) {
            for (GraphNodeContext statement : scene.graph.topLevelStatements()) {
                String name = statement.nodeAssignmentId();
                boolean[] mask = labels.vertexMask(name, mesh);
                if (mask != null) {
                    visible.put(name, statement);
                    vertices.put(name, IntStream.range(0, mask.length)
                            .filter(index -> mask[index]).toArray());
                }
            }
        }
        visible.forEach((name, statement) -> {
            for (GraphNodeContext source : statement.contributors(true)) {
                if (source.sourceLine > 0) {
                    List<String> names = objects.computeIfAbsent(source.sourceLine, key -> new ArrayList<>());
                    if (!names.contains(name)) {
                        names.add(name);
                    }
                }
            }
        });
    }

    /**
     * Intersect the renderer's triangle fan on the GPU-selected face at pixel centre.
     * @param x pixel from left
     * @param y pixel from top
     * @param revision source key
     * @return nearest positive hit or null on a miss
     */
    public ReviewAnchor pick(int x, int y, String revision) {
        HalfEdgeMeshRuntime runtime = scene.surfaceRuntime();
        if (!runtime.facePickReady() || runtime.pickMesh != mesh) {
            runtime.uploadFacePickBuffer(mesh, new boolean[0]);
        }
        int activeFace = runtime.faceIndexAtPixel(scene.camera, x, y);
        Vector3f origin = new Vector3f();
        Vector3f direction = new Vector3f();
        if (activeFace < 0 || !runtime.rayThroughPixel(scene.camera, x, y, origin, direction)) {
            return null;
        }
        int face = mesh.faceIdAt(activeFace);
        SurfacePicker hit = new SurfacePicker();
        if (!hit.hitFace(mesh, face, origin, direction)) {
            return null;
        }
        SurfaceAnchors surface = new SurfaceAnchors(1);
        surface.bind(mesh, 0, face, hit.fanCorner - 1, hit.weightAtSecondCorner, hit.weightAtThirdCorner);
        Vector3f point = hit.point;
        List<String> names = new ArrayList<>();
        faceMasks.forEach((name, faces) -> {
            if (faces.get(face)) {
                names.add(name);
            }
        });
        if (labels != null) {
            for (int tag = 0; tag < labels.names.size(); tag++) {
                String name = labels.names.get(tag);
                if (labels.contains(tag, face) && !names.contains(name)) {
                    names.add(name);
                }
            }
        }
        List<Integer> lines = new ArrayList<>();
        objects.forEach((line, owners) -> {
            if (owners.stream().anyMatch(names::contains)) {
                lines.add(line);
            }
        });
        return new ReviewAnchor(revision, null, new ReviewCamera(scene.camera, runtime.isOrthographic()),
                x, y, surface.faceId[0], new int[]{surface.first[0], surface.second[0], surface.third[0]},
                new float[]{hit.weightAtFirstCorner, (float) surface.u[0], (float) surface.v[0]},
                new float[]{point.x, point.y, point.z}, names, lines);
    }

    /**
     * Prefer narrow coverage, then a placed feature over its prototype or a combined result.
     * @param source current DSL lines
     * @return ordering of candidate source lines
     */
    public Comparator<Integer> ranking(String[] source) {
        return Comparator.<Integer>comparingInt(line -> coverageByLine.computeIfAbsent(line, number -> {
            BitSet affected = new BitSet();
            for (String name : objects.get(number)) {
                if (faceMasks.containsKey(name)) {
                    affected.or(faceMasks.get(name));
                } else {
                    for (int vertex : vertices.get(name)) {
                        affected.set(vertex);
                    }
                }
            }
            return affected.cardinality();
        })).thenComparingInt(line -> {
                    String statement = source[line - 1];
                    if (statement.contains("transform_geometry(")) {
                        return 0;
                    }
                    return statement.contains("mesh_boolean(") || statement.contains("join_geometry(") ? 2 : 1;
                }).thenComparing(Comparator.reverseOrder());
    }

    /**
     * Fit an enclosing sphere to the union so even an end-on part remains visible after orbiting.
     * @param names visible objects
     * @param aspect remaining viewport aspect
     */
    public void frame(List<String> names, float aspect) {
        Vector3f lower = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f upper = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f point = new Vector3f();
        for (String name : names) {
            for (int vertex : vertices.get(name)) {
                mesh.vertexPosition(vertex, point);
                lower.min(point);
                upper.max(point);
            }
        }
        if (lower.isFinite()) {
            float radius = lower.distance(upper) / 2;
            scene.camera.frame(lower.lerp(upper, 0.5f), radius, Camera3D.DEFAULT_FRAME_PADDING, aspect);
        }
    }
}
