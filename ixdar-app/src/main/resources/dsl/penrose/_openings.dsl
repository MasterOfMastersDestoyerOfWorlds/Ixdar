from _materials import sandFinish, trimFinish, wallFinish, nightFinish, shadeFinish

# A single closed spandrel from the spring line to the cornice.
def archHead() -> GEOMETRY_BUNDLE:
    left = curve_bezier(start=<-1.2, -2.17, 0.34>, handle_start=<-1.2, -1.50726, 0.34>, handle_end=<-0.66274, -0.97, 0.34>, end=<0, -0.97, 0.34>, resolution=20)
    right = curve_bezier(start=<0, -0.97, 0.34>, handle_start=<0.66274, -0.97, 0.34>, handle_end=<1.2, -1.50726, 0.34>, end=<1.2, -2.17, 0.34>, resolution=20)
    arch = join_curves(curve_a=left.curve, curve_b=right.curve)
    rim = curve_through_points(points="1.664,-2.17,0.34; 1.664,0,0.34; -1.664,0,0.34; -1.664,-2.17,0.34", resolution=1)
    outline = join_curves(curve_a=arch.curve, curve_b=rim.curve, close=true)
    stone = solidify_mesh(geometry=fill_curve(curves=outline.curve).mesh, thickness=0.68)
    wall = set_material(geometry=stone.geometry, material=wallFinish().material)
    cap = transform_geometry(geometry=cube().mesh, translation=<0, -0.12, 0>, scale=<3.39, 0.2, 0.79>)
    joined = join_geometry(items=[wall.geometry, set_material(geometry=cap.geometry, material=trimFinish().material).geometry])
    return(geometry=joined.geometry)
end

# window
# The cutter crosses the exterior plane. Its back sits behind the glass.
def reveal(wall: GEOMETRY_BUNDLE, center: VECTOR3, size: VECTOR3) -> GEOMETRY_BUNDLE:
    tool = transform_geometry(geometry=cube().mesh, translation=center, scale=size)
    socket = mesh_boolean(mesh_a=wall, mesh_b=tool.geometry, operation=DIFFERENCE)
    return(geometry=socket.geometry)
end

def window() -> GEOMETRY_BUNDLE:
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    joined = join_geometry(items=[
        set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, -0.245>, scale=<0.94, 1.45, 0.036>).geometry).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<-0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry,
        set_material(material=trimFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.727, -0.061>, scale=<1.055, 0.112, 0.374>).geometry).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.673, -0.171>, scale=<0.942, 0.092, 0.12>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0, -0.201>, scale=<0.07, 1.34, 0.052>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0, -0.24, -0.201>, scale=<0.763, 0.061, 0.052>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.205, -0.201>, scale=<0.763, 0.061, 0.052>).geometry,
    ])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end

def sash() -> GEOMETRY_BUNDLE:
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0, -0.201>, scale=<0.763, 0.078, 0.052>).geometry,
        set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, -0.245>, scale=<0.94, 1.45, 0.036>).geometry).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<-0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.673, -0.171>, scale=<0.942, 0.092, 0.12>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0, -0.201>, scale=<0.07, 1.34, 0.052>).geometry,
    ])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end

def casement() -> GEOMETRY_BUNDLE:
    ledge = transform_geometry(geometry=cube().mesh, translation=<0, -0.727, -0.061>, scale=<1.055, 0.112, 0.374>)
    sill = set_material(geometry=ledge.geometry, material=trimFinish().material)
    joined = join_geometry(items=[sash().geometry, sill.geometry])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end

def slit() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, -0.223>, scale=<1.09, 0.354, 0.037>).geometry).geometry,
        set_material(material=trimFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.203, -0.052>, scale=<1.175, 0.083, 0.332>).geometry).geometry,
    ])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end

# Flat-bottomed elliptical socket matched to the grille and recessed glazing.
def archReveal(wall: GEOMETRY_BUNDLE, center: VECTOR3, size: VECTOR3, turn: VECTOR3 = <0, 0, 0>) -> GEOMETRY_BUNDLE:
    drum = transform_geometry(geometry=cylinder(segments=32).mesh, translation=<0, -0.01, 0>, rotation=<1.570796, 0, 0>, scale=<0.816, 0.72, 0.698>)
    upper = transform_geometry(geometry=cube().mesh, translation=<0, 0.5, 0>, scale=<2, 1, 1>)
    arch = mesh_boolean(mesh_a=drum.geometry, mesh_b=upper.geometry, operation=INTERSECT)
    tool = transform_geometry(geometry=arch.geometry, translation=center, scale=size, rotation=turn)
    recess = mesh_boolean(mesh_a=wall, mesh_b=tool.geometry, operation=DIFFERENCE)
    return(geometry=recess.geometry)
end

def grilleBar(stock: GEOMETRY_BUNDLE, x: FLOAT) -> GEOMETRY_BUNDLE:
    t = x / 0.816
    arc = float_math(operation=SQRT, a=1 - t * t)
    height = arc.result * 0.698
    bar = transform_geometry(geometry=stock, translation=<x, height / 2, -0.151>, scale=<0.036, height, 0.038>)
    return(geometry=bar.geometry)
end

# Each diagonal runs between two upright bars or from sill to arch.
def lattice(stock: GEOMETRY_BUNDLE, x: FLOAT) -> GEOMETRY_BUNDLE:
    t = x / 0.816
    arc = float_math(operation=SQRT, a=1 - t * t)
    height = arc.result * 0.698
    lean = float_math(operation=ATAN2, a=0.199, b=height)
    span = vector_math(operation=ADD, a=<0.199, height, 0>)
    pair = join_geometry(items=[
        transform_geometry(geometry=stock, translation=<x, height / 2, -0.178>, rotation=<0, 0, (2 * i - 1) * lean.result>, scale=<0.018, span.result, 0.032>).geometry for i in range(2)
    ])
    return(geometry=pair.geometry)
end

def lunette() -> GEOMETRY_BUNDLE:
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    bars = join_geometry(items=[
        grilleBar(stock=shadeBlock.geometry, x=(i - 3) * 0.199).geometry for i in range(7)
    ])
    diamonds = join_geometry(items=[lattice(stock=shadeBlock.geometry, x=(i - 2.5) * 0.199).geometry for i in range(6)])
    joined = join_geometry(items=[
        diamonds.geometry,
        set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0.319, -0.226>, scale=<1.635, 0.753, 0.046>).geometry).geometry,
        set_material(material=sandFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.021, -0.049>, scale=<1.76, 0.082, 0.354>).geometry).geometry,
        bars.geometry,
    ])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end

def archedDoor() -> GEOMETRY_BUNDLE:
    nightCoat = nightFinish()
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    inside = curve_through_points(points="-0.582,1.756,0.104; -0.412,2.168,0.104; 0,2.338,0.104; 0.412,2.168,0.104; 0.582,1.756,0.104", resolution=8)
    outside = curve_through_points(points="0.706,1.756,0.104; 0.5,2.256,0.104; 0,2.462,0.104; -0.5,2.256,0.104; -0.706,1.756,0.104", resolution=8)
    outline = join_curves(curve_a=inside.curve, curve_b=outside.curve, close=true)
    band = solidify_mesh(geometry=fill_curve(curves=outline.curve).mesh, thickness=0.18)
    crown = set_material(geometry=band.geometry, material=trimFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=trimBlock.geometry, translation=<-0.644, 0.878, 0.014>, scale=<0.125, 1.756, 0.18>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0.644, 0.878, 0.014>, scale=<0.125, 1.756, 0.18>).geometry,
        crown.geometry,
        set_material(material=nightCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0.872, 0>, scale=<1.184, 1.744, 0.083>).geometry).geometry,
        set_material(material=nightCoat.material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 1.74, 0>, rotation=<1.5708, 0, 0>, scale=<0.595, 0.086, 0.595>).geometry).geometry,
    ])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end

def portal() -> GEOMETRY_BUNDLE:
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=trimBlock.geometry, translation=<0, 0.04, 0.05>, scale=<1.36, 0.09, 0.36>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<-0.56, 1.12, 0.01>, scale=<0.094, 2.22, 0.19>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0.56, 1.12, 0.01>, scale=<0.094, 2.22, 0.19>).geometry,
        set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 1.11, 0>, scale=<1.05, 2.22, 0.082>).geometry).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0, 2.27, 0>, scale=<1.35, 0.14, 0.26>).geometry,
    ])
    return(geometry=label_geometry(geometry=joined.geometry, labels="fitting").geometry)
end
