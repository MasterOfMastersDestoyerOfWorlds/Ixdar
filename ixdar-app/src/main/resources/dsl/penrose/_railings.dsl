from _materials import inkFinish, wallFinish, slateFinish, sandFinish

def ironwork() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=cylinder(segments=12).mesh, translation=<-0.5, 0.32, 0>, scale=<0.019, 0.64, 0.019>)
    part1 = transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0, 0.32, 0>, scale=<0.019, 0.64, 0.019>)
    part2 = transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0.5, 0.32, 0>, scale=<0.019, 0.64, 0.019>)
    part3 = transform_geometry(geometry=cube().mesh, translation=<0, 0.28, 0>, scale=<1.019, 0.026, 0.026>)
    part4 = transform_geometry(geometry=cube().mesh, translation=<0, 0.61, 0>, scale=<1.019, 0.026, 0.026>)
    part5 = transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=<0, 0.667, 0>, scale=<0.047, 0.053, 0.047>)
    part6 = transform_geometry(geometry=uv_sphere(segments=8, rings=6).mesh, translation=<0.5, 0.688, 0>, scale=<0.055, 0.084, 0.071>)
    joined = join_geometry(items=[
        part6.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry,
    ])
    return(geometry=set_material(material=inkFinish().material, geometry=joined.geometry).geometry)
end

def rail() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=ironwork().geometry, translation=<-0.25, 0, 0>, scale=<0.5, 1, 1>)
    part1 = transform_geometry(geometry=ironwork().geometry, translation=<0.25, 0, 0>, scale=<0.5, 1, 1>)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def crossrail() -> GEOMETRY_BUNDLE:
    post = tag_geometry(geometry=cube().mesh, tags="post")
    bar = tag_geometry(geometry=cube().mesh, tags="bar")
    brace = tag_geometry(geometry=cube().mesh, tags="brace")
    cap = tag_geometry(geometry=cube().mesh, tags="cap")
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
    return(geometry=caps.geometry)
end
