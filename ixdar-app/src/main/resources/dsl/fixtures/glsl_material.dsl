# A material written in GLSL (DSL-194): a ball and the ring it stands on, tagged `body` and `foot`, both
# drawn by fixtures/glsl/glazed_pot.glsl, which tells them apart by label. Save that file while this
# is open in the mesh viewer and the pot changes. The plinth is the library's stone. checker_material
# gives every part UVs of its own, as a scanned mesh has; the functions read none, so no checker shows.
from lib.materials import stone

ball = uv_sphere(radius=0.1, segments=64, rings=32)
ring = torus(major_radius=0.06, minor_radius=0.015)
ring_down = transform_geometry(geometry=ring.mesh, translation=<0.0, -0.085, 0.0>)
slab = cube(size=0.2)
slab_down = transform_geometry(geometry=slab.mesh, translation=<0.0, -0.2, 0.0>)
ball_with_uvs = checker_material(geometry=ball.mesh, tile_size=0.05)
ring_with_uvs = checker_material(geometry=ring_down.geometry, tile_size=0.05)
slab_with_uvs = checker_material(geometry=slab_down.geometry, tile_size=0.05)
body = label_geometry(geometry=ball_with_uvs.geometry, labels="body")
foot = label_geometry(geometry=ring_with_uvs.geometry, labels="foot")
plinth = label_geometry(geometry=slab_with_uvs.geometry, labels="plinth")
pot = join_geometry(a=body.geometry, b=foot.geometry)
glazed = set_material(geometry=pot.geometry, name="glazed_pot", glsl="glsl/glazed_pot.glsl")
standing = join_geometry(a=glazed.geometry, b=plinth.geometry)
shaded = stone(geometry=standing.geometry, label="plinth")
# The GLB holds only set_material's numbers: the log names the GLSL it leaves out.
exported = export_mesh(geometry=shaded.geometry, path="${IXDAR_DATA_ROOT}/ixdar-exports/glsl_material.glb", format="glb")
