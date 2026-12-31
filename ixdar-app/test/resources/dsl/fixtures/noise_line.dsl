line = curve_through_points(points="0,0,0; 18.13,5.39,-11.27", resolution=49)
noise = noise_field(geometry=line.curve, scale=2.5, seed=11)
