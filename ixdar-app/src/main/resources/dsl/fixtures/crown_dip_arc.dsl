# One crown band dip, exact: a band plate whose top edge dips between two rising sides. The outline is built by appending
# one straight side at a time with join_curves, and each corner that is rounded says so on the join that makes it: the
# V between the rising sides is rounded to radius 0.12, so the dip is the bottom of a circle tangent to both sides, and
# the two shoulders above it to radius 0.05. The last join closes the outline; fill_curve makes the plate.
bottom = curve_bezier(resolution=1, start=<-0.5, 0.0, 0.0>, end=<0.5, 0.0, 0.0>)
right_edge = curve_bezier(resolution=1, start=<0.5, 0.0, 0.0>, end=<0.5, 0.95, 0.0>)
right_top = curve_bezier(resolution=1, start=<0.5, 0.95, 0.0>, end=<0.3, 0.95, 0.0>)
right_rise = curve_bezier(resolution=1, start=<0.3, 0.95, 0.0>, end=<0.0, 0.35, 0.0>)
left_rise = curve_bezier(resolution=1, start=<0.0, 0.35, 0.0>, end=<-0.3, 0.95, 0.0>)
left_top = curve_bezier(resolution=1, start=<-0.3, 0.95, 0.0>, end=<-0.5, 0.95, 0.0>)
j1 = join_curves(curve_a=bottom.geometry, curve_b=right_edge.geometry)
j2 = join_curves(curve_a=j1.geometry, curve_b=right_top.geometry)
right_shoulder = join_curves(curve_a=j2.geometry, curve_b=right_rise.geometry, radius=0.05, resolution=24)
dip = join_curves(curve_a=right_shoulder.geometry, curve_b=left_rise.geometry, radius=0.12, resolution=24)
outline = join_curves(curve_a=dip.geometry, curve_b=left_top.geometry, radius=0.05, resolution=24, close=true)
plate = fill_curve(curves=outline.geometry)

# An arch over the dip, as a crown's arch looks from the front: an exact circle through the tops of the two shoulders and
# a crown point above the dip (circle_curve, three points), swept as a round wire.
arch_path = circle_curve(mode="THREE_POINTS", start=<0.4, 0.95, 0.0>, middle=<0.0, 1.45, 0.0>, end=<-0.4, 0.95, 0.0>, resolution=32)
arch = curve_to_mesh(curve=arch_path.geometry, radius=0.025, resolution=12, fill_caps=true)
crown_dip = join_geometry(a=plate.geometry, b=arch.geometry)
