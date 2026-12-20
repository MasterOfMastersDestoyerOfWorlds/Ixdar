# Nine cuts through each solid, including the outlines of both coplanar caps.
body = cube(size=2)
side = transform_geometry(geometry=body.mesh, translation=<2.7,0,0>, scale=<1,1,0.6>)
pair = join_geometry(a=body.mesh, b=side.geometry)
sections = mesh_to_curve(geometry=pair.geometry, source=SECTION, origin=<0,-1,0>, normal=<0,1,0>, count=9, spacing=0.25)
rings = curve_to_mesh(curve=sections.geometry, radius=0.035, resolution=10)
