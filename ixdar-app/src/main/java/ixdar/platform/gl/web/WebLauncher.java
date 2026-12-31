package ixdar.platform.gl.web;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.lang.reflect.InvocationTargetException;
import org.teavm.jso.browser.Window;

import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;

import ixdar.platform.Clock;
import ixdar.platform.Platforms;
import ixdar.platform.gl.Gl;
import ixdar.scenes.Scene;
import ixdar.scenes.CanvasSceneMap;

public final class WebLauncher {
    public static final String PRECISION_MEDIUMP_FLOAT_N = "precision mediump float;\n";
    public static final String VOID_MAIN_N = "void main(){\n";
    public static final int DEFAULT_CANVAS_WIDTH = 800;
    public static final int DEFAULT_CANVAS_HEIGHT = 400;
    public static final int FLOAT_SIZE_BYTES = 4;

    public static float startTime;
    public static boolean broken = false;

    private static String DEFAULT_CANVAS_NAME = "ixdar-canvas";
    private static Scene[] canvas3dScenes;
    private static HTMLCanvasElement[] canvasElements;
    private static WebPlatform[] webPlatforms;
    private static WebGl[] webGLs;

    private WebLauncher() {
    }

    /**
     * TeaVM/browser entry point: for each canvas id in {@code args}, locate the
     * matching {@code <canvas>} element, build its {@link WebPlatform}/{@link WebGl},
     * pick a {@link Scene} (OBJ viewer, DSL viewer, or registered scene), and
     * schedule the per-canvas animation tick.
     *
     * @param args canvas element ids to bind, one per scene
     * @throws InstantiationException if scene reflection fails
     * @throws IllegalAccessException if scene reflection fails
     * @throws IllegalArgumentException if scene reflection fails
     * @throws InvocationTargetException if scene reflection fails
     * @throws NoSuchMethodException if scene reflection fails
     * @throws SecurityException if scene reflection fails
     * @throws UnsupportedEncodingException propagated from scene initialization
     * @throws IOException propagated from scene initialization
     */
    public static void main(String[] args)
            throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException,
            NoSuchMethodException, SecurityException, UnsupportedEncodingException, IOException {
        startTime = Clock.time();
        System.setProperty("joml.format", "false");

        HTMLDocument document = Window.current().getDocument();
        canvasElements = new HTMLCanvasElement[args.length];
        canvas3dScenes = new Scene[args.length];
        webPlatforms = new WebPlatform[args.length];
        webGLs = new WebGl[args.length];
        for (int i = 0; i < canvasElements.length; i++) {
            String canvasId = args[i];
            HTMLCanvasElement canvas = (HTMLCanvasElement) document.getElementById(canvasId);
            webPlatforms[i] = new WebPlatform(canvas, canvasId);
            webGLs[i] = new WebGl(canvas);
            Platforms.init(webPlatforms[i], webGLs[i]);
            webPlatforms[i].log("WebLauncher is running for " + canvasId);

            webPlatforms[i].resizeFramebuffer();

            Scene canvas3d = CanvasSceneMap.create(canvasId, canvas.getAttribute("data-obj"),
                    canvas.getAttribute("data-dsl"), canvas.getAttribute("data-node"), canvas.getAttribute("data-port"));
            canvas3d.show();
            canvasElements[i] = canvas;
            canvas3dScenes[i] = canvas3d;
            final int j = i;
            Window.requestAnimationFrame(ts -> tick(j));
        }
    }

    private static void tick(int i) {
        Scene canvas3d = canvas3dScenes[i];
        HTMLCanvasElement canvas = canvasElements[i];
        Platforms.init(webPlatforms[i], webGLs[i]);
        Gl gl = Platforms.gl();
        if (!webPlatforms[i].loadedShaders()) {
            Window.requestAnimationFrame(ts -> tick(i));
            return;
        }
        if (!broken) {
            if (canvas == null)
                return;
            if (!WebPlatform.isElementVisible(canvas)) {
                Window.requestAnimationFrame(ts -> tick(i));
                return;
            }
            webPlatforms[i].resizeFramebuffer();
            Scene.instance = canvas3d;
            canvas3dScenes[i] = canvas3d.paintFrame();
        } else {
            if (gl != null) {
                gl.viewport(0, 0, Platforms.get().getWindowWidth(), Platforms.get().getWindowHeight());
                String vs = PRECISION_MEDIUMP_FLOAT_N
                        + "attribute vec2 a_pos;\n"
                        + VOID_MAIN_N
                        + "  gl_Position=vec4(a_pos,0.0,1.0);\n"
                        + "}";
                String fs = PRECISION_MEDIUMP_FLOAT_N
                        + VOID_MAIN_N
                        + "  gl_FragColor=vec4(1.0,0." + 2 * i + ",0.2,1.0);\n"
                        + "}";

                int vsh = gl.createShader(gl.VERTEX_SHADER());
                gl.shaderSource(vsh, vs);
                gl.compileShader(vsh);
                int fsh = gl.createShader(gl.FRAGMENT_SHADER());
                gl.shaderSource(fsh, fs);
                gl.compileShader(fsh);
                int prog = gl.createProgram();
                gl.attachShader(prog, vsh);
                gl.attachShader(prog, fsh);
                gl.linkProgram(prog);
                gl.useProgram(prog);

                int buf = gl.genBuffer();
                gl.bindArrayBuffer(buf);
                float[] verts = new float[] { 0f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f };
                gl.bufferDataArray(verts, gl.STATIC_DRAW());
                int loc = gl.getAttribLocation(prog, "a_pos");
                gl.enableVertexAttribArray(loc);
                gl.vertexAttribPointer(loc, 2, gl.FLOAT(), false, 2 * FLOAT_SIZE_BYTES, 0);
                gl.drawArrays(gl.TRIANGLES(), 0, 3);
            }
        }
        Window.requestAnimationFrame(ts -> tick(i));
    }
}
