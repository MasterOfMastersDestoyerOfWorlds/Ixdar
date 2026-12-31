corners = curve_through_points(points="0,0,0; 4,0,0; 0,2,0", resolution=1, closed=true)
anchor = fill_curve(curves=corners.curve)
back = transform_geometry(geometry=anchor.mesh, scale=<1,1,-1>)
