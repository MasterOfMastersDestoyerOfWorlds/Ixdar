package ixdar.gui.ui;

import ixdar.graphics.render.sdf.ShaderDrawable;
import ixdar.graphics.render.shaders.ShaderProgram.ShaderType;

/** The ring and its pointer share the same counterclockwise angle from red. */
public final class ColorWheel extends ShaderDrawable {
    public static final double TURN = Math.PI * 2;
    public float hue;
    public boolean dragging;

    /** Bind the hue wheel shader for this control. */
    public ColorWheel() {
        shader = ShaderType.ColorWheel.getShader();
    }

    @Override
    protected void setUniforms() {
        shader.setFloat("hue", hue);
    }

    /**
     * Keep tracking angle outside the ring until release. The exact centre has no hue.
     * @param x framebuffer x
     * @param y framebuffer y, increasing upwards
     */
    public void select(float x, float y) {
        if (x != center.x || y != center.y) {
            double turns = Math.atan2(y - center.y, x - center.x) / TURN;
            hue = (float) (turns - Math.floor(turns));
        }
    }
}
