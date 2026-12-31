# Masonry: courses of stone laid in a wall region, built from general nodes (curve_boolean, fill_curve, inset_faces,
# solidify_mesh). Units are metres; a wall region is a closed curve in the XY plane and its stones face +Z.

# A pseudo-random number in 0..1 from two numbers and a seed, per element when a or b is a field.
def hash2(u: FLOAT, v: FLOAT, seed: FLOAT) -> FLOAT:
    mixed = float_math(operation=ADD, a=u * 12.9898, b=v * 78.233)
    seeded = float_math(operation=ADD, a=mixed.result, b=seed * 37.719)
    wave = float_math(operation=SIN, a=seeded.result)
    spread = float_math(operation=MULTIPLY, a=wave.result, b=43758.5453)
    unit = float_math(operation=FRACT, a=spread.result)
    return(out=unit.result)
end

# The whole part of a number, per element.
def floor_of(value: FLOAT) -> FLOAT:
    part = float_math(operation=FRACT, a=value)
    whole = float_math(operation=SUBTRACT, a=value, b=part.result)
    return(out=whole.result)
end

# The stone row a sheet position belongs to: the grid has two bands per row, a stone band and a mortar band, centred on z = 0.
def course_of(z: FLOAT, pitch: FLOAT, courses: FLOAT) -> FLOAT:
    line = float_math(operation=ADD, a=z / pitch, b=courses + 0.5)
    line_whole = floor_of(value=line.result)
    half = float_math(operation=MULTIPLY, a=line_whole.out, b=0.5)
    row = floor_of(value=half.result)
    return(out=row.out)
end

# The height of the bottom of a sheet position's course: rows stacked from base, each row's height wobbling on its own.
def course_y(z: FLOAT, pitch: FLOAT, courses: FLOAT, base: FLOAT, seed: FLOAT) -> FLOAT:
    line = float_math(operation=ADD, a=z / pitch, b=courses + 0.5)
    line_whole = floor_of(value=line.result)
    level_half = float_math(operation=MULTIPLY, a=line_whole.out + 1.0, b=0.5)
    level = floor_of(value=level_half.result)
    wobble = float_math(operation=SIN, a=level.out * 1.7 + seed)
    rise = float_math(operation=ADD, a=level.out, b=wobble.result * 0.2)
    height = float_math(operation=ADD, a=base, b=rise.result * pitch)
    return(out=height.result)
end

# One quad per stone over the box of a region, as a flat sheet in the XY plane: courses of wobbling height stacked from the
# region's lowest point to past its highest, each course's joints shifted and jittered on their own (running bond, stones
# 0.5 to 1.5 times the nominal length). Every course owns its corners, so no two courses share a joint; the mortar bands between
# courses are not in the sheet.
def stone_sheet(region: GEOMETRY_BUNDLE, pitch: FLOAT, length: FLOAT, seed: FLOAT) -> GEOMETRY_BUNDLE:
    box = bound_box(geometry=region)
    lo = separate_xyz(vector=box.min)
    hi = separate_xyz(vector=box.max)
    width = float_math(operation=SUBTRACT, a=hi.x, b=lo.x)
    height = float_math(operation=SUBTRACT, a=hi.y, b=lo.y)
    across = float_to_int(value=width.result / length + 3.0, mode=CEIL)
    courses = float_to_int(value=height.result / pitch + 1.0, mode=CEIL)
    bands = integer_math(a=courses.result, b=2, operation=MULTIPLY)
    centre_x = float_math(operation=MULTIPLY, a=hi.x + lo.x, b=0.5)
    grid = mesh_grid(u_tiles=across.result, v_tiles=bands.result, u_total_size=across.result * length, v_total_size=bands.result * pitch)
    pos = input_position(geometry=grid.mesh)
    p = separate_xyz(vector=pos.position)
    # Points go to the mirror image of the grid's columns (x -> -x) so that moving them flat leaves the faces counter-clockwise
    # seen from +Z, the way the wall faces; the sheet's corners land where they always did.
    mirrored = float_math(operation=NEGATE, a=p.x)
    column = float_math(operation=ADD, a=mirrored.result / length, b=across.result * 0.5 + 0.5)
    column_whole = floor_of(value=column.result)
    course = course_of(z=p.z, pitch=pitch, courses=courses.result)
    rise_y = course_y(z=p.z, pitch=pitch, courses=courses.result, base=lo.y, seed=seed)
    shift = hash2(u=course.out, v=0.0, seed=seed)
    jitter = hash2(u=column_whole.out, v=course.out, seed=seed + 1.0)
    along = float_math(operation=ADD, a=shift.out * length, b=(jitter.out - 0.5) * length * 0.5)
    move_x = float_math(operation=ADD, a=along.result + centre_x.result, b=p.x * -2.0)
    move_z = float_math(operation=NEGATE, a=p.z)
    move = combine_xyz(x=move_x.result, y=rise_y.out, z=move_z.result)
    placed = set_position(geometry=grid.mesh, offset=move.vector)
    # mesh_grid numbers its faces column by column, a column's bands bottom to top, and the bands per column are even, so every
    # even face is a stone and every odd face a mortar band.
    face = input_face_index(geometry=placed.geometry)
    band_pair = floor_of(value=(face.face_index + 0.25) * 0.5)
    band_odd = float_math(operation=SUBTRACT, a=face.face_index, b=band_pair.out * 2.0)
    is_stone = compare(a=band_odd.result, b=0.5, mode=LESS)
    stones = separate_geometry(geometry=placed.geometry, selection=is_stone.value)
    return(geometry=stones.selected)
end

# The stones of a wall as flat faces: the sheet of stones clipped to the wall region and cut round the openings, each piece
# filled; pieces thinner than min_width are folded into their neighbour by the cuts. Openings is a set of closed curves, or empty.
def wall_footprints(region: GEOMETRY_BUNDLE, openings: GEOMETRY_BUNDLE, pitch: FLOAT, length: FLOAT, seed: FLOAT, min_width: FLOAT, gap: FLOAT) -> GEOMETRY_BUNDLE:
    sheet = stone_sheet(region=region, pitch=pitch, length=length, seed=seed)
    cut = sheet_footprints(sheet=sheet.geometry, region=region, openings=openings, min_width=min_width, gap=gap)
    return(geometry=cut.geometry)
end

# The quads of a sheet clipped to a region, cut round the openings and filled; the cuts fold pieces thinner than min_width into
# their neighbour. The quads are pulled apart a hair first so each comes out as its own closed loop.
def sheet_footprints(sheet: GEOMETRY_BUNDLE, region: GEOMETRY_BUNDLE, openings: GEOMETRY_BUNDLE, min_width: FLOAT, gap: FLOAT) -> GEOMETRY_BUNDLE:
    split = extrude_mesh(geometry=sheet, offset=0.0001)
    loose = separate_geometry(geometry=split.geometry, selection=split.generated)
    loops = mesh_to_curve(geometry=loose.selected, source=BOUNDARY)
    inside = curve_boolean(a=loops.curve, b=region, operation=INTERSECTION, min_width=min_width)
    cut = curve_boolean(a=inside.curve, b=openings, operation=DIFFERENCE, min_width=min_width)
    faces = fill_curve(curves=cut.curve, inset=gap)
    return(geometry=faces.mesh)
end

# Quoin stones along both ends of a region as a flat sheet: one stone per course at each end, alternately long and short so they
# interlock with the courses of wall_footprints (same rows, same heights).
def quoin_sheet(region: GEOMETRY_BUNDLE, pitch: FLOAT, long: FLOAT, short: FLOAT, seed: FLOAT) -> GEOMETRY_BUNDLE:
    box = bound_box(geometry=region)
    lo = separate_xyz(vector=box.min)
    hi = separate_xyz(vector=box.max)
    height = float_math(operation=SUBTRACT, a=hi.y, b=lo.y)
    courses = float_to_int(value=height.result / pitch + 1.0, mode=CEIL)
    bands = integer_math(a=courses.result, b=2, operation=MULTIPLY)
    grid = mesh_grid(u_tiles=4, v_tiles=bands.result, u_total_size=4.0, v_total_size=bands.result * pitch)
    pos = input_position(geometry=grid.mesh)
    p = separate_xyz(vector=pos.position)
    course = course_of(z=p.z, pitch=pitch, courses=courses.result)
    rise_y = course_y(z=p.z, pitch=pitch, courses=courses.result, base=lo.y, seed=seed)
    half_row = float_math(operation=MULTIPLY, a=course.out, b=0.5)
    whole_pair = floor_of(value=half_row.result)
    odd_row = float_math(operation=SUBTRACT, a=course.out, b=whole_pair.out * 2.0)
    reach = float_math(operation=ADD, a=short, b=odd_row.result * (long - short))
    centre = float_math(operation=MULTIPLY, a=hi.x + lo.x, b=0.5)
    mirrored = float_math(operation=NEGATE, a=p.x)
    column = floor_of(value=mirrored.result + 2.5)
    out_left = float_math(operation=SUBTRACT, a=lo.x, b=1.0)
    in_left = float_math(operation=ADD, a=lo.x, b=reach.result)
    in_right = float_math(operation=SUBTRACT, a=hi.x, b=reach.result)
    out_right = float_math(operation=ADD, a=hi.x, b=1.0)
    is_c1 = compare(a=column.out, b=0.5, mode=GREATER)
    is_c2 = compare(a=column.out, b=1.5, mode=GREATER)
    is_c3 = compare(a=column.out, b=2.5, mode=GREATER)
    is_c4 = compare(a=column.out, b=3.5, mode=GREATER)
    x0 = switch_float(switch=is_c1.value, false=out_left.result, true=in_left.result)
    x1 = switch_float(switch=is_c2.value, false=x0.result, true=centre.result)
    x2 = switch_float(switch=is_c3.value, false=x1.result, true=in_right.result)
    x3 = switch_float(switch=is_c4.value, false=x2.result, true=out_right.result)
    move_x = float_math(operation=SUBTRACT, a=x3.result, b=p.x)
    move_z = float_math(operation=NEGATE, a=p.z)
    move = combine_xyz(x=move_x.result, y=rise_y.out, z=move_z.result)
    placed = set_position(geometry=grid.mesh, offset=move.vector)
    face = input_face_index(geometry=placed.geometry)
    band_pair = floor_of(value=(face.face_index + 0.25) * 0.5)
    band_odd = float_math(operation=SUBTRACT, a=face.face_index, b=band_pair.out * 2.0)
    is_stone = compare(a=band_odd.result, b=0.5, mode=LESS)
    face_column = floor_of(value=(face.face_index + 0.25) / bands.result)
    end_gap = float_math(operation=MULTIPLY, a=face_column.out, b=3.0 - face_column.out)
    is_end = compare(a=end_gap.result, b=0.5, mode=LESS)
    keep = boolean_math(a=is_stone.value, b=is_end.value, operation=AND)
    stones = separate_geometry(geometry=placed.geometry, selection=keep.value)
    return(geometry=stones.selected)
end

# A wall with quoins: the quoin stones along both ends, and the running-bond courses over the rest of the region.
def quoined_footprints(region: GEOMETRY_BUNDLE, openings: GEOMETRY_BUNDLE, pitch: FLOAT, length: FLOAT, seed: FLOAT, long: FLOAT, short: FLOAT, min_width: FLOAT, gap: FLOAT) -> GEOMETRY_BUNDLE:
    quoins = quoin_sheet(region=region, pitch=pitch, long=long, short=short, seed=seed)
    quoin_faces = sheet_footprints(sheet=quoins.geometry, region=region, openings=openings, min_width=min_width, gap=gap)
    split = extrude_mesh(geometry=quoins.geometry, offset=0.0001)
    loose = separate_geometry(geometry=split.geometry, selection=split.generated)
    zone = mesh_to_curve(geometry=loose.selected, source=BOUNDARY)
    rest = curve_boolean(a=region, b=zone.curve, operation=DIFFERENCE)
    courses = wall_footprints(region=rest.curve, openings=openings, pitch=pitch, length=length, seed=seed, min_width=min_width, gap=gap)
    both = join_geometry(a=quoin_faces.geometry, b=courses.geometry)
    return(geometry=both.geometry)
end

# Footprints to stones: each extruded the wall thickness, and its edges bevelled by the joint width. A footprint is one stone
# however many faces fill it (fill_curve welds a notched stone's faces into one patch, and pulls it in by the joint gap).
def stones_from_footprints(footprints: GEOMETRY_BUNDLE, depth: FLOAT, joint: FLOAT) -> GEOMETRY_BUNDLE:
    solid = solidify_mesh(geometry=footprints, thickness=depth)
    rounded = bevel(geometry=solid.geometry, width=joint, segments=1, angle=35.0)
    return(geometry=rounded.geometry)
end

# A wall of stone: footprints for the region and openings, then stones.
def masonry_wall(region: GEOMETRY_BUNDLE, openings: GEOMETRY_BUNDLE, pitch: FLOAT, length: FLOAT, seed: FLOAT, depth: FLOAT, joint: FLOAT) -> GEOMETRY_BUNDLE:
    footprints = quoined_footprints(region=region, openings=openings, pitch=pitch, length=length, seed=seed, long=0.9, short=0.45, min_width=0.1, gap=0.04)
    stones = stones_from_footprints(footprints=footprints.geometry, depth=depth, joint=joint)
    return(geometry=stones.geometry)
end
