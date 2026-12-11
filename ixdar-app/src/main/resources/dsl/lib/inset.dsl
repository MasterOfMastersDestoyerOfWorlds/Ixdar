# Inset seats (MESH-118): a flat-floored recess cut into a curved surface along each point's normal,
# and a stone from lib/gems.dsl set in it. Nothing here is a node: a cutter is a prism swept with
# curve_to_mesh, stood on each surface point with align_rotation_to_vector, and taken out of the
# surface with mesh_boolean DIFFERENCE, so each floor is a plane square to its point's normal and
# the walls follow the outline. Raising a boss instead of cutting is the same cutter with
# operation="UNION" on a cutter whose depth is the boss height.
#   from lib.inset import *
#   from lib.gems import *
#   cutter = seat_cutter(size=0.26, depth=0.11, outline=1)
#   cut = inset_seats(surface=band.mesh, points=pts.geometry, cutter=cutter.mesh)

# A prism standing on +Y: its flat floor at y = -depth, its top `overshoot` above y = 0 so it clears
# a curved surface, its outline a lib/gems.dsl outline (0 round with `steps` corners, 1 square,
# 2 cushion, 3 cut corners) of girdle width `size`, stretched by `aspect` along Z.
def seat_cutter(size: FLOAT = 0.25, depth: FLOAT = 0.1, overshoot: FLOAT = 0.1, outline: INT = 1, steps: INT = 32, aspect: FLOAT = 1.0, corner: FLOAT = 0.3) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    floor = float_math(operation="NEGATE", a=depth)
    wall = profile_segment(r0=half.result, y0=floor.result, r1=half.result, y1=overshoot)
    axis = gem_axis()
    shape = gem_outline(kind=outline, steps=steps, corner=corner, aspect=aspect)
    prism = curve_to_mesh(curve=axis.curve, profile_curve=shape.curve, radius_profile=wall.curve)
    stretched = transform_geometry(geometry=prism.geometry, scale=<1.0, 1.0, aspect>)
    return(mesh=stretched.geometry)
end

# `cutter` taken out of `surface` at every point of `points`, standing on the point's normal with its
# +Z toward the point's tangent. `points` lie on the surface: a closed curve or a mesh's vertices.
# The boolean's output is the result, with no repair_mesh after it: the kernel's result is already a
# closed manifold, and repair_mesh is for scans (its unfold rewrites a solid's sharp edges).
def inset_seats(surface: GEOMETRY_BUNDLE, points: GEOMETRY_BUNDLE, cutter: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    normals = input_normal(geometry=points)
    tangents = input_tangent(geometry=points)
    stand = align_rotation_to_vector(vector=normals.vector, reference=tangents.vector)
    placed = instance_on_points(points=points, instance=cutter, rotation=stand.rotation)
    tools = realize_instances(geometry=placed.geometry)
    cut = mesh_boolean(mesh_a=surface, mesh_b=tools.mesh, operation="DIFFERENCE")
    return(mesh=cut.geometry)
end

# `stone` (girdle in its XZ plane, culet below, as lib/gems.dsl builds them) set at every point of
# `points` on the point's normal, shifted along it by `sink` (negative lowers it) so its culet can
# rest on a seat's floor.
def seat_stones(points: GEOMETRY_BUNDLE, stone: GEOMETRY_BUNDLE, sink: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    normals = input_normal(geometry=points)
    tangents = input_tangent(geometry=points)
    stand = align_rotation_to_vector(vector=normals.vector, reference=tangents.vector)
    lowered = transform_geometry(geometry=stone, translation=<0.0, sink, 0.0>)
    placed = instance_on_points(points=points, instance=lowered.geometry, rotation=stand.rotation)
    return(mesh=placed.geometry)
end
