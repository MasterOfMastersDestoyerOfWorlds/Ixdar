# Ornament demo (MESH-99): a ring band with an even row of pearls, alternating table-cut and
# cabochon stones in collets standing on the band's surface, and a fur roll below.
# The stones and pearls are the groups of lib/gems.dsl.
# align_rotation_to_vector turns +Y onto the field, and the gem stones and torus collets both have
# their axis along +Y, so each stands on the band's outward normal with its collet lying flat
# around its girdle.

from lib.gems import *
from lib.hair import *

# --- Band: torus lying in the XZ plane, axis Y ---
band = torus(major_radius=1.0, minor_radius=0.2, major_segments=96, minor_segments=32)

# --- Even row of pearls, set into the band's shoulder on both sides ---
upper_row = circle_curve(radius=1.08, resolution=96, center=<0.0, 0.16, 0.0>)
upper_pts = resample_curve(curve=upper_row.geometry, mode=COUNT, count=48)
pearl = gem_pearl(size=0.1, segments=16, rings=8)
upper_pearls = instance_on_points(points=upper_pts.geometry, instance=pearl.mesh)
lower_row = circle_curve(radius=1.08, resolution=96, center=<0.0, -0.16, 0.0>)
lower_pts = resample_curve(curve=lower_row.geometry, mode=COUNT, count=48)
lower_pearls = instance_on_points(points=lower_pts.geometry, instance=pearl.mesh)

# --- Stones: two interleaved sets of six on the outside of the band ---
table_row = circle_curve(radius=1.2, resolution=96, center=<0.0, 0.0, 0.0>)
table_pts = resample_curve(curve=table_row.geometry, mode=COUNT, count=6)
cab_row = circle_curve(radius=1.2, resolution=96, center=<0.0, 0.0, 0.0>)
cab_turned = transform_geometry(geometry=cab_row.geometry, rotation=<0.0, 0.5235988, 0.0>)
cab_pts = resample_curve(curve=cab_turned.geometry, mode=COUNT, count=6)

table_stone = gem_table(size=0.34, sides=8, table_fraction=0.6, crown_height=0.25, pavilion_height=0.4)
cab_stone = gem_cabochon(size=0.34, crown_height=0.35, segments=24)

# Collets: a ring around each stone's girdle, a torus whose axis is +Y.
collet_ring = torus(major_radius=0.19, minor_radius=0.03, major_segments=32, minor_segments=8)

table_normals = input_normal(geometry=table_pts.geometry)
table_align = align_rotation_to_vector(vector=table_normals.vector)
table_stones = instance_on_points(points=table_pts.geometry, instance=table_stone.mesh, rotation=table_align.rotation)
table_collets = instance_on_points(points=table_pts.geometry, instance=collet_ring.mesh, rotation=table_align.rotation)

cab_normals = input_normal(geometry=cab_pts.geometry)
cab_align = align_rotation_to_vector(vector=cab_normals.vector)
cab_stones = instance_on_points(points=cab_pts.geometry, instance=cab_stone.mesh, rotation=cab_align.rotation)
cab_collets = instance_on_points(points=cab_pts.geometry, instance=collet_ring.mesh, rotation=cab_align.rotation)

# --- Fur roll: a small torus below the ring, furred ---
roll = torus(major_radius=0.55, minor_radius=0.2, major_segments=48, minor_segments=24)
roll_low = transform_geometry(geometry=roll.mesh, translation=<0.0, -0.9, 0.0>)
fur = hair(surface=roll_low.geometry, count=2500, length=0.12, length_jitter=0.4, curl=0.15, radius=0.004, sides=4, points=5, seed=7)

# --- Assembly ---
j1 = join_geometry(a=band.mesh, b=upper_pearls.geometry)
j2 = join_geometry(a=j1.geometry, b=lower_pearls.geometry)
j3 = join_geometry(a=j2.geometry, b=table_stones.geometry)
j4 = join_geometry(a=j3.geometry, b=table_collets.geometry)
j5 = join_geometry(a=j4.geometry, b=cab_stones.geometry)
j6 = join_geometry(a=j5.geometry, b=cab_collets.geometry)
j7 = join_geometry(a=j6.geometry, b=roll_low.geometry)
ornament = join_geometry(a=j7.geometry, b=fur.geometry)
