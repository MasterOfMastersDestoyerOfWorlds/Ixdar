# MESH-126 launch fixture: the incident's stone-joint repro with ashlar_wall's original last statement, which joins the stones with
# the mortar slab they pass through (join_geometry, not a UNION). mesh_boolean unites the operand's crossing shells before each cut, so
# the circle cut is one clean solid with no mortar sliver at (4.4, 26.4, 0.1), the same solid as stone_joint_circle_cut.dsl's united wall.

# gaps + 1 points spaced evenly along X and centred on the origin.
def row_points(gaps: INT, spacing: FLOAT) -> GEOMETRY_BUNDLE:
    g = mesh_grid(u_tiles=gaps, v_tiles=1, u_total_size=gaps * spacing, v_total_size=0.002)
    pos = input_position(geometry=g.mesh)
    pz = separate_xyz(vector=pos.position)
    cond = compare(a=pz.z, b=0.0, mode=GREATER)
    d = delete_geometry(geometry=g.mesh, selection=cond.value, domain=POINT)
end

# gaps + 1 points spaced evenly along Y and centred on the origin.
def column_points(gaps: INT, spacing: FLOAT) -> GEOMETRY_BUNDLE:
    r = row_points(gaps=gaps, spacing=spacing)
    c = transform_geometry(geometry=r.geometry, rotation=<0.0, 0.0, 1.5708>)
end

# One course of ashlar: stones of hashed widths, mortar gap by inset, a proud chamfered face, each stone its own island.
def ashlar_course(length: FLOAT, height: FLOAT, stones: INT, depth: FLOAT, seed: FLOAT) -> GEOMETRY_BUNDLE:
    grid = mesh_grid(u_tiles=stones, v_tiles=1, u_total_size=length, v_total_size=height)
    edge_x = float_math(operation=SUBTRACT, a=length * 0.5, b=0.01)
    pos = input_position(geometry=grid.mesh)
    px = separate_xyz(vector=pos.position)
    ax = float_math(operation=ABSOLUTE, a=px.x)
    at_end = compare(a=ax.result, b=edge_x.result, mode=GREATER)
    keep = switch_float(switch=at_end.value, false=1.0, true=0.0)
    sn = float_math(operation=SIN, a=px.x * seed)
    amp2 = float_math(operation=MULTIPLY, a=sn.result * 0.13, b=keep.result)
    off = combine_xyz(x=amp2.result, y=0.0, z=0.0)
    jg = set_position(geometry=grid.mesh, offset=off.vector)
    split = extrude_mesh(geometry=jg.geometry, offset=-0.0001)
    loose = separate_geometry(geometry=split.geometry, selection=split.generated)
    ins = inset_faces(geometry=loose.selected, inset=0.004)
    sep = separate_geometry(geometry=ins.geometry, selection=ins.generated)
    ext = solidify_mesh(geometry=sep.selected, thickness=depth)
    front = select_by_normal(geometry=ext.geometry, direction=<0.0, -1.0, 0.0>, threshold=0.9)
    ins2 = inset_faces(geometry=ext.geometry, inset=0.03, selection=front.selection)
    ext2 = extrude_mesh(geometry=ins2.geometry, offset=0.004, selection=ins2.generated)
    pos2 = input_position(geometry=ext2.geometry)
    qx = separate_xyz(vector=pos2.position)
    tsum = float_math(operation=ADD, a=qx.x * 9.7, b=qx.z * 13.3)
    ts = float_math(operation=SIN, a=tsum.result)
    tshift = float_math(operation=ADD, a=ts.result * 0.003, b=0.0)
    toff = combine_xyz(x=0.0, y=tshift.result, z=0.0)
    tilt = set_position(geometry=ext2.geometry, offset=toff.vector)
    bev = bevel(geometry=tilt.geometry, width=0.006, segments=1, angle=35.0)
    rot = transform_geometry(geometry=bev.geometry, rotation=<-1.5708, 0.0, 0.0>)
end

# Ashlar panel width x (cycles * 2.4) m on a mortar slab: six course variants of differing heights and joints, stacked by instancing.
# The stones are joined with the mortar slab they pass through, so the wall's shells cross one another.
def ashlar_wall(width: FLOAT, cycles: INT, columns: INT, seed: FLOAT) -> GEOMETRY_BUNDLE:
    c1 = integer_math(a=cycles, b=1, operation=SUBTRACT)
    half_rise = float_math(operation=MULTIPLY, a=c1.result, b=1.2)
    pts = column_points(gaps=c1.result, spacing=2.4)
    n1 = integer_math(a=columns, b=1, operation=ADD)
    n2 = integer_math(a=columns, b=2, operation=ADD)
    n3 = integer_math(a=columns, b=1, operation=SUBTRACT)
    ca = ashlar_course(length=width, height=0.34, stones=columns, depth=0.098, seed=seed)
    cb = ashlar_course(length=width, height=0.44, stones=n1.result, depth=0.096, seed=seed + 1.7)
    cc = ashlar_course(length=width, height=0.38, stones=n3.result, depth=0.100, seed=seed + 3.1)
    cd = ashlar_course(length=width, height=0.46, stones=n2.result, depth=0.097, seed=seed + 4.9)
    ce = ashlar_course(length=width, height=0.36, stones=columns, depth=0.099, seed=seed + 6.3)
    cf = ashlar_course(length=width, height=0.42, stones=n1.result, depth=0.098, seed=seed + 8.1)
    pa = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 0.17), 0.0>)
    pb = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 0.56), 0.0>)
    pc = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 0.97), 0.0>)
    pd = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 1.39), 0.0>)
    pe = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 1.80), 0.0>)
    pf = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 2.19), 0.0>)
    ia = instance_on_points(points=pa.geometry, instance=ca.geometry)
    ib = instance_on_points(points=pb.geometry, instance=cb.geometry)
    ic = instance_on_points(points=pc.geometry, instance=cc.geometry)
    inst_d = instance_on_points(points=pd.geometry, instance=cd.geometry)
    ie = instance_on_points(points=pe.geometry, instance=ce.geometry)
    iff = instance_on_points(points=pf.geometry, instance=cf.geometry)
    ra = realize_instances(geometry=ia.instances)
    rb = realize_instances(geometry=ib.instances)
    rc = realize_instances(geometry=ic.instances)
    real_d = realize_instances(geometry=inst_d.instances)
    real_e = realize_instances(geometry=ie.instances)
    rf = realize_instances(geometry=iff.instances)
    j1 = join_geometry(a=ra.mesh, b=rb.mesh)
    j2 = join_geometry(a=j1.geometry, b=rc.mesh)
    j3 = join_geometry(a=j2.geometry, b=real_d.mesh)
    j4 = join_geometry(a=j3.geometry, b=real_e.mesh)
    j5 = join_geometry(a=j4.geometry, b=rf.mesh)
    total = float_math(operation=MULTIPLY, a=cycles, b=2.4)
    swi = float_to_int(value=width / 0.3, mode=ROUND)
    shi = float_to_int(value=total.result / 0.3, mode=ROUND)
    slab0 = mesh_grid(u_tiles=swi.result, v_tiles=shi.result, u_total_size=width, v_total_size=total.result)
    slab1 = transform_geometry(geometry=slab0.mesh, rotation=<-1.5708, 0.0, 0.0>)
    slab2 = transform_geometry(geometry=slab1.geometry, translation=<0.0, (total.result * 0.5), 0.0>)
    slab3 = solidify_mesh(geometry=slab2.geometry, thickness=0.12)
    slab = transform_geometry(geometry=slab3.geometry, translation=<0.0, 0.0, -0.03>)
    wall = join_geometry(a=j5.geometry, b=slab.geometry)
end

# Round opening in the wall plane.
def cut_circle(geometry: GEOMETRY_BUNDLE, cx: FLOAT, cy: FLOAT, radius: FLOAT) -> GEOMETRY_BUNDLE:
    cyl = cylinder(radius=radius, height=100.0, segments=96)
    cyl_z = transform_geometry(geometry=cyl.mesh, rotation=<1.5708, 0.0, 0.0>, translation=<cx, cy, 0.0>)
    out = mesh_boolean(mesh_a=geometry, mesh_b=cyl_z.geometry, operation=DIFFERENCE)
end

# Trims a wall to a gable: removes everything above the two slopes that rise from base_y at x = -+half_span to the apex at
# base_y + rise. Each slope is the bottom face of a long slab, which overshoots the apex so the two slabs overlap above it.
def cut_gable(geometry: GEOMETRY_BUNDLE, base_y: FLOAT, half_span: FLOAT, rise: FLOAT) -> GEOMETRY_BUNDLE:
    ang =float_math(operation=ATAN2, a=rise, b=half_span)
    sa = float_math(operation=SINE, a=ang.result)
    ca = float_math(operation=COSINE, a=ang.result)
    slope = float_math(operation=SQRT, a=half_span * half_span + rise * rise)
    run = float_math(operation=MULTIPLY, a=slope.result, b=3.0)
    slab_h = float_math(operation=ADD, a=rise * 2.0, b=10.0)
    mid = float_math(operation=MULTIPLY, a=slope.result, b=0.9)
    off = float_math(operation=MULTIPLY, a=slab_h.result, b=0.5)
    apex = float_math(operation=ADD, a=base_y, b=rise)
    dx = float_math(operation=MULTIPLY, a=ca.result, b=mid.result)
    dy = float_math(operation=MULTIPLY, a=sa.result, b=mid.result)
    nx = float_math(operation=MULTIPLY, a=sa.result, b=off.result)
    ny = float_math(operation=MULTIPLY, a=ca.result, b=off.result)
    cx_r = float_math(operation=ADD, a=dx.result, b=nx.result)
    cy_r = float_math(operation=ADD, a=apex.result - dy.result, b=ny.result)
    cx_l = float_math(operation=NEGATE, a=cx_r.result)
    nang = float_math(operation=NEGATE, a=ang.result)
    c = cube(size=1.0)
    slab_r = transform_geometry(geometry=c.mesh, scale=<run.result, slab_h.result, 100.0>, rotation=<0.0, 0.0, nang.result>, translation=<cx_r.result, cy_r.result, 0.0>)
    slab_l = transform_geometry(geometry=c.mesh, scale=<run.result, slab_h.result, 100.0>, rotation=<0.0, 0.0, ang.result>, translation=<cx_l.result, cy_r.result, 0.0>)
    one = mesh_boolean(mesh_a=geometry, mesh_b=slab_r.geometry, operation=DIFFERENCE)
    out = mesh_boolean(mesh_a=one.geometry, mesh_b=slab_l.geometry, operation=DIFFERENCE)
end

cw0 = ashlar_wall(width=12.0, cycles=15, columns=7, seed=6.1)
cw1 = cut_gable(geometry=cw0.geometry, base_y=29.4, half_span=6.0, rise=5.6)
cw2 = cut_circle(geometry=cw1.geometry, cx=0.0, cy=24.0, radius=5.0)
final = transform_geometry(geometry=cw2.geometry)
