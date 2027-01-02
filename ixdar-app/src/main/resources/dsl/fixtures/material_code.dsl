# Two materials to step through in the mesh viewer (VIEW-40): put the cursor on either and press
# ctrl+E. On the left a ball of the library's steel_blackened, which calls into five library files; on
# the right the glazed pot of fixtures/glsl_material.dsl, whose function branches on the label `body`.
from lib.materials import steel_blackened

sphere = uv_sphere(radius=0.2, segments=64, rings=32)
left = transform_geometry(geometry=sphere.mesh, translation=<-0.18, 0.0, 0.18>)
right = transform_geometry(geometry=sphere.mesh, translation=<0.18, 0.0, -0.18>)
ring = torus(major_radius=0.12, minor_radius=0.03)
ring_down = transform_geometry(geometry=ring.mesh, translation=<0.18, -0.17, -0.18>)
armour = label_geometry(geometry=left.geometry, labels="armour")
body = label_geometry(geometry=right.geometry, labels="body")
foot = label_geometry(geometry=ring_down.geometry, labels="foot")
pot = join_geometry(a=body.geometry, b=foot.geometry)
glazed = set_material(geometry=pot.geometry, name="glazed_pot", glsl="glsl/glazed_pot.glsl")
both = join_geometry(a=armour.geometry, b=glazed.geometry)
shaded = steel_blackened(geometry=both.geometry, label="armour")
