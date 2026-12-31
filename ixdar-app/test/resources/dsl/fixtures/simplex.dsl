corners = curve_through_points(points="0,0,0; 1,0,0; 0,1,0; 0,0,1", resolution=1)
unit = convex_hull(geometry=corners.curve, solid=true)
