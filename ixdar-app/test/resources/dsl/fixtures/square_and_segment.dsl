square = curve_through_points(points="0,0,0;1,0,0;1,0,1;0,0,1", closed=true, resolution=1)
segment = curve_through_points(points="5,0,0;6,0,0", resolution=1)
both = merge_curves(a=square.curve, b=segment.curve)
