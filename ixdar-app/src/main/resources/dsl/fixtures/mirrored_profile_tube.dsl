# TOOL-99 fixture: a curved tube swept by curve_to_mesh from a profile mirrored by a negative scale (line 6).
# The winding check (`ixdar-cli mesh-dsl-winding`, `ixd wt watertight`) reruns the tube with that mirror
# undone; since DSL-175 curve_to_mesh winds outward either way, so the mirror hides nothing and the tube passes.
ring = circle_curve(radius=1.0, resolution=8)
flat = transform_geometry(geometry=ring.geometry, rotation=<1.5708, 0.0, 0.0>)
section = transform_geometry(geometry=flat.geometry, scale=<-0.0035, 0.008, 1.0>)
path = curve_bezier(resolution=16, start=<0.04, 0.0, 0.0>, handle_start=<0.07, 0.03, 0.0>, handle_end=<0.07, 0.08, 0.0>, end=<0.016, 0.12, 0.0>)
out_tube = curve_to_mesh(curve=path.geometry, profile_curve=section.geometry, fill_caps=true)
