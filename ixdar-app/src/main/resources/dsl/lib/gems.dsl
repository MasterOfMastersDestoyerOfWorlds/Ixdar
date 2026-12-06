# Gem cuts a 1640s crown used (no brilliant cut), as def groups (MESH-99). Every stone has its girdle
# in the XZ plane and its top toward +Y, `size` is the girdle width along X and heights are fractions
# of it, so align_rotation_to_vector stands a stone on a surface. Each stone is curve_to_mesh along a
# straight vertical axis: a radius_profile of (radius, height) corners, one ring per corner, and an
# outline as the cross-section. Faceted cuts then split_sharp_edges, so each facet shades flat;
# cabochon and pearls stay smooth.
#
# Outline: every cut but the step cut takes `outline` (0 round with `sides` corners, a cabochon's
# `segments`; 1 square; 2 cushion; 3 cut corners) and `corner` (how far the cushion rounds or the
# cut-corner square cuts, a fraction of the half width). `aspect` stretches the stone along Z, so
# aspect 1.4 turns round into oval and square into rectangle. gem_outline builds the outline curves,
# which are closed XY-plane curves spanning -1..1 in X (their Y becomes the stone's Z).
#   from lib.gems import *
#   stone = gem_table(size=0.8, sides=8)                          # then stone.mesh
#   cushion = gem_table(size=0.8, outline=2, corner=0.35, aspect=1.2)

# A straight profile segment from (r0, y0) to (r1, y1) in the XY plane.
def profile_segment(r0: FLOAT, y0: FLOAT, r1: FLOAT, y1: FLOAT) -> GEOMETRY_BUNDLE:
    line = curve_bezier(resolution=1, start=<r0, y0, 0.0>, end=<r1, y1, 0.0>)
    return(curve=line.geometry)
end

# A straight outline segment from (x0, y0) to (x1, y1) in the XY plane.
def outline_segment(x0: FLOAT, y0: FLOAT, x1: FLOAT, y1: FLOAT) -> GEOMETRY_BUNDLE:
    line = curve_bezier(resolution=1, start=<x0, y0, 0.0>, end=<x1, y1, 0.0>)
    return(curve=line.geometry)
end

# The axis every stone is swept along: a unit line up +Y. Ring heights run past its ends.
def gem_axis() -> GEOMETRY_BUNDLE:
    line = curve_bezier(resolution=1, start=<0.0, 0.0, 0.0>, end=<0.0, 1.0, 0.0>)
    return(curve=line.geometry)
end

# Round outline with `steps` corners, first corner on +X.
def outline_round(steps: INT = 24) -> GEOMETRY_BUNDLE:
    circle = circle_curve(radius=1.0, resolution=steps)
    flat = transform_geometry(geometry=circle.geometry, rotation=<1.5707964, 0.0, 0.0>)
    return(curve=flat.geometry)
end

# Square outline, corners at (+-1, +-1).
def outline_square() -> GEOMETRY_BUNDLE:
    right = outline_segment(x0=1.0, y0=-1.0, x1=1.0, y1=1.0)
    top = outline_segment(x0=1.0, y0=1.0, x1=-1.0, y1=1.0)
    left = outline_segment(x0=-1.0, y0=1.0, x1=-1.0, y1=-1.0)
    j1 = join_curves(curve_a=right.curve, curve_b=top.curve)
    j2 = join_curves(curve_a=j1.geometry, curve_b=left.curve)
    return(curve=j2.geometry)
end

# Square with its four corners cut off, the emerald outline: `cut` along X and `cut_y` along Y, each
# a fraction of the half width (a stone stretched by `aspect` keeps a square chamfer with cut_y = cut / aspect).
def outline_cut_corner(cut: FLOAT = 0.2, cut_y: FLOAT = 0.2) -> GEOMETRY_BUNDLE:
    inner = float_math(operation="SUBTRACT", a=1.0, b=cut)
    low = float_math(operation="NEGATE", a=inner.result)
    inner_y = float_math(operation="SUBTRACT", a=1.0, b=cut_y)
    low_y = float_math(operation="NEGATE", a=inner_y.result)
    s1 = outline_segment(x0=1.0, y0=low_y.result, x1=1.0, y1=inner_y.result)
    s2 = outline_segment(x0=1.0, y0=inner_y.result, x1=inner.result, y1=1.0)
    s3 = outline_segment(x0=inner.result, y0=1.0, x1=low.result, y1=1.0)
    s4 = outline_segment(x0=low.result, y0=1.0, x1=-1.0, y1=inner_y.result)
    s5 = outline_segment(x0=-1.0, y0=inner_y.result, x1=-1.0, y1=low_y.result)
    s6 = outline_segment(x0=-1.0, y0=low_y.result, x1=low.result, y1=-1.0)
    s7 = outline_segment(x0=low.result, y0=-1.0, x1=inner.result, y1=-1.0)
    j1 = join_curves(curve_a=s1.curve, curve_b=s2.curve)
    j2 = join_curves(curve_a=j1.geometry, curve_b=s3.curve)
    j3 = join_curves(curve_a=j2.geometry, curve_b=s4.curve)
    j4 = join_curves(curve_a=j3.geometry, curve_b=s5.curve)
    j5 = join_curves(curve_a=j4.geometry, curve_b=s6.curve)
    j6 = join_curves(curve_a=j5.geometry, curve_b=s7.curve)
    return(curve=j6.geometry)
end

# Square with its corners rounded by `corner` (a fraction of the half width): the cushion outline.
def outline_cushion(corner: FLOAT = 0.35) -> GEOMETRY_BUNDLE:
    inner = float_math(operation="SUBTRACT", a=1.0, b=corner)
    low = float_math(operation="NEGATE", a=inner.result)
    s1 = outline_segment(x0=1.0, y0=low.result, x1=1.0, y1=inner.result)
    c1 = curve_bezier(resolution=4, start=<1.0, inner.result, 0.0>, handle_start=<1.0, 1.0, 0.0>, handle_end=<1.0, 1.0, 0.0>, end=<inner.result, 1.0, 0.0>)
    s2 = outline_segment(x0=inner.result, y0=1.0, x1=low.result, y1=1.0)
    c2 = curve_bezier(resolution=4, start=<low.result, 1.0, 0.0>, handle_start=<-1.0, 1.0, 0.0>, handle_end=<-1.0, 1.0, 0.0>, end=<-1.0, inner.result, 0.0>)
    s3 = outline_segment(x0=-1.0, y0=inner.result, x1=-1.0, y1=low.result)
    c3 = curve_bezier(resolution=4, start=<-1.0, low.result, 0.0>, handle_start=<-1.0, -1.0, 0.0>, handle_end=<-1.0, -1.0, 0.0>, end=<low.result, -1.0, 0.0>)
    s4 = outline_segment(x0=low.result, y0=-1.0, x1=inner.result, y1=-1.0)
    c4 = curve_bezier(resolution=4, start=<inner.result, -1.0, 0.0>, handle_start=<1.0, -1.0, 0.0>, handle_end=<1.0, -1.0, 0.0>, end=<1.0, low.result, 0.0>)
    j1 = join_curves(curve_a=s1.curve, curve_b=c1.geometry)
    j2 = join_curves(curve_a=j1.geometry, curve_b=s2.curve)
    j3 = join_curves(curve_a=j2.geometry, curve_b=c2.geometry)
    j4 = join_curves(curve_a=j3.geometry, curve_b=s3.curve)
    j5 = join_curves(curve_a=j4.geometry, curve_b=c3.geometry)
    j6 = join_curves(curve_a=j5.geometry, curve_b=s4.curve)
    j7 = join_curves(curve_a=j6.geometry, curve_b=c4.geometry)
    return(curve=j7.geometry)
end

# The outline a cut is swept with, by number: 0 round with `steps` corners, 1 square, 2 cushion
# (corners rounded by `corner`), 3 square with corners cut by `corner`.
def gem_outline(kind: INT = 0, steps: INT = 24, corner: FLOAT = 0.3, aspect: FLOAT = 1.0) -> GEOMETRY_BUNDLE:
    round = outline_round(steps=steps)
    square = outline_square()
    cushion = outline_cushion(corner=corner)
    corner_y = float_math(operation="DIVIDE", a=corner, b=aspect)
    cut = outline_cut_corner(cut=corner, cut_y=corner_y.result)
    is_square = compare(a=kind, b=1.0)
    is_cushion = compare(a=kind, b=2.0)
    is_cut = compare(a=kind, b=3.0)
    with_square = switch_geometry(switch=is_square.value, false=round.curve, true=square.curve)
    with_cushion = switch_geometry(switch=is_cushion.value, false=with_square.geometry, true=cushion.curve)
    chosen = switch_geometry(switch=is_cut.value, false=with_cushion.geometry, true=cut.curve)
    return(curve=chosen.geometry)
end

# Point cut: an octahedron, a four-cornered girdle between a pyramid above and one below.
def gem_point(size: FLOAT = 1.0, aspect: FLOAT = 1.0, crown_height: FLOAT = 0.3, pavilion_height: FLOAT = 0.45, outline: INT = 0, corner: FLOAT = 0.3) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    crown = float_math(operation="MULTIPLY", a=size, b=crown_height)
    pavilion = float_math(operation="MULTIPLY", a=size, b=pavilion_height)
    depth = float_math(operation="NEGATE", a=pavilion.result)
    upper = profile_segment(r0=0.0, y0=crown.result, r1=half.result, y1=0.0)
    lower = profile_segment(r0=half.result, y0=0.0, r1=0.0, y1=depth.result)
    profile = join_curves(curve_a=upper.curve, curve_b=lower.curve)
    axis = gem_axis()
    shape = gem_outline(kind=outline, steps=4, corner=corner, aspect=aspect)
    solid = curve_to_mesh(curve=axis.curve, profile_curve=shape.curve, radius_profile=profile.geometry)
    stretched = transform_geometry(geometry=solid.geometry, scale=<1.0, 1.0, aspect>)
    faceted = split_sharp_edges(geometry=stretched.geometry, angle=5.0)
    return(mesh=faceted.geometry)
end

# Table cut: a point cut ground flat on top; one band of crown facets and a pyramid of pavilion facets.
def gem_table(size: FLOAT = 1.0, sides: INT = 8, aspect: FLOAT = 1.0, table_fraction: FLOAT = 0.55, crown_height: FLOAT = 0.3, pavilion_height: FLOAT = 0.45, outline: INT = 0, corner: FLOAT = 0.3) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    table_radius = float_math(operation="MULTIPLY", a=half.result, b=table_fraction)
    crown = float_math(operation="MULTIPLY", a=size, b=crown_height)
    pavilion = float_math(operation="MULTIPLY", a=size, b=pavilion_height)
    depth = float_math(operation="NEGATE", a=pavilion.result)
    top = profile_segment(r0=0.0, y0=crown.result, r1=table_radius.result, y1=crown.result)
    crown_facets = profile_segment(r0=table_radius.result, y0=crown.result, r1=half.result, y1=0.0)
    pavilion_facets = profile_segment(r0=half.result, y0=0.0, r1=0.0, y1=depth.result)
    upper = join_curves(curve_a=top.curve, curve_b=crown_facets.curve)
    profile = join_curves(curve_a=upper.geometry, curve_b=pavilion_facets.curve)
    axis = gem_axis()
    shape = gem_outline(kind=outline, steps=sides, corner=corner, aspect=aspect)
    solid = curve_to_mesh(curve=axis.curve, profile_curve=shape.curve, radius_profile=profile.geometry)
    stretched = transform_geometry(geometry=solid.geometry, scale=<1.0, 1.0, aspect>)
    faceted = split_sharp_edges(geometry=stretched.geometry, angle=5.0)
    return(mesh=faceted.geometry)
end

# Step (trap) cut, emerald style: `rows` rows of long facets on each side of a rectangle with its
# corners cut by `corner_cut`, each row steeper than the one inside it, the pavilion stepping down
# to a point culet. `aspect` is length (Z) over width (X). A row's corners lie on a parabola
# (height H * (1 - t^2)), so each profile half is one quadratic curve of `rows` pieces.
def gem_step(size: FLOAT = 1.0, aspect: FLOAT = 1.4, rows: INT = 3, corner_cut: FLOAT = 0.2, table_fraction: FLOAT = 0.55, crown_height: FLOAT = 0.3, pavilion_height: FLOAT = 0.45) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    crown = float_math(operation="MULTIPLY", a=size, b=crown_height)
    pavilion = float_math(operation="MULTIPLY", a=size, b=pavilion_height)
    table_radius = float_math(operation="MULTIPLY", a=half.result, b=table_fraction)
    crown_control = float_math(operation="MULTIPLY", a=float_math(operation="ADD", a=table_radius.result, b=half.result).result, b=0.5)
    pavilion_control = float_math(operation="MULTIPLY", a=half.result, b=0.5)
    culet_depth = float_math(operation="NEGATE", a=pavilion.result)
    top = profile_segment(r0=0.0, y0=crown.result, r1=table_radius.result, y1=crown.result)
    crown_rows = curve_bezier(resolution=rows, start=<table_radius.result, crown.result, 0.0>, handle_start=<crown_control.result, crown.result, 0.0>, end=<half.result, 0.0, 0.0>, mode="QUADRATIC")
    pavilion_rows = curve_bezier(resolution=rows, start=<half.result, 0.0, 0.0>, handle_start=<pavilion_control.result, culet_depth.result, 0.0>, end=<0.0, culet_depth.result, 0.0>, mode="QUADRATIC")
    j1 = join_curves(curve_a=top.curve, curve_b=crown_rows.geometry)
    profile = join_curves(curve_a=j1.geometry, curve_b=pavilion_rows.geometry)
    corner_y = float_math(operation="DIVIDE", a=corner_cut, b=aspect)
    outline = outline_cut_corner(cut=corner_cut, cut_y=corner_y.result)
    axis = gem_axis()
    solid = curve_to_mesh(curve=axis.curve, profile_curve=outline.curve, radius_profile=profile.geometry)
    stretched = transform_geometry(geometry=solid.geometry, scale=<1.0, 1.0, aspect>)
    faceted = split_sharp_edges(geometry=stretched.geometry, angle=5.0)
    return(mesh=faceted.geometry)
end

# Rose cut with 6 facets: a flat hexagonal base under a six-sided pyramid.
def gem_rose_6(size: FLOAT = 1.0, aspect: FLOAT = 1.0, crown_height: FLOAT = 0.3, outline: INT = 0, corner: FLOAT = 0.3) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    dome = float_math(operation="MULTIPLY", a=size, b=crown_height)
    slope = profile_segment(r0=0.0, y0=dome.result, r1=half.result, y1=0.0)
    back = profile_segment(r0=half.result, y0=0.0, r1=0.0, y1=0.0)
    profile = join_curves(curve_a=slope.curve, curve_b=back.curve)
    axis = gem_axis()
    shape = gem_outline(kind=outline, steps=6, corner=corner, aspect=aspect)
    solid = curve_to_mesh(curve=axis.curve, profile_curve=shape.curve, radius_profile=profile.geometry)
    stretched = transform_geometry(geometry=solid.geometry, scale=<1.0, 1.0, aspect>)
    faceted = split_sharp_edges(geometry=stretched.geometry, angle=5.0)
    return(mesh=faceted.geometry)
end

# Rose cut with 12 facets: a flat hexagonal base under a dome of six triangles over six trapezoids.
def gem_rose(size: FLOAT = 1.0, aspect: FLOAT = 1.0, crown_height: FLOAT = 0.3, outline: INT = 0, corner: FLOAT = 0.3) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    dome = float_math(operation="MULTIPLY", a=size, b=crown_height)
    star_radius = float_math(operation="MULTIPLY", a=half.result, b=0.5)
    star_height = float_math(operation="MULTIPLY", a=dome.result, b=0.6)
    apex = profile_segment(r0=0.0, y0=dome.result, r1=star_radius.result, y1=star_height.result)
    slope = profile_segment(r0=star_radius.result, y0=star_height.result, r1=half.result, y1=0.0)
    back = profile_segment(r0=half.result, y0=0.0, r1=0.0, y1=0.0)
    upper = join_curves(curve_a=apex.curve, curve_b=slope.curve)
    profile = join_curves(curve_a=upper.geometry, curve_b=back.curve)
    axis = gem_axis()
    shape = gem_outline(kind=outline, steps=6, corner=corner, aspect=aspect)
    solid = curve_to_mesh(curve=axis.curve, profile_curve=shape.curve, radius_profile=profile.geometry)
    stretched = transform_geometry(geometry=solid.geometry, scale=<1.0, 1.0, aspect>)
    faceted = split_sharp_edges(geometry=stretched.geometry, angle=5.0)
    return(mesh=faceted.geometry)
end

# Rose cut with 24 facets: the star ring and the two lower rings sit half a facet apart (curve_to_mesh
# twist), so the bands between them are triangles. `sides` is the outline's corner count when no
# `outline` is given; the half-facet turn is 180 degrees over `sides`.
def gem_rose_24(size: FLOAT = 1.0, aspect: FLOAT = 1.0, crown_height: FLOAT = 0.3, sides: INT = 6, outline: INT = 0, corner: FLOAT = 0.3) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    dome = float_math(operation="MULTIPLY", a=size, b=crown_height)
    star_radius = float_math(operation="MULTIPLY", a=half.result, b=0.35)
    star_height = float_math(operation="MULTIPLY", a=dome.result, b=0.85)
    middle_radius = float_math(operation="MULTIPLY", a=half.result, b=0.7)
    middle_height = float_math(operation="MULTIPLY", a=dome.result, b=0.4)
    apex = profile_segment(r0=0.0, y0=dome.result, r1=star_radius.result, y1=star_height.result)
    star = profile_segment(r0=star_radius.result, y0=star_height.result, r1=middle_radius.result, y1=middle_height.result)
    slope = profile_segment(r0=middle_radius.result, y0=middle_height.result, r1=half.result, y1=0.0)
    back = profile_segment(r0=half.result, y0=0.0, r1=0.0, y1=0.0)
    j1 = join_curves(curve_a=apex.curve, curve_b=star.curve)
    j2 = join_curves(curve_a=j1.geometry, curve_b=slope.curve)
    profile = join_curves(curve_a=j2.geometry, curve_b=back.curve)
    ring = input_vertex_index(geometry=profile.geometry)
    below_apex = float_math(operation="MAXIMUM", a=float_math(operation="SUBTRACT", a=ring.result, b=1.0).result, b=0.0)
    turned = float_math(operation="MINIMUM", a=below_apex.result, b=1.0)
    half_turn = float_math(operation="DIVIDE", a=3.1415927, b=sides)
    half_facet = float_math(operation="MULTIPLY", a=turned.result, b=half_turn.result)
    axis = gem_axis()
    shape = gem_outline(kind=outline, steps=sides, corner=corner, aspect=aspect)
    solid = curve_to_mesh(curve=axis.curve, profile_curve=shape.curve, radius_profile=profile.geometry, twist=half_facet.result)
    stretched = transform_geometry(geometry=solid.geometry, scale=<1.0, 1.0, aspect>)
    faceted = split_sharp_edges(geometry=stretched.geometry, angle=5.0)
    return(mesh=faceted.geometry)
end

# Cabochon: a smooth ellipsoidal dome on a round or, with `aspect`, oval girdle, with a flat back, or
# with `back_dome` (a fraction of `size`) a second dome below the girdle: the double cabochon.
def gem_cabochon(size: FLOAT = 1.0, aspect: FLOAT = 1.0, crown_height: FLOAT = 0.3, back_dome: FLOAT = 0.0, segments: INT = 24, outline: INT = 0, corner: FLOAT = 0.3) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    dome = float_math(operation="MULTIPLY", a=size, b=crown_height)
    across = float_math(operation="MULTIPLY", a=half.result, b=0.5522848)
    up = float_math(operation="MULTIPLY", a=dome.result, b=0.5522848)
    back = float_math(operation="MULTIPLY", a=size, b=back_dome)
    below = float_math(operation="NEGATE", a=back.result)
    back_up = float_math(operation="MULTIPLY", a=below.result, b=0.5522848)
    arc = curve_bezier(resolution=12, start=<0.0, dome.result, 0.0>, handle_start=<across.result, dome.result, 0.0>, handle_end=<half.result, up.result, 0.0>, end=<half.result, 0.0, 0.0>)
    underside = curve_bezier(resolution=8, start=<half.result, 0.0, 0.0>, handle_start=<half.result, back_up.result, 0.0>, handle_end=<across.result, below.result, 0.0>, end=<0.0, below.result, 0.0>)
    profile = join_curves(curve_a=arc.geometry, curve_b=underside.geometry)
    axis = gem_axis()
    shape = gem_outline(kind=outline, steps=segments, corner=corner, aspect=aspect)
    solid = curve_to_mesh(curve=axis.curve, profile_curve=shape.curve, radius_profile=profile.geometry)
    stretched = transform_geometry(geometry=solid.geometry, scale=<1.0, 1.0, aspect>)
    return(mesh=stretched.geometry)
end

# Round pearl: a sphere of diameter `size`, poles on the Y axis.
def gem_pearl(size: FLOAT = 1.0, segments: INT = 24, rings: INT = 12) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    sphere = uv_sphere(radius=half.result, segments=segments, rings=rings)
    return(mesh=sphere.mesh)
end

# Drop pearl: a round pearl pulled up toward a point; `drop` 0 is the sphere, 1 a teardrop.
def gem_pearl_drop(size: FLOAT = 1.0, drop: FLOAT = 0.8, segments: INT = 24, rings: INT = 12) -> GEOMETRY_BUNDLE:
    half = float_math(operation="MULTIPLY", a=size, b=0.5)
    sphere = gem_pearl(size=size, segments=segments, rings=rings)
    position = input_position(geometry=sphere.mesh)
    axes = separate_xyz(vector=position.vector)
    unit_up = float_math(operation="MAXIMUM", a=float_math(operation="DIVIDE", a=axes.y, b=half.result).result, b=0.0)
    pull = float_math(operation="MULTIPLY", a=unit_up.result, b=drop)
    waist = float_math(operation="MULTIPLY", a=pull.result, b=-0.5)
    offset = combine_xyz(x=float_math(operation="MULTIPLY", a=axes.x, b=waist.result).result, y=float_math(operation="MULTIPLY", a=axes.y, b=pull.result).result, z=float_math(operation="MULTIPLY", a=axes.z, b=waist.result).result)
    pulled = set_position(geometry=sphere.mesh, offset=offset.vector)
    return(mesh=pulled.geometry)
end

# Baroque pearl: a drop pearl whose radius is varied by smooth 3D noise; `irregularity` is the
# fraction of the radius, `lobe_size` the noise feature size as a fraction of `size`.
def gem_pearl_baroque(size: FLOAT = 1.0, drop: FLOAT = 0.3, irregularity: FLOAT = 0.25, lobe_size: FLOAT = 0.6, seed: INT = 0, segments: INT = 24, rings: INT = 12) -> GEOMETRY_BUNDLE:
    base = gem_pearl_drop(size=size, drop=drop, segments=segments, rings=rings)
    position = input_position(geometry=base.mesh)
    axes = separate_xyz(vector=position.vector)
    lobes = noise_field(geometry=base.mesh, scale=float_math(operation="MULTIPLY", a=size, b=lobe_size).result, seed=seed)
    grow = float_math(operation="MULTIPLY", a=lobes.result, b=irregularity)
    offset = combine_xyz(x=float_math(operation="MULTIPLY", a=axes.x, b=grow.result).result, y=float_math(operation="MULTIPLY", a=axes.y, b=grow.result).result, z=float_math(operation="MULTIPLY", a=axes.z, b=grow.result).result)
    rough = set_position(geometry=base.mesh, offset=offset.vector)
    return(mesh=rough.geometry)
end
