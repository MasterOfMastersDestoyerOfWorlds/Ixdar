package ixdar.scenes.mesh;

import org.joml.Vector3f;

import ixdar.annotations.scene.SceneAnnotation;
import ixdar.graphics.render.color.Palettes;

/** Opens the mesh viewer at the eye used to construct the impossible landing in _path.dsl. */
@SceneAnnotation(id = "penrose-castle")
public final class PenroseCastleScene extends MeshNodeViewerScene {
    /** Use the packaged castle when the launcher supplies no working file. */
    public PenroseCastleScene() {
        super("penrose/penrose_castle.dsl", "castle", "geometry");
    }

    @Override
    public void initModel() {
        super.initModel();
        palette = Palettes.PAPER;
        camera.setTarget(new Vector3f(1.868071f, -4.119137f, 1.5f));
        camera.fov = 49;
        camera.setOrbit(1.04f, 0.72f, 49);
    }
}
