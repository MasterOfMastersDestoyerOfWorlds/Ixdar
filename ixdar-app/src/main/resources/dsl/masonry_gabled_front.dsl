# A gabled stone front, 10 m wide, 5 m to the eaves and 8 m to the ridge: a rectangular door, two pointed windows and a rose,
# in ashlar courses clipped to the gable and fitted round every opening, with quoins at both ends. The wall faces +Z, stands on y = 0
# and is centred on x = 0; every stone is extruded the full wall thickness, so the openings have real reveals.

# The gable as a closed curve in the XY plane: a rectangle to the eaves under a ridge at the middle.
def gable_outline(width: FLOAT, eave: FLOAT, ridge: FLOAT) -> GEOMETRY_BUNDLE:
    g = mesh_grid(u_tiles=2, v_tiles=1, u_total_size=width, v_total_size=1.0)
    pos = input_position(geometry=g.mesh)
    p = separate_xyz(vector=pos.vector)
    half = float_math(operation=MULTIPLY, a=width, b=0.5)
    ax = float_math(operation=ABSOLUTE, a=p.x)
    fall = float_math(operation=DIVIDE, a=ax.result, b=half.result)
    rise = float_math(operation=SUBTRACT, a=1.0, b=fall.result)
    pitch = float_math(operation=SUBTRACT, a=ridge, b=eave)
    crest = float_math(operation=MULTIPLY, a=rise.result, b=pitch.result)
    top_z = float_math(operation=ADD, a=eave, b=crest.result)
    is_top = compare(a=p.z, b=0.0, mode=GREATER)
    target = switch_float(switch=is_top.value, false=0.0, true=top_z.result)
    dz = float_math(operation=SUBTRACT, a=target.result, b=p.z)
    off = combine_xyz(x=0.0, y=0.0, z=dz.result)
    shaped = set_position(geometry=g.mesh, offset=off.vector)
    upright = transform_geometry(geometry=shaped.geometry, rotation=<-1.5708, 0.0, 0.0>)
    c = mesh_to_curve(geometry=upright.geometry, source=BOUNDARY)
end

# An equilateral pointed-arch opening as a closed curve in the XY plane: vertical sides from the sill to the spring line, then
# two arcs of radius twice the half width.
def lancet_outline(cx: FLOAT, sill: FLOAT, half_width: FLOAT, spring_height: FLOAT) -> GEOMETRY_BUNDLE:
    width = float_math(operation=MULTIPLY, a=half_width, b=2.0)
    g = mesh_grid(u_tiles=16, v_tiles=1, u_total_size=width.result, v_total_size=1.0)
    pos = input_position(geometry=g.mesh)
    p = separate_xyz(vector=pos.vector)
    ax = float_math(operation=ABSOLUTE, a=p.x)
    reach = float_math(operation=ADD, a=ax.result, b=half_width)
    reach2 = float_math(operation=MULTIPLY, a=reach.result, b=reach.result)
    hw2 = float_math(operation=MULTIPLY, a=half_width, b=half_width)
    r2 = float_math(operation=MULTIPLY, a=hw2.result, b=4.0)
    under = float_math(operation=SUBTRACT, a=r2.result, b=reach2.result)
    under0 = float_math(operation=MAXIMUM, a=under.result, b=0.0)
    arch = float_math(operation=SQRT, a=under0.result)
    spring = float_math(operation=ADD, a=sill, b=spring_height)
    top_z = float_math(operation=ADD, a=spring.result, b=arch.result)
    is_top = compare(a=p.z, b=0.0, mode=GREATER)
    target = switch_float(switch=is_top.value, false=sill, true=top_z.result)
    dz = float_math(operation=SUBTRACT, a=target.result, b=p.z)
    off = combine_xyz(x=0.0, y=0.0, z=dz.result)
    shaped = set_position(geometry=g.mesh, offset=off.vector)
    upright = transform_geometry(geometry=shaped.geometry, rotation=<-1.5708, 0.0, 0.0>)
    moved = transform_geometry(geometry=upright.geometry, translation=<cx, 0.0, 0.0>)
    c = mesh_to_curve(geometry=moved.geometry, source=BOUNDARY)
end

# A rectangular opening as a closed curve in the XY plane, standing on the sill.
def box_outline(cx: FLOAT, sill: FLOAT, half_width: FLOAT, box_height: FLOAT) -> GEOMETRY_BUNDLE:
    width = float_math(operation=MULTIPLY, a=half_width, b=2.0)
    g = mesh_grid(u_tiles=1, v_tiles=1, u_total_size=width.result, v_total_size=box_height)
    upright = transform_geometry(geometry=g.mesh, rotation=<-1.5708, 0.0, 0.0>)
    mid = float_math(operation=MULTIPLY, a=box_height, b=0.5)
    y0 = float_math(operation=ADD, a=sill, b=mid.result)
    moved = transform_geometry(geometry=upright.geometry, translation=<cx, y0.result, 0.0>)
    c = mesh_to_curve(geometry=moved.geometry, source=BOUNDARY)
end

# A circular opening as a closed curve in the XY plane.
def round_outline(cx: FLOAT, cy: FLOAT, radius: FLOAT) -> GEOMETRY_BUNDLE:
    d = mesh_disk(rings=1, angular_segments=48, radius=radius)
    upright = transform_geometry(geometry=d.mesh, rotation=<-1.5708, 0.0, 0.0>)
    moved = transform_geometry(geometry=upright.geometry, translation=<cx, cy, 0.0>)
    c = mesh_to_curve(geometry=moved.geometry, source=BOUNDARY)
end

from lib.masonry import *

outline = gable_outline(width=10.0, eave=5.0, ridge=8.0)
window_left = lancet_outline(cx=-2.7, sill=1.9, half_width=0.5, spring_height=1.7)
window_right = lancet_outline(cx=2.7, sill=1.9, half_width=0.5, spring_height=1.7)
door = box_outline(cx=0.0, sill=0.0, half_width=0.8, box_height=2.8)
rose = round_outline(cx=0.0, cy=5.8, radius=0.9)
windows = merge_curves(a=window_left.geometry, b=window_right.geometry)
doorway = merge_curves(a=door.geometry, b=rose.geometry)
openings = merge_curves(a=windows.geometry, b=doorway.geometry)
stones = masonry_wall(region=outline.geometry, openings=openings.geometry, pitch=0.4, length=0.9, seed=3.0, depth=0.5, joint=0.012)
