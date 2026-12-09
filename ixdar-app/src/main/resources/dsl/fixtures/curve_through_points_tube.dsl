# A tube swept along a smooth 3D curve that passes through six points.
spine = curve_through_points(points="0,0,0; 1,2,0.5; 3,2.5,2; 4.5,1,3; 5,-1,1; 3.5,-2,0", resolution=16)
tube = curve_to_mesh(curve=spine.geometry, radius=0.18, resolution=16, fill_caps=true)
