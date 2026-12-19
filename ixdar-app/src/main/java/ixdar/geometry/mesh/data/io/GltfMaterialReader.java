package ixdar.geometry.mesh.data.io;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.bundle.MaterialData;
import ixdar.geometry.mesh.data.bundle.MaterialSet;
import ixdar.nodegraph.field.IntField;
import ixdar.platform.Platforms;
import ixdar.platform.gl.DecodedImage;

/**
 * Turns a parsed {@link GltfModel}'s material arrays and image bytes into the one
 * {@link MaterialData} a bundle carries, decoding the images through the platform. Plain Java over
 * the parser's output, so the browser build links it and simply gets no pixels back.
 */
public final class GltfMaterialReader {

    private GltfMaterialReader() {
    }

    /**
     * Read a glTF file whole and hand back its bundle with the material slot attached.
     *
     * @param path filesystem path of a {@code .glb} or {@code .gltf} file
     * @throws IOException if the file cannot be read or holds no triangles
     * @return the parser's bundle: with {@link MaterialSet#SLOT} and a per-face index when the
     *     file has materials set_material assigned, else {@link MaterialData#SLOT} when it has a
     *     material whose images decoded
     */
    public static GeometryBundle loadBundle(String path) throws IOException {
        GltfModel model = GltfMeshParser.read(path);
        int chosen = 0;
        for (int index = model.materialCount() - 1; index >= 0; index--) {
            chosen = model.baseColorTexture[index] != GltfModel.NO_TEXTURE ? index : chosen;
        }
        List<MaterialData> assigned = new ArrayList<>();
        int[] setIndexOfMaterial = new int[model.materialCount()];
        MaterialData single = null;
        for (int index = 0; index < model.materialCount(); index++) {
            setIndexOfMaterial[index] = model.materialAssigned[index] ? assigned.size()
                    : MaterialSet.NO_MATERIAL;
            if (!model.materialAssigned[index] && index != chosen) {
                continue;
            }
            DecodedImage baseColor = decode(model, model.baseColorTexture[index], path);
            DecodedImage roughness = decode(model, model.metallicRoughnessTexture[index], path);
            DecodedImage normal = decode(model, model.normalTexture[index], path);
            float[] factor = Arrays.copyOfRange(model.baseColorFactor,
                    index * GltfModel.COLOR_COMPONENTS, (index + 1) * GltfModel.COLOR_COMPONENTS);
            MaterialData material = new MaterialData(
                    baseColor == null ? null : baseColor.rgba,
                    baseColor == null ? 0 : baseColor.width, baseColor == null ? 0 : baseColor.height,
                    roughness == null ? null : roughness.rgba,
                    roughness == null ? 0 : roughness.width, roughness == null ? 0 : roughness.height,
                    factor, (float) model.metallicFactor[index], (float) model.roughnessFactor[index]);
            material.name = model.materialName[index];
            material.normalRgba = normal == null ? null : normal.rgba;
            material.normalWidth = normal == null ? 0 : normal.width;
            material.normalHeight = normal == null ? 0 : normal.height;
            material.anisotropy = model.anisotropy[index];
            material.subsurface = model.subsurface[index];
            material.transmission = model.transmission[index];
            material.ior = model.ior[index];
            if (model.materialAssigned[index]) {
                assigned.add(material);
            }
            if (index == chosen && (baseColor != null || roughness != null)) {
                single = material;
            }
        }
        int[] faceMaterial = new int[model.bundle.mesh().faceIdBound()];
        int triangles = 0;
        for (int primitive = 0; primitive < model.primitiveCount(); primitive++) {
            int file = model.primitiveMaterial[primitive];
            int start = model.primitiveFaceStart[primitive];
            Arrays.fill(faceMaterial, Math.min(start, faceMaterial.length),
                    Math.min(start + model.primitiveFaceCount[primitive], faceMaterial.length),
                    file < 0 ? MaterialSet.NO_MATERIAL : setIndexOfMaterial[file]);
            triangles += model.primitiveFaceCount[primitive];
        }
        if (!assigned.isEmpty() && triangles == faceMaterial.length) {
            return model.bundle.withSlot(MaterialSet.SLOT,
                    new MaterialSet(assigned.toArray(new MaterialData[0])))
                    .withSlot(MaterialSet.FACE_MATERIAL_SLOT, new IntField(faceMaterial));
        }
        return single == null ? model.bundle : model.bundle.withSlot(MaterialData.SLOT, single);
    }

    /**
     * Resolve a texture index to its image's bytes and decode them through the active platform.
     *
     * @param model parsed model, read with images
     * @param texture index into the file's textures, or {@link GltfModel#NO_TEXTURE}
     * @param source file name, for log messages
     * @return decoded pixels, or null when the channel is unset, empty, or undecodable here
     */
    private static DecodedImage decode(GltfModel model, int texture, String source) {
        if (texture == GltfModel.NO_TEXTURE || texture >= model.textureImage.length) {
            return null;
        }
        int image = model.textureImage[texture];
        if (image < 0 || image >= model.imageCount()) {
            return null;
        }
        byte[] encoded = model.imageBytes[image];
        if (encoded == null || encoded.length == 0) {
            return null;
        }
        if (!Platforms.isInitialized()) {
            Platforms.log("[gltf] no platform registered; skipping the material of " + source);
            return null;
        }
        DecodedImage decoded = Platforms.get().decodeImage(encoded);
        if (decoded == null) {
            Platforms.log("[gltf] could not decode image " + model.imageName[image] + " of " + source);
        }
        return decoded;
    }
}
