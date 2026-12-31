tube = quad_cylinder(segments=12, rings=4, height=4, radius=1, cap_rings=0)
raised = transform_geometry(geometry=tube.mesh, translation=<0,2,0>)
