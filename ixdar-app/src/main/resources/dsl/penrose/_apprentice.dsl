from _materials import inkTone, honeyFinish, inkFinish, redFinish, peachFinish, foamFinish, blueFinish, goldFinish, roseFinish

# Draw on a plane in front of the crown. Project the sheet before adding thickness.
def embroidery(felt: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    outline = curve_through_points(closed=true, resolution=1, points="0,1,0; -0.235,0.324,0; -0.951,0.309,0; -0.38,-0.124,0; -0.588,-0.809,0; 0,-0.4,0; 0.588,-0.809,0; 0.38,-0.124,0; 0.951,0.309,0; 0.235,0.324,0")
    face = fill_curve(curves=outline.curve)
    star = inset_faces(geometry=face.mesh, inset=0.1)
    disc = circle_curve(radius=0.15, resolution=48)
    bite = circle_curve(radius=0.137, center=<0.078, 0, 0.034>, resolution=48)
    crescent = curve_boolean(a=disc.curve, b=bite.curve, operation=DIFFERENCE)
    moon = fill_curve(curves=crescent.curve)
    motifs = join_geometry(items=[
        transform_geometry(geometry=moon.mesh, translation=<0.025, 2.292, 0>, rotation=<-1.570796, 0, 0>).geometry,
        transform_geometry(geometry=star.geometry, translation=<0.245, 2.436, 0>, scale=<0.09, 0.09, 1>).geometry,
        transform_geometry(geometry=star.geometry, translation=<-0.218, 2.19, 0>, scale=<0.082, 0.082, 1>).geometry,
        transform_geometry(geometry=star.geometry, translation=<0.18, 2.715, 0>, scale=<0.071, 0.071, 1>).geometry,
    ])
    sheet = subdivision_surface(geometry=motifs.geometry, levels=2, smooth=false)
    front = set_position(geometry=sheet.geometry, offset=<0, 0, 0.6>)
    fitted = shrinkwrap(geometry=front.geometry, target=felt, direction=<0, 0, 1>, offset=0.012)
    patch = solidify_mesh(geometry=fitted.geometry, thickness=0.018)
    return(geometry=patch.geometry)
end

def wizardHat() -> GEOMETRY_BUNDLE:
    crown = curve_bezier(resolution=28, start=<0, 2, 0>, handle_start=<0.084, 2.61, 0>, handle_end=<0.179, 2.967, 0>, end=<0.666, 3.035, 0>)
    taper = float_curve(points="0,1, 0.22,0.83, 0.48,0.56, 0.67,0.35, 0.82,0.22, 0.95,0.085, 1,0.012")
    felt = curve_to_mesh(curve=crown.curve, radius=0.443, resolution=24, radius_closure=taper.closure)
    brim = transform_geometry(geometry=torus(major_radius=0.437, minor_radius=0.082, major_segments=32, minor_segments=10).mesh, translation=<0, 2.003, 0>, rotation=<0, 0, -0.132>)
    hat = join_geometry(items=[felt.mesh, brim.geometry])
    symbols = embroidery(felt=felt.mesh)
    joined = join_geometry(items=[
        set_material(geometry=hat.geometry, material=blueFinish().material).geometry,
        set_material(geometry=symbols.geometry, material=goldFinish().material).geometry,
    ])
    return(geometry=joined.geometry)
end

def robe() -> GEOMETRY_BUNDLE:
    spine = curve_bezier(resolution=28, start=<0, 0.294, 0>, handle_start=<0, 0.56, 0>, handle_end=<0, 0.91, 0>, end=<0, 1.304, 0>)
    silhouette = float_curve(points="0,0.97, 0.035,1, 0.19,0.84, 0.46,0.55, 0.5,0.53, 0.65,0.61, 0.78,0.65, 0.9,0.55, 1,0.37")
    cloth = curve_to_mesh(curve=spine.curve, radius=0.698, resolution=28, radius_closure=silhouette.closure)
    body = transform_geometry(geometry=cloth.mesh, scale=<1, 1, 0.79>)
    waist = mesh_to_curve(geometry=body.geometry, source=SECTION, origin=<0, 0.795, 0>)
    cord = curve_to_mesh(curve=waist.curve, radius=0.044, resolution=10)
    belted = join_geometry(items=[
        set_material(material=redFinish().material, geometry=body.geometry).geometry,
        set_material(material=goldFinish().material, geometry=cord.mesh).geometry,
    ])
    return(geometry=belted.geometry)
end

def sleeve(side: FLOAT, wrist: VECTOR3) -> GEOMETRY_BUNDLE:
    arm = curve_bezier(resolution=16, start=<side * 0.23, 1.053, 0>, handle_start=<side * 0.49, 1.04, 0>, handle_end=<side * 0.603, 0.818, 0>, end=wrist)
    flare = float_curve(points="0,0.85, 0.28,1, 0.61,0.86, 0.85,1.08, 0.95,1.17, 1,1.13")
    cloth = curve_to_mesh(curve=arm.curve, radius=0.219, resolution=18, radius_closure=flare.closure)
    return(geometry=set_material(material=redFinish().material, geometry=cloth.mesh).geometry)
end

# One glove outline runs from the wrist around the thumb and three curled digits.
def glove(wrist: VECTOR3, side: FLOAT) -> GEOMETRY_BUNDLE:
    outline = curve_through_points(points="-0.105,0.04,0.1; -0.108,-0.09,0.1; -0.158,-0.16,0.1; -0.161,-0.239,0.1; -0.127,-0.265,0.1; -0.074,-0.21,0.1; -0.052,-0.247,0.1; -0.046,-0.379,0.1; -0.005,-0.421,0.1; 0.036,-0.396,0.1; 0.046,-0.307,0.1; 0.072,-0.436,0.1; 0.12,-0.463,0.1; 0.158,-0.422,0.1; 0.15,-0.301,0.1; 0.191,-0.393,0.1; 0.235,-0.401,0.1; 0.27,-0.351,0.1; 0.253,-0.191,0.1; 0.211,-0.116,0.1; 0.171,-0.08,0.1; 0.167,0.039,0.1; 0.09,0.067,0.1", closed=true, resolution=2)
    shell = solidify_mesh(geometry=fill_curve(curves=outline.curve).mesh, thickness=0.2)
    soft = subdivision_surface(geometry=shell.geometry, levels=2)
    hand = transform_geometry(geometry=soft.geometry, translation=wrist, rotation=<-0.24, 0, 0>, scale=<side, 1, 1>)
    return(geometry=set_material(geometry=hand.geometry, material=inkTone(name="glove", tone=0.79).material).geometry)
end

def shoe(side: FLOAT) -> GEOMETRY_BUNDLE:
    last = curve_through_points(points="0,0.207,-0.19; 0,0.218,0; 0,0.181,0.3; 0,0.201,0.65", resolution=8)
    shape = float_curve(points="0,0.08, 0.07,0.68, 0.21,0.86, 0.48,0.92, 0.68,1, 0.84,0.93, 0.95,0.58, 1,0.08")
    upper = curve_to_mesh(curve=last.curve, radius=0.31, radius_closure=shape.closure, resolution=24)
    leather = transform_geometry(geometry=upper.mesh, translation=<side * 0.319, 0.075, 0>, rotation=<0, side * 0.23, 0>, scale=<1, 0.57, 1>)
    box = bound_box(geometry=leather.geometry)
    bottom = separate_xyz(vector=box.min)
    sole = transform_geometry(geometry=uv_sphere(segments=24, rings=12).mesh, translation=<side * 0.379, bottom.y + 0.012, 0.248>, rotation=<0, side * 0.23, 0>, scale=<0.294, 0.047, 0.398>)
    shoeParts = join_geometry(items=[
        set_material(geometry=leather.geometry, material=honeyFinish().material).geometry,
        set_material(geometry=sole.geometry, material=inkFinish().material).geometry,
    ])
    soleBounds = bound_box(geometry=sole.geometry)
    contact = separate_xyz(vector=soleBounds.min)
    stance = transform_geometry(geometry=shoeParts.geometry, translation=<0, -contact.y, -0.041 - side * 0.14>)
    return(geometry=stance.geometry)
end

def face() -> GEOMETRY_BUNDLE:
    ball = uv_sphere(segments=24, rings=16)
    half = join_geometry(items=[
        transform_geometry(geometry=ball.mesh, translation=<0.15, 1.61, 0.385>, rotation=<0, 0, -0.21>, scale=<0.239, 0.337, 0.145>).geometry,
        transform_geometry(geometry=ball.mesh, translation=<0.257, 1.423, 0.376>, scale=<0.218, 0.18, 0.158>).geometry,
    ])
    cheeks = mirror_geometry(geometry=half.geometry, merge_distance=0)
    muzzle = transform_geometry(geometry=ball.mesh, translation=<0, 1.427, 0.52>, scale=<0.335, 0.133, 0.211>)
    parts = join_geometry(items=[cheeks.geometry, muzzle.geometry])
    skin = mesh_boolean(mesh_a=parts.geometry, operation=BATCH_UNION)
    soft = smooth_mesh(geometry=skin.geometry, passes=8, lambda=0.46, mu=-0.25)
    return(geometry=set_material(geometry=soft.geometry, material=peachFinish().material).geometry)
end

def apprenticeSide(side: FLOAT, inkSphere: GEOMETRY_BUNDLE, foamSphere: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    wrist = <side * 0.732, 0.763, 0.044>
    eye = <side * 0.111, 1.655, 0.511>
    pupil = eye + <-side * 0.016, -0.032, 0.062>
    joined = join_geometry(items=[
        shoe(side=side).geometry,
        transform_geometry(geometry=inkSphere, translation=<side * 0.512, 1.99, -0.09>, scale=<0.337, 0.342, 0.15>).geometry,
        transform_geometry(geometry=foamSphere, translation=eye, rotation=<0, 0, side * -0.1>, scale=<0.105, 0.19, 0.073>).geometry,
        transform_geometry(geometry=inkSphere, translation=pupil, scale=<0.052, 0.093, 0.032>).geometry,
        transform_geometry(geometry=foamSphere, translation=pupil + <-0.012, 0.038, 0.029>, scale=<0.017, 0.023, 0.009>).geometry,
        sleeve(side=side, wrist=wrist).geometry,
        glove(side=side, wrist=wrist).geometry,
    ])
    return(geometry=joined.geometry)
end

def apprentice() -> GEOMETRY_BUNDLE:
    inkSphere = set_material(geometry=uv_sphere(segments=24, rings=16).mesh, material=inkFinish().material)
    foamSphere = set_material(geometry=uv_sphere(segments=24, rings=16).mesh, material=foamFinish().material)
    sides = join_geometry(items=[
        apprenticeSide(side=2 * i - 1, inkSphere=inkSphere.geometry, foamSphere=foamSphere.geometry).geometry for i in range(2)
    ])
    joined = join_geometry(items=[
        sides.geometry,
        robe().geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.57, 0>, scale=<0.556, 0.546, 0.49>).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.29, 0.491>, scale=<0.17, 0.115, 0.088>).geometry,
        set_material(material=roseFinish().material, geometry=transform_geometry(geometry=uv_sphere(segments=24, rings=16).mesh, translation=<0, 1.229, 0.552>, scale=<0.085, 0.038, 0.021>).geometry).geometry,
        face().geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.506, 0.727>, scale=<0.14, 0.095, 0.099>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<-0.04, 1.549, 0.81>, scale=<0.036, 0.017, 0.013>).geometry,
        wizardHat().geometry,
    ])
    return(geometry=joined.geometry)
end
