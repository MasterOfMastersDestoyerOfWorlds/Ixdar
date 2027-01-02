from _materials import inkFinish, wallFinish, slateFinish, sandFinish

def ornaments() -> GEOMETRY_BUNDLE:
    finials = join_geometry(items=[
        transform_geometry(geometry=uv_sphere(segments=8, rings=6).mesh, translation=<0.5, 0.688, 0>, scale=<0.055, 0.084, 0.071>).geometry,
        transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=<0, 0.667, 0>, scale=<0.047, 0.053, 0.047>).geometry,
    ])
    return(geometry=finials.geometry)
end

def ironwork(bays: FLOAT, trim: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    axis = curve_bezier(resolution=1, start=<-0.5, 0.32, 0>, end=<0.5, 0.32, 0>)
    centers = resample_curve(curve=axis.curve, mode=COUNT, count=bays * 4 + 1)
    post = transform_geometry(geometry=cylinder(segments=12, radius=0.019, height=0.64).mesh, scale=<1 / bays, 1, 1>)
    copies = instance_on_points(points=centers.curve, instance=post.geometry)
    posts = realize_instances(geometry=copies.instances)
    joined = join_geometry(items=[
        trim, posts.mesh,
        transform_geometry(geometry=cube().mesh, translation=<0, 0.28, 0>, scale=<1, 0.026, 0.026>).geometry,
        transform_geometry(geometry=cube().mesh, translation=<0, 0.61, 0>, scale=<1, 0.026, 0.026>).geometry,
    ])
    metal = set_material(material=inkFinish().material, geometry=joined.geometry)
    return(geometry=label_geometry(geometry=metal.geometry, labels="fitting").geometry)
end

def rail(bays: FLOAT = 2) -> GEOMETRY_BUNDLE:
    margin = 0.5 / bays
    axis = curve_bezier(resolution=1, start=<margin - 0.5, 0, 0>, end=<0.5 - margin, 0, 0>)
    centers = resample_curve(curve=axis.curve, mode=COUNT, count=bays)
    bay = transform_geometry(geometry=ornaments().geometry, scale=<1 / bays, 1, 1>)
    copies = instance_on_points(points=centers.curve, instance=bay.geometry)
    trim = realize_instances(geometry=copies.instances)
    return(geometry=ironwork(bays=bays, trim=trim.mesh).geometry)
end

def crossrail() -> GEOMETRY_BUNDLE:
    post = label_geometry(geometry=cube().mesh, labels="post")
    bar = label_geometry(geometry=cube().mesh, labels="bar")
    brace = label_geometry(geometry=cube().mesh, labels="brace")
    cap = label_geometry(geometry=cube().mesh, labels="cap")
    postA = transform_geometry(geometry=post.geometry, translation=<-0.5, 0.442, 0>, scale=<0.075, 0.975, 0.163>)
    postB = transform_geometry(geometry=post.geometry, translation=<0.5, 0.442, 0>, scale=<0.075, 0.975, 0.163>)
    barA = transform_geometry(geometry=bar.geometry, translation=<0, 0.12, 0>, scale=<1, 0.026, 0.032>)
    barB = transform_geometry(geometry=bar.geometry, translation=<0, 0.817, 0>, scale=<1, 0.026, 0.032>)
    braceA = transform_geometry(geometry=brace.geometry, translation=<0, 0.47, 0>, rotation=<0, 0, -0.601>, scale=<1.201, 0.021, 0.025>)
    braceB = transform_geometry(geometry=brace.geometry, translation=<0, 0.47, 0>, rotation=<0, 0, 0.601>, scale=<1.201, 0.021, 0.025>)
    capA = transform_geometry(geometry=cap.geometry, translation=<-0.5, 0.931, 0>, scale=<0.101, 0.075, 0.196>)
    capB = transform_geometry(geometry=cap.geometry, translation=<0.5, 0.931, 0>, scale=<0.101, 0.075, 0.196>)
    frame = join_geometry(items=[
        postA.geometry, postB.geometry, barA.geometry, barB.geometry,
        braceA.geometry, braceB.geometry, capA.geometry, capB.geometry,
    ])
    posts = set_material(geometry=frame.geometry, label="post", material=wallFinish().material)
    bars = set_material(geometry=posts.geometry, label="bar", material=inkFinish().material)
    braces = set_material(geometry=bars.geometry, label="brace", material=slateFinish().material)
    caps = set_material(geometry=braces.geometry, label="cap", material=sandFinish().material)
    return(geometry=label_geometry(geometry=caps.geometry, labels="fitting").geometry)
end
