# Four regions (an outline and its small courtyard holes) whose hole corners line up with the outline's corners, the way London's
# one-centimetre block data does. Two are cut from London cells 4_0 and 4_3; fill_curve threw "region has no ear" on all four before
# hole bridging met a corner on the hole's ray exactly. Every courtyard stays open in the filled result.
regions = load_mesh(path="dsl/fixtures/fill_curve_level_holes.obj")
outlines = mesh_to_curve(geometry=regions.geometry, source=BOUNDARY)
shown = fill_curve(curves=outlines.geometry)
