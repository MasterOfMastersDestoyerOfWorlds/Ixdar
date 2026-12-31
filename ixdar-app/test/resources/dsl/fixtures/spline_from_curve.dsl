knots = curve_through_points(points="0,0,0; 1,2,0.5; 3,2.5,2; 4.5,1,3; 5,-1,1; 3.5,-2,0", closed=false, resolution=1)
spline = curve_through_points(source=knots.curve, resolution=8)
