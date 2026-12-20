# Narrow source curves and thicker enclosing outlines, one per plane.
low = curve_through_points(points="-1,-0.55,0; -0.35,-0.55,0.8; 0,-0.55,0.35; 0.9,-0.55,0.5; 0.9,-0.55,-0.6; -0.7,-0.55,-0.7", closed=true, resolution=8)
high = curve_through_points(points="-0.75,0.35,0; 0,0.5,0.6; 0.75,0.65,0; 0,0.5,0.18", closed=true, resolution=8)
sections = merge_curves(a=low.geometry, b=high.geometry)
outlines = convex_hull(geometry=sections.geometry)
raw = curve_to_mesh(curve=sections.geometry, radius=0.012, resolution=8)
envelopes = curve_to_mesh(curve=outlines.curves, radius=0.025, resolution=8)
shown = join_geometry(a=raw.geometry, b=envelopes.geometry)
