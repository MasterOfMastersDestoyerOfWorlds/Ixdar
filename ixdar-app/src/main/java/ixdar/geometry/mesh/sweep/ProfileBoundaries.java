package ixdar.geometry.mesh.sweep;

import java.util.Map;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.quadlayout.embedding.model.EmbeddedPatch;

/** Shared path classification and analytic measurements before discrete mesh comparisons. */
final class ProfileBoundaries {
    private static final int INTERVALS = 16;
    final boolean[] creaseEdges;

    ProfileBoundaries(ProfileNetwork network, MeshTopology mesh, int[][] paths, float size, Map<String, Number> report) {
        Vector3f point = new Vector3f();
        var layout = network.layout;
        var cells = SurfaceContinuity.connect(network);
        int[][] sides = new int[paths.length][2];
        for (var patch : layout.patches) {
            for (int side = 0; side < EmbeddedPatch.SIDES; side++) {
                var ids = patch.sideArcIds.get(side);
                if (!ids.isEmpty()) {
                    var arc = layout.arcs.get(ids.getFirst());
                    sides[arc.arcId][arc.leftPatchId == patch.patchId ? 0 : 1] = side;
                }
            }
        }
        creaseEdges = new boolean[mesh.edgeCount()];
        float gap = 0, raw = 0, solved = 0;
        int worst = -1;
        int analytic = 0;
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();
        Vector3f c = new Vector3f();
        Vector3f d = new Vector3f();
        for (var arc : layout.arcs) {
            int id = arc.arcId;
            int[] path = paths[id];
            int left = sides[id][0];
            int right = sides[id][1];
            boolean forward = layout.patches.get(arc.leftPatchId).cornerNodeId(left) == arc.startNodeId;
            for (int i = 0; i < path.length; i++) {
                network.evaluateArc(arc, i / (float) (path.length - 1), point);
                gap = Math.max(gap, point.distance(mesh.vertexPosition(path[i], a)) / size);
            }
            if (network.creases.contains(id)) {
                for (int i = 1; i < path.length; i++) {
                    creaseEdges[mesh.edgeBetween(path[i - 1], path[i])] = true;
                }
                continue;
            }
            if (cells[arc.leftPatchId].trimmed() || cells[arc.rightPatchId].trimmed()
                    || network.circularCells.contains(arc.leftPatchId) || network.circularCells.contains(arc.rightPatchId)
                    || network.subdivisions.containsKey(arc.leftPatchId) || network.subdivisions.containsKey(arc.rightPatchId)) {
                continue;
            }
            analytic++;
            for (int i = 1; i < INTERVALS; i++) {
                float t = i / (float) INTERVALS;
                cells[arc.leftPatchId].correction(left, forward ? t : 1 - t, null, a, b);
                cells[arc.rightPatchId].correction(right, forward ? 1 - t : t, null, c, d);
                float angle = (float) Math.toDegrees(Math.atan2(a.cross(c, point).length(), a.dot(c)));
                if (angle > raw) {
                    worst = id;
                    raw = angle;
                }
                solved = Math.max(solved, (float) Math.toDegrees(Math.atan2(b.cross(d, point).length(), b.dot(d))));
            }
        }
        report.put("creaseArcs", network.creases.size());
        report.put("extraordinaryNodes", layout.nodes.stream().filter(n -> layout.degree(n.nodeId) != EmbeddedPatch.SIDES).count());
        report.put("arcs", paths.length);
        report.put("patches", cells.length);
        report.put("maxBoundaryDeviation", gap);
        report.put("maxCoonsDegrees", raw);
        report.put("worstCoonsArc", worst);
        report.put("analyticSmoothArcs", analytic);
        report.put("meshOnlySmoothArcs", paths.length - network.creases.size() - analytic);
        report.put("maxSolvedDegrees", solved);
    }
}
