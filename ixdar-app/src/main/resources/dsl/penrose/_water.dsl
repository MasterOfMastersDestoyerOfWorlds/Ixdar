from _materials import foamFinish, surfFinish, slateFinish

def ribbon() -> GEOMETRY_BUNDLE:
    foamCoat = foamFinish()
    part0 = set_material(material=surfFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0>, handle_start=<0.28, 0.56, 0>, handle_end=<0.75, 0.43, 0.04>, end=<1, 0, 0>).geometry, radius=0.076, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).geometry)
    part1 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0.04, -0.025>, handle_start=<0.33, 0.63, -0.05>, handle_end=<0.67, 0.51, 0.02>, end=<1, 0.012, -0.037>).geometry, radius=0.033, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).geometry)
    part2 = set_material(material=slateFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, -0.023, 0.042>, handle_start=<0.28, 0.518, 0.054>, handle_end=<0.75, 0.39, 0.079>, end=<1, -0.026, 0.049>).geometry, radius=0.024, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).geometry)
    part3 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0.024, 0.02>, handle_start=<0.22, 0.78, 0.14>, handle_end=<0.67, 0.27, 0.09>, end=<1, 0, 0.026>).geometry, radius=0.024, resolution=8, radius_closure=float_curve(points="0,0.9, 1,0.14").closure).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

def spray() -> GEOMETRY_BUNDLE:
    surfCoat = surfFinish()
    foamCoat = foamFinish()
    part0 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<0.24, 0.29, 0>, handle_end=<0.39, 0.21, 0>, end=<0.48, 0.1, 0>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part1 = set_material(material=surfCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<0.14964, 0.29, 0.18764>, handle_end=<0.24316, 0.37418, 0.30491>, end=<0.29928, 0.03599, 0.37528>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part2 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.05341, 0.29, 0.23398>, handle_end=<-0.08678, 0.41473, 0.38022>, end=<-0.10681, -0.10783, 0.46797>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part3 = set_material(material=surfCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.21623, 0.29, 0.10413>, handle_end=<-0.35138, 0.30112, 0.16921>, end=<-0.43247, -0.22316, 0.20826>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part4 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.21623, 0.29, -0.10413>, handle_end=<-0.35138, 0.11888, -0.16921>, end=<-0.43247, -0.22316, -0.20826>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part5 = set_material(material=surfCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.05341, 0.29, -0.23398>, handle_end=<-0.08678, 0.00527, -0.38022>, end=<-0.10681, -0.10783, -0.46797>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part6 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<0.14964, 0.29, -0.18764>, handle_end=<0.24316, 0.04582, -0.30491>, end=<0.29928, 0.03599, -0.37528>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    joined = join_geometry(items=[
        part6.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry,
    ])
    return(geometry=joined.geometry)
end

def outpour() -> GEOMETRY_BUNDLE:
    foamCoat = foamFinish()
    surfCoat = surfFinish()
    surfSphere = set_material(geometry=uv_sphere(segments=10, rings=6).mesh, material=surfFinish().material)
    part0 = set_material(material=slateFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, -0.1254>, handle_start=<1.86918, 0.152, -0.95118>, handle_end=<2.48435, -3.608, -1.20529>, end=<2.27029, -8.95448, -1.41961>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part1 = transform_geometry(geometry=surfSphere.geometry, translation=<2.26345, -9.12448, -1.44241>, scale=<0.025, 0.078, 0.025>)
    part2 = set_material(material=surfCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, -0.0836>, handle_start=<1.86918, 0.228, -0.85238>, handle_end=<2.48435, -3.532, -1.16729>, end=<2.30221, -9.07738, -1.31017>).geometry, radius=0.087, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part3 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, -0.0418>, handle_start=<1.86918, 0.304, -0.75358>, handle_end=<2.48435, -3.456, -1.12929>, end=<2.33413, -9.06653, -1.20073>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part4 = transform_geometry(geometry=surfSphere.geometry, translation=<2.33185, -9.23653, -1.20833>, scale=<0.025, 0.078, 0.025>)
    part5 = set_material(material=surfCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0>, handle_start=<1.86918, 0.38, -0.65478>, handle_end=<2.48435, -3.38, -1.09129>, end=<2.36605, -8.9319, -1.09129>).geometry, radius=0.087, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part6 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0.0418>, handle_start=<1.86918, 0.456, -0.55598>, handle_end=<2.48435, -3.304, -1.05329>, end=<2.39797, -8.79726, -0.98185>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part7 = transform_geometry(geometry=surfSphere.geometry, translation=<2.40025, -8.96726, -0.97425>, scale=<0.025, 0.078, 0.025>)
    part8 = set_material(material=surfCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0.0836>, handle_start=<1.86918, 0.532, -0.45718>, handle_end=<2.48435, -3.228, -1.01529>, end=<2.42989, -8.78641, -0.87241>).geometry, radius=0.087, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part9 = set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0.1254>, handle_start=<1.86918, 0.608, -0.35838>, handle_end=<2.48435, -3.152, -0.97729>, end=<2.46181, -8.90932, -0.76297>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part10 = transform_geometry(geometry=surfSphere.geometry, translation=<2.46865, -9.07932, -0.74017>, scale=<0.025, 0.078, 0.025>)
    joined = join_geometry(items=[
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry,
    ])
    return(geometry=joined.geometry)
end
