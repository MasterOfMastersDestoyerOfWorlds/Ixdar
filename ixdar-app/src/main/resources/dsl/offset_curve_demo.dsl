# MESH-116: offset_curve on a plate with a hole, left to right: the outline as drawn, grown with mitred corners, grown with round
# corners (a filleted outline), that filleted outline shrunk again, the plate shrunk (the hole opens up) and grown far enough to
# close the hole. Each result is filled so the holes show.
plate = mesh_grid(u_tiles=1, v_tiles=1, u_total_size=4.0, v_total_size=3.0)
plate_outline = mesh_to_curve(geometry=plate.mesh, source=BOUNDARY)
eye = mesh_grid(u_tiles=1, v_tiles=1, u_total_size=1.2, v_total_size=1.0)
eye_outline = mesh_to_curve(geometry=eye.mesh, source=BOUNDARY)
shape = merge_curves(a=plate_outline.geometry, b=eye_outline.geometry)

mitred = offset_curve(curves=shape.geometry, distance=0.4, join=MITRE)
rounded = offset_curve(curves=shape.geometry, distance=0.4, join=ROUND, arc_resolution=8)
filleted_in = offset_curve(curves=rounded.geometry, distance=-0.2, join=ROUND, arc_resolution=8)
shrunk = offset_curve(curves=shape.geometry, distance=-0.4, join=MITRE)
closed = offset_curve(curves=shape.geometry, distance=0.7, join=ROUND, arc_resolution=8)

drawn = offset_curve(curves=shape.geometry, distance=0.0)
f0 = fill_curve(curves=drawn.geometry)
f1 = fill_curve(curves=mitred.geometry)
f2 = fill_curve(curves=rounded.geometry)
f3 = fill_curve(curves=filleted_in.geometry)
f4 = fill_curve(curves=shrunk.geometry)
f5 = fill_curve(curves=closed.geometry)

m0 = transform_geometry(geometry=f0.geometry, translation=<-16.25, 0.0, 0.0>)
m1 = transform_geometry(geometry=f1.geometry, translation=<-9.75, 0.0, 0.0>)
m2 = transform_geometry(geometry=f2.geometry, translation=<-3.25, 0.0, 0.0>)
m3 = transform_geometry(geometry=f3.geometry, translation=<3.25, 0.0, 0.0>)
m4 = transform_geometry(geometry=f4.geometry, translation=<9.75, 0.0, 0.0>)
m5 = transform_geometry(geometry=f5.geometry, translation=<16.25, 0.0, 0.0>)

j1 = join_geometry(a=m0.geometry, b=m1.geometry)
j2 = join_geometry(a=j1.geometry, b=m2.geometry)
j3 = join_geometry(a=j2.geometry, b=m3.geometry)
j4 = join_geometry(a=j3.geometry, b=m4.geometry)
offsets = join_geometry(a=j4.geometry, b=m5.geometry)
