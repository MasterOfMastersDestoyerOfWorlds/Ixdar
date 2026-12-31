# Shared masonry groups for the Westminster buildings (see assets/westminster/build.py, which prepends lib/*.dsl to a part).
# Units are metres, Y up. A wall faces +Z with its mortar backing behind z = 0 and the stones proud of it.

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

# Bevelled stone block centred on the origin: every edge is a one-level crease, so two Catmull-Clark levels leave a chamfer.
def stone_block(w: FLOAT, h: FLOAT, d: FLOAT) -> GEOMETRY_BUNDLE:
    c = cube(size=1.0)
    s = transform_geometry(geometry=c.mesh, scale=<w, h, d>)
    m = mark_edges(geometry=s.geometry, label="crease", type=FLOAT, selection=true, value_float=1.0)
    sub = subdivision_surface(geometry=m.geometry, levels=2, smooth=true)
end

# Cheap dressed block centred on the origin: every face inset and raised a little, so the edges read as chamfers.
def chamfer_block(w: FLOAT, h: FLOAT, d: FLOAT) -> GEOMETRY_BUNDLE:
    c = cube(size=1.0)
    s = transform_geometry(geometry=c.mesh, scale=<w, h, d>)
    e = extrude_mesh(geometry=s.geometry, offset=-0.0001)
    i = inset_faces(geometry=e.geometry, inset=0.03, selection=e.generated)
    p = extrude_mesh(geometry=i.geometry, offset=-0.005, selection=i.generated)
    b = bevel(geometry=p.geometry, width=0.008, segments=1, angle=35.0)
end

# Solid stack of dressed blocks width x depth, cycles * 2.4 m tall, standing on y = 0 and centred on x = z = 0: six block
# heights per cycle so the bed joints fall differently on each cycle.
def block_stack(width: FLOAT, depth: FLOAT, cycles: INT) -> GEOMETRY_BUNDLE:
    c1 = integer_math(a=cycles, b=1, operation=SUBTRACT)
    half_rise = float_math(operation=MULTIPLY, a=c1.result, b=1.2)
    pts = column_points(gaps=c1.result, spacing=2.4)
    ba = chamfer_block(w=width, h=0.34, d=depth)
    bb = chamfer_block(w=width, h=0.44, d=depth)
    bc = chamfer_block(w=width, h=0.38, d=depth)
    bd = chamfer_block(w=width, h=0.46, d=depth)
    be = chamfer_block(w=width, h=0.36, d=depth)
    bf = chamfer_block(w=width, h=0.42, d=depth)
    pa = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 0.17), 0.0>)
    pb = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 0.56), 0.0>)
    pc = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 0.97), 0.0>)
    pd = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 1.39), 0.0>)
    pe = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 1.80), 0.0>)
    pf = transform_geometry(geometry=pts.geometry, translation=<0.0, (half_rise.result + 2.19), 0.0>)
    ia = instance_on_points(points=pa.geometry, instance=ba.geometry)
    ib = instance_on_points(points=pb.geometry, instance=bb.geometry)
    ic = instance_on_points(points=pc.geometry, instance=bc.geometry)
    inst_d = instance_on_points(points=pd.geometry, instance=bd.geometry)
    ie = instance_on_points(points=pe.geometry, instance=be.geometry)
    iff = instance_on_points(points=pf.geometry, instance=bf.geometry)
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
# columns is roughly width / 0.95; a variant's stone count differs by up to two so joints never line up.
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
    wall = mesh_boolean(mesh_a=j5.geometry, mesh_b=slab.geometry, operation=UNION)
end

# Openings in a closed ashlar wall, cut with an exact boolean: the stones an opening crosses are sliced, not half deleted, so the wall stays
# a watertight solid. The cutter is a closed solid 100 m deep (z from -50 to 50), longer than any wall.

# Pointed (equilateral) lancet opening with its cutter in the z slab [zmin, zmin + depth]: a rectangle from the sill to the spring line and
# the lens of two circles of radius 2 * half_width centred on the spring line at x = cx -+ half_width, above the spring line. The two cutters
# are subtracted one after the other, not unioned first: their side faces meet at the spring line, and the union left zero-thickness
# sliver shells in the stones it cut.
def cut_lancet_z(geometry: GEOMETRY_BUNDLE, cx: FLOAT, sill: FLOAT, half_width: FLOAT, spring_height: FLOAT, zmin: FLOAT, depth: FLOAT) -> GEOMETRY_BUNDLE:
    zc = float_math(operation=ADD, a=zmin, b=depth * 0.5)
    spring = float_math(operation=ADD, a=sill, b=spring_height)
    low = compare(a=sill, b=0.001, mode=LESS)
    bottom = switch_float(switch=low.value, false=sill, true=sill - 0.5)
    rect_h = float_math(operation=SUBTRACT, a=spring.result - 0.025, b=bottom.result)
    rect_y = float_math(operation=ADD, a=bottom.result, b=rect_h.result * 0.5)
    c = cube(size=1.0)
    rect = transform_geometry(geometry=c.mesh, scale=<half_width * 2.0, rect_h.result, depth>, translation=<cx, rect_y.result, zc.result>)
    cyl = cylinder(radius=half_width * 2.0, height=depth, segments=64)
    cyl_z = transform_geometry(geometry=cyl.mesh, rotation=<1.5708, 0.0, 0.0>)
    left = transform_geometry(geometry=cyl_z.geometry, translation=<cx - half_width, spring.result, zc.result>)
    right = transform_geometry(geometry=cyl_z.geometry, translation=<cx + half_width, spring.result, zc.result>)
    lens = mesh_boolean(mesh_a=left.geometry, mesh_b=right.geometry, operation=INTERSECT)
    cap = transform_geometry(geometry=c.mesh, scale=<half_width * 8.0, half_width * 3.0, depth>, translation=<cx, spring.result - 0.05 + half_width * 1.5, zc.result>)
    arch = mesh_boolean(mesh_a=lens.geometry, mesh_b=cap.geometry, operation=INTERSECT)
    one = mesh_boolean(mesh_a=geometry, mesh_b=rect.geometry, operation=DIFFERENCE)
    out = mesh_boolean(mesh_a=one.geometry, mesh_b=arch.geometry, operation=DIFFERENCE)
end

# Pointed-arch opening through the whole wall: rectangle from the sill to the spring line, then the equilateral arch.
def cut_lancet(geometry: GEOMETRY_BUNDLE, cx: FLOAT, sill: FLOAT, half_width: FLOAT, spring_height: FLOAT) -> GEOMETRY_BUNDLE:
    out = cut_lancet_z(geometry=geometry, cx=cx, sill=sill, half_width=half_width, spring_height=spring_height, zmin=-50.0, depth=100.0)
end

# cut_lancet restricted to the part of the wall in front of the plane z = zmin (a tower window cuts the front wall only, not the back one).
def cut_lancet_front(geometry: GEOMETRY_BUNDLE, cx: FLOAT, sill: FLOAT, half_width: FLOAT, spring_height: FLOAT, zmin: FLOAT) -> GEOMETRY_BUNDLE:
    out = cut_lancet_z(geometry=geometry, cx=cx, sill=sill, half_width=half_width, spring_height=spring_height, zmin=zmin, depth=50.0)
end

# Round opening in the wall plane.
def cut_circle(geometry: GEOMETRY_BUNDLE, cx: FLOAT, cy: FLOAT, radius: FLOAT) -> GEOMETRY_BUNDLE:
    cyl = cylinder(radius=radius, height=100.0, segments=96)
    cyl_z = transform_geometry(geometry=cyl.mesh, rotation=<1.5708, 0.0, 0.0>, translation=<cx, cy, 0.0>)
    out = mesh_boolean(mesh_a=geometry, mesh_b=cyl_z.geometry, operation=DIFFERENCE)
end

# Rectangular opening, half_width either side of cx and box_height tall from y0.
def cut_box(geometry: GEOMETRY_BUNDLE, cx: FLOAT, y0: FLOAT, half_width: FLOAT, box_height: FLOAT) -> GEOMETRY_BUNDLE:
    c = cube(size=1.0)
    box =transform_geometry(geometry=c.mesh, scale=<half_width * 2.0, box_height, 100.0>, translation=<cx, y0 + box_height * 0.5, 0.0>)
    out = mesh_boolean(mesh_a=geometry, mesh_b=box.geometry, operation=DIFFERENCE)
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

# Quoin post at a corner: long and short blocks alternating up the corner, flush with both wall faces. The corner is at x = z = 0 and
# the post lies in the -X, -Z quadrant (the wall faces are x = 0 and z = 0, and the blocks stand 0.1 behind them). `scale` shrinks
# the blocks for small towers. Standing on y = 0.
def quoin_post(rows: INT, scale: FLOAT) -> GEOMETRY_BUNDLE:
    r1 = integer_math(a=rows, b=1, operation=SUBTRACT)
    half = float_math(operation=MULTIPLY, a=r1.result, b=0.4)
    pts = column_points(gaps=r1.result, spacing=0.8)
    pa = transform_geometry(geometry=pts.geometry, translation=<0.0, (half.result + 0.19), 0.0>)
    pb = transform_geometry(geometry=pts.geometry, translation=<0.0, (half.result + 0.59), 0.0>)
    long = float_math(operation=MULTIPLY, a=scale, b=1.0)
    short = float_math(operation=MULTIPLY, a=scale, b=0.62)
    hl = float_math(operation=MULTIPLY, a=long.result, b=-0.5)
    hs = float_math(operation=MULTIPLY, a=short.result, b=-0.5)
    ba0 = chamfer_block(w=long.result, h=0.36, d=short.result)
    bb0 = chamfer_block(w=short.result, h=0.36, d=long.result)
    ba = transform_geometry(geometry=ba0.geometry, translation=<hl.result, 0.0, hs.result>)
    bb = transform_geometry(geometry=bb0.geometry, translation=<hs.result, 0.0, hl.result>)
    ia = instance_on_points(points=pa.geometry, instance=ba.geometry)
    ib = instance_on_points(points=pb.geometry, instance=bb.geometry)
    ra = realize_instances(geometry=ia.instances)
    rb = realize_instances(geometry=ib.instances)
    j = join_geometry(a=ra.mesh, b=rb.mesh)
end

# Four ashlar walls of a tower with quoin posts at the corners; centred on x = z = 0, standing on y = 0, height cycles * 2.4.
def masonry_tower(width: FLOAT, depth: FLOAT, cycles: INT, seed: FLOAT) -> GEOMETRY_BUNDLE:
    hw = float_math(operation=MULTIPLY, a=width, b=0.5)
    hd = float_math(operation=MULTIPLY, a=depth, b=0.5)
    nhw = float_math(operation=NEGATE, a=hw.result)
    nhd = float_math(operation=NEGATE, a=hd.result)
    colw_i = float_to_int(value=width / 0.95, mode=ROUND)
    cold_i = float_to_int(value=depth / 0.95, mode=ROUND)
    fw = ashlar_wall(width=width, cycles=cycles, columns=colw_i.result, seed=seed)
    bw = ashlar_wall(width=width, cycles=cycles, columns=colw_i.result, seed=seed + 5.1)
    lw = ashlar_wall(width=depth, cycles=cycles, columns=cold_i.result, seed=seed + 2.3)
    rw = ashlar_wall(width=depth, cycles=cycles, columns=cold_i.result, seed=seed + 7.7)
    f = transform_geometry(geometry=fw.geometry, translation=<0.0, 0.0, hd.result>)
    b = transform_geometry(geometry=bw.geometry, translation=<0.0, 0.0, nhd.result>, rotation=<0.0, 3.14159, 0.0>)
    l0 = transform_geometry(geometry=lw.geometry, translation=<0.0, 0.0, hw.result>)
    l = transform_geometry(geometry=l0.geometry, rotation=<0.0, -1.5708, 0.0>)
    r0 = transform_geometry(geometry=rw.geometry, translation=<0.0, 0.0, hw.result>)
    r = transform_geometry(geometry=r0.geometry, rotation=<0.0, 1.5708, 0.0>)
    rows = integer_math(a=cycles, b=3, operation=MULTIPLY)
    qs1 = float_math(operation=MINIMUM, a=width * 0.33, b=1.0)
    qs = float_math(operation=MAXIMUM, a=qs1.result, b=0.3)
    qp = quoin_post(rows=rows.result, scale=qs.result)
    cx = float_math(operation=ADD, a=hw.result, b=0.1)
    cz = float_math(operation=ADD, a=hd.result, b=0.1)
    ncx = float_math(operation=NEGATE, a=cx.result)
    ncz = float_math(operation=NEGATE, a=cz.result)
    q1r = transform_geometry(geometry=qp.geometry, translation=<cx.result, 0.0, cz.result>)
    q2r = transform_geometry(geometry=qp.geometry, rotation=<0.0, 1.5708, 0.0>)
    q2 = transform_geometry(geometry=q2r.geometry, translation=<cx.result, 0.0, ncz.result>)
    q3r = transform_geometry(geometry=qp.geometry, rotation=<0.0, 3.14159, 0.0>)
    q3 = transform_geometry(geometry=q3r.geometry, translation=<ncx.result, 0.0, ncz.result>)
    q4r = transform_geometry(geometry=qp.geometry, rotation=<0.0, 4.7124, 0.0>)
    q4 = transform_geometry(geometry=q4r.geometry, translation=<ncx.result, 0.0, cz.result>)
    j1 = join_geometry(a=f.geometry, b=b.geometry)
    j2 = join_geometry(a=j1.geometry, b=l.geometry)
    j3 = join_geometry(a=j2.geometry, b=r.geometry)
    j4 = join_geometry(a=j3.geometry, b=q1r.geometry)
    j5 = join_geometry(a=j4.geometry, b=q2.geometry)
    j6 = join_geometry(a=j5.geometry, b=q3.geometry)
    j7 = join_geometry(a=j6.geometry, b=q4.geometry)
end

# Voussoirs of one half of a pointed arch (the left one): six wedge stones along the arc whose centre is the right spring, long
# and short ones alternating, centred on the arc at radius `rc`. The arch springs at y = spring_y; front face at z0 + depth / 2.
def voussoir_half(half_width: FLOAT, spring_y: FLOAT, radial: FLOAT, depth: FLOAT, z0: FLOAT) -> GEOMETRY_BUNDLE:
    rc = float_math(operation=ADD, a=half_width * 2.0, b=radial * 0.5)
    tl = float_math(operation=MULTIPLY, a=rc.result, b=0.168)
    ba0 = chamfer_block(w=radial, h=tl.result, d=0.15)
    bb0 = chamfer_block(w=radial * 0.74, h=tl.result, d=0.15)
    ba = transform_geometry(geometry=ba0.geometry, translation=<0.0, 0.0, 0.025>)
    bb = transform_geometry(geometry=bb0.geometry, translation=<0.0, 0.0, 0.025>)
    px1 = float_math(operation=ADD, a=rc.result * -0.99619, b=half_width)
    px2 = float_math(operation=ADD, a=rc.result * -0.96593, b=half_width)
    px3 = float_math(operation=ADD, a=rc.result * -0.90631, b=half_width)
    px4 = float_math(operation=ADD, a=rc.result * -0.81915, b=half_width)
    px5 = float_math(operation=ADD, a=rc.result * -0.70711, b=half_width)
    px6 = float_math(operation=ADD, a=rc.result * -0.57358, b=half_width)
    py1 = float_math(operation=ADD, a=rc.result * 0.08716, b=spring_y)
    py2 = float_math(operation=ADD, a=rc.result * 0.25882, b=spring_y)
    py3 = float_math(operation=ADD, a=rc.result * 0.42262, b=spring_y)
    py4 = float_math(operation=ADD, a=rc.result * 0.57358, b=spring_y)
    py5 = float_math(operation=ADD, a=rc.result * 0.70711, b=spring_y)
    py6 = float_math(operation=ADD, a=rc.result * 0.81915, b=spring_y)
    v1 = transform_geometry(geometry=ba.geometry, rotation=<0.0, 0.0, 3.0543>, translation=<px1.result, py1.result, 0.0>)
    v2 = transform_geometry(geometry=bb.geometry, rotation=<0.0, 0.0, 2.8798>, translation=<px2.result, py2.result, 0.0>)
    v3 = transform_geometry(geometry=ba.geometry, rotation=<0.0, 0.0, 2.7053>, translation=<px3.result, py3.result, 0.0>)
    v4 = transform_geometry(geometry=bb.geometry, rotation=<0.0, 0.0, 2.5307>, translation=<px4.result, py4.result, 0.0>)
    v5 = transform_geometry(geometry=ba.geometry, rotation=<0.0, 0.0, 2.3562>, translation=<px5.result, py5.result, 0.0>)
    v6 = transform_geometry(geometry=bb.geometry, rotation=<0.0, 0.0, 2.1817>, translation=<px6.result, py6.result, 0.0>)
    j1 = join_geometry(a=v1.geometry, b=v2.geometry)
    j2 = join_geometry(a=j1.geometry, b=v3.geometry)
    j3 = join_geometry(a=j2.geometry, b=v4.geometry)
    j4 = join_geometry(a=j3.geometry, b=v5.geometry)
    j5 = join_geometry(a=j4.geometry, b=v6.geometry)
end

# Radial voussoirs of a whole pointed arch round an opening of half-width `half_width`.
def voussoir_ring(half_width: FLOAT, spring_y: FLOAT, radial: FLOAT, depth: FLOAT, z0: FLOAT) -> GEOMETRY_BUNDLE:
    left = voussoir_half(half_width=half_width, spring_y=spring_y, radial=radial, depth=depth, z0=z0)
    right = transform_geometry(geometry=left.geometry, scale=<-1.0, 1.0, 1.0>)
    j = join_geometry(a=left.geometry, b=right.geometry)
end

# Dressed jamb: a post of long-and-short stones from y0 to about y1 whose inner face is at x (the stones lie outside it on the side
# given by sign: -1 for the left jamb, +1 for the right), flush with the wall face.
def jamb_post(x: FLOAT, y0: FLOAT, y1: FLOAT, sign: FLOAT) -> GEOMETRY_BUNDLE:
    rows0 = float_math(operation=DIVIDE, a=y1 - y0, b=0.8)
    rows = float_to_int(value=rows0.result, mode=ROUND)
    r1 = integer_math(a=rows.result, b=1, operation=SUBTRACT)
    half = float_math(operation=MULTIPLY, a=r1.result, b=0.4)
    pts = column_points(gaps=r1.result, spacing=0.8)
    ya = float_math(operation=ADD, a=half.result + 0.19, b=y0)
    yb = float_math(operation=ADD, a=half.result + 0.59, b=y0)
    pa = transform_geometry(geometry=pts.geometry, translation=<0.0, ya.result, 0.0>)
    pb = transform_geometry(geometry=pts.geometry, translation=<0.0, yb.result, 0.0>)
    xa = float_math(operation=ADD, a=x, b=sign * 0.55)
    xb = float_math(operation=ADD, a=x, b=sign * 0.4)
    ba0 = chamfer_block(w=1.1, h=0.36, d=0.13)
    bb0 = chamfer_block(w=0.8, h=0.36, d=0.13)
    ba = transform_geometry(geometry=ba0.geometry, translation=<xa.result, 0.0, 0.035>)
    bb = transform_geometry(geometry=bb0.geometry, translation=<xb.result, 0.0, 0.035>)
    ia = instance_on_points(points=pa.geometry, instance=ba.geometry)
    ib = instance_on_points(points=pb.geometry, instance=bb.geometry)
    ra = realize_instances(geometry=ia.instances)
    rb = realize_instances(geometry=ib.instances)
    j = join_geometry(a=ra.mesh, b=rb.mesh)
end

cw0 = ashlar_wall(width=12.0, cycles=15, columns=7, seed=6.1)
cw1 = cut_gable(geometry=cw0.geometry, base_y=29.4, half_span=6.0, rise=5.6)
cw2 = cut_circle(geometry=cw1.geometry, cx=0.0, cy=24.0, radius=5.0)
final = transform_geometry(geometry=cw2.geometry)
