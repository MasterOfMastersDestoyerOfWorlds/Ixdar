# MESH-117: flat strips bent to follow curves with deform_along_curve. Strip x is arc length, z the side (up), y the
# depth outward. Left: one full lap of a circle closes into a seamless watertight ring. Middle: a strip along an
# open semicircular arch, its end tangent carrying straight on past the arch. Right: a strip along an oval, whose
# curvature changes, so edges are cut finer where it bends tighter.
ring_strip = mesh_grid(u_tiles=48, v_tiles=4, u_total_size=6.2831855, v_total_size=0.6)
ring_curve = circle_curve(radius=1.0, start_angle=0.0, end_angle=-360.0)
ring = deform_along_curve(geometry=ring_strip.mesh, curve=ring_curve.geometry, arc_axis="X", side_axis="Z", depth_axis="Y", side_direction=<0.0, 1.0, 0.0>)
ring_solid = solidify_mesh(geometry=ring.geometry, thickness=0.1)

arch_strip = mesh_grid(u_tiles=24, v_tiles=4, u_total_size=3.0, v_total_size=0.6)
arch_curve = circle_curve(radius=1.2, start_angle=0.0, end_angle=-180.0)
arch_bent = deform_along_curve(geometry=arch_strip.mesh, curve=arch_curve.geometry, arc_axis="X", side_axis="Z", depth_axis="Y", side_direction=<0.0, 1.0, 0.0>)
arch_solid = solidify_mesh(geometry=arch_bent.geometry, thickness=0.1)
arch = transform_geometry(geometry=arch_solid.geometry, translation=<3.2, 0.0, 0.0>)

oval_strip = mesh_grid(u_tiles=24, v_tiles=4, u_total_size=6.0, v_total_size=0.6)
oval_circle = circle_curve(radius=1.0, start_angle=0.0, end_angle=-360.0)
oval_curve = transform_geometry(geometry=oval_circle.geometry, scale=<1.8, 1.0, 1.0>)
oval_bent = deform_along_curve(geometry=oval_strip.mesh, curve=oval_curve.geometry, arc_axis="X", side_axis="Z", depth_axis="Y", side_direction=<0.0, 1.0, 0.0>)
oval_solid = solidify_mesh(geometry=oval_bent.geometry, thickness=0.1)
oval = transform_geometry(geometry=oval_solid.geometry, translation=<7.0, 0.0, 0.0>)

parts = join_geometry(a=ring_solid.geometry, b=arch.geometry)
all_bands = join_geometry(a=parts.geometry, b=oval.geometry)
