package ixdar.tools.review;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

import org.joml.Vector3f;

import ixdar.graphics.cameras.Camera3D;

/** A copy of the camera pose and lens at the instant of a pick or capture. */
final class ReviewCamera {
    public final Vector3f position;
    public final Vector3f target;
    public final Vector3f up;
    public final Vector3f orbitTarget;
    public final float azimuth;
    public final float elevation;
    public final float distance;
    public final float roll;
    public final float fov;
    public final boolean orthographic;

    ReviewCamera(Camera3D camera, boolean orthographic) {
        position = new Vector3f(camera.position);
        target = new Vector3f(camera.target);
        up = new Vector3f(camera.up);
        orbitTarget = new Vector3f(camera.orbitTarget);
        azimuth = camera.azimuth;
        elevation = camera.elevation;
        distance = camera.distance;
        roll = camera.roll;
        fov = (float) camera.fov;
        this.orthographic = orthographic;
    }

    ReviewCamera(DataInput input) throws IOException {
        position = vector(input);
        target = vector(input);
        up = vector(input);
        orbitTarget = vector(input);
        azimuth = input.readFloat();
        elevation = input.readFloat();
        distance = input.readFloat();
        roll = input.readFloat();
        fov = input.readFloat();
        orthographic = input.readBoolean();
    }

    private static Vector3f vector(DataInput input) throws IOException {
        return new Vector3f(input.readFloat(), input.readFloat(), input.readFloat());
    }

    /**
     * Store the pose independently of the renderer.
     * @param output evidence stream
     * @throws IOException on write failure
     */
    public void write(DataOutput output) throws IOException {
        for (Vector3f vector : new Vector3f[]{position, target, up, orbitTarget}) {
            output.writeFloat(vector.x);
            output.writeFloat(vector.y);
            output.writeFloat(vector.z);
        }
        output.writeFloat(azimuth);
        output.writeFloat(elevation);
        output.writeFloat(distance);
        output.writeFloat(roll);
        output.writeFloat(fov);
        output.writeBoolean(orthographic);
    }
}
