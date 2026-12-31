path = curve_through_points(resolution=1, closed=true, points="-1,-1,0; 1,-1,0; 0,1,0")
part = fill_curve(curves=path.curve)
