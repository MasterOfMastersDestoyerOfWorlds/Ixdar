from _materials import foamFinish, surfFinish, slateFinish

def ribbon() -> GEOMETRY_BUNDLE:
    foamCoat = foamFinish()
    joined = join_geometry(items=[
        set_material(material=surfFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0>, handle_start=<0.28, 0.56, 0>, handle_end=<0.75, 0.43, 0.04>, end=<1, 0, 0>).curve, radius=0.076, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).mesh).geometry,
        set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0.04, -0.025>, handle_start=<0.33, 0.63, -0.05>, handle_end=<0.67, 0.51, 0.02>, end=<1, 0.012, -0.037>).curve, radius=0.033, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).mesh).geometry,
        set_material(material=slateFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, -0.023, 0.042>, handle_start=<0.28, 0.518, 0.054>, handle_end=<0.75, 0.39, 0.079>, end=<1, -0.026, 0.049>).curve, radius=0.024, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).mesh).geometry,
        set_material(material=foamCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0.024, 0.02>, handle_start=<0.22, 0.78, 0.14>, handle_end=<0.67, 0.27, 0.09>, end=<1, 0, 0.026>).curve, radius=0.024, resolution=8, radius_closure=float_curve(points="0,0.9, 1,0.14").closure).mesh).geometry,
    ])
    return(geometry=joined.geometry)
end

def splashJet(index: FLOAT) -> GEOMETRY_BUNDLE:
    angle = index * 6.283185 / 7
    x = float_math(operation=COSINE, a=angle)
    z = float_math(operation=SINE, a=angle)
    direction = <x.result, 0, z.result>
    reach = 0.47 + 0.09 * z.result
    tip = direction * reach + <0, 0.17 * x.result - 0.07, 0>
    arc = curve_bezier(resolution=8, start=<0, 0, 0>, handle_start=direction * 0.16 + <0, 0.35, 0>, handle_end=direction * 0.38 + <0, 0.21 + 0.19 * z.result, 0>, end=tip)
    jet = curve_to_mesh(curve=arc.curve, radius=0.032, resolution=6, radius_closure=float_curve(points="0,1.5, 0.65,0.74, 1,0.09").closure)
    drop = transform_geometry(geometry=uv_sphere(segments=6, rings=4).mesh, translation=tip + direction * 0.031 - <0, 0.061, 0>, scale=<0.021, 0.043, 0.021>)
    spray = join_geometry(items=[jet.mesh, drop.geometry])
    return(geometry=spray.geometry)
end

def spray() -> GEOMETRY_BUNDLE:
    light = join_geometry(items=[splashJet(index=2 * i).geometry for i in range(4)])
    dark = join_geometry(items=[splashJet(index=2 * i + 1).geometry for i in range(3)])
    joined = join_geometry(items=[
        set_material(geometry=light.geometry, material=foamFinish().material).geometry,
        set_material(geometry=dark.geometry, material=surfFinish().material).geometry,
    ])
    return(geometry=joined.geometry)
end

def cascade(target: VECTOR3, lane: FLOAT, radius: FLOAT) -> GEOMETRY_BUNDLE:
    spread = <0.029, 0, 0.101> * lane
    path = curve_bezier(resolution=24, start=spread * 0.32, handle_start=<1.54, 0.38 + lane * 0.063, -0.51> + spread, handle_end=target * 0.8 + <0.62, 3.76, 0> + spread, end=target + spread)
    taper = float_curve(points="0,1, 0.34,0.87, 0.68,0.62, 0.87,0.45, 0.98,0.28, 1,0.04")
    stream = curve_to_mesh(curve=path.curve, radius=radius, resolution=8, radius_closure=taper.closure, width_scale=float_curve(points="0,1, 0.62,1.45, 1,0.74").closure)
    return(geometry=stream.mesh)
end

def outpour(target: VECTOR3) -> GEOMETRY_BUNDLE:
    water = join_geometry(items=[
        cascade(target=target, lane=(i - 1) * 1.4, radius=0.103).geometry for i in range(3)
    ])
    foam = join_geometry(items=[
        cascade(target=target + <0, i * 0.058, 0>, lane=i * 1.4 - 2.1, radius=0.047).geometry for i in range(4)
    ])
    beads = join_geometry(items=[
        transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=target + <(i - 2) * 0.045, -0.068 - i * 0.054, (i - 2) * 0.087>, scale=<0.028, 0.061, 0.028>).geometry for i in range(5)
    ])
    froth = join_geometry(items=[foam.geometry, beads.geometry])
    joined = join_geometry(items=[
        set_material(material=surfFinish().material, geometry=water.geometry).geometry,
        set_material(material=foamFinish().material, geometry=froth.geometry).geometry,
    ])
    return(geometry=joined.geometry)
end
