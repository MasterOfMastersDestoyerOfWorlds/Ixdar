corners = curve_through_points(points="0,0,0; 1,0,0; 0,1,0; 0,0,1", resolution=1)
unit = convex_hull(geometry=corners.curve, solid=true)
placed = transform_geometry(geometry=unit.mesh, translation=<0,0,0>, scale=<1,1,1>)
