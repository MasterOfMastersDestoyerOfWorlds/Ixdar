package ixdar.graphics.render.shaders;

import java.io.File;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import ixdar.geometry.mesh.data.bundle.SurfaceFile;
import ixdar.geometry.mesh.data.bundle.SurfaceFunction;
import ixdar.nodegraph.runtime.GlslImports;
import ixdar.platform.Platforms;

/**
 * The mesh shader with one material's surface function in it. Saving the function's file or one it
 * includes reloads it; an edit that is refused or does not compile leaves the last one that worked
 * drawing.
 */
public final class SurfaceShader extends MeshShader {

    /** The function drawn and what it is joined with. */
    public final SurfaceSource source;

    /** When each file the function was read from was last saved, as of that reading. */
    private final Map<String, Long> savedAt = new HashMap<>();

    private String refusal = "";

    /**
     * Compile the mesh shader around a surface function and keep it reloading with the others.
     *
     * @param source the function and the mesh's labels
     * @throws UnsupportedEncodingException on shader source encoding error
     * @throws IOException on shader source I/O error
     */
    public SurfaceShader(SurfaceSource source) throws UnsupportedEncodingException, IOException {
        super(MESH_VS, "mesh.fs", source::joined);
        this.source = source;
        Platforms.gl().addShader(this);
        if (source.function.file.path != null) {
            savedAt.put(source.function.file.path, new File(source.function.file.path).lastModified());
        }
        for (SurfaceFile library : source.function.libraries) {
            if (library.path != null) {
                savedAt.put(library.path, new File(library.path).lastModified());
            }
        }
    }

    /**
     * Why the function's current text is not what draws.
     *
     * @return {@code file:line: message} lines, or empty when the current text draws
     */
    public String problem() {
        return refusal.isEmpty() ? source.located(compileLog) : refusal;
    }

    /**
     * Reload after a save of any file of the function, as well as of the shared shader. When the
     * result is refused or does not compile, keep what draws and set {@link #problem}.
     */
    @Override
    public void hotReload() {
        super.hotReload();
        boolean saved = false;
        for (Map.Entry<String, Long> file : savedAt.entrySet()) {
            saved |= new File(file.getKey()).lastModified() != file.getValue();
        }
        if (!saved || !Platforms.get().canHotReload()) {
            return;
        }
        SurfaceFunction drawn = source.function;
        SurfaceFile file = drawn.file;
        savedAt.clear();
        try {
            if (file.path != null) {
                file = GlslImports.read(file.name, Path.of(file.path), savedAt);
            }
            source.function = GlslImports.load(file, drawn.folder, drawn.seed, drawn.baseColor,
                    drawn.metallic, drawn.roughness, savedAt);
            refusal = "";
            boolean same = source.function.compilesLike(drawn) && compileLog.isEmpty();
            if (!same && !reloadJoinedFragment()) {
                refusal = source.located(compileLog);
                source.function = drawn;
            }
        } catch (IllegalArgumentException refused) {
            refusal = refused.getMessage();
        }
    }

    /** Release the program and stop reloading it. */
    public void delete() {
        gl.deleteProgram(ID);
        vao.delete();
        vbo.delete();
        gl.getShaders().remove(this);
    }
}
