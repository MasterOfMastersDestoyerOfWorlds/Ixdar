# MESH-99: feathers over a sphere. scatter_points gives each feather a root, the surface normal and a
# heading (<0,0,-1> projected onto the surface, tailward); align_rotation_to_vector aims the feather's
# +Y along the heading and rolls its vane to face the normal; a random uniform scale varies the size.
# The feather is pitched 0.3 rad about X first, so its tip lifts off the surface like a lying plume.
from lib.feathers import *

body = uv_sphere(radius=0.5, segments=48, rings=24)
roots = scatter_points(surface=body.mesh, count=150, direction=<0.0, 0.0, -1.0>, seed=5)
aim = align_rotation_to_vector(vector=roots.heading, reference=roots.normal)
size = random_value(mode="FLOAT", domain="POINT", geometry=roots.geometry, min=3.0, max=5.0, seed=2)
feather = covert_feather()
pitched = transform_geometry(geometry=feather.mesh, rotation=<0.3, 0.0, 0.0>)
plumage = instance_on_points(points=roots.geometry, instance=pitched.geometry, rotation=aim.rotation, uniform_scale=size.float_out)
dressed = join_geometry(a=body.mesh, b=plumage.geometry)
