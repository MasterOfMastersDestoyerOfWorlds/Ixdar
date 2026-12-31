barrel = quad_cylinder(radius=1, height=4, segments=12, rings=8, cap_rings=0)
split = triangulate_mesh(geometry=barrel.mesh)
along_x = transform_geometry(geometry=split.geometry, rotation=<0,0,-1.5707963267948966>)
