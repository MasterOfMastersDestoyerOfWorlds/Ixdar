ring = torus(major_radius=2.0, minor_radius=1.0, major_segments=16, minor_segments=8, triangulate=true)
upright = transform_geometry(geometry=ring.mesh, rotation=<1.5707963267948966, 0, 0>, scale=<1, 1, -1>)
