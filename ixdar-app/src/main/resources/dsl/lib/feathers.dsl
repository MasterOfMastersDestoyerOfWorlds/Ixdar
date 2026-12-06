# Feathers as def groups (MESH-99), after the covert feather chain of the Cromwell's Nightmare raven
# (cromwell_movie/dsl/feathers.dsl): a mesh_grid shaped by fields of the grid's own position into a
# vane with a ridged rachis, ripples for the barbs, a cupped cross-section and a droop, then solidified.
# The feather stands along +Y from its calamus at the origin with the vane's face toward +Z, which is
# the frame align_rotation_to_vector uses: `vector` aims +Y and `reference` turns +Z toward the
# surface normal, so a feather scattered by scatter_points lies along its `heading` with its vane
# rolled flat to the surface:
#   from lib.feathers import *
#   roots = scatter_points(surface=body.mesh, count=400, direction=<0.0, 0.0, -1.0>)
#   aim = align_rotation_to_vector(vector=roots.heading, reference=roots.normal)
#   plumage = instance_on_points(points=roots.geometry, instance=covert_feather().mesh, rotation=aim.rotation)

# A covert feather 0.085 long. `droop` is how far its tip hangs below the vane plane, `cup` how
# far its edges curl up.
def covert_feather(droop: FLOAT = 0.0187, cup: FLOAT = 0.0152, tiles_across: INT = 14, tiles_along: INT = 48) -> GEOMETRY_BUNDLE:
    grid = mesh_grid(u_tiles=tiles_across, v_tiles=tiles_along, u_total_size=0.038, v_total_size=0.085)
    pos = input_position(geometry=grid.mesh)
    xyz = separate_xyz(vector=pos.vector)
    t1 = float_math(operation=ADD, a=xyz.z / 0.085, b=0.5)
    t2 = float_math(operation=MAXIMUM, a=t1.result, b=0.0)
    t = float_math(operation=MINIMUM, a=t2.result, b=1.0)
    tq = float_math(operation=POWER, a=t.result, b=0.7)
    sp = float_math(operation=SIN, a=tq.result * 3.14159265, b=0.0)
    spc = float_math(operation=MAXIMUM, a=sp.result, b=0.0)
    prof = float_math(operation=POWER, a=spc.result, b=0.75)
    wr1 = float_math(operation=DIVIDE, a=t.result - 0.07, b=0.14)
    wr2 = float_math(operation=MAXIMUM, a=wr1.result, b=0.0)
    wr3 = float_math(operation=MINIMUM, a=wr2.result, b=1.0)
    s1 = float_math(operation=MINIMUM, a=xyz.x * 10000.0, b=1.0)
    s = float_math(operation=MAXIMUM, a=s1.result, b=0.0)
    dl = float_math(operation=SUBTRACT, a=0.9, b=1.0)
    ratio = float_math(operation=ADD, a=1.0, b=dl.result * s.result)
    ws0 = float_math(operation=MULTIPLY, a=prof.result, b=wr3.result * wr3.result)
    xs = float_math(operation=MULTIPLY, a=xyz.x, b=ws0.result * ratio.result)
    t2s = float_math(operation=MULTIPLY, a=t.result, b=t.result)
    bx1 = float_math(operation=DIVIDE, a=t2s.result * 0.017, b=10.0)
    nx = float_math(operation=NEGATE, a=xs.result, b=0.0)
    ax = float_math(operation=MAXIMUM, a=xs.result, b=nx.result)
    zz = float_math(operation=SUBTRACT, a=t.result * 0.085, b=ax.result * 0.8)
    ph3 = float_math(operation=MULTIPLY, a=zz.result / 0.0042, b=6.2831853)
    bs = float_math(operation=SIN, a=ph3.result, b=0.0)
    vm = float_math(operation=MINIMUM, a=ws0.result, b=1.0)
    bamp1 = float_math(operation=MULTIPLY, a=bs.result * 0.0004, b=vm.result)
    nxg = float_math(operation=NEGATE, a=xyz.x, b=0.0)
    axg = float_math(operation=MAXIMUM, a=xyz.x, b=nxg.result)
    xr1 = float_math(operation=DIVIDE, a=axg.result / 0.019, b=0.12)
    tent1 = float_math(operation=MAXIMUM, a=1.0 - xr1.result, b=0.0)
    rtap = float_math(operation=SUBTRACT, a=1.0, b=t.result * 0.8)
    rid1 = float_math(operation=MULTIPLY, a=tent1.result * rtap.result, b=0.001)
    xw = float_math(operation=DIVIDE, a=xs.result, b=0.019)
    cupped = float_math(operation=MULTIPLY, a=xw.result * xw.result, b=cup)
    cup1 = float_math(operation=NEGATE, a=cupped.result, b=0.0)
    dr1 = float_math(operation=NEGATE, a=t2s.result * droop, b=0.0)
    y1 = float_math(operation=ADD, a=bamp1.result + rid1.result, b=cup1.result)
    ox = float_math(operation=SUBTRACT, a=xs.result + bx1.result, b=xyz.x)
    off = combine_xyz(x=ox.result, y=y1.result + dr1.result, z=0.0425)
    shaped = set_position(geometry=grid.mesh, offset=off.vector)
    solid = solidify_mesh(geometry=shaped.geometry, thickness=0.0006)
    upright = transform_geometry(geometry=solid.geometry, rotation=<-1.5707964, 0.0, 0.0>)
    facing = transform_geometry(geometry=upright.geometry, rotation=<0.0, 3.1415927, 0.0>)
    return(mesh=facing.geometry)
end
