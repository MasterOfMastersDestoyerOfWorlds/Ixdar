# Inset gem seats demo (MESH-118): a ring band with a row of square and round seats cut into its
# outer face, alternating, each with a flat floor and a stone from lib/gems.dsl resting in it.
# The seats are lib/inset.dsl: a prism cutter per outline, boolean-differenced out of the band.

from lib.gems import *
from lib.inset import *

band = torus(major_radius=1.0, minor_radius=0.25, major_segments=192, minor_segments=64)

# Points on the band's outer equator, eight seats, square and round interleaved.
row = circle_curve(radius=1.25, resolution=96)
round_row = transform_geometry(geometry=row.geometry, rotation=<0.0, 0.7853982, 0.0>)
square_points = resample_curve(curve=row.geometry, mode=COUNT, count=4)
round_points = resample_curve(curve=round_row.geometry, mode=COUNT, count=4)

square_cutter = seat_cutter(size=0.26, depth=0.11, overshoot=0.1, outline=1)
round_cutter = seat_cutter(size=0.26, depth=0.11, overshoot=0.1, outline=0, steps=32)
with_squares = inset_seats(surface=band.mesh, points=square_points.geometry, cutter=square_cutter.mesh)
seated = inset_seats(surface=with_squares.mesh, points=round_points.geometry, cutter=round_cutter.mesh)

# Stones with their culets on the floors: the floor is 0.11 down, the pavilion 0.45 of the stone's
# 0.22 size is 0.099, so the girdle sits 0.011 below the surface point.
square_stone = gem_table(size=0.22, outline=1, table_fraction=0.6)
round_stone = gem_table(size=0.22, outline=0, sides=16, table_fraction=0.6)
square_set = seat_stones(points=square_points.geometry, stone=square_stone.mesh, sink=-0.011)
round_set = seat_stones(points=round_points.geometry, stone=round_stone.mesh, sink=-0.011)

# Display copy of the band: the walls and floors shade flat against the smooth surface, so the rim
# slivers the boolean leaves carry no averaged normal. The welded `seated` above is the solid.
crisp = split_sharp_edges(geometry=seated.mesh, angle=30.0)
j1 = join_geometry(a=crisp.geometry, b=square_set.mesh)
ring = join_geometry(a=j1.geometry, b=round_set.mesh)
