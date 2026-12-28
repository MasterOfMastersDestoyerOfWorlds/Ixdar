package ixdar.tools.review;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import ixdar.graphics.render.Texture;
import ixdar.graphics.render.sdf.ShaderDrawable;
import ixdar.graphics.render.shaders.ShaderProgram.ShaderType;
import ixdar.platform.Platforms;
import ixdar.platform.gl.DecodedImage;

final class ReviewImage extends ShaderDrawable {
    public final Texture texture;

    ReviewImage(Path path) throws IOException {
        DecodedImage decoded = Platforms.get().decodeImage(Files.readAllBytes(path));
        if (decoded == null) {
            throw new IOException("Unreadable capture " + path.getFileName());
        }
        texture = new Texture(path.toString(), decoded);
        shader = ShaderType.TextureRGBA.getShader();
    }

    /**
     * Fit the original into the drawing area without changing its aspect ratio.
     * @param review current panel and toolbar layout
     * @return editor pixels per original pixel
     */
    public float editorScale(MeshReview review) {
        return Math.min(review.left / texture.width,
                (review.height - review.toolbarHeight - 2 * review.row) / texture.height);
    }

    @Override
    protected void setUniforms() {
        shader.setTexture("innerTexture", texture, gl.TEXTURE0(), 0);
    }
}
