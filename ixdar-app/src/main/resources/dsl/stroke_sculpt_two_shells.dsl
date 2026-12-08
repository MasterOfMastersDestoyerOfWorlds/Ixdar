# MESH-114: a base of two separate shells (two spheres) is sculpted as it is; several manifold shells
# need no repair. A base with non-manifold edges is refused by stroke_sculpt with their count, their
# positions and the fix (repair_mesh before the sculpt, or a volume remesh).
left = sphere(size=1.0, resolution=24)
right = sphere(size=1.0, resolution=24)
moved = transform_geometry(geometry=right.mesh, translation=<1.5, 0.0, 0.0>)
both = join_geometry(a=left.mesh, b=moved.geometry)
dented = stroke_sculpt(geometry=both.geometry, strokes="-0.06 r=0.2: -0.2 0.2 0.45, 0.0 0.2 0.46, 0.2 0.2 0.45; -0.06 r=0.2: 1.3 0.2 0.45, 1.5 0.2 0.46, 1.7 0.2 0.45")
