flat = curve_through_points(points="0,0,0; 2,0,0; 1,1,0; 2,2,0; 0,2,0", resolution=1, closed=true)
tilted = curve_through_points(points="0,0,5; 0,2,5; 1,2,6; 1,0,6", resolution=1)
outlines = merge_curves(a=flat.curve, b=tilted.curve)
