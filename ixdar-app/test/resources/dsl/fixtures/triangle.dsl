corners = curve_through_points(points="0,0,0; 1,0,0; 0,1,0", closed=true, resolution=1)
triangle = fill_curve(curves=corners.curve)
