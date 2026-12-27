from _materials import paint_sand, paint_trim, paint_wall, paint_night, paint_shade

# bay
def archHead() -> GEOMETRY_BUNDLE:
    part0 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.42217, -2.02052, 0>, rotation=<0, 0, 0.10472>, scale=<0.47, 0.34, 0.66>).geometry)
    part1 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.36001, -1.72811, 0>, rotation=<0, 0, 0.31416>, scale=<0.47, 0.34, 0.66>).geometry)
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.23842, -1.455, 0>, rotation=<0, 0, 0.5236>, scale=<0.47, 0.34, 0.66>).geometry)
    part3 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.0627, -1.21314, 0>, rotation=<0, 0, 0.73304>, scale=<0.47, 0.34, 0.66>).geometry)
    part4 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.84053, -1.01311, 0>, rotation=<0, 0, 0.94248>, scale=<0.47, 0.34, 0.66>).geometry)
    part5 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.58163, -0.86363, 0>, rotation=<0, 0, 1.15192>, scale=<0.47, 0.34, 0.66>).geometry)
    part6 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.29731, -0.77125, 0>, rotation=<0, 0, 1.36136>, scale=<0.47, 0.34, 0.66>).geometry)
    part7 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.74, 0>, rotation=<0, 0, 1.5708>, scale=<0.47, 0.34, 0.66>).geometry)
    part8 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.29731, -0.77125, 0>, rotation=<0, 0, 1.78024>, scale=<0.47, 0.34, 0.66>).geometry)
    part9 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.58163, -0.86363, 0>, rotation=<0, 0, 1.98968>, scale=<0.47, 0.34, 0.66>).geometry)
    part10 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.84053, -1.01311, 0>, rotation=<0, 0, 2.19911>, scale=<0.47, 0.34, 0.66>).geometry)
    part11 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.0627, -1.21314, 0>, rotation=<0, 0, 2.40855>, scale=<0.47, 0.34, 0.66>).geometry)
    part12 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.23842, -1.455, 0>, rotation=<0, 0, 2.61799>, scale=<0.47, 0.34, 0.66>).geometry)
    part13 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.36001, -1.72811, 0>, rotation=<0, 0, 2.82743>, scale=<0.47, 0.34, 0.66>).geometry)
    part14 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.42217, -2.02052, 0>, rotation=<0, 0, 3.03687>, scale=<0.47, 0.34, 0.66>).geometry)
    part15 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.446, 0>, scale=<3.32, 0.896, 0.65>).geometry)
    part16 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -1.31, 0>, scale=<0.42, 1.63, 0.61>).geometry)
    part17 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -1.31, 0>, scale=<0.42, 1.63, 0.61>).geometry)
    part18 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.12, 0>, scale=<3.39, 0.2, 0.79>).geometry)
    joined = join_geometry(items=[
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part0.geometry, part1.geometry,
        part2.geometry, part3.geometry, part4.geometry, part5.geometry,
    ])
    return(geometry=joined.geometry)
end

# window
# The cutter crosses the exterior plane. Its back sits behind the glass.
def reveal(wall: GEOMETRY_BUNDLE, center: VECTOR3, size: VECTOR3) -> GEOMETRY_BUNDLE:
    tool = transform_geometry(geometry=cube(size=1).mesh, translation=center, scale=size)
    socket = mesh_boolean(mesh_a=wall, mesh_b=tool.geometry, operation=DIFFERENCE)
    return(geometry=socket.geometry)
end

def window() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.245>, scale=<0.94, 1.45, 0.036>).geometry)
    part1 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry)
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry)
    part3 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.727, -0.061>, scale=<1.055, 0.112, 0.374>).geometry)
    part4 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.673, -0.171>, scale=<0.942, 0.092, 0.12>).geometry)
    part5 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.151>, scale=<0.07, 1.34, 0.12>).geometry)
    part6 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.24, -0.153>, scale=<0.8, 0.061, 0.118>).geometry)
    part7 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.205, -0.153>, scale=<0.8, 0.061, 0.118>).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry,
    ])
    return(geometry=joined.geometry)
end

def casement() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.245>, scale=<0.94, 1.45, 0.036>).geometry)
    part1 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry)
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.426, 0, -0.176>, scale=<0.089, 1.416, 0.114>).geometry)
    part3 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.727, -0.061>, scale=<1.055, 0.112, 0.374>).geometry)
    part4 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.673, -0.171>, scale=<0.942, 0.092, 0.12>).geometry)
    part5 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.151>, scale=<0.07, 1.34, 0.12>).geometry)
    part6 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.153>, scale=<0.8, 0.078, 0.118>).geometry)
    joined = join_geometry(items=[
        part6.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry,
    ])
    return(geometry=joined.geometry)
end

def slit() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.223>, scale=<1.09, 0.354, 0.037>).geometry)
    part1 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.203, -0.052>, scale=<1.175, 0.083, 0.332>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

# Flat-bottomed elliptical socket matched to the grille and recessed glazing.
def archReveal(wall: GEOMETRY_BUNDLE, center: VECTOR3, size: VECTOR3, turn: VECTOR3 = <0, 0, 0>) -> GEOMETRY_BUNDLE:
    drum = transform_geometry(geometry=cylinder(segments=32).mesh, translation=<0, -0.01, 0>, rotation=<1.570796, 0, 0>, scale=<0.816, 0.72, 0.698>)
    upper = transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.5, 0>, scale=<2, 1, 1>)
    arch = mesh_boolean(mesh_a=drum.geometry, mesh_b=upper.geometry, operation=INTERSECT)
    tool = transform_geometry(geometry=arch.geometry, translation=center, scale=size, rotation=turn)
    recess = mesh_boolean(mesh_a=wall, mesh_b=tool.geometry, operation=DIFFERENCE)
    return(geometry=recess.geometry)
end

def lunette() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.319, -0.226>, scale=<1.635, 0.753, 0.046>).geometry)
    part1 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.021, -0.049>, scale=<1.76, 0.082, 0.354>).geometry)
    part2 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.597, 0.22314, -0.151>, scale=<0.036, 0.44627, 0.038>).geometry)
    part3 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.398, 0.28681, -0.151>, scale=<0.036, 0.57363, 0.038>).geometry)
    part4 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.199, 0.31898, -0.151>, scale=<0.036, 0.63795, 0.038>).geometry)
    part5 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.329, -0.151>, scale=<0.036, 0.658, 0.038>).geometry)
    part6 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.199, 0.31898, -0.151>, scale=<0.036, 0.63795, 0.038>).geometry)
    part7 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.398, 0.28681, -0.151>, scale=<0.036, 0.57363, 0.038>).geometry)
    part8 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.597, 0.22314, -0.151>, scale=<0.036, 0.44627, 0.038>).geometry)
    part9 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.531, 0.252, -0.151>, rotation=<0, 0, -0.581>, scale=<0.018, 0.152, 0.022>).geometry)
    part10 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.531, 0.252, -0.151>, rotation=<0, 0, 0.581>, scale=<0.018, 0.152, 0.022>).geometry)
    part11 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.354, 0.252, -0.151>, rotation=<0, 0, -0.581>, scale=<0.018, 0.412, 0.022>).geometry)
    part12 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.354, 0.252, -0.151>, rotation=<0, 0, 0.581>, scale=<0.018, 0.412, 0.022>).geometry)
    part13 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.177, 0.252, -0.151>, rotation=<0, 0, -0.581>, scale=<0.018, 0.568, 0.022>).geometry)
    part14 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.177, 0.252, -0.151>, rotation=<0, 0, 0.581>, scale=<0.018, 0.568, 0.022>).geometry)
    part15 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.252, -0.151>, rotation=<0, 0, -0.581>, scale=<0.018, 0.62, 0.022>).geometry)
    part16 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.252, -0.151>, rotation=<0, 0, 0.581>, scale=<0.018, 0.62, 0.022>).geometry)
    part17 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.177, 0.252, -0.151>, rotation=<0, 0, -0.581>, scale=<0.018, 0.568, 0.022>).geometry)
    part18 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.177, 0.252, -0.151>, rotation=<0, 0, 0.581>, scale=<0.018, 0.568, 0.022>).geometry)
    part19 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.354, 0.252, -0.151>, rotation=<0, 0, -0.581>, scale=<0.018, 0.412, 0.022>).geometry)
    part20 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.354, 0.252, -0.151>, rotation=<0, 0, 0.581>, scale=<0.018, 0.412, 0.022>).geometry)
    part21 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.531, 0.252, -0.151>, rotation=<0, 0, -0.581>, scale=<0.018, 0.152, 0.022>).geometry)
    part22 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.531, 0.252, -0.151>, rotation=<0, 0, 0.581>, scale=<0.018, 0.152, 0.022>).geometry)
    joined = join_geometry(items=[
        part14.geometry, part15.geometry, part16.geometry, part17.geometry, part18.geometry,
        part19.geometry, part20.geometry, part21.geometry, part22.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry, part4.geometry, part5.geometry,
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry,
    ])
    return(geometry=joined.geometry)
end

def archedDoor() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.872, 0>, scale=<1.184, 1.744, 0.083>).geometry)
    part1 = paint_night(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 1.74, 0>, rotation=<1.5708, 0, 0>, scale=<0.595, 0.086, 0.595>).geometry)
    part2 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.644, 0.878, 0.014>, scale=<0.125, 1.756, 0.18>).geometry)
    part3 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.644, 0.878, 0.014>, scale=<0.125, 1.756, 0.18>).geometry)
    part4 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.6393, 1.82263, 0.014>, rotation=<0, 0, 0.12083>, scale=<0.131, 0.17, 0.18>).geometry)
    part5 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.60215, 1.97337, 0.014>, rotation=<0, 0, 0.36249>, scale=<0.131, 0.17, 0.18>).geometry)
    part6 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.53, 2.11083, 0.014>, rotation=<0, 0, 0.60415>, scale=<0.131, 0.17, 0.18>).geometry)
    part7 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.42705, 2.22704, 0.014>, rotation=<0, 0, 0.84581>, scale=<0.131, 0.17, 0.18>).geometry)
    part8 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.29928, 2.31523, 0.014>, rotation=<0, 0, 1.08747>, scale=<0.131, 0.17, 0.18>).geometry)
    part9 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.15412, 2.37029, 0.014>, rotation=<0, 0, 1.32914>, scale=<0.131, 0.17, 0.18>).geometry)
    part10 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 2.389, 0.014>, rotation=<0, 0, 1.5708>, scale=<0.131, 0.17, 0.18>).geometry)
    part11 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.15412, 2.37029, 0.014>, rotation=<0, 0, 1.81246>, scale=<0.131, 0.17, 0.18>).geometry)
    part12 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.29928, 2.31523, 0.014>, rotation=<0, 0, 2.05412>, scale=<0.131, 0.17, 0.18>).geometry)
    part13 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.42705, 2.22704, 0.014>, rotation=<0, 0, 2.29578>, scale=<0.131, 0.17, 0.18>).geometry)
    part14 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.53, 2.11083, 0.014>, rotation=<0, 0, 2.53744>, scale=<0.131, 0.17, 0.18>).geometry)
    part15 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.60215, 1.97337, 0.014>, rotation=<0, 0, 2.7791>, scale=<0.131, 0.17, 0.18>).geometry)
    part16 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.6393, 1.82263, 0.014>, rotation=<0, 0, 3.02076>, scale=<0.131, 0.17, 0.18>).geometry)
    joined = join_geometry(items=[
        part2.geometry, part3.geometry, part4.geometry, part5.geometry, part6.geometry,
        part7.geometry, part8.geometry, part9.geometry, part10.geometry, part11.geometry,
        part12.geometry, part13.geometry, part14.geometry, part15.geometry, part16.geometry,
        part0.geometry, part1.geometry,
    ])
    return(geometry=joined.geometry)
end

def portal() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 1.11, 0>, scale=<1.05, 2.22, 0.082>).geometry)
    part1 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 2.27, 0>, scale=<1.35, 0.14, 0.26>).geometry)
    part2 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.04, 0.05>, scale=<1.36, 0.09, 0.36>).geometry)
    part3 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.56, 1.12, 0.01>, scale=<0.094, 2.22, 0.19>).geometry)
    part4 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.56, 1.12, 0.01>, scale=<0.094, 2.22, 0.19>).geometry)
    joined = join_geometry(items=[
        part2.geometry, part3.geometry, part4.geometry, part0.geometry, part1.geometry,
    ])
    return(geometry=joined.geometry)
end
