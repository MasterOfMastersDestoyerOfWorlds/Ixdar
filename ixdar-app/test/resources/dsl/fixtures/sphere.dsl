raw = sphere(size=1, resolution=8)
ball = merge_by_distance(geometry=raw.mesh, distance=0.0001)
