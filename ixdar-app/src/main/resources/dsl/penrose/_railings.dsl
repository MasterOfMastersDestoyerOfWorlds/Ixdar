from _materials import paint_ink, paint_wall, paint_slate, paint_sand

def ironwork() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=cylinder(segments=12).mesh, translation=<-0.5, 0.32, 0>, scale=<0.019, 0.64, 0.019>)
    part1 = transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0, 0.32, 0>, scale=<0.019, 0.64, 0.019>)
    part2 = transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0.5, 0.32, 0>, scale=<0.019, 0.64, 0.019>)
    part3 = transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.28, 0>, scale=<1.019, 0.026, 0.026>)
    part4 = transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.61, 0>, scale=<1.019, 0.026, 0.026>)
    part5 = transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=<0, 0.667, 0>, scale=<0.047, 0.053, 0.047>)
    part6 = transform_geometry(geometry=uv_sphere(segments=8, rings=6).mesh, translation=<0.5, 0.688, 0>, scale=<0.055, 0.084, 0.071>)
    joined = join_geometry(items=[
        part6.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry,
    ])
    return(geometry=paint_ink(shape=joined.geometry).geometry)
end

def rail() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=ironwork().geometry, translation=<-0.25, 0, 0>, scale=<0.5, 1, 1>)
    part1 = transform_geometry(geometry=ironwork().geometry, translation=<0.25, 0, 0>, scale=<0.5, 1, 1>)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def crossrail() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.5, 0.442, 0>, scale=<0.075, 0.975, 0.163>).geometry)
    part1 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.5, 0.442, 0>, scale=<0.075, 0.975, 0.163>).geometry)
    part2 = paint_ink(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.12, 0>, scale=<1, 0.026, 0.032>).geometry)
    part3 = paint_ink(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.817, 0>, scale=<1, 0.026, 0.032>).geometry)
    part4 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.47, 0>, rotation=<0, 0, -0.601>, scale=<1.201, 0.021, 0.025>).geometry)
    part5 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.47, 0>, rotation=<0, 0, 0.601>, scale=<1.201, 0.021, 0.025>).geometry)
    part6 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.5, 0.931, 0>, scale=<0.101, 0.075, 0.196>).geometry)
    part7 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.5, 0.931, 0>, scale=<0.101, 0.075, 0.196>).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry,
    ])
    return(geometry=joined.geometry)
end
