from _materials import tileFinish, trimFinish, inkFinish, sandFinish, wallFinish
from _openings import archReveal, lunette, casement, reveal

def pantile() -> GEOMETRY_BUNDLE:
    path = curve_bezier(resolution=6, start=<0, 0.168, -0.255>, handle_start=<0, 0.111, -0.17>, handle_end=<0, -0.08, 0.17>, end=<0, -0.156, 0.255>)
    tile = curve_to_mesh(curve=path.curve, radius=0.104, resolution=12, radius_closure=float_curve(points="0,0.74, 0.83,1, 1,1.06").closure)
    return(geometry=tile.mesh)
end

def tileRow(tile: GEOMETRY_BUNDLE, row: FLOAT) -> GEOMETRY_BUNDLE:
    edge = row * 0.5 - 0.375
    center = <0, 1.915 - row * 0.33, 0.25 + row * 0.5>
    axis = curve_bezier(start=center - <edge, 0, 0>, handle_start=center, end=center + <edge, 0, 0>, mode=QUADRATIC, resolution=2)
    centers = resample_curve(curve=axis.curve, mode=COUNT, count=row * 4 - 2)
    copies = instance_on_points(points=centers.curve, instance=tile)
    tiles = realize_instances(geometry=copies.instances)
    return(geometry=set_material(geometry=tiles.mesh, material=tileFinish().material).geometry)
end

def hip() -> GEOMETRY_BUNDLE:
    tile = pantile()
    courses = join_geometry(items=[tileRow(tile=tile.geometry, row=i + 1).geometry for i in range(5)])
    cut = set_material(geometry=transform_geometry(geometry=tile.geometry, scale=<1, 0.52, 0.52>).geometry, material=tileFinish().material)
    left = join_geometry(items=[transform_geometry(geometry=cut.geometry, translation=<-0.125 - i * 0.5, 1.831 - i * 0.33, 0.378 + i * 0.5>).geometry for i in range(6)])
    right = transform_geometry(geometry=left.geometry, scale=<-1, 1, 1>)
    joined = join_geometry(items=[courses.geometry, left.geometry, right.geometry])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end

def campanileRoof() -> GEOMETRY_BUNDLE:
    trimCoat = trimFinish()
    # A solid hip closes the tower without trapping a second shell under the tiles.
    pyramid = cone(segments=4, radius=4.384062, height=2.046)
    panel = transform_geometry(geometry=pyramid.mesh, rotation=<0, 0.78539816, 0>, translation=<0, 1.023, 0>)
    lining = set_material(geometry=panel.geometry, material=tileFinish().material)
    joined = join_geometry(items=[
        lining.geometry,
        set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.104, 0>, scale=<6.56, 0.21, 6.56>).geometry).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0>).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 1.5708, 0>).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 3.14159, 0>).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 4.71239, 0>).geometry,
        label_geometry(geometry=set_material(material=inkFinish().material, geometry=transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0, 2.39, 0>, scale=<0.053, 0.731, 0.053>).geometry).geometry, labels="fitting").geometry,
        label_geometry(geometry=set_material(material=trimCoat.material, geometry=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 2.74, 0>, scale=<0.09, 0.149, 0.09>).geometry).geometry, labels="fitting").geometry,
    ])
    return(geometry=joined.geometry)
end

def vaultCap() -> GEOMETRY_BUNDLE:
    sandCoat = sandFinish()
    joined = join_geometry(items=[
        set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, 0>, scale=<3.4, 0.124, 3.57>).geometry).geometry,
        set_material(material=sandCoat.material, geometry=transform_geometry(geometry=bevel(geometry=cube().mesh, width=0.31, segments=6).geometry, translation=<0, -0.095, 0>, scale=<2.98, 1.67, 3.14>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def vault() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        set_material(material=wallFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.336, 2.54, 3.53>).geometry).geometry,
        vaultCap().geometry,
    ])
    return(geometry=joined.geometry)
end

def endVault() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        set_material(material=wallFinish().material, geometry=archReveal(wall=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.336, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry, center=<0, -1.205, 1.77>, size=<0.74, 0.67, 1>).geometry).geometry,
        vaultCap().geometry,
        transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>).geometry,
        transform_geometry(geometry=lunette().geometry, translation=<0, -1.205, 1.77>, scale=<0.74, 0.67, 1>).geometry,
    ])
    return(geometry=joined.geometry)
end

def sideVault() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>).geometry,
        set_material(material=wallFinish().material, geometry=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.336, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry).geometry,
        vaultCap().geometry,
    ])
    return(geometry=joined.geometry)
end

# Staggered round scales overlap along the slope, with the free edge above the next course.
def scaleTile() -> GEOMETRY_BUNDLE:
    blank = transform_geometry(geometry=cylinder(segments=24).mesh, scale=<0.283, 0.047, 0.185>)
    lip = bevel(geometry=blank.geometry, width=0.011, segments=2, angle=45)
    return(geometry=set_material(geometry=lip.geometry, material=tileFinish().material).geometry)
end

def course(row: GEOMETRY_BUNDLE, index: FLOAT) -> GEOMETRY_BUNDLE:
    t = (index + 0.5) / 16
    height = 0.25 + 2.45 * (1 - t) * (1 - t)
    tangent = float_math(operation=ATAN2, a=-4.9 * (1 - t), b=3.31)
    tiles = transform_geometry(geometry=row, translation=<3.31 * t, height + 0.081, 0>, rotation=<0, 0, tangent.result + 0.205>)
    return(geometry=tiles.geometry)
end

def slope() -> GEOMETRY_BUNDLE:
    tile = scaleTile()
    pitch = 0.356
    even = join_geometry(items=[transform_geometry(geometry=tile.geometry, translation=<0, 0, (i - 5) * pitch>).geometry for i in range(11)])
    odd = join_geometry(items=[transform_geometry(geometry=tile.geometry, translation=<0, 0, (i - 4.5) * pitch>).geometry for i in range(10)])
    upper = join_geometry(items=[course(row=even.geometry, index=2 * i).geometry for i in range(8)])
    lower = join_geometry(items=[course(row=odd.geometry, index=2 * i + 1).geometry for i in range(8)])
    return(geometry=join_geometry(items=[upper.geometry, lower.geometry]).geometry)
end

def rake() -> GEOMETRY_BUNDLE:
    path = curve_bezier(start=<0, 2.77, 0>, handle_start=<1.655, 0.32, 0>, end=<3.31, 0.32, 0>, mode=QUADRATIC, resolution=32)
    edge = curve_to_mesh(curve=path.curve, radius=0.107, resolution=12)
    return(geometry=set_material(geometry=edge.mesh, material=sandFinish().material).geometry)
end

def saddle() -> GEOMETRY_BUNDLE:
    left = curve_bezier(start=<-3.31, 0.25, 2.045>, handle_start=<-1.655, 0.25, 2.045>, end=<0, 2.7, 2.045>, mode=QUADRATIC, resolution=32)
    right = curve_bezier(start=<0, 2.7, 2.045>, handle_start=<1.655, 0.25, 2.045>, end=<3.31, 0.25, 2.045>, mode=QUADRATIC, resolution=32)
    arch = join_curves(curve_a=left.curve, curve_b=right.curve)
    base = curve_bezier(start=<3.31, 0, 2.045>, end=<-3.31, 0, 2.045>, resolution=1)
    profile = join_curves(curve_a=arch.curve, curve_b=base.curve, close=true)
    gable = solidify_mesh(geometry=fill_curve(curves=profile.curve).mesh, thickness=4.09)
    body = transform_geometry(geometry=gable.geometry, translation=<0, 0, -4.09>)
    opening = <-0.27, 0.897, 2.045>
    socket = reveal(wall=body.geometry, center=opening, size=<0.714, 1.123, 0.65>)
    wall = set_material(geometry=socket.geometry, material=wallFinish().material)
    frame = transform_geometry(geometry=casement().geometry, translation=opening, scale=<0.744, 0.774, 1>)
    cap = set_material(geometry=cylinder(segments=24).mesh, material=tileFinish().material)
    broad = transform_geometry(geometry=cap.geometry, translation=<0, 2.803, 0>, rotation=<1.57079633, 0, 0>, scale=<0.183, 4.24, 0.183>)
    collars = join_geometry(items=[transform_geometry(geometry=cap.geometry, translation=<0, 2.803, (i - 6) * 0.342>, rotation=<1.57079633, 0, 0>, scale=<0.226, 0.106, 0.226>).geometry for i in range(13)])
    edge = rake()
    half = join_geometry(items=[
        slope().geometry,
        transform_geometry(geometry=edge.geometry, translation=<0, 0, 2.053>).geometry,
        transform_geometry(geometry=edge.geometry, translation=<0, 0, -2.053>).geometry,
    ])
    tiles = join_geometry(items=[broad.geometry, collars.geometry, half.geometry, transform_geometry(geometry=half.geometry, rotation=<0, 3.14159265, 0>).geometry])
    loose = label_geometry(geometry=tiles.geometry, labels="fitting")
    roof = join_geometry(items=[wall.geometry, frame.geometry, loose.geometry])
    return(geometry=roof.geometry)
end
