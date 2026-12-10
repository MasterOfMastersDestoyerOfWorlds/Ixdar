# A plate with a square hole (curve_boolean DIFFERENCE leaves the hole as a clockwise loop), passed as b to INTERSECTION with a wider bar:
# the bar keeps the plate's hole, a rectangle with a square notch cut out of its middle; a hole filled in would show a plain rectangle.
plate_mesh = mesh_grid(u_tiles=1, v_tiles=1, u_total_size=4.0, v_total_size=4.0)
plate = mesh_to_curve(geometry=plate_mesh.mesh, source=BOUNDARY)
hole_mesh = mesh_grid(u_tiles=1, v_tiles=1, u_total_size=1.5, v_total_size=1.5)
hole = mesh_to_curve(geometry=hole_mesh.mesh, source=BOUNDARY)
holed = curve_boolean(a=plate.geometry, b=hole.geometry, operation=DIFFERENCE)
bar_mesh = mesh_grid(u_tiles=1, v_tiles=1, u_total_size=6.0, v_total_size=2.0)
bar = mesh_to_curve(geometry=bar_mesh.mesh, source=BOUNDARY)
clipped = curve_boolean(a=bar.geometry, b=holed.geometry, operation=INTERSECTION)
shown = fill_curve(curves=clipped.geometry)
