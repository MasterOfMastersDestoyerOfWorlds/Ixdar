package ixdar.nodegraph.nodes.curve;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.representation.HalfEdgeMesh;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.representation.TriangleGeometry;

/** Narayan2023 section 3. Implicit Voronoi partition of the root, transported by the same
 * center and two neighboring perimeter weights as the enclosed strands. */
final class TubeSites {
    public final PackedPoints paths;
    public final int count;

    TubeSites(TubeSections[] rings, int count, int seed) {
        if (count < 0 || count > 256) {
            throw new IllegalArgumentException("Choose between 0 and 256 clumps.");
        }
        this.count = count;
        paths = new PackedPoints(Math.multiplyExact(count, rings.length));
        Random random = new Random(seed);
        Vector3f candidate = new Vector3f();
        for (int site = 0; site < count; site++) {
            double best = -1;
            double turn = 0;
            float radius = 0;
            for (int draw = 0; draw <= site; draw++) {
                double angle = random.nextDouble();
                float r = (float) Math.sqrt(random.nextDouble());
                rings[0].sample(angle, r, candidate);
                int neighbor = paths.nearest(candidate, 0, site);
                double distance = neighbor < 0 ? 0 : paths.distanceSquared(neighbor, candidate);
                if (distance > best) {
                    turn = angle;
                    radius = r;
                    best = distance;
                }
            }
            for (int i = 0; i < rings.length; i++) {
                rings[i].sample(turn, radius, candidate);
                paths.set(i * count + site, candidate);
            }
        }
    }

    public HalfEdgeMesh envelopes(TubeSections[] rings, float taper) {
        TubeSections root = rings[0];
        float[] weights = new float[3];
        HalfEdgeMesh mesh = new HalfEdgeMesh();
        int last = rings.length - 1;
        Vector3f point = new Vector3f();
        Vector3f target = new Vector3f();
        for (int site = 0; site < count; site++) {
            List<Vector3f> polygon = new ArrayList<>();
            for (int i = 0; i < root.ring().size(); i++) {
                polygon.add(root.ring().at(i));
            }
            Vector3f origin = paths.at(site);
            for (int other = 0; other < count && !polygon.isEmpty(); other++) {
                if (other == site) {
                    continue;
                }
                Vector3f neighbor = paths.at(other);
                List<Vector3f> clipped = new ArrayList<>();
                Vector3f previous = polygon.getLast();
                float before = previous.distanceSquared(origin) - previous.distanceSquared(neighbor);
                for (Vector3f current : polygon) {
                    float after = current.distanceSquared(origin) - current.distanceSquared(neighbor);
                    if (before * after < 0) {
                        clipped.add(new Vector3f(previous).lerp(current, before / (before - after)));
                    }
                    if (after <= 0) {
                        clipped.add(current);
                    }
                    previous = current;
                    before = after;
                }
                polygon = clipped;
            }
            int size = polygon.size();
            if (size < 3) {
                throw new IllegalArgumentException("Clumps need a convex, planar root. Reduce the number of sites.");
            }
            int[][] rows = new int[rings.length][size];
            boolean pointed = taper == 1;
            int tip = pointed ? mesh.addVertex(paths.get(last * count + site, target)) : -1;
            for (int j = 0; j < size; j++) {
                double best = -Double.MAX_VALUE;
                double turn = 0;
                float radius = 0;
                int fanSize = root.ring().size();
                for (int i = 0; i < fanSize; i++) {
                    if (!TriangleGeometry.barycentric(root.center(), root.ring().at(i),
                            root.ring().at((i + 1) % fanSize), polygon.get(j), weights)) {
                        continue;
                    }
                    float u = weights[1];
                    float v = weights[2];
                    double score = Math.min(weights[0], Math.min(u, v));
                    if (score > best) {
                        best = score;
                        radius = Math.clamp(u + v, 0f, 1f);
                        double fraction = radius == 0 ? 0 : Math.clamp(v / radius, 0f, 1f);
                        turn = ((i + fraction) / fanSize) % 1;
                    }
                }
                for (int i = 0; i <= last; i++) {
                    rings[i].sample(turn, radius, point);
                    float amount = taper * i / last;
                    rows[i][j] = pointed && i == last ? tip
                            : mesh.addVertex(point.lerp(paths.get(i * count + site, target), amount));
                }
            }
            for (int i = 1; i <= last; i++) {
                for (int j = 0; j < size; j++) {
                    int k = (j + 1) % size;
                    if (pointed && i == last) {
                        mesh.addFace(rows[i - 1][j], rows[i - 1][k], tip);
                    } else {
                        mesh.addFace(rows[i - 1][j], rows[i - 1][k], rows[i][k], rows[i][j]);
                    }
                }
            }
        }
        return mesh;
    }
}
