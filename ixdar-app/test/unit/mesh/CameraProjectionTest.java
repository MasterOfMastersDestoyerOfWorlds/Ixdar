package unit.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ixdar.graphics.cameras.Bounds;
import ixdar.graphics.cameras.Camera3D;

/**
 * The one 3D projection: the orthographic view is as tall as the perspective one at the orbit
 * target, so toggling it keeps the target plane where it was. Projecting points to pixels is
 * covered through the runtime by {@link PixelPickProjectTest}.
 */
class CameraProjectionTest {
    private static final float NEAR_PLANE = 0.05f;
    private static final float FAR_PLANE = 50f;
    private static final float NDC_TOLERANCE = 1e-5f;
    private static final float ORBIT_DISTANCE = 4f;
    private static final float AZIMUTH = 0.7f;
    private static final float ELEVATION = 0.3f;

    private Camera3D camera;

    /** An orbit camera looking at a point off the origin. */
    @BeforeEach
    void buildOrbit() {
        camera = new Camera3D(new Vector3f(), 0f, 0f);
        camera.setTarget(new Vector3f(0.5f, -0.2f, 1f));
        camera.setOrbit(AZIMUTH, ELEVATION, ORBIT_DISTANCE);
    }

    @Test
    void theOrthographicViewMatchesThePerspectiveViewOnTheTargetPlane() {
        Vector3f right = new Vector3f(camera.position).sub(camera.target).cross(camera.up).normalize();
        Vector3f onTargetPlane = new Vector3f(camera.target).add(new Vector3f(camera.up).mul(0.6f))
                .add(right.mul(-0.4f));
        Vector4f perspective = clip(false, onTargetPlane);
        Vector4f orthographic = clip(true, onTargetPlane);
        assertEquals(perspective.x / perspective.w, orthographic.x / orthographic.w, NDC_TOLERANCE);
        assertEquals(perspective.y / perspective.w, orthographic.y / orthographic.w, NDC_TOLERANCE);
    }

    @Test
    void framedTargetStaysAtTheVisibleCentreThroughOrbitAndProjectionChanges() {
        Bounds visible = new Bounds(0, 40, 620, 960, "scene");
        float aspect = camera.frameBounds(visible, 1000, 1000);
        assertEquals(0.62f, aspect, NDC_TOLERANCE);
        camera.frame(new Vector3f(1, 2, 3), 1, Camera3D.DEFAULT_FRAME_PADDING, aspect);
        for (boolean orthographic : new boolean[]{false, true}) {
            camera.setOrbit(camera.azimuth + AZIMUTH, ELEVATION, camera.distance);
            Vector4f point = clip(orthographic, camera.target);
            assertEquals(-0.38f, point.x / point.w, NDC_TOLERANCE);
            assertEquals(0.04f, point.y / point.w, NDC_TOLERANCE);
        }
        camera.projectionCenter.zero();
        Vector4f restored = clip(false, camera.target);
        assertEquals(0, restored.x / restored.w, NDC_TOLERANCE);
        assertEquals(0, restored.y / restored.w, NDC_TOLERANCE);
    }

    @Test
    void updateProjectionRebuildsTheCameraMatrix() {
        camera.frameBounds(new Bounds(0, 0, 800, 400, "projection"), 800, 400);
        assertSame(camera.projection, camera.updateProjection(false, NEAR_PLANE, FAR_PLANE));
        assertEquals(0f, camera.projection.m33(), NDC_TOLERANCE);
        assertSame(camera.projection, camera.updateProjection(true, NEAR_PLANE, FAR_PLANE));
        assertEquals(1f, camera.projection.m33(), NDC_TOLERANCE);
        assertEquals(0f, camera.projection.m23(), NDC_TOLERANCE);
    }

    private Vector4f clip(boolean orthographic, Vector3f world) {
        Vector4f point = new Vector4f(world, 1f);
        camera.view.transform(point);
        return camera.updateProjection(orthographic, NEAR_PLANE, FAR_PLANE).transform(point);
    }
}
