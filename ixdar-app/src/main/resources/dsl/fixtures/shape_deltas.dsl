# Each target starts on the same rest mesh. Offsets and radii are in local mesh units.
rest = icosphere(radius=1.0, subdivisions=3)
crown = deform_handles(geometry=rest.mesh, handles="0,1,0", offsets="0,0.44,0", radius=1.3)
jaw = deform_handles(geometry=rest.mesh, handles="-0.76,-0.58,0;0.76,-0.58,0", offsets="-0.24,-0.08,0;0.24,-0.08,0", radius=1.1)
chin = deform_handles(geometry=rest.mesh, handles="0,-0.9,0.4", offsets="0,-0.36,0.23", radius=1.0)

# Each geometry output keeps the rest positions and carries all keys authored so far.
top = shape_delta(rest=rest.mesh, target=crown.geometry, name="crown")
lower = shape_delta(rest=top.geometry, target=jaw.geometry, name="jaw")
keys = shape_delta(rest=lower.geometry, target=chin.geometry, name="chin")

# Compare the rest mesh, a single key and a weighted combination.
high = apply_shape_delta(geometry=rest.mesh, delta=top.delta, weight=1.0)
full = mix_shape_deltas(geometry=keys.geometry, weights="crown=1;jaw=1;chin=0.7")
left = transform_geometry(geometry=rest.mesh, translation=<-2.6,0,0>)
right = transform_geometry(geometry=full.geometry, translation=<2.6,0,0>)
pair = join_geometry(a=left.geometry, b=high.geometry)
comparison = join_geometry(a=pair.geometry, b=right.geometry)
