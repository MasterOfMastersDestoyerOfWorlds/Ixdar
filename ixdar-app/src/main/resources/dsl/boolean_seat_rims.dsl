# MESH-121: the raw mesh_boolean of square and round prism cutters out of a torus band, as inset_seats takes
# them with no repair after. The kernel's exact result carries flat triangles and vertex pairs one float apart
# at the seat rims; the backend must hand back a closed, outward, sliver-free solid.

from lib.gems import *
from lib.inset import *

band = torus(major_radius=1.0, minor_radius=0.25, major_segments=192, minor_segments=64)
row = circle_curve(radius=1.25, resolution=96)
round_row = transform_geometry(geometry=row.geometry, rotation=<0.0, 0.7853982, 0.0>)
square_points = resample_curve(curve=row.geometry, mode=COUNT, count=4)
round_points = resample_curve(curve=round_row.geometry, mode=COUNT, count=4)
square_cutter = seat_cutter(size=0.26, depth=0.11, overshoot=0.1, outline=1)
round_cutter = seat_cutter(size=0.26, depth=0.11, overshoot=0.1, outline=0, steps=32)

square_normals = input_normal(geometry=square_points.geometry)
square_tangents = input_tangent(geometry=square_points.geometry)
square_stand = align_rotation_to_vector(vector=square_normals.vector, reference=square_tangents.vector)
square_placed = instance_on_points(points=square_points.geometry, instance=square_cutter.mesh, rotation=square_stand.rotation)
square_tools = realize_instances(geometry=square_placed.geometry)
with_squares = mesh_boolean(mesh_a=band.mesh, mesh_b=square_tools.mesh, operation="DIFFERENCE")

round_normals = input_normal(geometry=round_points.geometry)
round_tangents = input_tangent(geometry=round_points.geometry)
round_stand = align_rotation_to_vector(vector=round_normals.vector, reference=round_tangents.vector)
round_placed = instance_on_points(points=round_points.geometry, instance=round_cutter.mesh, rotation=round_stand.rotation)
round_tools = realize_instances(geometry=round_placed.geometry)
cut = mesh_boolean(mesh_a=with_squares.geometry, mesh_b=round_tools.mesh, operation="DIFFERENCE")
