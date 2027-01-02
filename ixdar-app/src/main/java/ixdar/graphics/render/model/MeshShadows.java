package ixdar.graphics.render.model;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import ixdar.platform.gl.DecodedImage;

/**
 * Two orthographic depth maps for a static mesh, in the mesh's own coordinates.
 * RG stores the nearest surface toward the key, BA the nearest toward the sky.
 * Both use unsigned 16-bit depths with zero reserved for empty space.
 */
public final class MeshShadows {
    public static final int SIZE = 1536;
    public static final String SAMPLER = "shadowDepth";
    private static final int MAX_DEPTH = 65535;
    private static final int SKY_OFFSET = 2;
    private static final int BYTE_BITS = 8;
    private static final float MARGIN = 1.02f;
    private static final float HALF = 0.5f;
    private static final float KEY_X = 0.84f;
    private static final float KEY_Z = -0.27f;
    private static final float SKY_X = -0.22f;
    private static final float SKY_Z = 0.18f;

    public final Matrix4f key = new Matrix4f();
    public final Matrix4f sky = new Matrix4f();
    public final DecodedImage image;

    /**
     * Rasterize each projection once per mesh upload. Camera movement needs no rebuild.
     *
     * @param mesh triangle list with interleaved positions in the viewer's vertex layout
     * @param size side length of the square maps in texels
     * @throws IllegalArgumentException for an empty map or a degenerate mesh bound
     */
    public MeshShadows(HalfEdgeCompiledMeshData mesh, int size) {
        if (size <= 0 || !(mesh.radius > 0)) {
            throw new IllegalArgumentException("Mesh shadows need nonempty maps and a positive mesh radius");
        }
        image = new DecodedImage(new byte[size * size * DecodedImage.BYTES_PER_PIXEL], size, size);
        float scale = HALF / (mesh.radius * MARGIN);
        for (Matrix4f light : new Matrix4f[] {key, sky}) {
            Vector3f direction = light == key ? new Vector3f(KEY_X, 1, KEY_Z) : new Vector3f(SKY_X, 1, SKY_Z);
            light.translation(HALF, HALF, HALF).scale(scale)
                    .lookAt(new Vector3f(), direction.negate(), new Vector3f(0, 1, 0))
                    .translate(-mesh.center.x, -mesh.center.y, -mesh.center.z);
            Vector3f[] corner = {new Vector3f(), new Vector3f(), new Vector3f()};
            for (int index = 0; index < mesh.indices.length; index += corner.length) {
                for (int i = 0; i < corner.length; i++) {
                    int start = mesh.indices[index + i] * HalfEdgeMeshRuntime.VERTEX_STRIDE;
                    Vector3f point = corner[i].set(mesh.vertices[start], mesh.vertices[start + 1], mesh.vertices[start + 2]);
                    light.transformPosition(point);
                    point.x = point.x * size - HALF;
                    point.y = point.y * size - HALF;
                }
                rasterize(corner[0], corner[1], corner[2], light == key ? 0 : SKY_OFFSET);
            }
        }
    }

    /**
     * Interpolate depth at texel centres for either winding, including thin two-sided surfaces.
     *
     * @param a first projected corner
     * @param b second projected corner
     * @param c third projected corner
     * @param channel high byte of the selected depth pair
     */
    private void rasterize(Vector3f a, Vector3f b, Vector3f c, int channel) {
        int size = image.width;
        Vector3f lower = new Vector3f(a).min(b).min(c).ceil();
        Vector3f upper = new Vector3f(a).max(b).max(c).floor();
        int left = Math.max(0, (int) lower.x);
        int right = Math.min(size - 1, (int) upper.x);
        int bottom = Math.max(0, (int) lower.y);
        int top = Math.min(size - 1, (int) upper.y);
        float bx = b.x - a.x;
        float by = b.y - a.y;
        float cx = c.x - a.x;
        float cy = c.y - a.y;
        float area = bx * cy - by * cx;
        if (area == 0 || left > right) {
            return;
        }
        byte[] pixels = image.rgba;
        for (int y = bottom; y <= top; y++) {
            for (int x = left; x <= right; x++) {
                float u = ((x - a.x) * cy - (y - a.y) * cx) / area;
                float v = (bx * (y - a.y) - by * (x - a.x)) / area;
                if (u < 0 || v < 0 || u + v > 1) {
                    continue;
                }
                int offset = (y * size + x) * DecodedImage.BYTES_PER_PIXEL + channel;
                int depth = Math.round(MAX_DEPTH * (a.z + u * (b.z - a.z) + v * (c.z - a.z)));
                int previous = (Byte.toUnsignedInt(pixels[offset]) << BYTE_BITS) | Byte.toUnsignedInt(pixels[offset + 1]);
                if (depth > previous) {
                    pixels[offset] = (byte) (depth >>> BYTE_BITS);
                    pixels[offset + 1] = (byte) depth;
                }
            }
        }
    }
}
