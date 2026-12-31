ring = circle_curve(radius=2.0, resolution=24)
leaf = mesh_grid(u_tiles=1, v_tiles=1, u_tile_size=0.2, v_tile_size=0.2)

index = input_vertex_index(geometry=ring.curve)
yaw = combine_xyz(x=0.0, y=index.vertex_index, z=0.0)
placed = instance_on_points(points=ring.curve, instance=leaf.mesh, rotation=<0.0, 1.5707964, 0.0>)
