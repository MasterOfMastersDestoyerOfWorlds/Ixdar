ring = circle_curve(radius=2.0, resolution=24)
leaf = mesh_grid(u_tiles=1, v_tiles=1, u_tile_size=0.2, v_tile_size=0.2)

tangent = input_tangent(geometry=ring.curve)
align = align_rotation_to_vector(vector=tangent.tangent)
placed = instance_on_points(points=ring.curve, instance=leaf.mesh, rotation=align.rotation)
