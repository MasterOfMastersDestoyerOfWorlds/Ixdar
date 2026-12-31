# Shaping a sheet round a body about a vertical axis, the way a breastplate, a backplate, a corset or a cast is fitted to a
# torso (DSL-89). The sheet starts as a flat pattern: x is the distance round the axis measured on a cylinder of radius
# `unroll` (so x / unroll is the angle, 0 straight ahead along +Z, positive toward +X), y is the height, z is 0. It is
# rolled onto a cylinder round the axis and cast radially, straight away from or toward the axis, onto the body, onto a
# hull of it, or onto a finished form. Parts made flat on the same pattern (the outline's sheet, a roll swept along a
# line drawn there, rivets, straps) are laid onto the form the same way and keep their section.
#   from lib.fit_round import *
#   form = fit_round(pattern=grid.geometry, body=body.geometry, trunk=trunk.geometry, closed=weight.result, axis=<0.0, 0.0, -0.02>)
#   standing = push_out(geometry=form.mesh, amount=0.02, axis=<0.0, 0.0, -0.02>)
#   plate = lay_on(geometry=outline_sheet.mesh, target=standing.mesh, axis=<0.0, 0.0, -0.02>)
# The angle is measured from +Z; a piece on the back fits the same way with the body turned half round about Y first
# (transform_geometry rotation <0, 3.1415927, 0>) and the result turned back.

# The horizontal direction straight away from the vertical axis through `axis`, at every point of `geometry`.
def away_from_axis(geometry: GEOMETRY_BUNDLE, axis: VECTOR3 = <0.0, 0.0, 0.0>) -> VECTOR3:
    at = separate_xyz(vector=input_position(geometry=geometry).position)
    centre = separate_xyz(vector=axis)
    outward = combine_xyz(x=at.x - centre.x, y=0.0, z=at.z - centre.z)
    unit = vector_math(operation=NORMALIZE, a=outward.vector)
    return(direction=unit.vector)
end

# The angle round the axis of every point of a flat pattern, in degrees: 0 straight ahead, positive toward +X.
def pattern_angle(pattern: GEOMETRY_BUNDLE, unroll: FLOAT = 0.17) -> FLOAT:
    at = separate_xyz(vector=input_position(geometry=pattern).position)
    degrees = float_math(operation=MULTIPLY, a=at.x / unroll, b=57.29578)
    return(degrees=degrees.result)
end

# A flat pattern (or a line or points drawn on it) rolled onto the cylinder of `radius` round the axis.
def roll_pattern(pattern: GEOMETRY_BUNDLE, radius: FLOAT, axis: VECTOR3 = <0.0, 0.0, 0.0>, unroll: FLOAT = 0.17) -> GEOMETRY_BUNDLE:
    at = separate_xyz(vector=input_position(geometry=pattern).position)
    centre = separate_xyz(vector=axis)
    across = float_math(operation=SINE, a=at.x / unroll)
    ahead = float_math(operation=COSINE, a=at.x / unroll)
    rolled = set_position(geometry=pattern, offset=combine_xyz(x=centre.x + radius * across.result - at.x, y=0.0, z=centre.z + radius * ahead.result - at.z).vector)
    return(mesh=rolled.geometry)
end

# Every point cast along the line through it straight out from the axis onto `target`, to the nearer hit inward or
# outward, standing `lift` further out than the surface (negative sinks it in).
def press_round(geometry: GEOMETRY_BUNDLE, target: GEOMETRY_BUNDLE, axis: VECTOR3 = <0.0, 0.0, 0.0>, lift: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    outward = away_from_axis(geometry=geometry, axis=axis)
    pressed = shrinkwrap(geometry=geometry, target=target, offset=lift, direction=outward.direction)
    return(mesh=pressed.geometry)
end

# A mesh made on the flat pattern (a roll swept along a line drawn there, a rivet, a strap) laid onto `target`: each
# vertex goes where its pattern point presses onto the target, then stands out from it by its own pattern z, so the part
# keeps its section. Pressed from outside, from the cylinder of radius `outside`, so it lands on the target's outer face.
def lay_on(geometry: GEOMETRY_BUNDLE, target: GEOMETRY_BUNDLE, axis: VECTOR3 = <0.0, 0.0, 0.0>, lift: FLOAT = 0.0, unroll: FLOAT = 0.17, outside: FLOAT = 1.0) -> GEOMETRY_BUNDLE:
    rolled = roll_pattern(pattern=geometry, radius=outside, axis=axis, unroll=unroll)
    pressed = press_round(geometry=rolled.mesh, target=target, axis=axis, lift=lift)
    height = separate_xyz(vector=input_position(geometry=geometry).position)
    raised = push_out(geometry=pressed.mesh, amount=height.z, axis=axis)
    return(mesh=raised.mesh)
end

# Every point pushed straight out from the axis by `amount`, a number or a field over the points.
def push_out(geometry: GEOMETRY_BUNDLE, amount: FLOAT, axis: VECTOR3 = <0.0, 0.0, 0.0>) -> GEOMETRY_BUNDLE:
    outward = away_from_axis(geometry=geometry, axis=axis)
    step = vector_math(operation=SCALE, a=outward.direction, scale=amount)
    moved = set_position(geometry=geometry, offset=step.vector)
    return(mesh=moved.geometry)
end

# A pattern fitted round a body. It is rolled small, inside the trunk, and cast out onto the body, so each ray meets the
# trunk's own surface first and never an arm outside it. Where `closed` is 1 it stands out instead to the convex hull of
# `trunk` (the body's points the sheet may bridge between), spanning the hollows between and below the bumps the way a
# stiff sheet does; 0 follows the body into them; between, it blends. `closed` is a field over the pattern's points. A
# point whose ray leaves the hull's height range keeps the body.
def fit_round(pattern: GEOMETRY_BUNDLE, body: GEOMETRY_BUNDLE, trunk: GEOMETRY_BUNDLE, closed: FLOAT = 1.0, axis: VECTOR3 = <0.0, 0.0, 0.0>, unroll: FLOAT = 0.17, core: FLOAT = 0.04) -> GEOMETRY_BUNDLE:
    rolled = roll_pattern(pattern=pattern, radius=core, axis=axis, unroll=unroll)
    on_body = press_round(geometry=rolled.mesh, target=body, axis=axis)
    hull = convex_hull(geometry=trunk)
    on_hull = press_round(geometry=rolled.mesh, target=hull.mesh, axis=axis)
    outward = away_from_axis(geometry=on_body.mesh, axis=axis)
    span = vector_math(operation=SUBTRACT, a=input_position(geometry=on_hull.mesh).position, b=input_position(geometry=on_body.mesh).position)
    gap = vector_math(operation=DOT, a=span.vector, b=outward.direction)
    bridged = float_math(operation=MAXIMUM, a=gap.result, b=0.0)
    lift = vector_math(operation=SCALE, a=outward.direction, scale=bridged.result * closed)
    fitted = set_position(geometry=on_body.mesh, offset=lift.vector)
    return(mesh=fitted.geometry)
end
