# One swept tube, shared by the stand-in body (lib/mannequin.dsl) and the garments (lib/cloth.dsl).

# A tube along the straight line start to end. `ring` is the cross-section radius, `depth` the
# front-to-back share of it (1 is round, applied to world Z for a vertical line), and `profile`
# the taper as "t,scale,t,scale,..." along the line. `closed_ends` caps the two ends; a garment
# panel leaves them open so its rim is a boundary loop.
def sweep_tube(start: VECTOR3 = <0.0, 0.0, 0.0>, end: VECTOR3 = <0.0, 1.0, 0.0>, ring: FLOAT = 0.05, depth: FLOAT = 1.0, profile: STRING = "0,1,1,1", segments: INT = 20, closed_ends: BOOLEAN = true, spacing: FLOAT = 0.04) -> GEOMETRY_BUNDLE:
    axis = curve_bezier(resolution=2, start=start, handle_start=start, handle_end=end, end=end, mode=CUBIC)
    fine = resample_curve(curve=axis.geometry, length=spacing)
    circle = circle_curve(radius=ring, resolution=segments)
    section = transform_geometry(geometry=circle.geometry, scale=<1.0, 1.0, depth>, rotation=<-1.5707963, 0.0, 0.0>)
    taper = float_curve(points=profile)
    tube = curve_to_mesh(curve=fine.geometry, profile_curve=section.geometry, radius_closure=taper.closure, fill_caps=closed_ends)
    return(mesh=tube.geometry)
end
