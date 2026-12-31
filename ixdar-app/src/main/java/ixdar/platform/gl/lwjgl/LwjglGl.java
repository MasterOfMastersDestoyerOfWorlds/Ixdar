package ixdar.platform.gl.lwjgl;

import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MAJOR;
import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MINOR;
import static org.lwjgl.glfw.GLFW.GLFW_FALSE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_CORE_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_FORWARD_COMPAT;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZABLE;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.GLFW_VISIBLE;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetMouseButton;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwMakeContextCurrent;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;
import static org.lwjgl.opengl.GL11.GL_BLEND;
import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT;
import static org.lwjgl.opengl.GL11.GL_DEPTH_TEST;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_LINEAR_MIPMAP_LINEAR;
import static org.lwjgl.opengl.GL11.GL_LINES;
import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_REPEAT;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_RGBA8;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_TRIANGLES;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_INT;
import static org.lwjgl.opengl.GL11.glBindTexture;
import static org.lwjgl.opengl.GL11.glBlendFunc;
import static org.lwjgl.opengl.GL11.glClear;
import static org.lwjgl.opengl.GL11.glClearColor;
import static org.lwjgl.opengl.GL11.glDeleteTextures;
import static org.lwjgl.opengl.GL11.glDisable;
import static org.lwjgl.opengl.GL11.glDrawArrays;
import static org.lwjgl.opengl.GL11.glDrawElements;
import static org.lwjgl.opengl.GL11.glEnable;
import static org.lwjgl.opengl.GL11.glGenTextures;
import static org.lwjgl.opengl.GL11.glLineWidth;
import static org.lwjgl.opengl.GL11.glReadPixels;
import static org.lwjgl.opengl.GL11.glTexImage2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL11.glViewport;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;
import static org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15.GL_DYNAMIC_DRAW;
import static org.lwjgl.opengl.GL15.GL_ELEMENT_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15.GL_STATIC_DRAW;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL15.glBufferData;
import static org.lwjgl.opengl.GL15.glBufferSubData;
import static org.lwjgl.opengl.GL15.glDeleteBuffers;
import static org.lwjgl.opengl.GL15.glGenBuffers;
import static org.lwjgl.opengl.GL20.GL_ACTIVE_UNIFORMS;
import static org.lwjgl.opengl.GL20.GL_ATTACHED_SHADERS;
import static org.lwjgl.opengl.GL20.GL_COMPILE_STATUS;
import static org.lwjgl.opengl.GL20.GL_FLOAT_VEC2;
import static org.lwjgl.opengl.GL20.GL_FLOAT_VEC4;
import static org.lwjgl.opengl.GL20.GL_FRAGMENT_SHADER;
import static org.lwjgl.opengl.GL20.GL_LINK_STATUS;
import static org.lwjgl.opengl.GL20.GL_SAMPLER_2D;
import static org.lwjgl.opengl.GL20.GL_VERTEX_SHADER;
import static org.lwjgl.opengl.GL20.glAttachShader;
import static org.lwjgl.opengl.GL20.glCompileShader;
import static org.lwjgl.opengl.GL20.glCreateProgram;
import static org.lwjgl.opengl.GL20.glCreateShader;
import static org.lwjgl.opengl.GL20.glDeleteProgram;
import static org.lwjgl.opengl.GL20.glDeleteShader;
import static org.lwjgl.opengl.GL20.glDetachShader;
import static org.lwjgl.opengl.GL20.glEnableVertexAttribArray;
import static org.lwjgl.opengl.GL20.glGetActiveUniform;
import static org.lwjgl.opengl.GL20.glGetAttribLocation;
import static org.lwjgl.opengl.GL20.glGetProgramInfoLog;
import static org.lwjgl.opengl.GL20.glGetProgramiv;
import static org.lwjgl.opengl.GL20.glGetShaderInfoLog;
import static org.lwjgl.opengl.GL20.glGetShaderiv;
import static org.lwjgl.opengl.GL20.glGetUniformLocation;
import static org.lwjgl.opengl.GL20.glGetUniformfv;
import static org.lwjgl.opengl.GL20.glLinkProgram;
import static org.lwjgl.opengl.GL20.glShaderSource;
import static org.lwjgl.opengl.GL20.glUniform1f;
import static org.lwjgl.opengl.GL20.glUniform1i;
import static org.lwjgl.opengl.GL20.glUniform2fv;
import static org.lwjgl.opengl.GL20.glUniform3fv;
import static org.lwjgl.opengl.GL20.glUniform4fv;
import static org.lwjgl.opengl.GL20.glUniformMatrix4fv;
import static org.lwjgl.opengl.GL20.glUseProgram;
import static org.lwjgl.opengl.GL20.glVertexAttribPointer;
import static org.lwjgl.opengl.GL30.glBindFragDataLocation;
import static org.lwjgl.opengl.GL30.glBindVertexArray;
import static org.lwjgl.opengl.GL30.glDeleteVertexArrays;
import static org.lwjgl.opengl.GL30.glGenVertexArrays;
import static org.lwjgl.opengl.GL30.glGenerateMipmap;
import static org.lwjgl.system.MemoryUtil.NULL;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import ixdar.graphics.render.color.Color;
import ixdar.graphics.render.shaders.ShaderProgram;
import ixdar.platform.gl.Gl;
import ixdar.platform.gl.IxBuffer;
import ixdar.platform.input.MouseButtons;

/**
 * The desktop OpenGL 3.3 core backend over LWJGL. It draws into the context current on the calling
 * thread: the window's, or, for headless runs, the hidden window it creates itself.
 */
public class LwjglGl implements Gl {
    public static final int RGBA_BYTES_PER_PIXEL = 4;
    public static final int BYTE_MASK = 0xFF;
    public static final int ALPHA_SHIFT = 24;
    public static final int RED_SHIFT = 16;
    public static final int MAT4_FLOATS = 16;
    public static final int GREEN_SHIFT = 8;
    public static final int ALPHA_BYTE_OFFSET = 3;
    public static final int GL_VERSION_MAJOR = 3;
    public static final int GL_VERSION_MINOR = 3;

    private static int staticId = 0;

    /** The hidden window this GL created for an offscreen context, or {@code NULL} when it has none. */
    public long offscreenWindow = NULL;

    private int id = staticId++;
    private final ArrayList<ShaderProgram> shaders = new ArrayList<>();

    /**
     * Draw into the context a window has already made current on the drawing thread.
     */
    public LwjglGl() {
    }

    /**
     * Create a hidden {@code width x height} GLFW window and make its OpenGL 3.3 core context
     * current, for rendering with no visible window.
     *
     * @param width offscreen framebuffer width in pixels
     * @param height offscreen framebuffer height in pixels
     * @throws RuntimeException if GLFW or the hidden window cannot be created
     */
    public LwjglGl(int width, int height) {
        GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) {
            throw new RuntimeException("Failed to initialize GLFW");
        }
        configureWindow(false);
        offscreenWindow = glfwCreateWindow(width, height, "Headless Render", NULL, NULL);
        if (offscreenWindow == NULL) {
            glfwTerminate();
            throw new RuntimeException("Failed to create headless window");
        }
        glfwMakeContextCurrent(offscreenWindow);
        createCapabilities();
    }

    /**
     * Request the same core context for both desktop and offscreen rendering.
     *
     * @param visible whether the window is visible and resizable
     */
    public static void configureWindow(boolean visible) {
        int enabled = visible ? GLFW_TRUE : GLFW_FALSE;
        glfwWindowHint(GLFW_VISIBLE, enabled);
        glfwWindowHint(GLFW_RESIZABLE, enabled);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, GL_VERSION_MAJOR);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, GL_VERSION_MINOR);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
    }

    /**
     * Destroy the hidden window, if this GL created one, and terminate GLFW.
     */
    public void shutdown() {
        if (offscreenWindow != NULL) {
            glfwDestroyWindow(offscreenWindow);
            offscreenWindow = NULL;
        }
        glfwTerminate();
    }

    @Override
    public ArrayList<ShaderProgram> getShaders() {
        return shaders;
    }

    @Override
    public void addShader(ShaderProgram shader) {
        shaders.add(shader);
    }

    @Override
    public void viewport(int x, int y, int w, int h) {
        glViewport(x, y, w, h);
    }

    @Override
    public void clearColor(float r, float g, float b, float a) {
        glClearColor(r, g, b, a);
    }

    @Override
    public void clear(int mask) {
        glClear(mask);
    }

    @Override
    public int createProgram() {
        return glCreateProgram();
    }

    @Override
    public int createShader(int type) {
        return glCreateShader(type);
    }

    @Override
    public void shaderSource(int shader, String src) {
        glShaderSource(shader, src);
    }

    @Override
    public void compileShader(int shader) {
        glCompileShader(shader);
    }

    @Override
    public int getShaderiv(int shader, int pname) {
        IntBuffer buf = BufferUtils.createIntBuffer(1);
        glGetShaderiv(shader, pname, buf);
        return buf.get(0);
    }

    @Override
    public String getShaderInfoLog(int shader) {
        return glGetShaderInfoLog(shader);
    }

    @Override
    public void attachShader(int program, int shader) {
        glAttachShader(program, shader);
    }

    @Override
    public void linkProgram(int program) {
        glLinkProgram(program);
    }

    @Override
    public int getProgramiv(int program, int pname) {
        IntBuffer buf = BufferUtils.createIntBuffer(1);
        glGetProgramiv(program, pname, buf);
        return buf.get(0);
    }

    @Override
    public String getProgramInfoLog(int program) {
        return glGetProgramInfoLog(program);
    }

    @Override
    public void useProgram(int program) {
        glUseProgram(program);
    }

    @Override
    public void deleteShader(int shader) {
        glDeleteShader(shader);
    }

    @Override
    public void deleteProgram(int program) {
        glDeleteProgram(program);
    }

    @Override
    public int genBuffer() {
        return glGenBuffers();
    }

    @Override
    public void bindArrayBuffer(int buffer) {
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
    }

    @Override
    public void bufferDataArray(IxBuffer data, int usage) {
        glBufferData(GL_ARRAY_BUFFER, ((DefaultBuffer) data).getFloatBuffer(), usage);
    }

    @Override
    public void bufferDataArray(float[] data, int usage) {
        glBufferData(GL_ARRAY_BUFFER, data, usage);
    }

    @Override
    public void enableVertexAttribArray(int index) {
        glEnableVertexAttribArray(index);
    }

    @Override
    public void vertexAttribPointer(int index, int size, int type, boolean normalized, int stride, int pointer) {
        glVertexAttribPointer(index, size, type, normalized, stride, pointer);
    }

    @Override
    public int genVertexArray() {
        return glGenVertexArrays();
    }

    @Override
    public void bindVertexArray(int vao) {
        glBindVertexArray(vao);
    }

    @Override
    public void drawArrays(int mode, int first, int count) {
        glDrawArrays(mode, first, count);
    }

    @Override
    public void drawElements(int mode, int count, int type, int indicesOffsetBytes) {
        glDrawElements(mode, count, type, indicesOffsetBytes);
    }

    @Override
    public int getUniformLocation(int program, String name) {
        return glGetUniformLocation(program, name);
    }

    @Override
    public void uniform1f(int loc, float v) {
        glUniform1f(loc, v);
    }

    @Override
    public void uniform1i(int loc, int v) {
        glUniform1i(loc, v);
    }

    @Override
    public void uniform2fv(int loc, IxBuffer buf) {
        glUniform2fv(loc, ((DefaultBuffer) buf).getFloatBuffer());
    }

    @Override
    public void uniform3fv(int loc, IxBuffer buf) {
        glUniform3fv(loc, ((DefaultBuffer) buf).getFloatBuffer());
    }

    @Override
    public void uniform4fv(int loc, IxBuffer buf) {
        glUniform4fv(loc, ((DefaultBuffer) buf).getFloatBuffer());
    }

    @Override
    public void uniformMatrix4fv(int loc, boolean transpose, IxBuffer buf) {
        glUniformMatrix4fv(loc, transpose, ((DefaultBuffer) buf).getFloatBuffer());
    }

    @Override
    public int genTexture() {
        return glGenTextures();
    }

    @Override
    public void deleteTexture(int id) {
        glDeleteTextures(id);
    }

    @Override
    public void bindTexture2D(int id) {
        glBindTexture(GL_TEXTURE_2D, id);
    }

    @Override
    public void texParameteri(int target, int pname, int param) {
        glTexParameteri(target, pname, param);
    }

    @Override
    public void texImage2D(int target, int level, int internalFormat, int width, int height, int border, int format,
            int type, ByteBuffer data) {
        glTexImage2D(target, level, internalFormat, width, height, border, format, type, data);
    }

    @Override
    public void generateMipmap(int target) {
        glGenerateMipmap(target);
    }

    @Override
    public int COLOR_BUFFER_BIT() {
        return GL_COLOR_BUFFER_BIT;
    }

    @Override
    public int TRIANGLES() {
        return GL_TRIANGLES;
    }

    @Override
    public int ARRAY_BUFFER() {
        return GL_ARRAY_BUFFER;
    }

    @Override
    public int ELEMENT_ARRAY_BUFFER() {
        return GL_ELEMENT_ARRAY_BUFFER;
    }

    @Override
    public int STATIC_DRAW() {
        return GL_STATIC_DRAW;
    }

    @Override
    public int FLOAT() {
        return GL_FLOAT;
    }

    @Override
    public int FRAGMENT_SHADER() {
        return GL_FRAGMENT_SHADER;
    }

    @Override
    public int VERTEX_SHADER() {
        return GL_VERTEX_SHADER;
    }

    @Override
    public int TEXTURE_2D() {
        return GL_TEXTURE_2D;
    }

    @Override
    public int LINES() {
        return GL_LINES;
    }

    @Override
    public void lineWidth(float width) {
        glLineWidth(width);
    }

    @Override
    public int RGBA() {
        return GL_RGBA;
    }

    @Override
    public int RGBA8() {
        return GL_RGBA8;
    }

    @Override
    public int UNSIGNED_BYTE() {
        return GL_UNSIGNED_BYTE;
    }

    @Override
    public int UNSIGNED_INT() {
        return GL_UNSIGNED_INT;
    }

    @Override
    public int TEXTURE_WRAP_S() {
        return org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
    }

    @Override
    public int TEXTURE_WRAP_T() {
        return org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
    }

    @Override
    public int TEXTURE_MIN_FILTER() {
        return org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
    }

    @Override
    public int TEXTURE_MAG_FILTER() {
        return org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
    }

    @Override
    public int LINEAR() {
        return GL_LINEAR;
    }

    @Override
    public int REPEAT() {
        return GL_REPEAT;
    }

    @Override
    public boolean getMouseButton(long window, MouseButtons mouseButton) {
        if (offscreenWindow != NULL) {
            return false;
        }
        int state = glfwGetMouseButton(window, GLFW_MOUSE_BUTTON_LEFT);
        return state == GLFW_PRESS;
    }

    @Override
    public int SRC_ALPHA() {
        return GL_SRC_ALPHA;
    }

    @Override
    public int ONE_MINUS_SRC_ALPHA() {
        return GL_ONE_MINUS_SRC_ALPHA;
    }

    @Override
    public int BLEND() {
        return GL_BLEND;
    }

    @Override
    public void blendFunc(int SRC_ALPHA, int ONE_MINUS_SRC_ALPHA) {
        glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
    }

    @Override
    public void enable(int blend) {
        glEnable(blend);
    }

    @Override
    public void disable(int depthTest) {
        glDisable(depthTest);
    }

    @Override
    public void depthMask(boolean flag) {
        org.lwjgl.opengl.GL11.glDepthMask(flag);
    }

    @Override
    public void depthFunc(int func) {
        org.lwjgl.opengl.GL11.glDepthFunc(func);
    }

    @Override
    public void polygonOffset(float factor, float units) {
        org.lwjgl.opengl.GL11.glPolygonOffset(factor, units);
    }

    @Override
    public int POLYGON_OFFSET_FILL() {
        return org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_FILL;
    }

    @Override
    public int LEQUAL() {
        return org.lwjgl.opengl.GL11.GL_LEQUAL;
    }

    @Override
    public void createCapabilities() {
        org.lwjgl.opengl.GL.createCapabilities();
    }

    @Override
    public int DEPTH_TEST() {
        return GL_DEPTH_TEST;
    }

    @Override
    public int DEPTH_BUFFER_BIT() {
        return GL_DEPTH_BUFFER_BIT;
    }

    @Override
    public int genVertexArrays() {
        return glGenVertexArrays();
    }

    @Override
    public void deleteVertexArrays(int id) {
        glDeleteVertexArrays(id);
    }

    @Override
    public int genBuffers() {
        return glGenBuffers();
    }

    @Override
    public void bindBuffer(int target, int id) {
        glBindBuffer(target, id);
    }

    @Override
    public void bufferData(int target, IxBuffer data, int usage) {
        glBufferData(target, ((DefaultBuffer) data).getFloatBuffer(), usage);
    }

    @Override
    public void bufferData(int target, float[] data, int usage) {
        glBufferData(target, data, usage);
    }

    @Override
    public void bufferData(int target, long size, int usage) {
        glBufferData(target, size, usage);
    }

    @Override
    public void bufferSubData(int target, long offset, IxBuffer data) {
        glBufferSubData(target, offset, ((DefaultBuffer) data).getFloatBuffer());
    }

    @Override
    public void bufferData(int target, int[] data, int usage) {
        glBufferData(target, data, usage);
    }

    @Override
    public void deleteBuffers(int id) {
        glDeleteBuffers(id);
    }

    @Override
    public int getAttribLocation(int iD, CharSequence name) {
        return glGetAttribLocation(iD, name);
    }

    @Override
    public int DYNAMIC_DRAW() {
        return GL_DYNAMIC_DRAW;
    }

    @Override
    public void bindFragDataLocation(int iD, int i, String string) {
        glBindFragDataLocation(iD, i, string);
    }

    @Override
    public void activeTexture(int i) {
        glActiveTexture(i);
    }

    @Override
    public void detachShader(int iD, int fragmentShader) {
        glDetachShader(iD, fragmentShader);
    }

    @Override
    public void shaderSource(int fragmentShader, CharSequence[] fragmentShaderSource) {
        glShaderSource(fragmentShader, fragmentShaderSource);
    }

    @Override
    public int LINK_STATUS() {
        return GL_LINK_STATUS;
    }

    @Override
    public void getProgramiv(int shader, int link_STATUS, IntBuffer success) {
        glGetProgramiv(shader, link_STATUS, success);
    }

    @Override
    public void getAttachedShaders(int shader, IntBuffer success) {
        glGetProgramiv(shader, GL_ATTACHED_SHADERS, success);
    }

    @Override
    public void getActiveUniforms(int shader, IntBuffer success) {
        glGetProgramiv(shader, GL_ACTIVE_UNIFORMS, success);
    }

    @Override
    public int COMPILE_STATUS() {
        return GL_COMPILE_STATUS;
    }

    @Override
    public void getShaderiv(int shader, int compile_STATUS, IntBuffer success) {
        glGetShaderiv(shader, compile_STATUS, success);
    }

    @Override
    public void uniform3fv(Integer integer, IxBuffer vec3) {
        glUniform3fv(integer, ((DefaultBuffer) vec3).getFloatBuffer());
    }

    @Override
    public int[] readPixels(int i, int j, int width, int height, int rgba, int unsigned_BYTE, int size) {
        ByteBuffer frameBuffer = MemoryUtil.memAlloc(width * height * RGBA_BYTES_PER_PIXEL);
        glReadPixels(i, j, width, height, rgba, unsigned_BYTE, frameBuffer);
        int[] pixels = new int[width * height];
        for (int k = 0; k < pixels.length; k++) {
            int bindex = k * RGBA_BYTES_PER_PIXEL;
            int r = frameBuffer.get(bindex) & BYTE_MASK;
            int g = frameBuffer.get(bindex + 1) & BYTE_MASK;
            int b = frameBuffer.get(bindex + 2) & BYTE_MASK;
            int a = frameBuffer.get(bindex + ALPHA_BYTE_OFFSET) & BYTE_MASK;
            pixels[k] = (a << ALPHA_SHIFT) | (r << RED_SHIFT) | (g << GREEN_SHIFT) | b;
        }
        MemoryUtil.memFree(frameBuffer);
        return pixels;
    }

    @Override
    public float[] readDepths(int x, int y, int width, int height) {
        FloatBuffer depth = MemoryUtil.memAllocFloat(width * height);
        glReadPixels(x, y, width, height, GL_DEPTH_COMPONENT, GL_FLOAT, depth);
        float[] values = new float[width * height];
        depth.get(values);
        MemoryUtil.memFree(depth);
        return values;
    }

    @Override
    public int TEXTURE0() {
        return GL_TEXTURE0;
    }

    @Override
    public void coldStartStack() {
        Thread t1 = new Thread(new Runnable() {
            @Override
            public void run() {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    @SuppressWarnings("unused")
                    FloatBuffer buffer = new Matrix4f().get(stack.mallocFloat(MAT4_FLOATS));
                }
            }
        });
        t1.start();
    }

    @Override
    public int ACTIVE_UNIFORMS() {
        return GL_ACTIVE_UNIFORMS;
    }

    @Override
    public String getActiveUniform(int iD, int i, IntBuffer sizeBuffer, IntBuffer typeBuffer) {
        return glGetActiveUniform(iD, i, sizeBuffer, typeBuffer);
    }

    @Override
    public int FLOAT_VEC2() {
        return GL_FLOAT_VEC2;
    }

    @Override
    public int FLOAT_VEC4() {
        return GL_FLOAT_VEC4;
    }

    @Override
    public int SAMPLER_2D() {
        return GL_SAMPLER_2D;
    }

    @Override
    public void getUniformfv(int iD, int location, IxBuffer val) {
        glGetUniformfv(iD, location, ((DefaultBuffer) val).getFloatBuffer());
    }

    @Override
    public void setPlatformID(Integer p) {
        if (p != null) {
            this.id = p.intValue();
        }
    }

    @Override
    public int getPlatformID() {
        return id;
    }

    @Override
    public int LINEAR_MIPMAP_LINEAR() {
        return GL_LINEAR_MIPMAP_LINEAR;
    }

    /** {@inheritDoc}. */
    @Override
    public void clearColor(Color c) {
        Vector4f c4 = c.toVector4f();
        glClearColor(c4.x, c4.y, c4.z, c4.w);
    }

}
