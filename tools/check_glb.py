"""Import a GLB in headless Blender and print what the importer made of it.

Run it with a Blender of your choice (the path is yours, none is recorded here):

    blender -b --factory-startup --python tools/check_glb.py -- file.glb [more.glb ...]

For each file it prints the mesh object's vertex and polygon counts, the vertex groups, the
``_LABEL_<name>`` attributes with how many vertices each marks, the materials with their base
colour and how many polygons use each, and the ``ixdar`` extras on the mesh. Exit status is 1 when a
file imports no mesh, or when a ``_LABEL_`` attribute has no material of its own, so the script
doubles as an assertion for the export.
"""

import json
import sys

import bpy

LABEL_PREFIX = "_LABEL_"


def arguments_after_separator():
    """The file paths after the ``--`` that ends Blender's own arguments."""
    return sys.argv[sys.argv.index("--") + 1 :] if "--" in sys.argv else []


def clear_scene():
    """Remove every object so each file is checked on its own."""
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.object.delete()


def base_colour(material):
    """The base colour of a material's principled node, or None when it has none."""
    if material is None or not material.use_nodes:
        return None
    for node in material.node_tree.nodes:
        if node.type == "BSDF_PRINCIPLED":
            colour = node.inputs["Base Color"].default_value
            return [round(colour[0], 4), round(colour[1], 4), round(colour[2], 4)]
    return None


def extras_of(mesh):
    """The custom properties of a mesh as plain Python, which is where glTF extras land."""
    extras = {}
    for key in mesh.keys():
        value = mesh[key]
        extras[key] = value.to_dict() if hasattr(value, "to_dict") else (
            list(value) if hasattr(value, "to_list") else value
        )
    return extras


def report(path):
    """Print the check for one imported file and return the number of problems found."""
    clear_scene()
    bpy.ops.import_scene.gltf(filepath=path)
    meshes = [obj for obj in bpy.context.scene.objects if obj.type == "MESH"]
    print(f"FILE {path}")
    print(f"mesh objects: {len(meshes)}")
    problems = 0 if meshes else 1
    for obj in meshes:
        mesh = obj.data
        print(f"object {obj.name!r}: {len(mesh.vertices)} vertices, {len(mesh.polygons)} polygons")
        print(f"vertex groups ({len(obj.vertex_groups)}): {sorted(g.name for g in obj.vertex_groups)}")
        labels = {}
        for attribute in mesh.attributes:
            if attribute.name.startswith(LABEL_PREFIX):
                values = [0.0] * len(mesh.vertices)
                attribute.data.foreach_get("value", values)
                labels[attribute.name[len(LABEL_PREFIX):]] = int(sum(1 for v in values if v > 0.5))
        print(f"label attributes ({len(labels)}): {json.dumps(labels, sort_keys=True)}")
        polygons_per_material = [0] * max(1, len(mesh.materials))
        for polygon in mesh.polygons:
            polygons_per_material[polygon.material_index] += 1
        print(f"materials ({len(mesh.materials)}):")
        material_names = set()
        for index, material in enumerate(mesh.materials):
            name = material.name if material else None
            material_names.add(name)
            print(f"  [{index}] {name!r} base_colour={base_colour(material)} "
                  f"polygons={polygons_per_material[index]}")
        missing = [label for label in labels if label not in material_names]
        if missing:
            print(f"PROBLEM labels without a material of their own: {missing}")
            problems += len(missing)
        print(f"mesh extras: {json.dumps(extras_of(mesh), sort_keys=True, default=str)}")
    return problems


def main():
    """Check every file named after ``--`` and exit non-zero on a problem."""
    paths = arguments_after_separator()
    if not paths:
        print("usage: blender -b --factory-startup --python tools/check_glb.py -- file.glb ...")
        sys.exit(2)
    problems = sum(report(path) for path in paths)
    print(f"RESULT {'OK' if problems == 0 else 'FAILED'} ({problems} problems)")
    sys.exit(1 if problems else 0)


main()
