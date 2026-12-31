a = curve_through_points(points="1.3,0,0; 0,1.2,0.2; -1,0,0.3; 0,-0.8,0.2; 0.7,0,0", resolution=1)
b = curve_through_points(points="0.7,0,0; 0,0.8,-0.2; -1,0,-0.3; 0,-1.2,-0.2; 1.3,0,0", resolution=1)
strip = bi_rail_loft(rail_a=a.curve, rail_b=b.curve, x_resolution=13, y_resolution=2, thickness=0)
triangles = triangulate_mesh(geometry=strip.mesh)
