carrier = icosphere(radius=1, subdivisions=2)
surface = surface_metric(geometry=carrier.mesh)
waist = spline_ring(geometry=surface.geometry, metric=surface.metric, points="0,1,0; 1,0,0; 0,-1,0; -1,0,0", normal="0,0,1", label="waist")
