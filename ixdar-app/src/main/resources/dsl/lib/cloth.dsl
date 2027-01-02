# Cloth for Cromwell's Nightmare (DSL-69). A garment is a thin swept sheet, one panel per body
# region, fitted to the body, folded and given thickness; cromwell_movie/dsl/plans/cloth.md has the
# reasoning. Every group takes the body mesh as an input; the joint points a panel is swept along
# come from lib/mannequin.dsl's arm_joint for the stand-in body and from the body plan otherwise.
#   from lib.cloth import *
#   from lib.sweep import *
#   sleeve = cloth_fit(sheet=sweep_tube(..., closed_ends=false).mesh, body=body.mesh, label="doublet_sleeve_left")

from sweep import *

# Folds an open sheet: noise of height `fold_amount` and size `fold_scale` pushed along its normals.
def cloth_fold(sheet: GEOMETRY_BUNDLE, fold_amount: FLOAT = 0.0, fold_scale: FLOAT = 0.15, seed: INT = 1) -> GEOMETRY_BUNDLE:
    normal = input_normal(geometry=sheet)
    wave = noise_field(geometry=sheet, scale=fold_scale, seed=seed)
    push = vector_math(operation=SCALE, a=normal.normal, scale=wave.result * fold_amount)
    folded = set_position(geometry=sheet, offset=push.vector)
    return(sheet=folded.geometry)
end

# Tears an open sheet, thickens it `thickness` outward along its normals into a watertight shell
# and labels it `label`.
def cloth_finish(sheet: GEOMETRY_BUNDLE, thickness: FLOAT = 0.004, tears: FLOAT = 0.0, seed: INT = 1, label: STRING = "cloth") -> GEOMETRY_BUNDLE:
    worn = cloth_tear(sheet=sheet, amount=tears, scale=0.12, seed=seed + 40)
    shell = solidify_mesh(geometry=worn.sheet, thickness=thickness)
    labelled = label_geometry(geometry=shell.geometry, labels=label)
    return(mesh=labelled.geometry)
end

# Folds, tears and thickens an open sheet with nothing beneath it to clear (a sample swatch, a
# yoke on its own); a garment worn over a body or other garments goes through cloth_layer.
def cloth_loose(sheet: GEOMETRY_BUNDLE, thickness: FLOAT = 0.004, fold_amount: FLOAT = 0.0, fold_scale: FLOAT = 0.15, seed: INT = 1, tears: FLOAT = 0.0, label: STRING = "cloth") -> GEOMETRY_BUNDLE:
    folded = cloth_fold(sheet=sheet, fold_amount=fold_amount, fold_scale=fold_scale, seed=seed)
    shell = cloth_finish(sheet=folded.sheet, thickness=thickness, tears=tears, seed=seed, label=label)
    return(mesh=shell.mesh)
end

# Lifts every vertex of a sheet that lies inside `under` or nearer to it than `clearance` to that
# clearance above its closest point, leaving the rest of the sheet's shape alone: a weightless
# cloth_drape of a few frames whose edge lengths pull the neighbours along. `under` is the body
# joined with the open sheets of the garments already on it, so `clearance` must exceed the
# thickness of the layer beneath.
def cloth_clear(sheet: GEOMETRY_BUNDLE, under: GEOMETRY_BUNDLE, clearance: FLOAT = 0.012) -> GEOMETRY_BUNDLE:
    cleared = cloth_drape(geometry=sheet, body=under, gravity=0.0, frames=6, iterations=4, stretch=1.0, bend=0.5, offset=clearance, friction=1.0, damping=1.0)
    return(sheet=cleared.geometry)
end

# One garment layer worn over `under` (the body and the open sheets of the layers beneath): the
# sheet is folded, cleared of `under` and thickened. It returns the shell as `mesh` and the cleared
# open sheet as `sheet`, which joins `under` for the next layer out.
def cloth_layer(sheet: GEOMETRY_BUNDLE, under: GEOMETRY_BUNDLE, clearance: FLOAT = 0.012, thickness: FLOAT = 0.004, fold_amount: FLOAT = 0.0, fold_scale: FLOAT = 0.15, seed: INT = 1, tears: FLOAT = 0.0, label: STRING = "cloth") -> GEOMETRY_BUNDLE:
    folded = cloth_fold(sheet=sheet, fold_amount=fold_amount, fold_scale=fold_scale, seed=seed)
    cleared = cloth_clear(sheet=folded.sheet, under=under, clearance=clearance)
    shell = cloth_finish(sheet=cleared.sheet, thickness=thickness, tears=tears, seed=seed, label=label)
    return(mesh=shell.mesh, sheet=cleared.sheet)
end

# Cuts away the part of an open sheet buried deeper than `depth` inside `body` (one closed surface,
# such as the unioned mannequin), as a sleeve is cut at the armhole: a pattern piece swept through
# the body would otherwise be dragged out across it and pass through the layers beside it.
def cloth_trim(sheet: GEOMETRY_BUNDLE, body: GEOMETRY_BUNDLE, depth: FLOAT = 0.02) -> GEOMETRY_BUNDLE:
    buried = select_inside(geometry=sheet, target=body, depth=depth)
    trimmed = delete_geometry(geometry=sheet, selection=buried.selection, domain=POINT)
    return(sheet=trimmed.geometry)
end

# Fits a pattern piece cut close to `body`: the part buried in the body is trimmed away and the rest
# worn over `under` as cloth_layer does, at least `ease` off everything beneath (tight garments a
# centimetre, loose ones more). The piece keeps its cut shape wherever it already clears the body:
# casting it onto the body instead drags vertices across onto neighbouring limbs.
def cloth_fit(sheet: GEOMETRY_BUNDLE, body: GEOMETRY_BUNDLE, under: GEOMETRY_BUNDLE, ease: FLOAT = 0.012, thickness: FLOAT = 0.004, fold_amount: FLOAT = 0.0, fold_scale: FLOAT = 0.15, seed: INT = 1, tears: FLOAT = 0.0, label: STRING = "cloth") -> GEOMETRY_BUNDLE:
    trimmed = cloth_trim(sheet=sheet, body=body)
    layer = cloth_layer(sheet=trimmed.sheet, under=under, clearance=ease, thickness=thickness, fold_amount=fold_amount, fold_scale=fold_scale, seed=seed, tears=tears, label=label)
    return(mesh=layer.mesh, sheet=layer.sheet)
end

# Blends a sheet toward `body`: where `weight` is 1 it lies `ease` off the body, cast onto it along its normals,
# where it is 0 it keeps its place, and between the two it moves that share of the way. A yoke that
# hugs the shoulders and flares into a skirt is one sheet with a weight falling along it, so there
# is no second sheet and no seam. The shrinkwrap offsets are read from the wrapped copy.
def cloth_blend(sheet: GEOMETRY_BUNDLE, body: GEOMETRY_BUNDLE, weight: FLOAT = 1.0, ease: FLOAT = 0.01) -> GEOMETRY_BUNDLE:
    wrapped = shrinkwrap(geometry=sheet, target=body, offset=ease)
    before = input_position(geometry=sheet)
    after = input_position(geometry=wrapped.geometry)
    carried = vector_math(operation=SCALE, a=vector_math(operation=SUBTRACT, a=after.position, b=before.position).vector, scale=weight)
    blended = set_position(geometry=sheet, offset=carried.vector)
    return(sheet=blended.geometry)
end

# Pipes the rim of an open sheet: a round tube of `radius` along every boundary loop, for a hem,
# cuff or edging. Take it from the sheet, before cloth_loose thickens it, and join it to the shell.
def cloth_pipe(sheet: GEOMETRY_BUNDLE, radius: FLOAT = 0.006, sides: INT = 6) -> GEOMETRY_BUNDLE:
    rim = mesh_to_curve(geometry=sheet, source="BOUNDARY")
    piping = curve_to_mesh(curve=rim.curve, radius=radius, resolution=sides)
    return(mesh=piping.mesh)
end

# Sews two sheets that meet along a seam: their vertices closer than `distance` become one, so the
# seam is a shared edge and the shell is thickened as a single sheet. Sheets whose seam loops have
# different vertex counts are bridged with adaptive_bridge_loops instead, which leaves the strip a
# seam allowance wide.
def cloth_seam(a: GEOMETRY_BUNDLE, b: GEOMETRY_BUNDLE, distance: FLOAT = 0.002) -> GEOMETRY_BUNDLE:
    both = join_geometry(a=a, b=b)
    sewn = merge_by_distance(geometry=both.geometry, distance=distance)
    return(sheet=sewn.geometry)
end

# Tears an open sheet: every vertex where the noise of size `scale` is above `1 - 2 * amount` is
# cut away (0 tears nothing, 0.5 half the cloth), leaving ragged holes and edges. It runs on the
# sheet before thickening; solidify_mesh splits the vertices where two holes touch, so the torn
# edges get walls like any other.
def cloth_tear(sheet: GEOMETRY_BUNDLE, amount: FLOAT = 0.15, scale: FLOAT = 0.12, seed: INT = 5) -> GEOMETRY_BUNDLE:
    noise = noise_field(geometry=sheet, scale=scale, seed=seed)
    torn_away = compare(a=noise.result, b=1.0 - amount * 2.0, mode=GREATER)
    holed = delete_geometry(geometry=sheet, selection=torn_away.value, domain=POINT)
    return(sheet=holed.geometry)
end

# Slashes a sheet in `slits` vertical cuts around it between heights `from_y` and `to_y`, each
# cut `width` of its pitch wide (0 cuts nothing), as slashed silk lets the lining show. Run it on
# the sheet before cloth_fit; slits must be few enough to leave a vertex of cloth between two cuts.
def cloth_slash(sheet: GEOMETRY_BUNDLE, slits: INT = 12, width: FLOAT = 0.1, from_y: FLOAT = 0.95, to_y: FLOAT = 1.4) -> GEOMETRY_BUNDLE:
    position = input_position(geometry=sheet)
    axes = separate_xyz(vector=position.position)
    angle = float_math(operation=ATAN2, a=axes.z, b=axes.x)
    column = float_math(operation=COSINE, a=angle.result * slits, b=0.0)
    in_slit = compare(a=column.result, b=1.0 - width, mode=GREATER)
    above = compare(a=axes.y, b=from_y, mode=GREATER)
    below = compare(a=axes.y, b=to_y, mode=LESS)
    in_band = boolean_math(a=above.value, b=below.value, operation=AND)
    cut = boolean_math(a=in_slit.value, b=in_band.value, operation=AND)
    slashed = delete_geometry(geometry=sheet, selection=cut.value, domain=POINT)
    return(sheet=slashed.geometry)
end

# A cloak hung from the neck at `neck_height` to `hem_height`, open down the front. It is cut as a
# wide cone with `pleats` folds `pleat_depth` deep, its collar ring pinned, and cloth_drape lets it
# fall over the shoulders and arms of `body` for `frames` frames, stopping `ease` from them; the
# front opening is cut before the fall so the edges hang free. `flare` scales the width at the hem.
def cloak(body: GEOMETRY_BUNDLE, neck_height: FLOAT = 1.59, hem_height: FLOAT = 0.7, flare: FLOAT = 1.0, pleats: INT = 11, pleat_depth: FLOAT = 0.05, ease: FLOAT = 0.02, frames: INT = 60, thickness: FLOAT = 0.006, tears: FLOAT = 0.0, label: STRING = "cloak") -> GEOMETRY_BUNDLE:
    low = combine_xyz(x=0.0, y=hem_height, z=0.0)
    high = combine_xyz(x=0.0, y=neck_height, z=0.0)
    cone = sweep_tube(start=low.vector, end=high.vector, ring=0.5 * flare, depth=0.75, profile="0,1,0.3,1,0.62,0.78,0.8,0.7,0.93,0.62,1,0.16", segments=60, closed_ends=false, spacing=0.03)
    position = input_position(geometry=cone.mesh)
    axes = separate_xyz(vector=position.position)
    angle = float_math(operation=ATAN2, a=axes.z, b=axes.x)
    fold = float_math(operation=SINE, a=angle.result * pleats, b=0.0)
    hang = float_math(operation=MINIMUM, a=(neck_height - axes.y) / (neck_height - hem_height), b=1.0)
    outward = vector_math(operation=NORMALIZE, a=combine_xyz(x=axes.x, y=0.0, z=axes.z).vector)
    pleated = set_position(geometry=cone.mesh, offset=vector_math(operation=SCALE, a=outward.vector, scale=fold.result * hang.result * pleat_depth).vector)
    front = compare(a=axes.z, b=0.0, mode=GREATER)
    centre = compare(a=float_math(operation=ABSOLUTE, a=axes.x, b=0.0).result, b=0.08, mode=LESS)
    low_enough = compare(a=axes.y, b=neck_height - 0.02, mode=LESS)
    seam_front = boolean_math(a=front.value, b=centre.value, operation=AND)
    opening = boolean_math(a=seam_front.value, b=low_enough.value, operation=AND)
    open_cone = delete_geometry(geometry=pleated.geometry, selection=opening.value, domain=POINT)
    open_position = input_position(geometry=open_cone.geometry)
    open_axes = separate_xyz(vector=open_position.position)
    collar_ring = compare(a=open_axes.y, b=neck_height - 0.005, mode=GREATER)
    fallen = cloth_drape(geometry=open_cone.geometry, body=body, pinned=collar_ring.value, frames=frames, iterations=40, bend=0.3, offset=ease, friction=0.4, damping=0.2, self_distance=0.025)
    shell = cloth_loose(sheet=fallen.geometry, thickness=thickness, fold_amount=0.0, tears=tears, label=label)
    return(mesh=shell.mesh)
end

# Breeches worn over `body`, cut as a tailor does: two baggy leg pieces from the waist to the knee at
# `knee_height`, each notched on its inner side above `crotch_height`, and sewn to each other along
# the notch: the front rise, the back rise and the inseam below them. Returns the shell as `mesh`
# and the open sheet as `sheet`, for the layers worn over it.
def breeches(body: GEOMETRY_BUNDLE, waist_height: FLOAT = 0.9, crotch_height: FLOAT = 0.68, knee_height: FLOAT = 0.46, thickness: FLOAT = 0.005, tears: FLOAT = 0.0, label: STRING = "breeches") -> GEOMETRY_BUNDLE:
    hip = combine_xyz(x=0.09, y=waist_height, z=0.0)
    knee = combine_xyz(x=0.09, y=knee_height, z=0.0)
    below_knee = combine_xyz(x=0.09, y=knee_height - 0.05, z=0.0)
    leg = sweep_tube(start=knee.vector, end=hip.vector, ring=0.12, depth=1.25, profile="0,0.8,0.3,1.15,0.6,1.15,0.85,1.03,1,1.0", segments=28, closed_ends=false, spacing=0.03)
    cuff = sweep_tube(start=below_knee.vector, end=knee.vector, ring=0.082, depth=1.0, profile="0,1,1,1", segments=28, closed_ends=false, spacing=0.025)
    leg_at = input_position(geometry=leg.mesh)
    leg_axes = separate_xyz(vector=leg_at.position)
    inner_side = compare(a=leg_axes.x, b=0.03, mode=LESS)
    above_fork = compare(a=leg_axes.y, b=crotch_height, mode=GREATER)
    notch = boolean_math(a=inner_side.value, b=above_fork.value, operation=AND)
    notched = delete_geometry(geometry=leg.mesh, selection=notch.value, domain=POINT)
    legs_and_cuffs = join_geometry(a=notched.geometry, b=cuff.mesh)
    mirrored_legs = mirror_geometry(geometry=legs_and_cuffs.geometry, axis=X, merge_distance=0.0)
    at = input_position(geometry=mirrored_legs.geometry)
    axes = separate_xyz(vector=at.position)
    across = float_math(operation=ABSOLUTE, a=axes.x, b=0.0)
    near_fork = compare(a=across.result, b=0.075, mode=LESS)
    above_edge = compare(a=axes.y, b=crotch_height - 0.04, mode=GREATER)
    fork_edge = boolean_math(a=near_fork.value, b=above_edge.value, operation=AND)
    rise = compare(a=axes.y, b=crotch_height + 0.02, mode=GREATER)
    in_front = compare(a=axes.z, b=0.0, mode=GREATER)
    front_rise = boolean_math(a=fork_edge.value, b=rise.value, operation=AND)
    to_front = boolean_math(a=front_rise.value, b=in_front.value, operation=AND)
    behind = compare(a=axes.z, b=0.0, mode=LESS)
    to_back = boolean_math(a=front_rise.value, b=behind.value, operation=AND)
    front_seam = switch_float(switch=to_front.value, false=0.0, true=1.0)
    back_seam = switch_float(switch=to_back.value, false=front_seam.result, true=2.0)
    low = compare(a=axes.y, b=crotch_height + 0.02, mode=LESS)
    to_inseam = boolean_math(a=fork_edge.value, b=low.value, operation=AND)
    inseam_seam = switch_float(switch=to_inseam.value, false=back_seam.result, true=3.0)
    above_hem = compare(a=axes.y, b=knee_height - 0.005, mode=GREATER)
    below_hem = compare(a=axes.y, b=knee_height + 0.005, mode=LESS)
    at_hem = boolean_math(a=above_hem.value, b=below_hem.value, operation=AND)
    seams = switch_float(switch=at_hem.value, false=inseam_seam.result, true=4.0)
    sewn = cloth_sew(pieces=mirrored_legs.geometry, seam=false, under=body, clearance=thickness + 0.012, seam_group=seams.result)
    folded = cloth_fold(sheet=sewn.sheet, fold_amount=0.012, fold_scale=0.18, seed=7)
    shell = cloth_finish(sheet=folded.sheet, thickness=thickness, tears=tears, seed=7, label=label)
    return(mesh=shell.mesh, sheet=folded.sheet)
end

# Sews the pieces of one joined sheet along the boundary vertices `seam` selects: each run of them
# is stitched, by arc length, to the nearest run on another piece and the paired vertices are
# welded into one, so the pieces become a single sheet joined along the seam. The sheet is also
# cleared of `under` by `clearance`, as cloth_clear does.
def cloth_sew(pieces: GEOMETRY_BUNDLE, seam: BOOLEAN, under: GEOMETRY_BUNDLE, clearance: FLOAT = 0.012, frames: INT = 16, seam_group: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    pulled = cloth_drape(geometry=pieces, body=under, gravity=0.0, frames=frames, iterations=16, stretch=1.0, bend=0.5, offset=clearance, friction=1.0, damping=1.0, seam=seam, seam_group=seam_group)
    welded = merge_by_distance(geometry=pulled.geometry, distance=0.0005)
    return(sheet=welded.geometry)
end

# The points of `geometry`, on either side of the body, within `radius` of the arm's axis from
# `shoulder` towards `wrist` and no further than `length` along it: the slot a sleeve passes through,
# which reaches below the shoulder to where the arm leaves the torso.
def arm_slot(geometry: GEOMETRY_BUNDLE, shoulder: VECTOR3, wrist: VECTOR3, radius: FLOAT, length: FLOAT) -> BOOLEAN:
    at = input_position(geometry=geometry)
    axes = separate_xyz(vector=at.position)
    across = float_math(operation=ABSOLUTE, a=axes.x, b=0.0)
    left = combine_xyz(x=across.result, y=axes.y, z=axes.z)
    along = vector_math(operation=SUBTRACT, a=wrist, b=shoulder)
    direction = vector_math(operation=NORMALIZE, a=along.vector, b=<0.0, 0.0, 0.0>)
    offset = vector_math(operation=SUBTRACT, a=left.vector, b=shoulder)
    reach = vector_math(operation=DOT, a=offset.vector, b=direction.vector)
    squared_offset = float_math(operation=MULTIPLY, a=offset.result, b=offset.result)
    squared_reach = float_math(operation=MULTIPLY, a=reach.result, b=reach.result)
    squared_off_axis = float_math(operation=SUBTRACT, a=squared_offset.result, b=squared_reach.result)
    near = compare(a=squared_off_axis.result, b=radius * radius, mode=LESS)
    past_shoulder = compare(a=reach.result, b=0.0, mode=GREATER)
    before_end = compare(a=reach.result, b=length, mode=LESS)
    in_range = boolean_math(a=past_shoulder.value, b=before_end.value, operation=AND)
    slot = boolean_math(a=near.value, b=in_range.value, operation=AND)
    return(value=slot.value)
end

# The pieces of a doublet fitted to `body`, joined but not yet sewn: a sleeve along the left arm from
# `shoulder` to `wrist` mirrored to the right, the torso panel from the waist to the shoulders with
# the armholes cut in it, a flared skirt of tabs below it and a stand collar over the torso.
# `slashes` is the share of each slashed band cut away (0 for the plain black doublet) and `slits`
# how many bands go round the torso.
def doublet_pieces(body: GEOMETRY_BUNDLE, shoulder: VECTOR3, wrist: VECTOR3, slashes: FLOAT = 0.0, slits: INT = 14) -> GEOMETRY_BUNDLE:
    arm_sheet = sweep_tube(start=shoulder, end=wrist, ring=0.07, depth=1.0, profile="0,1.35,0.3,1,1,0.75", segments=28, closed_ends=false, spacing=0.02)
    arm_trimmed = cloth_trim(sheet=arm_sheet.mesh, body=body)
    arms = mirror_geometry(geometry=arm_trimmed.sheet, axis=X, merge_distance=0.0)
    left_at = separate_xyz(vector=shoulder)
    right_shoulder = combine_xyz(x=0.0 - left_at.x, y=left_at.y, z=left_at.z)
    panel = sweep_tube(start=<0.0, 0.93, 0.0>, end=<0.0, 1.5, 0.0>, ring=0.19, depth=0.68, profile="0,1,0.3,0.82,0.7,1.08,0.88,1.07,0.91,0.8,0.95,0.6,1,0.42", segments=56, closed_ends=false, spacing=0.02)
    slashed = cloth_slash(sheet=panel.mesh, slits=slits, width=slashes, from_y=1.0, to_y=1.4)
    panel_at = input_position(geometry=slashed.sheet)
    panel_left = vector_math(operation=SUBTRACT, a=panel_at.position, b=shoulder)
    panel_right = vector_math(operation=SUBTRACT, a=panel_at.position, b=right_shoulder.vector)
    hole_left = compare(a=panel_left.result, b=0.075, mode=LESS)
    hole_right = compare(a=panel_right.result, b=0.075, mode=LESS)
    ball_holes = boolean_math(a=hole_left.value, b=hole_right.value, operation=OR)
    slot_holes = arm_slot(geometry=slashed.sheet, shoulder=shoulder, wrist=wrist, radius=0.075, length=0.25)
    armholes = boolean_math(a=ball_holes.value, b=slot_holes.value, operation=OR)
    torso = delete_geometry(geometry=slashed.sheet, selection=armholes.value, domain=POINT)
    skirt = sweep_tube(start=<0.0, 0.74, 0.0>, end=<0.0, 0.93, 0.0>, ring=0.22, depth=0.75, profile="0,1.3,1,0.95", segments=56, closed_ends=false, spacing=0.02)
    collar = sweep_tube(start=<0.0, 1.5, 0.0>, end=<0.0, 1.57, 0.0>, ring=0.075, depth=1.0, profile="0,1,1,0.95", segments=56, closed_ends=false, spacing=0.02)
    a = join_geometry(a=torso.geometry, b=skirt.mesh)
    b = join_geometry(a=a.geometry, b=arms.geometry)
    pieces = join_geometry(a=b.geometry, b=collar.mesh)
    return(geometry=pieces.geometry)
end

# The boundary vertices of `pieces` (the doublet's pieces, as doublet_pieces joins them) to sew:
# the sleeve heads to the armholes, the skirt to the waist and the collar to the neckline.
def doublet_seams(pieces: GEOMETRY_BUNDLE, shoulder: VECTOR3, wrist: VECTOR3) -> BOOLEAN:
    left_at = separate_xyz(vector=shoulder)
    right_shoulder = combine_xyz(x=0.0 - left_at.x, y=left_at.y, z=left_at.z)
    at = input_position(geometry=pieces)
    axes = separate_xyz(vector=at.position)
    across = float_math(operation=ABSOLUTE, a=axes.x, b=0.0)
    to_left = vector_math(operation=SUBTRACT, a=at.position, b=shoulder)
    to_right = vector_math(operation=SUBTRACT, a=at.position, b=right_shoulder.vector)
    near_left = compare(a=to_left.result, b=0.12, mode=LESS)
    near_right = compare(a=to_right.result, b=0.12, mode=LESS)
    near_ball = boolean_math(a=near_left.value, b=near_right.value, operation=OR)
    near_slot = arm_slot(geometry=pieces, shoulder=shoulder, wrist=wrist, radius=0.13, length=0.34)
    armhole_seams = boolean_math(a=near_ball.value, b=near_slot.value, operation=OR)
    above_waist = compare(a=axes.y, b=0.92, mode=GREATER)
    below_waist = compare(a=axes.y, b=0.94, mode=LESS)
    at_waist = boolean_math(a=above_waist.value, b=below_waist.value, operation=AND)
    inside = compare(a=across.result, b=0.3, mode=LESS)
    waist_seam = boolean_math(a=at_waist.value, b=inside.value, operation=AND)
    above_neck = compare(a=axes.y, b=1.49, mode=GREATER)
    below_neck = compare(a=axes.y, b=1.51, mode=LESS)
    at_neck = boolean_math(a=above_neck.value, b=below_neck.value, operation=AND)
    narrow = compare(a=across.result, b=0.11, mode=LESS)
    neck_seam = boolean_math(a=at_neck.value, b=narrow.value, operation=AND)
    body_seams = boolean_math(a=waist_seam.value, b=neck_seam.value, operation=OR)
    seams = boolean_math(a=body_seams.value, b=armhole_seams.value, operation=OR)
    return(value=seams.value)
end

# A doublet fitted to `body` and worn over `under` (the body and the open sheets of what is beneath,
# the breeches): the pieces of doublet_pieces sewn along doublet_seams, folded and given thickness.
# `ease` is the gap to the body. Returns the shell as `mesh` and the open sheet as `sheet`, for the
# layers worn over it.
def doublet(body: GEOMETRY_BUNDLE, under: GEOMETRY_BUNDLE, shoulder: VECTOR3 = <0.16, 1.43, 0.0>, wrist: VECTOR3 = <0.44, 0.92, 0.0>, ease: FLOAT = 0.012, thickness: FLOAT = 0.004, slashes: FLOAT = 0.0, slits: INT = 14, tears: FLOAT = 0.0, label: STRING = "doublet") -> GEOMETRY_BUNDLE:
    pieces = doublet_pieces(body=body, shoulder=shoulder, wrist=wrist, slashes=slashes, slits=slits)
    seams = doublet_seams(pieces=pieces.geometry, shoulder=shoulder, wrist=wrist)
    sewn = cloth_sew(pieces=pieces.geometry, seam=seams.value, under=under, clearance=ease)
    folded = cloth_fold(sheet=sewn.sheet, fold_amount=0.006, fold_scale=0.1, seed=2)
    shell = cloth_finish(sheet=folded.sheet, thickness=thickness, tears=tears, seed=2, label=label)
    return(mesh=shell.mesh, sheet=folded.sheet)
end

# A doublet and its falling band made as one sewn sheet: the band's neck ring is stitched to the top
# of the collar, so the band hangs from the collar and the two cannot cross at the neck. Each piece
# is labelled, carried through the settle and split apart again, so the doublet and the band come back
# as their own shells (`doublet_mesh`, `band_mesh`) and open sheets (`doublet_sheet`, `band_sheet`).
# The two meet at one ring and are not merged, so each keeps its own outward side.
# `rim_height`, `spread`, `scallops`, `drop` and `lace_holes` shape the band as band_piece does.
def banded_doublet(body: GEOMETRY_BUNDLE, under: GEOMETRY_BUNDLE, shoulder: VECTOR3 = <0.16, 1.43, 0.0>, wrist: VECTOR3 = <0.44, 0.92, 0.0>, ease: FLOAT = 0.012, thickness: FLOAT = 0.004, band_thickness: FLOAT = 0.002, slashes: FLOAT = 0.0, slits: INT = 14, lace_holes: FLOAT = 0.0, tears: FLOAT = 0.0, label: STRING = "doublet", band_label: STRING = "falling_band") -> GEOMETRY_BUNDLE:
    pieces = doublet_pieces(body=body, shoulder=shoulder, wrist=wrist, slashes=slashes, slits=slits)
    coat_labelled = label_geometry(geometry=pieces.geometry, labels="coat_piece")
    ruff = band_piece(lace_holes=lace_holes)
    ruff_labelled = label_geometry(geometry=ruff.geometry, labels="band_piece")
    joined = join_geometry(a=coat_labelled.geometry, b=ruff_labelled.geometry)
    coat_seams = doublet_seams(pieces=joined.geometry, shoulder=shoulder, wrist=wrist)
    in_band = input_label(geometry=joined.geometry, label="band_piece", domain=POINT)
    not_band = boolean_math(a=in_band.value, b=false, operation=NOT)
    seams = boolean_math(a=coat_seams.value, b=not_band.value, operation=AND)
    at = input_position(geometry=joined.geometry)
    axes = separate_xyz(vector=at.position)
    collar_top = compare(a=axes.y, b=1.565, mode=GREATER)
    weld = switch_float(switch=collar_top.value, false=0.0, true=1.0)
    pulled = cloth_drape(geometry=joined.geometry, body=under, gravity=0.0, frames=16, iterations=16, stretch=1.0, bend=0.5, offset=ease, friction=1.0, damping=1.0, seam=seams.value, seam_group=weld.result)
    band_labelled = input_label(geometry=pulled.geometry, label="band_piece", domain=POINT)
    coat_labelled_after = input_label(geometry=pulled.geometry, label="coat_piece", domain=POINT)
    ruff_sheet = delete_geometry(geometry=pulled.geometry, selection=coat_labelled_after.value, domain=POINT)
    coat_pulled = delete_geometry(geometry=pulled.geometry, selection=band_labelled.value, domain=POINT)
    coat_welded = merge_by_distance(geometry=coat_pulled.geometry, distance=0.0005)
    coat_normal = input_normal(geometry=coat_welded.geometry)
    coat_wave = noise_field(geometry=coat_welded.geometry, scale=0.1, seed=2)
    coat_at = input_position(geometry=coat_welded.geometry)
    coat_axes = separate_xyz(vector=coat_at.position)
    away_from_ring = float_math(operation=MAXIMUM, a=float_math(operation=MINIMUM, a=(1.565 - coat_axes.y) / 0.03, b=1.0).result, b=0.0)
    coat_push = vector_math(operation=SCALE, a=coat_normal.normal, scale=coat_wave.result * 0.006 * away_from_ring.result)
    coat_sheet = set_position(geometry=coat_welded.geometry, offset=coat_push.vector)
    coat_shell = cloth_finish(sheet=coat_sheet.geometry, thickness=thickness, tears=tears, seed=2, label=label)
    band_shell = cloth_finish(sheet=ruff_sheet.geometry, thickness=band_thickness, tears=tears, seed=5, label=band_label)
    return(doublet_mesh=coat_shell.mesh, doublet_sheet=coat_sheet.geometry, band_mesh=band_shell.mesh, band_sheet=ruff_sheet.geometry)
end


# A falling band: a flat collar lying over the shoulders, `spread` wide at its rim `rim_height`
# up the body and 0.41 of that at the neck, 0.065 higher. The rim hangs in `scallops` rounded
# points `drop` long; `lace_holes` above zero opens a lace pattern of holes through it, the share
# of the pattern cut away. Its neck ring is pinned where the doublet's collar ends (1.57 up, 0.0713
# round, the defaults), so the band hangs from the collar's top edge. It is worn over `under` (the
# body and the doublet's open sheets) and returns the shell as `mesh` and its open sheet as `sheet`.
def falling_band(under: GEOMETRY_BUNDLE, rim_height: FLOAT = 1.505, spread: FLOAT = 0.174, scallops: INT = 14, drop: FLOAT = 0.018, lace_holes: FLOAT = 0.0, thickness: FLOAT = 0.002, tears: FLOAT = 0.0, label: STRING = "falling_band") -> GEOMETRY_BUNDLE:
    piece = band_piece(rim_height=rim_height, spread=spread, scallops=scallops, drop=drop, lace_holes=lace_holes)
    piece_at = input_position(geometry=piece.geometry)
    piece_axes = separate_xyz(vector=piece_at.position)
    neck_ring = compare(a=piece_axes.y, b=rim_height + 0.06, mode=GREATER)
    cleared = cloth_drape(geometry=piece.geometry, body=under, pinned=neck_ring.value, gravity=0.0, frames=6, iterations=4, stretch=1.0, bend=0.5, offset=0.007, friction=1.0, damping=1.0)
    shell = cloth_finish(sheet=cleared.geometry, thickness=thickness, tears=tears, seed=5, label=label)
    return(mesh=shell.mesh, sheet=cleared.geometry)
end

# The flat sheet of a falling band before it is draped: a cone `spread` wide at its rim `rim_height`
# up the body and 0.41 of that at the neck, 0.065 higher, its rim in `scallops` rounded points
# `drop` long and `lace_holes` of the lace pattern cut away.
def band_piece(rim_height: FLOAT = 1.505, spread: FLOAT = 0.174, scallops: INT = 14, drop: FLOAT = 0.018, lace_holes: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    lower = combine_xyz(x=0.0, y=rim_height, z=0.0)
    upper = combine_xyz(x=0.0, y=rim_height + 0.065, z=0.0)
    cone = sweep_tube(start=lower.vector, end=upper.vector, ring=spread, depth=1.0, profile="0,1,0.5,0.7,1,0.41", segments=56, closed_ends=false, spacing=0.012)
    position = input_position(geometry=cone.mesh)
    axes = separate_xyz(vector=position.position)
    angle = float_math(operation=ATAN2, a=axes.z, b=axes.x)
    wave = float_math(operation=COSINE, a=angle.result * scallops, b=0.0)
    toward_rim = float_math(operation=MAXIMUM, a=1.0 - (axes.y - rim_height) / 0.065, b=0.0)
    rim_weight = float_math(operation=MULTIPLY, a=toward_rim.result, b=toward_rim.result)
    hang = float_math(operation=MULTIPLY, a=(0.5 + wave.result * 0.5) * rim_weight.result, b=0.0 - drop)
    scalloped = set_position(geometry=cone.mesh, offset=combine_xyz(x=0.0, y=hang.result, z=0.0).vector)
    rows = float_math(operation=COSINE, a=axes.y * 131.0, b=0.0)
    across = compare(a=wave.result, b=1.0 - lace_holes, mode=GREATER)
    along = compare(a=rows.result, b=1.0 - lace_holes, mode=GREATER)
    pattern = boolean_math(a=across.value, b=along.value, operation=AND)
    near_rim = compare(a=toward_rim.result, b=0.15, mode=GREATER)
    in_lace = boolean_math(a=pattern.value, b=near_rim.value, operation=AND)
    laced = delete_geometry(geometry=scalloped.geometry, selection=in_lace.value, domain=POINT)
    return(geometry=laced.geometry)
end
