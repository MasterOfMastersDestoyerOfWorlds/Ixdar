tube = quad_cylinder(radius=1, height=4, segments=12, rings=8, cap_rings=0)
upright = transform_geometry(geometry=tube.mesh, scale=<1,-1,1>, rotation=<-1.5707963267948966,0,0>, translation=<0,0,2>)
