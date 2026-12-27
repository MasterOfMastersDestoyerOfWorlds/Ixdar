# Single-view reconstruction. Use the Paper palette.
# Perspective orbit 1.04, 0.72, distance 49, FOV 59.233634 degrees.
# Target (1.868071, -4.119137, 1.5).

def paint_oak(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="oak", base_color=<0.055,0.055,0.055>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_honey(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="honey", base_color=<0.115,0.115,0.115>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_gold(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="gold", base_color=<0.77,0.77,0.77>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_straw(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="straw", base_color=<0.298,0.298,0.298>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_iron(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="iron", base_color=<0.3,0.3,0.3>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_foam(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="foam", base_color=<0.98,0.98,0.98>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_surf(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="surf", base_color=<0.79,0.79,0.79>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_ink(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="ink", base_color=<0.004,0.004,0.004>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_peach(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="peach", base_color=<0.74,0.74,0.74>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_red(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="red", base_color=<0.1,0.1,0.1>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_blue(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="blue", base_color=<0.036,0.036,0.036>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_rose(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="rose", base_color=<0.42,0.42,0.42>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_wall(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="wall", base_color=<0.455,0.455,0.455>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_shade(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="shade", base_color=<0.19,0.19,0.19>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_trim(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="trim", base_color=<0.695,0.695,0.695>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_slate(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="slate", base_color=<0.045,0.045,0.045>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_tile(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="tile", base_color=<0.34,0.34,0.34>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_night(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="night", base_color=<0.012,0.012,0.012>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

def paint_sand(shape: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    coat = set_material(geometry=shape, name="sand", base_color=<0.65,0.65,0.65>, glsl="penrose_ink.glsl")
    return(geometry=coat.geometry)
end

# pail
def pail() -> GEOMETRY_BUNDLE:
    part0 = paint_honey(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 0, 0>, scale=<0.29, 0.62, 0.29>).geometry)
    part1 = paint_honey(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, 0.278>, rotation=<0, 0, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part2 = paint_oak(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.139, 0, 0.24076>, rotation=<0, 0.5236, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part3 = paint_honey(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.24076, 0, 0.139>, rotation=<0, 1.0472, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part4 = paint_oak(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.278, 0, 0>, rotation=<0, 1.5708, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part5 = paint_honey(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.24076, 0, -0.139>, rotation=<0, 2.0944, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part6 = paint_oak(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.139, 0, -0.24076>, rotation=<0, 2.61799, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part7 = paint_honey(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.278>, rotation=<0, 3.14159, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part8 = paint_oak(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.139, 0, -0.24076>, rotation=<0, 3.66519, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part9 = paint_honey(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.24076, 0, -0.139>, rotation=<0, 4.18879, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part10 = paint_oak(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.278, 0, 0>, rotation=<0, 4.71239, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part11 = paint_honey(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.24076, 0, 0.139>, rotation=<0, 5.23599, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part12 = paint_oak(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.139, 0, 0.24076>, rotation=<0, 5.75959, 0>, scale=<0.143, 0.61, 0.034>).geometry)
    part13 = paint_iron(shape=transform_geometry(geometry=torus(major_radius=0.3, minor_radius=0.033, major_segments=16, minor_segments=6).mesh, translation=<0, -0.24, 0>).geometry)
    part14 = paint_iron(shape=transform_geometry(geometry=torus(major_radius=0.3, minor_radius=0.033, major_segments=16, minor_segments=6).mesh, translation=<0, 0.2, 0>).geometry)
    part15 = paint_iron(shape=transform_geometry(geometry=torus(major_radius=0.3, minor_radius=0.033, major_segments=16, minor_segments=6).mesh, translation=<0, 0.31, 0>).geometry)
    part16 = paint_surf(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 0.314, 0>, scale=<0.28, 0.018, 0.28>).geometry)
    part17 = paint_iron(shape=transform_geometry(geometry=torus(major_radius=0.36, minor_radius=0.024, major_segments=16, minor_segments=6).mesh, translation=<0, 0.22, 0>, rotation=<1.5708, 0, 0>).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry, part8.geometry, part9.geometry,
        part10.geometry, part11.geometry, part12.geometry, part13.geometry, part14.geometry,
        part15.geometry, part16.geometry, part17.geometry,
    ])
    return(geometry=joined.geometry)
end

# brush
def brush() -> GEOMETRY_BUNDLE:
    part0 = paint_gold(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0, 0.44, 0>, scale=<0.45, 0.88, 0.37>).geometry)
    part1 = paint_gold(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0, 0.34, 0.24>, rotation=<-0.38, 0, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part2 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.11715, 0.34, 0.21623>, rotation=<-0.38, 0.4488, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part3 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.21109, 0.34, 0.14964>, rotation=<-0.38, 0.8976, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part4 = paint_gold(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.26323, 0.34, 0.05341>, rotation=<-0.38, 1.3464, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part5 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.26323, 0.34, -0.05341>, rotation=<-0.38, 1.7952, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part6 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.21109, 0.34, -0.14964>, rotation=<-0.38, 2.24399, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part7 = paint_gold(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.11715, 0.34, -0.21623>, rotation=<-0.38, 2.69279, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part8 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0, 0.34, -0.24>, rotation=<-0.38, 3.14159, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part9 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<-0.11715, 0.34, -0.21623>, rotation=<-0.38, 3.59039, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part10 = paint_gold(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<-0.21109, 0.34, -0.14964>, rotation=<-0.38, 4.03919, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part11 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<-0.26323, 0.34, -0.05341>, rotation=<-0.38, 4.48799, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part12 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<-0.26323, 0.34, 0.05341>, rotation=<-0.38, 4.93679, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part13 = paint_gold(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<-0.21109, 0.34, 0.14964>, rotation=<-0.38, 5.38559, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part14 = paint_straw(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<-0.11715, 0.34, 0.21623>, rotation=<-0.38, 5.83439, 0>, scale=<0.116, 0.68, 0.112>).geometry)
    part15 = paint_oak(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 1.52, 0>, rotation=<0, 0, -0.09>, scale=<0.081, 1.94, 0.081>).geometry)
    part16 = paint_honey(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.087, 2.46, 0>, scale=<0.082, 0.12, 0.083>).geometry)
    part17 = paint_red(shape=transform_geometry(geometry=torus(major_radius=0.19, minor_radius=0.041, major_segments=16, minor_segments=6).mesh, translation=<0, 0.55, 0>).geometry)
    part18 = paint_red(shape=transform_geometry(geometry=torus(major_radius=0.15480000000000002, minor_radius=0.041, major_segments=16, minor_segments=6).mesh, translation=<0, 0.63, 0>).geometry)
    part19 = paint_red(shape=transform_geometry(geometry=torus(major_radius=0.11960000000000004, minor_radius=0.041, major_segments=16, minor_segments=6).mesh, translation=<0, 0.71, 0>).geometry)
    part20 = paint_oak(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.18, 1.68, -0.11>, rotation=<0, 0, -0.84>, scale=<0.075, 0.34, 0.083>).geometry)
    part21 = paint_honey(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.53, 1.92, -0.22>, rotation=<0, 0, 0.21>, scale=<0.29, 0.068, 0.07>).geometry)
    part22 = paint_oak(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.77, 1.98, -0.22>, scale=<0.093, 0.12, 0.094>).geometry)
    part23 = paint_oak(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.18, 1.68, 0.11>, rotation=<0, 0, -0.84>, scale=<0.075, 0.34, 0.083>).geometry)
    part24 = paint_honey(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.53, 1.92, 0.22>, rotation=<0, 0, 0.21>, scale=<0.29, 0.068, 0.07>).geometry)
    part25 = paint_oak(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.77, 1.98, 0.22>, scale=<0.093, 0.12, 0.094>).geometry)
    part26 = transform_geometry(geometry=pail().geometry, translation=<0.88, 1.76, 0>, rotation=<0, 0, -2.05>)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry, part8.geometry, part9.geometry,
        part10.geometry, part11.geometry, part12.geometry, part13.geometry, part14.geometry,
        part15.geometry, part16.geometry, part17.geometry, part18.geometry, part19.geometry,
        part20.geometry, part21.geometry, part22.geometry, part23.geometry, part24.geometry,
        part25.geometry, part26.geometry,
    ])
    return(geometry=joined.geometry)
end

# apprentice
def apprentice() -> GEOMETRY_BUNDLE:
    part0 = paint_honey(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.354, 0.15, 0.16>, rotation=<0, 0, -0.1>, scale=<0.335, 0.16, 0.48>).geometry)
    part1 = paint_ink(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.512, 1.99, -0.09>, scale=<0.337, 0.342, 0.15>).geometry)
    part2 = paint_honey(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.354, 0.15, 0.16>, rotation=<0, 0, 0.1>, scale=<0.335, 0.16, 0.48>).geometry)
    part3 = paint_ink(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.512, 1.99, -0.09>, scale=<0.337, 0.342, 0.15>).geometry)
    part4 = paint_red(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0, 0.78, 0>, scale=<0.745, 1.48, 0.55>).geometry)
    part5 = paint_red(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 0.958, 0>, scale=<0.432, 0.412, 0.337>).geometry)
    part6 = paint_gold(shape=transform_geometry(geometry=torus(major_radius=0.376, minor_radius=0.044, major_segments=16, minor_segments=6).mesh, translation=<0, 0.795, 0>).geometry)
    part7 = paint_ink(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 1.57, 0>, scale=<0.556, 0.546, 0.49>).geometry)
    part8 = paint_peach(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.155, 1.61, 0.394>, rotation=<0, 0, 0.2>, scale=<0.238, 0.334, 0.14>).geometry)
    part9 = paint_peach(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.258, 1.42, 0.385>, scale=<0.219, 0.174, 0.134>).geometry)
    part10 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.112, 1.648, 0.522>, rotation=<0, 0, 0.1>, scale=<0.103, 0.193, 0.061>).geometry)
    part11 = paint_ink(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.107, 1.609, 0.58>, scale=<0.052, 0.1, 0.033>).geometry)
    part12 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.107, 1.659, 0.611>, scale=<0.017, 0.023, 0.009>).geometry)
    part13 = paint_red(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.474, 0.900, 0>, rotation=<0, 0, 0.98>, scale=<0.234, 0.411, 0.27>).geometry)
    part14 = paint_red(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.704, 0.752, 0>, rotation=<0, 0, 0.99>, scale=<0.276, 0.154, 0.314>).geometry)
    part15 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.835, 0.585, 0.02>, rotation=<0, 0, 0.36>, scale=<0.18, 0.208, 0.114>).geometry)
    part16 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.754, 0.410, 0.024>, rotation=<0, 0, -0.256>, scale=<0.055, 0.148, 0.064>).geometry)
    part17 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.859, 0.449, 0.024>, rotation=<0, 0, 0.064>, scale=<0.055, 0.148, 0.064>).geometry)
    part18 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.964, 0.488, 0.024>, rotation=<0, 0, 0.384>, scale=<0.055, 0.148, 0.064>).geometry)
    part19 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.695, 0.578, 0.113>, rotation=<0, 0, -0.61>, scale=<0.069, 0.139, 0.061>).geometry)
    part20 = paint_peach(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.155, 1.61, 0.394>, rotation=<0, 0, -0.2>, scale=<0.238, 0.334, 0.14>).geometry)
    part21 = paint_peach(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.258, 1.42, 0.385>, scale=<0.219, 0.174, 0.134>).geometry)
    part22 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.112, 1.648, 0.522>, rotation=<0, 0, -0.1>, scale=<0.103, 0.193, 0.061>).geometry)
    part23 = paint_ink(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.107, 1.609, 0.58>, scale=<0.052, 0.1, 0.033>).geometry)
    part24 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.107, 1.659, 0.611>, scale=<0.017, 0.023, 0.009>).geometry)
    part25 = paint_red(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.474, 0.900, 0>, rotation=<0, 0, -0.98>, scale=<0.234, 0.411, 0.27>).geometry)
    part26 = paint_red(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.704, 0.752, 0>, rotation=<0, 0, -0.99>, scale=<0.276, 0.154, 0.314>).geometry)
    part27 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.835, 0.585, 0.02>, rotation=<0, 0, -0.36>, scale=<0.18, 0.208, 0.114>).geometry)
    part28 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.754, 0.410, 0.024>, rotation=<0, 0, 0.256>, scale=<0.055, 0.148, 0.064>).geometry)
    part29 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.859, 0.449, 0.024>, rotation=<0, 0, -0.064>, scale=<0.055, 0.148, 0.064>).geometry)
    part30 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.964, 0.488, 0.024>, rotation=<0, 0, -0.384>, scale=<0.055, 0.148, 0.064>).geometry)
    part31 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.695, 0.578, 0.113>, rotation=<0, 0, 0.61>, scale=<0.069, 0.139, 0.061>).geometry)
    part32 = paint_ink(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 1.287, 0.472>, scale=<0.165, 0.152, 0.066>).geometry)
    part33 = paint_rose(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 1.217, 0.519>, scale=<0.104, 0.055, 0.038>).geometry)
    part34 = paint_peach(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 1.436, 0.544>, scale=<0.292, 0.13, 0.206>).geometry)
    part35 = paint_ink(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 1.506, 0.727>, scale=<0.14, 0.095, 0.099>).geometry)
    part36 = paint_foam(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.04, 1.549, 0.81>, scale=<0.036, 0.017, 0.013>).geometry)
    part37 = paint_blue(shape=transform_geometry(geometry=torus(major_radius=0.437, minor_radius=0.082, major_segments=16, minor_segments=6).mesh, translation=<0, 2.003, 0>, rotation=<0, 0, -0.132>).geometry)
    part38 = paint_blue(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.109, 2.46, 0>, rotation=<0, 0, -0.237>, scale=<0.446, 1.02, 0.437>).geometry)
    part39 = paint_blue(shape=transform_geometry(geometry=cone(segments=16).mesh, translation=<0.376, 2.904, 0>, rotation=<0, 0, -1.12>, scale=<0.148, 0.556, 0.155>).geometry)
    part40 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.09405, 2.37647, 0.31092>, scale=<0.037, 0.039, 0.032>).geometry)
    part41 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.03094, 2.40407, 0.30036>, scale=<0.037, 0.039, 0.032>).geometry)
    part42 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.03673, 2.39285, 0.30465>, scale=<0.037, 0.039, 0.032>).geometry)
    part43 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.08829, 2.34624, 0.32249>, scale=<0.037, 0.039, 0.032>).geometry)
    part44 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.10799, 2.27848, 0.34843>, scale=<0.037, 0.039, 0.032>).geometry)
    part45 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.08982, 2.21027, 0.37455>, scale=<0.037, 0.039, 0.032>).geometry)
    part46 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.03931, 2.16244, 0.39285>, scale=<0.037, 0.039, 0.032>).geometry)
    part47 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.02808, 2.14961, 0.39777>, scale=<0.037, 0.039, 0.032>).geometry)
    part48 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.09179, 2.17569, 0.38778>, scale=<0.037, 0.039, 0.032>).geometry)
    part49 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.272, 2.436, 0.185>, scale=<0.024, 0.091, 0.022>).geometry)
    part50 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.272, 2.436, 0.185>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>).geometry)
    part51 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.272, 2.436, 0.185>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>).geometry)
    part52 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.24, 2.16, 0.273>, scale=<0.024, 0.091, 0.022>).geometry)
    part53 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.24, 2.16, 0.273>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>).geometry)
    part54 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<-0.24, 2.16, 0.273>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>).geometry)
    part55 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.18, 2.72, 0.15>, scale=<0.024, 0.091, 0.022>).geometry)
    part56 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.18, 2.72, 0.15>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>).geometry)
    part57 = paint_gold(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0.18, 2.72, 0.15>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry, part8.geometry, part9.geometry,
        part10.geometry, part11.geometry, part12.geometry, part13.geometry, part14.geometry,
        part15.geometry, part16.geometry, part17.geometry, part18.geometry, part19.geometry,
        part20.geometry, part21.geometry, part22.geometry, part23.geometry, part24.geometry,
        part25.geometry, part26.geometry, part27.geometry, part28.geometry, part29.geometry,
        part30.geometry, part31.geometry, part32.geometry, part33.geometry, part34.geometry,
        part35.geometry, part36.geometry, part37.geometry, part38.geometry, part39.geometry,
        part40.geometry, part41.geometry, part42.geometry, part43.geometry, part44.geometry,
        part45.geometry, part46.geometry, part47.geometry, part48.geometry, part49.geometry,
        part50.geometry, part51.geometry, part52.geometry, part53.geometry, part54.geometry,
        part55.geometry, part56.geometry, part57.geometry,
    ])
    return(geometry=joined.geometry)
end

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

def roundColumn() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, -4.11, 0>, scale=<0.355, 3.38, 0.29>).geometry)
    part1 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -5.958, 0>, scale=<0.837, 0.487, 0.759>).geometry)
    part2 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -2.245, 0>, scale=<0.837, 0.222, 0.793>).geometry)
    part3 = paint_trim(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, -2.425, 0>, scale=<0.42, 0.167, 0.361>).geometry)
    part4 = paint_sand(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, -2.565, 0>, scale=<0.336, 0.124, 0.302>).geometry)
    part5 = paint_trim(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, -5.7, 0>, scale=<0.42, 0.167, 0.361>).geometry)
    part6 = paint_sand(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, -5.56, 0>, scale=<0.336, 0.124, 0.302>).geometry)
    part7 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -6.259, 0>, scale=<0.904, 0.226, 0.814>).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry,
    ])
    return(geometry=joined.geometry)
end

def bay() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -4.13, 0>, scale=<0.42, 4.14, 0.65>).geometry)
    part1 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -6.05, 0>, scale=<0.55, 0.16, 0.78>).geometry)
    part2 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -2.17, 0>, scale=<0.55, 0.16, 0.78>).geometry)
    part3 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -2.36, 0>, scale=<0.55, 0.16, 0.78>).geometry)
    part4 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -5.75, 0>, scale=<0.49, 0.62, 0.73>).geometry)
    part5 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -4.13, 0>, scale=<0.42, 4.14, 0.65>).geometry)
    part6 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -6.05, 0>, scale=<0.55, 0.16, 0.78>).geometry)
    part7 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -2.17, 0>, scale=<0.55, 0.16, 0.78>).geometry)
    part8 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -2.36, 0>, scale=<0.55, 0.16, 0.78>).geometry)
    part9 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -5.75, 0>, scale=<0.49, 0.62, 0.73>).geometry)
    part10 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -2.16, 0>, scale=<0.694, 0.166, 0.933>).geometry)
    part11 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -2.025, 0>, scale=<0.589, 0.118, 0.824>).geometry)
    part12 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -5.56, 0>, scale=<0.694, 0.166, 0.933>).geometry)
    part13 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.45, -5.425, 0>, scale=<0.589, 0.118, 0.824>).geometry)
    part14 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -2.16, 0>, scale=<0.694, 0.166, 0.933>).geometry)
    part15 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -2.025, 0>, scale=<0.589, 0.118, 0.824>).geometry)
    part16 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -5.56, 0>, scale=<0.694, 0.166, 0.933>).geometry)
    part17 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.45, -5.425, 0>, scale=<0.589, 0.118, 0.824>).geometry)
    part18 = archHead()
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

# The hips are four fans of tapered barrel tiles.

def pantile() -> GEOMETRY_BUNDLE:
    part0 = paint_tile(shape=curve_to_mesh(curve=curve_bezier(resolution=7, start=<0, 0.234, -0.355>, handle_start=<0, 0.14, -0.191>, handle_end=<0, -0.163, 0.18>, end=<0, -0.234, 0.355>).geometry, radius=0.137, resolution=8, radius_closure=float_curve(points="0,0.7, 0.74,0.88, 0.9,1.04, 1,1.16").closure).geometry)
    return(geometry=part0.geometry)
end

def hip() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 1.815, 0.25>)
    part1 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 1.815, 0.25>)
    part2 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 1.691, 0.25>, rotation=<0.583, 0, 0>, scale=<0.62, 0.17, 0.64>).geometry)
    part3 = transform_geometry(geometry=pantile().geometry, translation=<-0.625, 1.485, 0.75>)
    part4 = transform_geometry(geometry=pantile().geometry, translation=<-0.375, 1.485, 0.75>)
    part5 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 1.485, 0.75>)
    part6 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 1.485, 0.75>)
    part7 = transform_geometry(geometry=pantile().geometry, translation=<0.375, 1.485, 0.75>)
    part8 = transform_geometry(geometry=pantile().geometry, translation=<0.625, 1.485, 0.75>)
    part9 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 1.361, 0.75>, rotation=<0.583, 0, 0>, scale=<1.62, 0.17, 0.64>).geometry)
    part10 = transform_geometry(geometry=pantile().geometry, translation=<-1.125, 1.155, 1.25>)
    part11 = transform_geometry(geometry=pantile().geometry, translation=<-0.875, 1.155, 1.25>)
    part12 = transform_geometry(geometry=pantile().geometry, translation=<-0.625, 1.155, 1.25>)
    part13 = transform_geometry(geometry=pantile().geometry, translation=<-0.375, 1.155, 1.25>)
    part14 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 1.155, 1.25>)
    part15 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 1.155, 1.25>)
    part16 = transform_geometry(geometry=pantile().geometry, translation=<0.375, 1.155, 1.25>)
    part17 = transform_geometry(geometry=pantile().geometry, translation=<0.625, 1.155, 1.25>)
    part18 = transform_geometry(geometry=pantile().geometry, translation=<0.875, 1.155, 1.25>)
    part19 = transform_geometry(geometry=pantile().geometry, translation=<1.125, 1.155, 1.25>)
    part20 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 1.031, 1.25>, rotation=<0.583, 0, 0>, scale=<2.62, 0.17, 0.64>).geometry)
    part21 = transform_geometry(geometry=pantile().geometry, translation=<-1.625, 0.825, 1.75>)
    part22 = transform_geometry(geometry=pantile().geometry, translation=<-1.375, 0.825, 1.75>)
    part23 = transform_geometry(geometry=pantile().geometry, translation=<-1.125, 0.825, 1.75>)
    part24 = transform_geometry(geometry=pantile().geometry, translation=<-0.875, 0.825, 1.75>)
    part25 = transform_geometry(geometry=pantile().geometry, translation=<-0.625, 0.825, 1.75>)
    part26 = transform_geometry(geometry=pantile().geometry, translation=<-0.375, 0.825, 1.75>)
    part27 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 0.825, 1.75>)
    part28 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 0.825, 1.75>)
    part29 = transform_geometry(geometry=pantile().geometry, translation=<0.375, 0.825, 1.75>)
    part30 = transform_geometry(geometry=pantile().geometry, translation=<0.625, 0.825, 1.75>)
    part31 = transform_geometry(geometry=pantile().geometry, translation=<0.875, 0.825, 1.75>)
    part32 = transform_geometry(geometry=pantile().geometry, translation=<1.125, 0.825, 1.75>)
    part33 = transform_geometry(geometry=pantile().geometry, translation=<1.375, 0.825, 1.75>)
    part34 = transform_geometry(geometry=pantile().geometry, translation=<1.625, 0.825, 1.75>)
    part35 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.701, 1.75>, rotation=<0.583, 0, 0>, scale=<3.62, 0.17, 0.64>).geometry)
    part36 = transform_geometry(geometry=pantile().geometry, translation=<-2.125, 0.495, 2.25>)
    part37 = transform_geometry(geometry=pantile().geometry, translation=<-1.875, 0.495, 2.25>)
    part38 = transform_geometry(geometry=pantile().geometry, translation=<-1.625, 0.495, 2.25>)
    part39 = transform_geometry(geometry=pantile().geometry, translation=<-1.375, 0.495, 2.25>)
    part40 = transform_geometry(geometry=pantile().geometry, translation=<-1.125, 0.495, 2.25>)
    part41 = transform_geometry(geometry=pantile().geometry, translation=<-0.875, 0.495, 2.25>)
    part42 = transform_geometry(geometry=pantile().geometry, translation=<-0.625, 0.495, 2.25>)
    part43 = transform_geometry(geometry=pantile().geometry, translation=<-0.375, 0.495, 2.25>)
    part44 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 0.495, 2.25>)
    part45 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 0.495, 2.25>)
    part46 = transform_geometry(geometry=pantile().geometry, translation=<0.375, 0.495, 2.25>)
    part47 = transform_geometry(geometry=pantile().geometry, translation=<0.625, 0.495, 2.25>)
    part48 = transform_geometry(geometry=pantile().geometry, translation=<0.875, 0.495, 2.25>)
    part49 = transform_geometry(geometry=pantile().geometry, translation=<1.125, 0.495, 2.25>)
    part50 = transform_geometry(geometry=pantile().geometry, translation=<1.375, 0.495, 2.25>)
    part51 = transform_geometry(geometry=pantile().geometry, translation=<1.625, 0.495, 2.25>)
    part52 = transform_geometry(geometry=pantile().geometry, translation=<1.875, 0.495, 2.25>)
    part53 = transform_geometry(geometry=pantile().geometry, translation=<2.125, 0.495, 2.25>)
    part54 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.371, 2.25>, rotation=<0.583, 0, 0>, scale=<4.62, 0.17, 0.64>).geometry)
    part55 = transform_geometry(geometry=pantile().geometry, translation=<-2.625, 0.165, 2.75>)
    part56 = transform_geometry(geometry=pantile().geometry, translation=<-2.375, 0.165, 2.75>)
    part57 = transform_geometry(geometry=pantile().geometry, translation=<-2.125, 0.165, 2.75>)
    part58 = transform_geometry(geometry=pantile().geometry, translation=<-1.875, 0.165, 2.75>)
    part59 = transform_geometry(geometry=pantile().geometry, translation=<-1.625, 0.165, 2.75>)
    part60 = transform_geometry(geometry=pantile().geometry, translation=<-1.375, 0.165, 2.75>)
    part61 = transform_geometry(geometry=pantile().geometry, translation=<-1.125, 0.165, 2.75>)
    part62 = transform_geometry(geometry=pantile().geometry, translation=<-0.875, 0.165, 2.75>)
    part63 = transform_geometry(geometry=pantile().geometry, translation=<-0.625, 0.165, 2.75>)
    part64 = transform_geometry(geometry=pantile().geometry, translation=<-0.375, 0.165, 2.75>)
    part65 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 0.165, 2.75>)
    part66 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 0.165, 2.75>)
    part67 = transform_geometry(geometry=pantile().geometry, translation=<0.375, 0.165, 2.75>)
    part68 = transform_geometry(geometry=pantile().geometry, translation=<0.625, 0.165, 2.75>)
    part69 = transform_geometry(geometry=pantile().geometry, translation=<0.875, 0.165, 2.75>)
    part70 = transform_geometry(geometry=pantile().geometry, translation=<1.125, 0.165, 2.75>)
    part71 = transform_geometry(geometry=pantile().geometry, translation=<1.375, 0.165, 2.75>)
    part72 = transform_geometry(geometry=pantile().geometry, translation=<1.625, 0.165, 2.75>)
    part73 = transform_geometry(geometry=pantile().geometry, translation=<1.875, 0.165, 2.75>)
    part74 = transform_geometry(geometry=pantile().geometry, translation=<2.125, 0.165, 2.75>)
    part75 = transform_geometry(geometry=pantile().geometry, translation=<2.375, 0.165, 2.75>)
    part76 = transform_geometry(geometry=pantile().geometry, translation=<2.625, 0.165, 2.75>)
    part77 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.041, 2.75>, rotation=<0.583, 0, 0>, scale=<5.62, 0.17, 0.64>).geometry)
    part78 = paint_slate(shape=curve_to_mesh(curve=curve_bezier(resolution=1, start=<0, 2.09, 0>, handle_start=<0, 2.09, 0>, handle_end=<3.08, 0.02, 3.08>, end=<3.08, 0.02, 3.08>).geometry, radius=0.143, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry, part8.geometry, part9.geometry,
        part10.geometry, part11.geometry, part12.geometry, part13.geometry, part14.geometry,
        part15.geometry, part16.geometry, part17.geometry, part18.geometry, part19.geometry,
        part20.geometry, part21.geometry, part22.geometry, part23.geometry, part24.geometry,
        part25.geometry, part26.geometry, part27.geometry, part28.geometry, part29.geometry,
        part30.geometry, part31.geometry, part32.geometry, part33.geometry, part34.geometry,
        part35.geometry, part36.geometry, part37.geometry, part38.geometry, part39.geometry,
        part40.geometry, part41.geometry, part42.geometry, part43.geometry, part44.geometry,
        part45.geometry, part46.geometry, part47.geometry, part48.geometry, part49.geometry,
        part50.geometry, part51.geometry, part52.geometry, part53.geometry, part54.geometry,
        part55.geometry, part56.geometry, part57.geometry, part58.geometry, part59.geometry,
        part60.geometry, part61.geometry, part62.geometry, part63.geometry, part64.geometry,
        part65.geometry, part66.geometry, part67.geometry, part68.geometry, part69.geometry,
        part70.geometry, part71.geometry, part72.geometry, part73.geometry, part74.geometry,
        part75.geometry, part76.geometry, part77.geometry, part78.geometry,
    ])
    return(geometry=joined.geometry)
end

def campanileRoof() -> GEOMETRY_BUNDLE:
    part0 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.104, 0>, scale=<6.2, 0.21, 6.2>).geometry)
    part1 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0>)
    part2 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 1.5708, 0>)
    part3 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 3.14159, 0>)
    part4 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 4.71239, 0>)
    part5 = paint_ink(shape=transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0, 2.39, 0>, scale=<0.053, 0.731, 0.053>).geometry)
    part6 = paint_trim(shape=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 2.74, 0>, scale=<0.09, 0.149, 0.09>).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry,
    ])
    return(geometry=joined.geometry)
end

def ribbon() -> GEOMETRY_BUNDLE:
    part0 = paint_surf(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0>, handle_start=<0.28, 0.56, 0>, handle_end=<0.75, 0.43, 0.04>, end=<1, 0, 0>).geometry, radius=0.076, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).geometry)
    part1 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0.04, -0.025>, handle_start=<0.33, 0.63, -0.05>, handle_end=<0.67, 0.51, 0.02>, end=<1, 0.012, -0.037>).geometry, radius=0.033, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).geometry)
    part2 = paint_slate(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, -0.023, 0.042>, handle_start=<0.28, 0.518, 0.054>, handle_end=<0.75, 0.39, 0.079>, end=<1, -0.026, 0.049>).geometry, radius=0.024, resolution=8, radius_closure=float_curve(points="0,1.12, 0.57,0.62, 1,1.14").closure).geometry)
    part3 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0.024, 0.02>, handle_start=<0.22, 0.78, 0.14>, handle_end=<0.67, 0.27, 0.09>, end=<1, 0, 0.026>).geometry, radius=0.024, resolution=8, radius_closure=float_curve(points="0,0.9, 1,0.14").closure).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

def spray() -> GEOMETRY_BUNDLE:
    part0 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<0.24, 0.29, 0>, handle_end=<0.39, 0.21, 0>, end=<0.48, 0.1, 0>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part1 = paint_surf(shape=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<0.14964, 0.29, 0.18764>, handle_end=<0.24316, 0.37418, 0.30491>, end=<0.29928, 0.03599, 0.37528>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part2 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.05341, 0.29, 0.23398>, handle_end=<-0.08678, 0.41473, 0.38022>, end=<-0.10681, -0.10783, 0.46797>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part3 = paint_surf(shape=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.21623, 0.29, 0.10413>, handle_end=<-0.35138, 0.30112, 0.16921>, end=<-0.43247, -0.22316, 0.20826>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part4 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.21623, 0.29, -0.10413>, handle_end=<-0.35138, 0.11888, -0.16921>, end=<-0.43247, -0.22316, -0.20826>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part5 = paint_surf(shape=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<-0.05341, 0.29, -0.23398>, handle_end=<-0.08678, 0.00527, -0.38022>, end=<-0.10681, -0.10783, -0.46797>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    part6 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=6, start=<0, 0, 0>, handle_start=<0.14964, 0.29, -0.18764>, handle_end=<0.24316, 0.04582, -0.30491>, end=<0.29928, 0.03599, -0.37528>).geometry, radius=0.042, resolution=8, radius_closure=float_curve(points="0,1.4, 1,0.13").closure).geometry)
    joined = join_geometry(items=[
        part6.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry,
    ])
    return(geometry=joined.geometry)
end

def outpour() -> GEOMETRY_BUNDLE:
    part0 = paint_slate(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, -0.1254>, handle_start=<1.86918, 0.152, -0.95118>, handle_end=<2.48435, -3.608, -1.20529>, end=<2.27029, -8.95448, -1.41961>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part1 = paint_surf(shape=transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=<2.26345, -9.12448, -1.44241>, scale=<0.025, 0.078, 0.025>).geometry)
    part2 = paint_surf(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, -0.0836>, handle_start=<1.86918, 0.228, -0.85238>, handle_end=<2.48435, -3.532, -1.16729>, end=<2.30221, -9.07738, -1.31017>).geometry, radius=0.087, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part3 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, -0.0418>, handle_start=<1.86918, 0.304, -0.75358>, handle_end=<2.48435, -3.456, -1.12929>, end=<2.33413, -9.06653, -1.20073>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part4 = paint_surf(shape=transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=<2.33185, -9.23653, -1.20833>, scale=<0.025, 0.078, 0.025>).geometry)
    part5 = paint_surf(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0>, handle_start=<1.86918, 0.38, -0.65478>, handle_end=<2.48435, -3.38, -1.09129>, end=<2.36605, -8.9319, -1.09129>).geometry, radius=0.087, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part6 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0.0418>, handle_start=<1.86918, 0.456, -0.55598>, handle_end=<2.48435, -3.304, -1.05329>, end=<2.39797, -8.79726, -0.98185>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part7 = paint_surf(shape=transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=<2.40025, -8.96726, -0.97425>, scale=<0.025, 0.078, 0.025>).geometry)
    part8 = paint_surf(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0.0836>, handle_start=<1.86918, 0.532, -0.45718>, handle_end=<2.48435, -3.228, -1.01529>, end=<2.42989, -8.78641, -0.87241>).geometry, radius=0.087, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part9 = paint_foam(shape=curve_to_mesh(curve=curve_bezier(resolution=12, start=<0, 0, 0.1254>, handle_start=<1.86918, 0.608, -0.35838>, handle_end=<2.48435, -3.152, -0.97729>, end=<2.46181, -8.90932, -0.76297>).geometry, radius=0.052, resolution=8, radius_closure=float_curve(points="0,1, 0.54,0.86, 0.92,0.61, 1,0.1").closure).geometry)
    part10 = paint_surf(shape=transform_geometry(geometry=uv_sphere(segments=10, rings=6).mesh, translation=<2.46865, -9.07932, -0.74017>, scale=<0.025, 0.078, 0.025>).geometry)
    joined = join_geometry(items=[
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry,
    ])
    return(geometry=joined.geometry)
end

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

# Each lane closes through the projected depth change between the top and bottom steps.
def downstream() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=brush().geometry, translation=<-5.33408, 0.86, -7.788>, rotation=<0, -3.09375, 0>, scale=<0.67353, 0.67353, 0.67353>)
    part1 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.02735>, scale=<2.85437, 0.9568, 1>).geometry, translation=<-6.08085, 1.95112, -7.75224>, rotation=<0, -3.09375, 0>)
    part2 = transform_geometry(geometry=spray().geometry, translation=<-5.33408, 1.72, -7.788>, rotation=<0, -3.09375, 0>, scale=<0.71, 0.79, 0.71>)
    part3 = transform_geometry(geometry=brush().geometry, translation=<-2.325, 1.01, -7.788>, rotation=<0, 3.14159, 0>, scale=<0.66852, 0.66852, 0.66852>)
    part4 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.16307>, scale=<2.2975, 0.73676, 1>).geometry, translation=<-3.06706, 2.09301, -7.788>, rotation=<0, 3.14159, 0>)
    part5 = transform_geometry(geometry=spray().geometry, translation=<-2.325, 1.87, -7.788>, rotation=<0, 3.14159, 0>, scale=<0.71, 0.79, 0.71>)
    part6 = transform_geometry(geometry=brush().geometry, translation=<0.325, 1.16, -7.788>, rotation=<0, 3.14159, 0>, scale=<0.61548, 0.61548, 0.61548>)
    part7 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.14493>, scale=<1.98766, 0.51882, 1>).geometry, translation=<-0.35818, 2.15707, -7.788>, rotation=<0, 3.14159, 0>)
    part8 = transform_geometry(geometry=spray().geometry, translation=<0.325, 2.02, -7.788>, rotation=<0, 3.14159, 0>, scale=<0.71, 0.79, 0.71>)
    part9 = transform_geometry(geometry=brush().geometry, translation=<2.975, 1.31, -7.788>, rotation=<0, 3.14159, 0>, scale=<0.67856, 0.67856, 0.67856>)
    part10 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.20241>, scale=<1.93633, 0.65277, 1>).geometry, translation=<2.2218, 2.40926, -7.788>, rotation=<0, 3.14159, 0>)
    part11 = transform_geometry(geometry=spray().geometry, translation=<2.975, 2.17, -7.788>, rotation=<0, 3.14159, 0>, scale=<0.71, 0.79, 0.71>)
    part12 = transform_geometry(geometry=brush().geometry, translation=<5.99, 1.56, -7.59>, rotation=<0, 3.07602, 0>, scale=<0.66255, 0.66255, 0.66255>)
    part13 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.19997>, scale=<2.33255, 0.89858, 1>).geometry, translation=<5.25615, 2.63333, -7.63819>, rotation=<0, 3.07602, 0>)
    part14 = transform_geometry(geometry=spray().geometry, translation=<5.99, 2.42, -7.59>, rotation=<0, 3.07602, 0>, scale=<0.71, 0.79, 0.71>)
    part15 = transform_geometry(geometry=brush().geometry, translation=<6.188, 1.62, -4.5625>, rotation=<0, 1.6361, 0>, scale=<0.61699, 0.61699, 0.61699>)
    part16 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.08473>, scale=<2.35757, 0.79381, 1>).geometry, translation=<6.14331, 2.61953, -5.2459>, rotation=<0, 1.6361, 0>)
    part17 = transform_geometry(geometry=spray().geometry, translation=<6.188, 2.48, -4.5625>, rotation=<0, 1.6361, 0>, scale=<0.71, 0.79, 0.71>)
    part18 = transform_geometry(geometry=brush().geometry, translation=<6.188, 1.78, -1.8875>, rotation=<0, 1.5708, 0>, scale=<0.68287, 0.68287, 0.68287>)
    part19 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.20883>, scale=<1.95959, 0.52853, 1>).geometry, translation=<6.188, 2.88625, -2.64549>, rotation=<0, 1.5708, 0>)
    part20 = transform_geometry(geometry=spray().geometry, translation=<6.188, 2.64, -1.8875>, rotation=<0, 1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part21 = transform_geometry(geometry=brush().geometry, translation=<6.188, 1.94, 0.7875>, rotation=<0, 1.5708, 0>, scale=<0.65631, 0.65631, 0.65631>)
    part22 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.18448>, scale=<1.9801, 0.60959, 1>).geometry, translation=<6.188, 3.00322, 0.059>, rotation=<0, 1.5708, 0>)
    part23 = transform_geometry(geometry=spray().geometry, translation=<6.188, 2.8, 0.7875>, rotation=<0, 1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part24 = transform_geometry(geometry=brush().geometry, translation=<6.188, 2.1, 3.4625>, rotation=<0, 1.5708, 0>, scale=<0.61951, 0.61951, 0.61951>)
    part25 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.1516>, scale=<2.0104, 0.85075, 1>).geometry, translation=<6.188, 3.1036, 2.77485>, rotation=<0, 1.5708, 0>)
    part26 = transform_geometry(geometry=spray().geometry, translation=<6.188, 2.96, 3.4625>, rotation=<0, 1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part27 = transform_geometry(geometry=brush().geometry, translation=<6.01578, 2.26, 6.51578>, rotation=<0, 0.25, 0>, scale=<0.68636, 0.68636, 0.68636>)
    part28 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.14013>, scale=<2.94907, 0.8899, 1>).geometry, translation=<6.75395, 3.3719, 6.32729>, rotation=<0, 1.76584, 0>)
    part29 = transform_geometry(geometry=spray().geometry, translation=<6.01578, 3.12, 6.51578>, rotation=<0, 0.25, 0>, scale=<0.71, 0.79, 0.71>)
    part30 = transform_geometry(geometry=brush().geometry, translation=<3.38125, 2.47, 6.688>, rotation=<0, 0.06528, 0>, scale=<0.64998, 0.64998, 0.64998>)
    part31 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.20701>, scale=<1.96054, 0.55594, 1>).geometry, translation=<4.10119, 3.52296, 6.64094>, rotation=<0, 0.06528, 0>)
    part32 = transform_geometry(geometry=spray().geometry, translation=<3.38125, 3.33, 6.688>, rotation=<0, 0.06528, 0>, scale=<0.71, 0.79, 0.71>)
    part33 = transform_geometry(geometry=brush().geometry, translation=<1.54375, 2.74, 6.688>, scale=<0.62295, 0.62295, 0.62295>)
    part34 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.35066>, scale=<1.22028, 0.49671, 1>).geometry, translation=<2.23523, 3.74918, 6.688>)
    part35 = transform_geometry(geometry=spray().geometry, translation=<1.54375, 3.6, 6.688>, scale=<0.71, 0.79, 0.71>)
    part36 = transform_geometry(geometry=brush().geometry, translation=<-0.29375, 3.01, 6.688>, scale=<0.68892, 0.68892, 0.68892>)
    part37 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.45589>, scale=<1.19483, 0.73541, 1>).geometry, translation=<0.47095, 4.12604, 6.688>)
    part38 = transform_geometry(geometry=spray().geometry, translation=<-0.29375, 3.87, 6.688>, scale=<0.71, 0.79, 0.71>)
    part39 = transform_geometry(geometry=brush().geometry, translation=<-2.13125, 3.28, 6.688>, scale=<0.64373, 0.64373, 0.64373>)
    part40 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.38331>, scale=<1.21083, 0.76431, 1>).geometry, translation=<-1.41671, 4.32284, 6.688>)
    part41 = transform_geometry(geometry=spray().geometry, translation=<-2.13125, 4.14, 6.688>, scale=<0.71, 0.79, 0.71>)
    part42 = transform_geometry(geometry=brush().geometry, translation=<-4.76578, 3.46, 6.51578>, rotation=<0, -0.06528, 0>, scale=<0.62723, 0.62723, 0.62723>)
    part43 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.17121>, scale=<1.97277, 0.59636, 1>).geometry, translation=<-4.07103, 4.47612, 6.56119>, rotation=<0, -0.06528, 0>)
    part44 = transform_geometry(geometry=spray().geometry, translation=<-4.76578, 4.32, 6.51578>, rotation=<0, -0.06528, 0>, scale=<0.71, 0.79, 0.71>)
    part45 = transform_geometry(geometry=brush().geometry, translation=<-4.938, 3.59, 4.13025>, rotation=<0, -1.49873, 0>, scale=<0.69048, 0.69048, 0.69048>)
    part46 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.23467>, scale=<1.67111, 0.50908, 1>).geometry, translation=<-4.88281, 4.70857, 4.8947>, rotation=<0, -1.49873, 0>)
    part47 = transform_geometry(geometry=spray().geometry, translation=<-4.938, 4.45, 4.13025>, rotation=<0, -1.49873, 0>, scale=<0.71, 0.79, 0.71>)
    part48 = transform_geometry(geometry=brush().geometry, translation=<-4.938, 3.65, 2.79076>, rotation=<0, -1.5708, 0>, scale=<0.63774, 0.63774, 0.63774>)
    part49 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.35361>, scale=<0.67325, 0.6532, 1>).geometry, translation=<-4.938, 4.68314, 3.49865>, rotation=<0, -1.5708, 0>)
    part50 = transform_geometry(geometry=spray().geometry, translation=<-4.938, 4.51, 2.79076>, rotation=<0, -1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part51 = transform_geometry(geometry=brush().geometry, translation=<-4.938, 3.71, 1.45127>, rotation=<0, -1.5708, 0>, scale=<0.63223, 0.63223, 0.63223>)
    part52 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.33808>, scale=<0.67598, 0.74539, 1>).geometry, translation=<-4.938, 4.73421, 2.15305>, rotation=<0, -1.5708, 0>)
    part53 = transform_geometry(geometry=spray().geometry, translation=<-4.938, 4.57, 1.45127>, rotation=<0, -1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part54 = transform_geometry(geometry=brush().geometry, translation=<-4.938, 3.77, 0.11178>, rotation=<0, -1.5708, 0>, scale=<0.691, 0.691, 0.691>)
    part55 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.50893>, scale=<0.65556, 0.51894, 1>).geometry, translation=<-4.938, 4.88942, 0.87879>, rotation=<0, -1.5708, 0>)
    part56 = transform_geometry(geometry=spray().geometry, translation=<-4.938, 4.63, 0.11178>, rotation=<0, -1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part57 = transform_geometry(geometry=brush().geometry, translation=<-4.76578, 3.86, -2.27374>, rotation=<0, -1.64287, 0>, scale=<0.63217, 0.63217, 0.63217>)
    part58 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.14925>, scale=<1.70902, 0.49667, 1>).geometry, translation=<-4.81631, 4.88412, -1.57385>, rotation=<0, -1.64287, 0>)
    part59 = transform_geometry(geometry=spray().geometry, translation=<-4.76578, 4.72, -2.27374>, rotation=<0, -1.64287, 0>, scale=<0.71, 0.79, 0.71>)
    joined = join_geometry(items=[
        part56.geometry, part57.geometry, part58.geometry, part59.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry, part4.geometry, part5.geometry,
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part19.geometry, part20.geometry,
        part21.geometry, part22.geometry, part23.geometry, part24.geometry, part25.geometry,
        part26.geometry, part27.geometry, part28.geometry, part29.geometry, part30.geometry,
        part31.geometry, part32.geometry, part33.geometry, part34.geometry, part35.geometry,
        part36.geometry, part37.geometry, part38.geometry, part39.geometry, part40.geometry,
        part41.geometry, part42.geometry, part43.geometry, part44.geometry, part45.geometry,
        part46.geometry, part47.geometry, part48.geometry, part49.geometry, part50.geometry,
        part51.geometry, part52.geometry, part53.geometry, part54.geometry, part55.geometry,
    ])
    return(geometry=joined.geometry)
end

def upstream() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=brush().geometry, translation=<-5.33408, 0.86, -6.612>, scale=<0.67353, 0.67353, 0.67353>)
    part1 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.03586>, scale=<2.26292, 0.90353, 1>).geometry, translation=<-4.58646, 1.95112, -6.612>)
    part2 = transform_geometry(geometry=spray().geometry, translation=<-5.33408, 1.72, -6.612>, scale=<0.71, 0.79, 0.71>)
    part3 = transform_geometry(geometry=brush().geometry, translation=<-2.325, 1.01, -6.612>, scale=<0.615, 0.615, 0.615>)
    part4 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.00696>, scale=<1.9674, 0.70979, 1>).geometry, translation=<-1.64235, 2.0063, -6.612>)
    part5 = transform_geometry(geometry=spray().geometry, translation=<-2.325, 1.87, -6.612>, scale=<0.71, 0.79, 0.71>)
    part6 = transform_geometry(geometry=brush().geometry, translation=<0.325, 1.16, -6.612>, scale=<0.67407, 0.67407, 0.67407>)
    part7 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.04308>, scale=<1.90355, 0.51296, 1>).geometry, translation=<1.07321, 2.25199, -6.612>)
    part8 = transform_geometry(geometry=spray().geometry, translation=<0.325, 2.02, -6.612>, scale=<0.71, 0.79, 0.71>)
    part9 = transform_geometry(geometry=brush().geometry, translation=<2.975, 1.31, -6.612>, rotation=<0, 0.08836, 0>, scale=<0.66794, 0.66794, 0.66794>)
    part10 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.0186>, scale=<1.5026, 0.61727, 1>).geometry, translation=<3.71352, 2.39206, -6.67743>, rotation=<0, 0.08836, 0>)
    part11 = transform_geometry(geometry=spray().geometry, translation=<2.975, 2.17, -6.612>, rotation=<0, 0.08836, 0>, scale=<0.71, 0.79, 0.71>)
    part12 = transform_geometry(geometry=brush().geometry, translation=<5.21, 1.56, -6.81>, rotation=<0, -1.65867, 0>, scale=<0.61558, 0.61558, 0.61558>)
    part13 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.04907>, scale=<1.5748, 0.83439, 1>).geometry, translation=<5.15004, 2.55724, -6.12934>, rotation=<0, -1.65867, 0>)
    part14 = transform_geometry(geometry=spray().geometry, translation=<5.21, 2.42, -6.81>, rotation=<0, -1.65867, 0>, scale=<0.71, 0.79, 0.71>)
    part15 = transform_geometry(geometry=brush().geometry, translation=<5.012, 1.62, -4.5625>, rotation=<0, -1.5708, 0>, scale=<0.67903, 0.67903, 0.67903>)
    part16 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.04163>, scale=<1.92295, 0.75531, 1>).geometry, translation=<5.012, 2.72002, -3.80878>, rotation=<0, -1.5708, 0>)
    part17 = transform_geometry(geometry=spray().geometry, translation=<5.012, 2.48, -4.5625>, rotation=<0, -1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part18 = transform_geometry(geometry=brush().geometry, translation=<5.012, 1.78, -1.8875>, rotation=<0, -1.5708, 0>, scale=<0.66193, 0.66193, 0.66193>)
    part19 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.02696>, scale=<1.94097, 0.53062, 1>).geometry, translation=<5.012, 2.85232, -1.15276>, rotation=<0, -1.5708, 0>)
    part20 = transform_geometry(geometry=spray().geometry, translation=<5.012, 2.64, -1.8875>, rotation=<0, -1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part21 = transform_geometry(geometry=brush().geometry, translation=<5.012, 1.94, 0.7875>, rotation=<0, -1.5708, 0>, scale=<0.6172, 0.6172, 0.6172>)
    part22 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.01012>, scale=<1.99001, 0.61349, 1>).geometry, translation=<5.012, 2.93987, 1.47259>, rotation=<0, -1.5708, 0>)
    part23 = transform_geometry(geometry=spray().geometry, translation=<5.012, 2.8, 0.7875>, rotation=<0, -1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part24 = transform_geometry(geometry=brush().geometry, translation=<5.012, 2.1, 3.4625>, rotation=<0, -1.49343, 0>, scale=<0.68326, 0.68326, 0.68326>)
    part25 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.05904>, scale=<1.47253, 0.80419, 1>).geometry, translation=<5.07061, 3.20688, 4.21865>, rotation=<0, -1.49343, 0>)
    part26 = transform_geometry(geometry=spray().geometry, translation=<5.012, 2.96, 3.4625>, rotation=<0, -1.49343, 0>, scale=<0.71, 0.79, 0.71>)
    part27 = transform_geometry(geometry=brush().geometry, translation=<5.18422, 2.26, 5.68422>, rotation=<0, 3.04636, 0>, scale=<0.65567, 0.65567, 0.65567>)
    part28 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.00721>, scale=<1.08341, 0.72459, 1>).geometry, translation=<4.45972, 3.32219, 5.61502>, rotation=<0, 3.04636, 0>)
    part29 = transform_geometry(geometry=spray().geometry, translation=<5.18422, 3.12, 5.68422>, rotation=<0, 3.04636, 0>, scale=<0.71, 0.79, 0.71>)
    part30 = transform_geometry(geometry=brush().geometry, translation=<3.38125, 2.47, 5.512>, rotation=<0, 3.14159, 0>, scale=<0.61981, 0.61981, 0.61981>)
    part31 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.10909>, scale=<1.15638, 0.48671, 1>).geometry, translation=<2.69326, 3.4741, 5.512>, rotation=<0, 3.14159, 0>)
    part32 = transform_geometry(geometry=spray().geometry, translation=<3.38125, 3.33, 5.512>, rotation=<0, 3.14159, 0>, scale=<0.71, 0.79, 0.71>)
    part33 = transform_geometry(geometry=brush().geometry, translation=<1.54375, 2.74, 5.512>, rotation=<0, 3.14159, 0>, scale=<0.68666, 0.68666, 0.68666>)
    part34 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.01638>, scale=<1.07545, 0.49035, 1>).geometry, translation=<0.78156, 3.85239, 5.512>, rotation=<0, 3.14159, 0>)
    part35 = transform_geometry(geometry=spray().geometry, translation=<1.54375, 3.6, 5.512>, rotation=<0, 3.14159, 0>, scale=<0.71, 0.79, 0.71>)
    part36 = transform_geometry(geometry=brush().geometry, translation=<-0.29375, 3.01, 5.512>, rotation=<0, 3.14159, 0>, scale=<0.64934, 0.64934, 0.64934>)
    part37 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.06979>, scale=<1.11946, 0.73936, 1>).geometry, translation=<-1.01452, 4.06193, 5.512>, rotation=<0, 3.14159, 0>)
    part38 = transform_geometry(geometry=spray().geometry, translation=<-0.29375, 3.87, 5.512>, rotation=<0, 3.14159, 0>, scale=<0.71, 0.79, 0.71>)
    part39 = transform_geometry(geometry=brush().geometry, translation=<-2.13125, 3.28, 5.512>, rotation=<0, -3.04636, 0>, scale=<0.62335, 0.62335, 0.62335>)
    part40 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0.02695>, scale=<1.11967, 0.76398, 1>).geometry, translation=<-2.82003, 4.28983, 5.57779>, rotation=<0, -3.04636, 0>)
    part41 = transform_geometry(geometry=spray().geometry, translation=<-2.13125, 4.14, 5.512>, rotation=<0, -3.04636, 0>, scale=<0.71, 0.79, 0.71>)
    part42 = transform_geometry(geometry=brush().geometry, translation=<-3.93422, 3.46, 5.68422>, rotation=<0, 1.46042, 0>, scale=<0.68912, 0.68912, 0.68912>)
    part43 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.15695>, scale=<0.8085, 0.49328, 1>).geometry, translation=<-3.84996, 4.57637, 4.92395>, rotation=<0, 1.46042, 0>)
    part44 = transform_geometry(geometry=spray().geometry, translation=<-3.93422, 4.32, 5.68422>, rotation=<0, 1.46042, 0>, scale=<0.71, 0.79, 0.71>)
    part45 = transform_geometry(geometry=brush().geometry, translation=<-3.762, 3.59, 4.13025>, rotation=<0, 1.5708, 0>, scale=<0.64311, 0.64311, 0.64311>)
    part46 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.19234>, scale=<0.63739, 0.41911, 1>).geometry, translation=<-3.762, 4.63184, 3.4164>, rotation=<0, 1.5708, 0>)
    part47 = transform_geometry(geometry=spray().geometry, translation=<-3.762, 4.45, 4.13025>, rotation=<0, 1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part48 = transform_geometry(geometry=brush().geometry, translation=<-3.762, 3.65, 2.79076>, rotation=<0, 1.5708, 0>, scale=<0.62771, 0.62771, 0.62771>)
    part49 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.14961>, scale=<0.65, 0.6542, 1>).geometry, translation=<-3.762, 4.66688, 2.09401>, rotation=<0, 1.5708, 0>)
    part50 = transform_geometry(geometry=spray().geometry, translation=<-3.762, 4.51, 2.79076>, rotation=<0, 1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part51 = transform_geometry(geometry=brush().geometry, translation=<-3.762, 3.71, 1.45127>, rotation=<0, 1.5708, 0>, scale=<0.69058, 0.69058, 0.69058>)
    part52 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.33388>, scale=<0.60644, 0.73956, 1>).geometry, translation=<-3.762, 4.82874, 0.68473>, rotation=<0, 1.5708, 0>)
    part53 = transform_geometry(geometry=spray().geometry, translation=<-3.762, 4.57, 1.45127>, rotation=<0, 1.5708, 0>, scale=<0.71, 0.79, 0.71>)
    part54 = transform_geometry(geometry=brush().geometry, translation=<-3.762, 3.77, 0.11178>, rotation=<0, 1.68117, 0>, scale=<0.63716, 0.63716, 0.63716>)
    part55 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.0957>, scale=<0.86017, 0.54448, 1>).geometry, translation=<-3.8399, 4.80219, -0.59116>, rotation=<0, 1.68117, 0>)
    part56 = transform_geometry(geometry=spray().geometry, translation=<-3.762, 4.63, 0.11178>, rotation=<0, 1.68117, 0>, scale=<0.71, 0.79, 0.71>)
    part57 = transform_geometry(geometry=brush().geometry, translation=<-3.93422, 3.86, -1.44218>, rotation=<0, -0.07129, 0>, scale=<0.63277, 0.63277, 0.63277>)
    part58 = transform_geometry(geometry=transform_geometry(geometry=ribbon().geometry, translation=<0, 0, 0>, rotation=<0, 0, -0.13425>, scale=<1.73087, 0.49894, 1>).geometry, translation=<-3.23363, 4.88508, -1.39215>, rotation=<0, -0.07129, 0>)
    part59 = transform_geometry(geometry=spray().geometry, translation=<-3.93422, 4.72, -1.44218>, rotation=<0, -0.07129, 0>, scale=<0.71, 0.79, 0.71>)
    joined = join_geometry(items=[
        part56.geometry, part57.geometry, part58.geometry, part59.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry, part4.geometry, part5.geometry,
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part19.geometry, part20.geometry,
        part21.geometry, part22.geometry, part23.geometry, part24.geometry, part25.geometry,
        part26.geometry, part27.geometry, part28.geometry, part29.geometry, part30.geometry,
        part31.geometry, part32.geometry, part33.geometry, part34.geometry, part35.geometry,
        part36.geometry, part37.geometry, part38.geometry, part39.geometry, part40.geometry,
        part41.geometry, part42.geometry, part43.geometry, part44.geometry, part45.geometry,
        part46.geometry, part47.geometry, part48.geometry, part49.geometry, part50.geometry,
        part51.geometry, part52.geometry, part53.geometry, part54.geometry, part55.geometry,
    ])
    return(geometry=joined.geometry)
end

def rail() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=ironwork().geometry, translation=<-0.25, 0, 0>, scale=<0.5, 1, 1>)
    part1 = transform_geometry(geometry=ironwork().geometry, translation=<0.25, 0, 0>, scale=<0.5, 1, 1>)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

# Level slab with a projecting nose and a vertical riser. The railing never pitches.
def tread() -> GEOMETRY_BUNDLE:
    part0 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.097, -1.21>, scale=<1, 0.19, 0.25>).geometry)
    part1 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.097, 1.21>, scale=<1, 0.19, 0.25>).geometry)
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.061, 0>, scale=<1, 0.122, 2.6>).geometry)
    part3 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.496, -0.15, 0>, scale=<0.018, 0.086, 2.6>).geometry)
    part4 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.48, -0.017, 0>, scale=<0.052, 0.039, 2.616>).geometry)
    part5 = transform_geometry(geometry=rail().geometry, translation=<0, 0, -1.235>)
    part6 = transform_geometry(geometry=rail().geometry, translation=<0, 0, 1.235>)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry,
    ])
    return(geometry=joined.geometry)
end

def slit() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.223>, scale=<1.09, 0.354, 0.037>).geometry)
    part1 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.203, -0.052>, scale=<1.175, 0.083, 0.332>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def turnSlab0() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<0, 0, -1.3>)
    rim = curve_bezier(resolution=1, start=<0, 0, -1.3>, end=<-1.3, 0, -1.3>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = paint_sand(shape=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab1() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, -1.3>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, -1.3>, end=<0, 0, -1.3>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = paint_sand(shape=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab2() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, 0>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, 0>, end=<1.3, 0, -1.3>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = paint_sand(shape=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab3() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, 1.3>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, 1.3>, end=<1.3, 0, 0>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = paint_sand(shape=stone.geometry)
    return(geometry=treadTop.geometry)
end

def winders() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=turnSlab0().geometry, translation=<0, -0.105, 0>)
    part1 = transform_geometry(geometry=ironwork().geometry, translation=<-0.6175, -0.105, -1.235>, scale=<1.24, 1, 1>)
    part2 = transform_geometry(geometry=turnSlab1().geometry, translation=<0, -0.035, 0>)
    part3 = transform_geometry(geometry=ironwork().geometry, translation=<0.6175, -0.035, -1.235>, scale=<1.24, 1, 1>)
    part4 = transform_geometry(geometry=turnSlab2().geometry, translation=<0, 0.035, 0>)
    part5 = transform_geometry(geometry=ironwork().geometry, translation=<1.235, 0.035, -0.6175>, rotation=<0, -1.5708, 0>, scale=<1.24, 1, 1>)
    part6 = transform_geometry(geometry=turnSlab3().geometry, translation=<0, 0.105, 0>)
    part7 = transform_geometry(geometry=ironwork().geometry, translation=<1.235, 0.105, 0.6175>, rotation=<0, -1.5708, 0>, scale=<1.24, 1, 1>)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry,
    ])
    return(geometry=joined.geometry)
end

# Four straight treads per flight. Each near turn fans around its inner post.
def paradox() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=tread().geometry, translation=<-5.33408, 0.86, -7.2>, scale=<3.36816, 1, 1>)
    part1 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-5.33408, -0.5525, -7.2>, scale=<3.36816, 2.61, 2.6>).geometry)
    part2 = transform_geometry(geometry=tread().geometry, translation=<-2.325, 1.01, -7.2>, scale=<2.65, 1, 1>)
    part3 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<-2.054, -0.4775, -6.655>, scale=<2.03, 2.76, 3.69>).geometry, center=<-2.054, -0.613, -4.802>, size=<1.1712, 2.0155, 0.65>).geometry)
    part4 = transform_geometry(geometry=tread().geometry, translation=<0.325, 1.16, -7.2>, scale=<2.65, 1, 1>)
    part5 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.024, -0.4025, -6.655>, scale=<2.03, 2.91, 3.69>).geometry, center=<-0.024, -0.463, -4.802>, size=<1.1712, 2.0155, 0.65>).geometry)
    part6 = transform_geometry(geometry=tread().geometry, translation=<2.975, 1.31, -7.2>, scale=<2.65, 1, 1>)
    part7 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<2.006, -0.3275, -6.655>, scale=<2.03, 3.06, 3.69>).geometry, center=<2.006, -0.313, -4.802>, size=<1.1712, 2.0155, 0.65>).geometry)
    part8 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.6, -0.2, -7.2>, scale=<2.6, 3.18, 2.6>).geometry)
    part9 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.6, 1.4, -7.2>, scale=<2.6, 0.12, 2.6>).geometry)
    part10 = transform_geometry(geometry=rail().geometry, translation=<6.835, 1.46, -7.2>, rotation=<0, -1.5708, 0>, scale=<2.5, 1, 1>)
    part11 = transform_geometry(geometry=rail().geometry, translation=<5.6, 1.46, -8.435>, rotation=<0, 0, 0>, scale=<2.5, 1, 1>)
    part12 = transform_geometry(geometry=tread().geometry, translation=<5.6, 1.62, -4.5625>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part13 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.6, -0.1725, -4.5625>, scale=<2.6, 3.37, 2.675>).geometry)
    part14 = transform_geometry(geometry=tread().geometry, translation=<5.6, 1.78, -1.8875>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part15 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<5.6, -0.0925, -1.8875>, scale=<2.6, 3.53, 2.675>).geometry, center=<6.91, -0.11, -1.8875>, size=<0.65, 0.4654, 1.177>).geometry)
    part16 = transform_geometry(geometry=tread().geometry, translation=<5.6, 1.94, 0.7875>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part17 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<5.6, -0.0125, 0.7875>, scale=<2.6, 3.69, 2.675>).geometry, center=<6.91, 0.05, 0.7875>, size=<0.65, 0.4654, 1.177>).geometry)
    part18 = transform_geometry(geometry=tread().geometry, translation=<5.6, 2.1, 3.4625>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part19 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<5.6, 0.0675, 3.4625>, scale=<2.6, 3.85, 2.675>).geometry, center=<6.91, 0.21, 3.4625>, size=<0.65, 1.9865, 1.056>).geometry)
    part20 = paint_wall(shape=reveal(wall=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<5.6, 0.115, 6.1>, scale=<2.6, 3.91, 2.6>).geometry, center=<5.23, 0.08, 7.41>, size=<1.239, 1.697, 0.65>).geometry, center=<6.91, 0.245, 6.1>, size=<0.65, 1.58, 1.03776>).geometry)
    part21 = transform_geometry(geometry=winders().geometry, translation=<5.6, 2.26, 6.1>, rotation=<0, -1.5708, 0>)
    part22 = transform_geometry(geometry=tread().geometry, translation=<3.38125, 2.47, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part23 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.38125, 0.2525, 6.1>, scale=<1.8375, 4.22, 2.6>).geometry)
    part24 = transform_geometry(geometry=tread().geometry, translation=<1.54375, 2.74, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part25 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<1.54375, 0.3875, 6.1>, scale=<1.8375, 4.49, 2.6>).geometry, center=<1.647, 0.648, 7.41>, size=<1.2864, 2.2765, 0.65>).geometry)
    part26 = transform_geometry(geometry=tread().geometry, translation=<-0.29375, 3.01, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part27 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.29375, 0.5225, 6.1>, scale=<1.8375, 4.76, 2.6>).geometry)
    part28 = transform_geometry(geometry=tread().geometry, translation=<-2.13125, 3.28, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part29 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<-2.13125, 0.6575, 6.1>, scale=<1.8375, 5.03, 2.6>).geometry, center=<-1.977, 2.066, 7.41>, size=<1.276, 0.45824, 0.65>).geometry)
    part30 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, 0.715, 6.1>, scale=<2.6, 5.11, 2.6>).geometry)
    part31 = transform_geometry(geometry=winders().geometry, translation=<-4.35, 3.46, 6.1>, rotation=<0, 3.14159, 0>)
    part32 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.59, 4.13025>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part33 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, 0.8125, 4.13025>, scale=<2.6, 5.34, 1.33949>).geometry)
    part34 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.65, 2.79076>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part35 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, 0.8425, 2.79076>, scale=<2.6, 5.4, 1.33949>).geometry)
    part36 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.71, 1.45127>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part37 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, 0.8725, 1.45127>, scale=<2.6, 5.46, 1.33949>).geometry)
    part38 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.77, 0.11178>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part39 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, 0.9025, 0.11178>, scale=<2.6, 5.52, 1.33949>).geometry)
    part40 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, -0.47, -4.52898>, scale=<2.6, 2.57, 2.74204>).geometry)
    part41 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, 1, -1.85796>, scale=<2.59, 5.58, 2.59>).geometry)
    part42 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-4.35, 3.8, -1.85796>, scale=<2.6, 0.12, 2.6>).geometry)
    part43 = transform_geometry(geometry=rail().geometry, translation=<-5.585, 3.86, -1.85796>, rotation=<0, 1.5708, 0>, scale=<2.49, 1, 1>)
    part44 = transform_geometry(geometry=rail().geometry, translation=<-4.35, 3.86, -3.09296>, scale=<2.49, 1, 1>)
    part45 = transform_geometry(geometry=window().geometry, translation=<-2.054, -0.613, -4.802>, scale=<1.22, 1.39, 1>)
    part46 = transform_geometry(geometry=window().geometry, translation=<-0.024, -0.463, -4.802>, scale=<1.22, 1.39, 1>)
    part47 = transform_geometry(geometry=window().geometry, translation=<2.006, -0.313, -4.802>, scale=<1.22, 1.39, 1>)
    part48 = transform_geometry(geometry=slit().geometry, translation=<6.91, -0.11, -1.8875>, rotation=<0, 1.5708, 0>, scale=<1.07, 1.3, 1>)
    part49 = transform_geometry(geometry=slit().geometry, translation=<6.91, 0.05, 0.7875>, rotation=<0, 1.5708, 0>, scale=<1.07, 1.3, 1>)
    part50 = transform_geometry(geometry=window().geometry, translation=<6.91, 0.21, 3.4625>, rotation=<0, 1.5708, 0>, scale=<1.1, 1.37, 1>)
    part51 = transform_geometry(geometry=casement().geometry, translation=<5.23, 0.08, 7.41>, scale=<1.29, 1.17, 1>)
    part52 = transform_geometry(geometry=casement().geometry, translation=<6.91, 0.245, 6.1>, rotation=<0, 1.5708, 0>, scale=<1.081, 1.09, 1>)
    part53 = transform_geometry(geometry=window().geometry, translation=<1.647, 0.648, 7.41>, scale=<1.34, 1.57, 1>)
    part54 = transform_geometry(geometry=slit().geometry, translation=<-1.977, 2.066, 7.41>, scale=<1.16, 1.28, 1>)
    part55 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-2.054, 0.856, -5.356>, scale=<2.03, 0.117, 1.13>).geometry)
    part56 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.024, 1.006, -5.356>, scale=<2.03, 0.117, 1.13>).geometry)
    part57 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.006, 1.156, -5.356>, scale=<2.03, 0.117, 1.13>).geometry)
    part58 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.64, -0.3275, -6.655>, scale=<1.32, 3.06, 3.69>).geometry)
    part59 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.36, -0.4775, -7.2>, scale=<0.588, 2.76, 2.6>).geometry)
    joined = join_geometry(items=[
        part56.geometry, part57.geometry, part58.geometry, part59.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry, part4.geometry, part5.geometry,
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part19.geometry, part20.geometry,
        part21.geometry, part22.geometry, part23.geometry, part24.geometry, part25.geometry,
        part26.geometry, part27.geometry, part28.geometry, part29.geometry, part30.geometry,
        part31.geometry, part32.geometry, part33.geometry, part34.geometry, part35.geometry,
        part36.geometry, part37.geometry, part38.geometry, part39.geometry, part40.geometry,
        part41.geometry, part42.geometry, part43.geometry, part44.geometry, part45.geometry,
        part46.geometry, part47.geometry, part48.geometry, part49.geometry, part50.geometry,
        part51.geometry, part52.geometry, part53.geometry, part54.geometry, part55.geometry,
    ])
    return(geometry=joined.geometry)
end

def arcade() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=bay().geometry, translation=<-4.98, 0, 0>)
    part1 = transform_geometry(geometry=bay().geometry, translation=<-1.66, 0, 0>)
    part2 = transform_geometry(geometry=bay().geometry, translation=<1.66, 0, 0>)
    part3 = transform_geometry(geometry=bay().geometry, translation=<4.98, 0, 0>)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

def tower() -> GEOMETRY_BUNDLE:
    part0 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, 0>, scale=<2.61, 0.189, 2.61>).geometry)
    part1 = transform_geometry(geometry=bay().geometry, translation=<0, 2.56, 0.932>, rotation=<0, 0, 0>, scale=<0.648, 0.414, 0.739>)
    part2 = transform_geometry(geometry=bay().geometry, translation=<0.932, 2.56, 0>, rotation=<0, 1.5708, 0>, scale=<0.648, 0.414, 0.739>)
    part3 = transform_geometry(geometry=bay().geometry, translation=<0, 2.56, -0.932>, rotation=<0, 3.14159, 0>, scale=<0.648, 0.414, 0.739>)
    part4 = transform_geometry(geometry=bay().geometry, translation=<-0.932, 2.56, 0>, rotation=<0, 4.71239, 0>, scale=<0.648, 0.414, 0.739>)
    part5 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 2.64, 0>, scale=<2.61, 0.189, 2.61>).geometry)
    part6 = transform_geometry(geometry=bay().geometry, translation=<0, 4.432, 0.6524>, rotation=<0, 0, 0>, scale=<0.4536, 0.2898, 0.512>)
    part7 = transform_geometry(geometry=bay().geometry, translation=<0.6524, 4.432, 0>, rotation=<0, 1.5708, 0>, scale=<0.4536, 0.2898, 0.512>)
    part8 = transform_geometry(geometry=bay().geometry, translation=<0, 4.432, -0.6524>, rotation=<0, 3.14159, 0>, scale=<0.4536, 0.2898, 0.512>)
    part9 = transform_geometry(geometry=bay().geometry, translation=<-0.6524, 4.432, 0>, rotation=<0, 4.71239, 0>, scale=<0.4536, 0.2898, 0.512>)
    part10 = transform_geometry(geometry=campanileRoof().geometry, translation=<0, 4.521, 0>, scale=<0.392, 0.807, 0.392>)
    part11 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 4.422, 0>, scale=<1.965, 0.164, 1.965>).geometry)
    part12 = paint_trim(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-0.082, 6.751, 0>, rotation=<0, 0, 0.312>, scale=<0.031, 0.335, 0.031>).geometry)
    part13 = paint_trim(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0.082, 6.751, 0>, rotation=<0, 0, -0.312>, scale=<0.031, 0.335, 0.031>).geometry)
    joined = join_geometry(items=[
        part12.geometry, part13.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry, part4.geometry, part5.geometry, part6.geometry, part7.geometry,
        part8.geometry, part9.geometry, part10.geometry, part11.geometry,
    ])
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

def vaultCap() -> GEOMETRY_BUNDLE:
    part0 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, 0>, scale=<3.4, 0.124, 3.57>).geometry)
    part1 = paint_sand(shape=transform_geometry(geometry=bevel(geometry=cube(size=1).mesh, width=0.31, segments=6).geometry, translation=<0, -0.095, 0>, scale=<2.98, 1.67, 3.14>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def vault() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry)
    part1 = vaultCap()
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def endVault() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=archReveal(wall=archReveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry, center=<0, -1.205, 1.77>, size=<0.74, 0.67, 1>).geometry)
    part1 = vaultCap()
    part2 = transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>)
    part3 = transform_geometry(geometry=lunette().geometry, translation=<0, -1.205, 1.77>, scale=<0.74, 0.67, 1>)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

def sideVault() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=archReveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry)
    part1 = vaultCap()
    part2 = transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>)
    joined = join_geometry(items=[part2.geometry, part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def terrace() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.45, 0>, scale=<3.32, 0.9, 0.25>).geometry)
    part1 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, 0>, scale=<3.38, 0.115, 0.32>).geometry)
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.58, -0.383, 0>, scale=<0.26, 1.12, 0.345>).geometry)
    part3 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.58, -0.383, 0>, scale=<0.26, 1.12, 0.345>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

def cloister() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=arcade().geometry, translation=<0.235, -1.77, 6.81>, scale=<0.986, 1.045, 1>)
    part1 = transform_geometry(geometry=arcade().geometry, translation=<6.21, -1.77, 0.155>, rotation=<0, 1.5708, 0>, scale=<1.018, 1.045, 1>)
    part2 = transform_geometry(geometry=arcade().geometry, translation=<-5, -1.77, 0.24>, rotation=<0, 1.5708, 0>, scale=<0.871, 1.045, 1>)
    part3 = transform_geometry(geometry=arcade().geometry, translation=<-0.2, -1.77, -6.424>, scale=<0.965, 1.045, 1>)
    part4 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.19, -3.9, -2.35>, scale=<9.82, 0.32, 7.215>).geometry)
    part5 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -2.245, -5.796>, scale=<11.03, 0.834, 0.31>).geometry)
    part6 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.29, -1.737, 6.81>, scale=<13.34, 0.199, 1.34>).geometry)
    part7 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<6.21, -1.737, 0>, scale=<1.34, 0.199, 13.95>).geometry)
    part8 = transform_geometry(geometry=vault().geometry, translation=<-5.369, 0.713, -10.239>)
    part9 = transform_geometry(geometry=vault().geometry, translation=<-2.049, 0.713, -10.239>)
    part10 = transform_geometry(geometry=vault().geometry, translation=<1.271, 0.713, -10.239>)
    part11 = transform_geometry(geometry=vault().geometry, translation=<4.591, 0.713, -10.239>)
    part12 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.3, -2.87, -4.697>, scale=<9.061, 1.97, 0.16>).geometry)
    part13 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.3, -1.795, -4.6>, scale=<9.12, 0.145, 0.52>).geometry)
    part14 = transform_geometry(geometry=rail().geometry, translation=<-2.52, -1.72, -4.191>, scale=<2.91, 1, 1>)
    part15 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.9, -2.7, -4.38>, scale=<0.334, 1.875, 0.264>).geometry)
    part16 = transform_geometry(geometry=rail().geometry, translation=<0.39, -1.72, -4.191>, scale=<2.91, 1, 1>)
    part17 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.99, -2.7, -4.38>, scale=<0.334, 1.875, 0.264>).geometry)
    part18 = transform_geometry(geometry=rail().geometry, translation=<3.3, -1.72, -4.191>, scale=<2.91, 1, 1>)
    part19 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.92, -2.7, -4.38>, scale=<0.334, 1.875, 0.264>).geometry)
    part20 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.2, -5.16, 1.18>, scale=<8.65, 6.1, 0.45>).geometry)
    part21 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.16, -2.381, -5.61>, scale=<8.27, 1.01, 0.2>).geometry)
    part22 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.83, -5.096, 3.864>, scale=<0.46, 6.228, 5.695>).geometry)
    joined = join_geometry(items=[
        part14.geometry, part15.geometry, part16.geometry, part17.geometry, part18.geometry,
        part19.geometry, part20.geometry, part21.geometry, part22.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry, part4.geometry, part5.geometry,
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry,
    ])
    return(geometry=joined.geometry)
end

def belfry() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=tower().geometry, translation=<5.6, 1.46, -7.2>, scale=<1.1, 1.187, 1.1>)
    return(geometry=part0.geometry)
end

def westTower() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-8.757, -1.71, -1.21>, scale=<4.76, 15.06, 6.18>).geometry)
    part1 = transform_geometry(geometry=campanileRoof().geometry, translation=<-8.757, 5.835, -1.21>, scale=<0.942, 1.045, 1.124>)
    part2 = transform_geometry(geometry=portal().geometry, translation=<-8.791, 3.398, 1.897>, scale=<0.77, 1, 1>)
    part3 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-7.868, 3.307, 2.554>, scale=<4.7, 0.189, 1.34>).geometry)
    part4 = transform_geometry(geometry=rail().geometry, translation=<-7.868, 3.398, 3.169>, scale=<4.7, 1, 1>)
    part5 = transform_geometry(geometry=rail().geometry, translation=<-10.19, 3.398, 2.554>, rotation=<0, 1.5708, 0>, scale=<1.23, 1, 1>)
    part6 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-8.757, 8.276, -1.21>, scale=<0.51, 0.497, 0.51>).geometry)
    part7 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-8.757, 8.507, -1.21>, scale=<0.66, 0.084, 0.66>).geometry)
    part8 = paint_slate(shape=transform_geometry(geometry=cone(segments=4).mesh, translation=<-8.757, 8.65, -1.21>, rotation=<0, 0.7854, 0>, scale=<0.47, 0.29, 0.47>).geometry)
    part9 = paint_trim(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-8.757, 8.96, -1.21>, scale=<0.054, 0.439, 0.054>).geometry)
    joined = join_geometry(items=[
        part4.geometry, part5.geometry, part6.geometry, part7.geometry, part8.geometry,
        part9.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
    ])
    return(geometry=joined.geometry)
end

def eastBays() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<9.795, -7.62, -4.743>, scale=<1.69, 8.173, 8.16>).geometry, center=<10.096, -4.98, -0.64>, size=<0.96, 1.45, 0.65>).geometry)
    part1 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<10.841, -9.08025, -7.419>, scale=<0.402, 5.2525, 2.808>).geometry, center=<11.063, -8.3, -7.32>, size=<0.65, 1.7545, 0.8352>).geometry)
    part2 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<10.841, -9.08025, -4.71>, scale=<0.402, 5.2525, 2.61>).geometry, center=<11.063, -8.3, -4.71>, size=<0.65, 1.7545, 0.8352>).geometry)
    part3 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<10.841, -9.08025, -2.034>, scale=<0.402, 5.2525, 2.742>).geometry, center=<11.063, -8.3, -2.1>, size=<0.65, 1.7545, 0.8352>).geometry)
    part4 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<10.841, -4.99375, -7.419>, scale=<0.402, 2.9205, 2.808>).geometry, center=<11.063, -4.98, -7.32>, size=<0.65, 1.7545, 0.8352>).geometry)
    part5 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<10.841, -4.99375, -4.71>, scale=<0.402, 2.9205, 2.61>).geometry, center=<11.063, -4.98, -4.71>, size=<0.65, 1.7545, 0.8352>).geometry)
    part6 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<10.841, -4.99375, -2.034>, scale=<0.402, 2.9205, 2.742>).geometry, center=<11.063, -4.98, -2.1>, size=<0.65, 1.7545, 0.8352>).geometry)
    joined = join_geometry(items=[
        part6.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry,
    ])
    return(geometry=joined.geometry)
end

def eastGallery() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=sideVault().geometry, translation=<7.41, 0.231, -6.928>, scale=<1.017, 1, 0.957>)
    part1 = transform_geometry(geometry=endVault().geometry, translation=<7.41, 0.231, -3.55>, scale=<1.017, 1, 0.957>)
    part2 = transform_geometry(geometry=bay().geometry, translation=<6.03, -2.748, -5.64>, rotation=<0, 1.5708, 0>, scale=<1, 1.02, 1>)
    part3 = transform_geometry(geometry=bay().geometry, translation=<6.03, -2.748, -2.32>, rotation=<0, 1.5708, 0>, scale=<1, 1.02, 1>)
    part4 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<8.21, -3.444, -4.853>, scale=<5.62, 0.382, 8.316>).geometry)
    part5 = eastBays()
    part6 = transform_geometry(geometry=terrace().geometry, translation=<10.896, -2.383, -7.557>, rotation=<0, 1.5708, 0>, scale=<0.82, 1, 1>)
    part7 = transform_geometry(geometry=terrace().geometry, translation=<10.896, -2.383, -4.845>, rotation=<0, 1.5708, 0>, scale=<0.82, 1, 1>)
    part8 = transform_geometry(geometry=terrace().geometry, translation=<10.896, -2.383, -2.133>, rotation=<0, 1.5708, 0>, scale=<0.82, 1, 1>)
    part9 = transform_geometry(geometry=terrace().geometry, translation=<6.666, -2.383, -0.78>, scale=<0.86, 1, 1>)
    part10 = transform_geometry(geometry=terrace().geometry, translation=<9.516, -2.383, -0.78>, scale=<0.86, 1, 1>)
    part11 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<6.619, -10.47, -4.885>, scale=<3.602, 2.752, 8.372>).geometry)
    part12 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.592, -6.025, -4.987>, scale=<1.18, 6.367, 8.122>).geometry)
    part13 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<6.964, -9.038, -4.999>, scale=<3.58, 0.17, 8.536>).geometry)
    part14 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<7.41, -2.86, -5.24>, scale=<3.39, 1.105, 6.792>).geometry)
    part15 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.63, -2.209, -3.021>, scale=<0.31, 2.361, 5.31>).geometry)
    part16 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.351, -1.196, -6.534>, scale=<2.49, 2.623, 3.984>).geometry)
    part17 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<9.562, -6.454, -0.589>, scale=<3.089, 0.122, 0.218>).geometry)
    part18 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<11.037, -6.454, -4.768>, scale=<0.215, 0.122, 8.248>).geometry)
    part19 = transform_geometry(geometry=window().geometry, translation=<11.063, -4.98, -2.1>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part20 = transform_geometry(geometry=window().geometry, translation=<11.063, -4.98, -4.71>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part21 = transform_geometry(geometry=window().geometry, translation=<11.063, -4.98, -7.32>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part22 = transform_geometry(geometry=window().geometry, translation=<11.063, -8.3, -2.1>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part23 = transform_geometry(geometry=window().geometry, translation=<11.063, -8.3, -4.71>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part24 = transform_geometry(geometry=window().geometry, translation=<11.063, -8.3, -7.32>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part25 = transform_geometry(geometry=casement().geometry, translation=<10.096, -4.98, -0.64>)
    part26 = transform_geometry(geometry=archedDoor().geometry, translation=<10.096, -11.55, -0.643>, scale=<0.94, 1.205, 1>)
    part27 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<10.096, -11.62, -0.49>, scale=<1.58, 0.18, 0.65>).geometry)
    part28 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<10.096, -10.427, -0.566>, scale=<0.911, 2.146, 0.079>).geometry)
    part29 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<10.096, -10.957, -0.514>, scale=<0.87, 0.042, 0.035>).geometry)
    part30 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<10.096, -10.427, -0.514>, scale=<0.87, 0.042, 0.035>).geometry)
    part31 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<10.096, -9.897, -0.514>, scale=<0.87, 0.042, 0.035>).geometry)
    part32 = paint_wall(shape=archReveal(wall=archReveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<7.171, -9.725, -0.027>, scale=<3.588, 4.15, 1.429>).geometry, center=<6.96, -9.465, 0.706>, size=<0.548, 1.21, 0.78>).geometry, center=<8.135, -9.465, 0.706>, size=<0.548, 1.21, 0.78>).geometry)
    part33 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<7.551, -7.596, -0.144>, scale=<2.952, 0.184, 1.835>).geometry)
    part34 = transform_geometry(geometry=lunette().geometry, translation=<6.96, -9.465, 0.706>, scale=<0.548, 1.21, 0.78>)
    part35 = transform_geometry(geometry=lunette().geometry, translation=<8.135, -9.465, 0.706>, scale=<0.548, 1.21, 0.78>)
    part36 = transform_geometry(geometry=bay().geometry, translation=<6.179, -3.551, -0.288>, scale=<0.557, 0.638, 1>)
    part37 = transform_geometry(geometry=bay().geometry, translation=<8.029, -3.551, -0.288>, scale=<0.557, 0.638, 1>)
    part38 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<7.45, -3.439, -0.612>, scale=<4.93, 0.349, 1.38>).geometry)
    part39 = transform_geometry(geometry=crossrail().geometry, translation=<7.96, -7.513, 0.584>, scale=<1.86, 1, 1>)
    part40 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<9.671, -3.428, -0.608>, scale=<2.615, 0.347, 1.373>).geometry)
    part41 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.61, -1.375, -4.885>, scale=<0.25, 3.185, 7.05>).geometry)
    part42 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.61, 0.2, -4.885>, scale=<0.29, 0.17, 7.05>).geometry)
    part43 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<7.55, -9.5, 0.812>, scale=<2.48, 0.102, 0.249>).geometry)
    part44 = transform_geometry(geometry=crossrail().geometry, translation=<6.13, -7.513, 0.584>, scale=<1.8, 1, 1>)
    part45 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.86, -7.663, 0.082>, scale=<1.47, 0.21, 1.385>).geometry)
    part46 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<7.48, -5.53, -2.91>, scale=<3.2, 4.24, 0.22>).geometry)
    part47 = transform_geometry(geometry=crossrail().geometry, translation=<5.32, -7.51, 1.49>, rotation=<0, 1.5708, 0>, scale=<1.86, 1, 1>)
    part48 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.355, -7.675, 1.56>, scale=<0.65, 0.28, 1.95>).geometry)
    part49 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.31, -1.1, -5.24>, scale=<0.9, 2.62, 6.8>).geometry)
    part50 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.31, 0.216, -5.24>, scale=<0.9, 0.115, 6.8>).geometry)
    part51 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.159, -4.762, -4.94>, scale=<1.24, 7.04, 6.58>).geometry)
    joined = join_geometry(items=[
        part40.geometry, part41.geometry, part42.geometry, part43.geometry, part44.geometry,
        part45.geometry, part46.geometry, part47.geometry, part48.geometry, part49.geometry,
        part50.geometry, part51.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry, part4.geometry, part5.geometry, part6.geometry, part7.geometry,
        part8.geometry, part9.geometry, part10.geometry, part11.geometry, part12.geometry,
        part13.geometry, part14.geometry, part15.geometry, part16.geometry, part17.geometry,
        part18.geometry, part19.geometry, part20.geometry, part21.geometry, part22.geometry,
        part23.geometry, part24.geometry, part25.geometry, part26.geometry, part27.geometry,
        part28.geometry, part29.geometry, part30.geometry, part31.geometry, part32.geometry,
        part33.geometry, part34.geometry, part35.geometry, part36.geometry, part37.geometry,
        part38.geometry, part39.geometry,
    ])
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

def descent() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.238, -1.8147, 0>, scale=<0.476, 3.62939, 5.77>).geometry)
    part1 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.238, -0.05538, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part2 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.714, -1.965, 0>, scale=<0.476, 3.32877, 5.77>).geometry)
    part3 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.714, -0.356, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part4 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.19, -2.11531, 0>, scale=<0.476, 3.02815, 5.77>).geometry)
    part5 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.19, -0.65661, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part6 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.666, -2.26562, 0>, scale=<0.476, 2.72754, 5.77>).geometry)
    part7 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.666, -0.95723, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part8 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.142, -2.41593, 0>, scale=<0.476, 2.42692, 5.77>).geometry)
    part9 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.142, -1.25785, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part10 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.618, -2.56624, 0>, scale=<0.476, 2.1263, 5.77>).geometry)
    part11 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.618, -1.55847, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part12 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.094, -2.71655, 0>, scale=<0.476, 1.82568, 5.77>).geometry)
    part13 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.094, -1.85909, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part14 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.57, -2.86686, 0>, scale=<0.476, 1.52507, 5.77>).geometry)
    part15 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.57, -2.1597, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part16 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.046, -3.01717, 0>, scale=<0.476, 1.22445, 5.77>).geometry)
    part17 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.046, -2.46032, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part18 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.522, -3.16748, 0>, scale=<0.476, 0.92383, 5.77>).geometry)
    part19 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.522, -2.76094, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part20 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.998, -3.31779, 0>, scale=<0.476, 0.62321, 5.77>).geometry)
    part21 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.998, -3.06156, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part22 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.474, -3.46809, 0>, scale=<0.476, 0.32259, 5.77>).geometry)
    part23 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.474, -3.36218, 0>, scale=<0.486, 0.11075, 5.795>).geometry)
    part24 = transform_geometry(geometry=crossrail().geometry, translation=<0.714, 0.03955, -2.82>, scale=<1.428, 0.879, 1>)
    part25 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.714, -0.3516, -2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part26 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.714, 0.01143, -2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    part27 = transform_geometry(geometry=crossrail().geometry, translation=<0.714, 0.03955, 2.82>, scale=<1.428, 0.879, 1>)
    part28 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.714, -0.3516, 2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part29 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.714, 0.01143, 2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    part30 = transform_geometry(geometry=crossrail().geometry, translation=<2.142, -0.8623, -2.82>, scale=<1.428, 0.879, 1>)
    part31 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.142, -1.25345, -2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part32 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.142, -0.89043, -2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    part33 = transform_geometry(geometry=crossrail().geometry, translation=<2.142, -0.8623, 2.82>, scale=<1.428, 0.879, 1>)
    part34 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.142, -1.25345, 2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part35 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.142, -0.89043, 2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    part36 = transform_geometry(geometry=crossrail().geometry, translation=<3.57, -1.76415, -2.82>, scale=<1.428, 0.879, 1>)
    part37 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.57, -2.15531, -2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part38 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.57, -1.79228, -2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    part39 = transform_geometry(geometry=crossrail().geometry, translation=<3.57, -1.76415, 2.82>, scale=<1.428, 0.879, 1>)
    part40 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.57, -2.15531, 2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part41 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.57, -1.79228, 2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    part42 = transform_geometry(geometry=crossrail().geometry, translation=<4.998, -2.66601, -2.82>, scale=<1.428, 0.879, 1>)
    part43 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.998, -3.05716, -2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part44 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.998, -2.69414, -2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    part45 = transform_geometry(geometry=crossrail().geometry, translation=<4.998, -2.66601, 2.82>, scale=<1.428, 0.879, 1>)
    part46 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.998, -3.05716, 2.82>, scale=<1.428, 0.78231, 0.293>).geometry)
    part47 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<4.998, -2.69414, 2.82>, scale=<1.44, 0.07384, 0.35>).geometry)
    joined = join_geometry(items=[
        part32.geometry, part33.geometry, part34.geometry, part35.geometry, part36.geometry,
        part37.geometry, part38.geometry, part39.geometry, part40.geometry, part41.geometry,
        part42.geometry, part43.geometry, part44.geometry, part45.geometry, part46.geometry,
        part47.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry, part6.geometry, part7.geometry, part8.geometry,
        part9.geometry, part10.geometry, part11.geometry, part12.geometry, part13.geometry,
        part14.geometry, part15.geometry, part16.geometry, part17.geometry, part18.geometry,
        part19.geometry, part20.geometry, part21.geometry, part22.geometry, part23.geometry,
        part24.geometry, part25.geometry, part26.geometry, part27.geometry, part28.geometry,
        part29.geometry, part30.geometry, part31.geometry,
    ])
    return(geometry=joined.geometry)
end

# Circular overlapping shingles. The exposed lower rim follows the disc beneath.
def scaleTile() -> GEOMETRY_BUNDLE:
    part0 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 0.012, 0>, scale=<0.247, 0.059, 0.201>).geometry)
    part1 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-0.035, 0.049, 0>, scale=<0.231, 0.038, 0.194>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def evenCourse() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -1.87>)
    part1 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -1.496>)
    part2 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -1.122>)
    part3 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -0.748>)
    part4 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -0.374>)
    part5 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 0>)
    part6 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 0.374>)
    part7 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 0.748>)
    part8 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 1.122>)
    part9 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 1.496>)
    part10 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 1.87>)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry, part8.geometry, part9.geometry,
        part10.geometry,
    ])
    return(geometry=joined.geometry)
end

def oddCourse() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -1.683>)
    part1 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -1.309>)
    part2 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -0.935>)
    part3 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -0.561>)
    part4 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, -0.187>)
    part5 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 0.187>)
    part6 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 0.561>)
    part7 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 0.935>)
    part8 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 1.309>)
    part9 = transform_geometry(geometry=scaleTile().geometry, translation=<0, 0, 1.683>)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry, part8.geometry, part9.geometry,
    ])
    return(geometry=joined.geometry)
end

# Each successive course shifts by half a disc and follows the saddle tangent.
def slope() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=evenCourse().geometry, translation=<0.11821, 1.75105, 0>, rotation=<0, 0, -0.65755>)
    part1 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.11821, 0.83353, 0>, scale=<0.243, 1.66705, 4.09>).geometry)
    part2 = transform_geometry(geometry=oddCourse().geometry, translation=<0.35464, 1.53748, 0>, rotation=<0, 0, -0.61928>)
    part3 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.35464, 0.72674, 0>, scale=<0.243, 1.45348, 4.09>).geometry)
    part4 = transform_geometry(geometry=evenCourse().geometry, translation=<0.59107, 1.34034, 0>, rotation=<0, 0, -0.57828>)
    part5 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.59107, 0.62817, 0>, scale=<0.243, 1.25634, 4.09>).geometry)
    part6 = transform_geometry(geometry=oddCourse().geometry, translation=<0.8275, 1.15963, 0>, rotation=<0, 0, -0.53441>)
    part7 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0.8275, 0.53781, 0>, scale=<0.243, 1.07563, 4.09>).geometry)
    part8 = transform_geometry(geometry=evenCourse().geometry, translation=<1.06393, 0.99534, 0>, rotation=<0, 0, -0.48755>)
    part9 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.06393, 0.45567, 0>, scale=<0.243, 0.91134, 4.09>).geometry)
    part10 = transform_geometry(geometry=oddCourse().geometry, translation=<1.30036, 0.84748, 0>, rotation=<0, 0, -0.43759>)
    part11 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.30036, 0.38174, 0>, scale=<0.243, 0.76348, 4.09>).geometry)
    part12 = transform_geometry(geometry=evenCourse().geometry, translation=<1.53679, 0.71605, 0>, rotation=<0, 0, -0.38450>)
    part13 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.53679, 0.31603, 0>, scale=<0.243, 0.63205, 4.09>).geometry)
    part14 = transform_geometry(geometry=oddCourse().geometry, translation=<1.77321, 0.60105, 0>, rotation=<0, 0, -0.32831>)
    part15 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.77321, 0.25853, 0>, scale=<0.243, 0.51705, 4.09>).geometry)
    part16 = transform_geometry(geometry=evenCourse().geometry, translation=<2.00964, 0.50248, 0>, rotation=<0, 0, -0.26911>)
    part17 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.00964, 0.20924, 0>, scale=<0.243, 0.41848, 4.09>).geometry)
    part18 = transform_geometry(geometry=oddCourse().geometry, translation=<2.24607, 0.42034, 0>, rotation=<0, 0, -0.20711>)
    part19 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.24607, 0.16817, 0>, scale=<0.243, 0.33634, 4.09>).geometry)
    part20 = transform_geometry(geometry=evenCourse().geometry, translation=<2.4825, 0.35463, 0>, rotation=<0, 0, -0.14262>)
    part21 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.4825, 0.13531, 0>, scale=<0.243, 0.27063, 4.09>).geometry)
    part22 = transform_geometry(geometry=oddCourse().geometry, translation=<2.71893, 0.30534, 0>, rotation=<0, 0, -0.07603>)
    part23 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.71893, 0.11067, 0>, scale=<0.243, 0.22134, 4.09>).geometry)
    part24 = transform_geometry(geometry=evenCourse().geometry, translation=<2.95536, 0.27248, 0>, rotation=<0, 0, -0.00787>)
    part25 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.95536, 0.09424, 0>, scale=<0.243, 0.18848, 4.09>).geometry)
    part26 = transform_geometry(geometry=oddCourse().geometry, translation=<3.19179, 0.25605, 0>, rotation=<0, 0, 0.06126>)
    part27 = paint_slate(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.19179, 0.08603, 0>, scale=<0.243, 0.17205, 4.09>).geometry)
    joined = join_geometry(items=[
        part24.geometry, part25.geometry, part26.geometry, part27.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry, part4.geometry, part5.geometry,
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part19.geometry, part20.geometry,
        part21.geometry, part22.geometry, part23.geometry,
    ])
    return(geometry=joined.geometry)
end

def saddle() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=slope().geometry, translation=<0, 0, 0>, scale=<1.11, 1.52838, 1>)
    part1 = transform_geometry(geometry=slope().geometry, translation=<0, 1.81, 0>, rotation=<0, 3.14159, 0>, scale=<1, 0.55, 1>)
    part2 = paint_sand(shape=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, -2.113>, handle_start=<-1.2, 2.1818, -2.113>, handle_end=<-2.36, 1.964, -2.113>, end=<-3.49, 1.91725, -2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part3 = paint_sand(shape=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, -2.113>, handle_start=<1.332, 1.03318, -2.113>, handle_end=<2.6196, 0.42795, -2.113>, end=<3.8739, 0.29803, -2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part4 = paint_sand(shape=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, 2.113>, handle_start=<-1.2, 2.1818, 2.113>, handle_end=<-2.36, 1.964, 2.113>, end=<-3.49, 1.91725, 2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part5 = paint_sand(shape=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, 2.113>, handle_start=<1.332, 1.03318, 2.113>, handle_end=<2.6196, 0.42795, 2.113>, end=<3.8739, 0.29803, 2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part6 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, -1.97>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part7 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, -1.668>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part8 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, -1.366>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part9 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, -1.064>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part10 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, -0.762>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part11 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, -0.46>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part12 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, -0.158>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part13 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, 0.144>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part14 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, 0.446>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part15 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, 0.748>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part16 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, 1.05>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part17 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, 1.352>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part18 = paint_slate(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, 1.654>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    part19 = paint_tile(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 2.853, 1.956>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry)
    joined = join_geometry(items=[
        part8.geometry, part9.geometry, part10.geometry, part11.geometry, part12.geometry,
        part13.geometry, part14.geometry, part15.geometry, part16.geometry, part17.geometry,
        part18.geometry, part19.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry, part4.geometry, part5.geometry, part6.geometry, part7.geometry,
    ])
    return(geometry=joined.geometry)
end

def loggia() -> GEOMETRY_BUNDLE:
    part0 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0, -0.422>, scale=<6.04, 2, 0.055>).geometry)
    part1 = paint_wall(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<-0.9525, -0.257, 0.314>, scale=<0.157, 1.398, 0.159>).geometry)
    part2 = paint_sand(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<-0.9525, -0.865, 0.307>, scale=<0.248, 0.125, 0.24>).geometry)
    part3 = paint_sand(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<-0.9525, 0.354, 0.307>, scale=<0.248, 0.125, 0.24>).geometry)
    part4 = paint_wall(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0.9525, -0.257, 0.314>, scale=<0.157, 1.398, 0.159>).geometry)
    part5 = paint_sand(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0.9525, -0.865, 0.307>, scale=<0.248, 0.125, 0.24>).geometry)
    part6 = paint_sand(shape=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0.9525, 0.354, 0.307>, scale=<0.248, 0.125, 0.24>).geometry)
    part7 = transform_geometry(geometry=archHead().geometry, translation=<-1.905, 1.243, 0.096>, scale=<0.575, 0.508, 0.68>)
    part8 = transform_geometry(geometry=archHead().geometry, translation=<0, 1.243, 0.096>, scale=<0.575, 0.508, 0.68>)
    part9 = transform_geometry(geometry=archHead().geometry, translation=<1.905, 1.243, 0.096>, scale=<0.575, 0.508, 0.68>)
    part10 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-2.96, 0, 0.09>, scale=<0.65, 2.43, 0.487>).geometry)
    part11 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<2.96, 0, 0.09>, scale=<0.65, 2.43, 0.487>).geometry)
    part12 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -1.006, 0.07>, scale=<6.35, 0.43, 0.54>).geometry)
    part13 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, -0.837, 0.1>, scale=<6.45, 0.115, 0.62>).geometry)
    joined = join_geometry(items=[
        part12.geometry, part13.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry, part4.geometry, part5.geometry, part6.geometry, part7.geometry,
        part8.geometry, part9.geometry, part10.geometry, part11.geometry,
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

def cellar() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=archedDoor().geometry, translation=<0, 0.908, 0>)
    part1 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.45, 0.164>, scale=<1.556, 0.9, 0.324>).geometry)
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.36, 0.474>, scale=<1.556, 0.72, 0.324>).geometry)
    part3 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.27, 0.784>, scale=<1.556, 0.54, 0.324>).geometry)
    part4 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.18, 1.094>, scale=<1.556, 0.36, 0.324>).geometry)
    part5 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<0, 0.09, 1.404>, scale=<1.556, 0.18, 0.324>).geometry)
    joined = join_geometry(items=[
        part4.geometry, part5.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry,
    ])
    return(geometry=joined.geometry)
end

def ground() -> GEOMETRY_BUNDLE:
    paving = transform_geometry(geometry=cube(size=1).mesh, translation=<0.872, -11.754, 1.225>, scale=<37.5, 0.08, 29.2>)
    paper = set_material(geometry=paving.geometry, name="ground", base_color=<0.1,0.1,0.1>, glsl="penrose_ground.glsl")
    return(geometry=paper.geometry)
end

def basementBays() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=archReveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<3.825, -10.079, 3.785>, scale=<2.85, 3.518, 11.19>).geometry, center=<3.42, -10.917, 9.402>, size=<1.195, 1.38, 1>).geometry)
    part1 = paint_wall(shape=archReveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<6.675, -10.079, 3.785>, scale=<2.85, 3.518, 11.19>).geometry, center=<6.367, -10.917, 9.402>, size=<1.195, 1.38, 1>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def forecourt() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<3.785, -9.823, -3.733>, scale=<3.692, 4.026, 4.614>).geometry)
    part1 = basementBays()
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<5.25, -8.32, 3.8>, scale=<5.85, 0.22, 11.3>).geometry)
    part3 = transform_geometry(geometry=crossrail().geometry, translation=<3.35, -8.21, 9.38>, scale=<1.9, 1, 1>)
    part4 = transform_geometry(geometry=crossrail().geometry, translation=<5.25, -8.21, 9.38>, scale=<1.9, 1, 1>)
    part5 = transform_geometry(geometry=crossrail().geometry, translation=<7.15, -8.21, 9.38>, scale=<1.9, 1, 1>)
    part6 = transform_geometry(geometry=crossrail().geometry, translation=<8.05, -8.21, -0.7>, rotation=<0, 1.5708, 0>, scale=<2.23, 1, 1>)
    part7 = transform_geometry(geometry=crossrail().geometry, translation=<8.05, -8.21, 7.16>, rotation=<0, 1.5708, 0>, scale=<1.45, 1, 1>)
    part8 = transform_geometry(geometry=crossrail().geometry, translation=<8.05, -8.21, 8.635>, rotation=<0, 1.5708, 0>, scale=<1.49, 1, 1>)
    part9 = transform_geometry(geometry=lunette().geometry, translation=<3.42, -10.917, 9.402>, scale=<1.195, 1.38, 1>)
    part10 = transform_geometry(geometry=lunette().geometry, translation=<6.367, -10.917, 9.402>, scale=<1.195, 1.38, 1>)
    part11 = transform_geometry(geometry=cellar().geometry, translation=<8.11, -11.836, 8.2>, rotation=<0, 1.5708, 0>, scale=<0.92, 1, 1>)
    part12 = ground()
    part13 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.61, -10.075, 1.83>, scale=<1.615, 3.682, 10.7>).geometry)
    part14 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.61, -8.315, 2.24>, scale=<1.625, 0.21, 9.96>).geometry)
    part15 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.513, -10.039, 7.263>, scale=<1.79, 3.58, 0.49>).geometry)
    part16 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<1.513, -8.316, 7.263>, scale=<1.79, 0.211, 0.55>).geometry)
    part17 = transform_geometry(geometry=crossrail().geometry, translation=<1.56, -8.21, 7.263>, scale=<1.74, 1, 1>)
    part18 = transform_geometry(geometry=crossrail().geometry, translation=<2.418, -8.21, 8.326>, rotation=<0, 1.5708, 0>, scale=<2.115, 1, 1>)
    joined = join_geometry(items=[
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part0.geometry, part1.geometry,
        part2.geometry, part3.geometry, part4.geometry, part5.geometry,
    ])
    return(geometry=joined.geometry)
end

def outerStairs() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=descent().geometry, translation=<8.1, -8.21, 5.474>)
    part1 = transform_geometry(geometry=apprentice().geometry, translation=<8.915, -8.51, 6.132>, rotation=<0, 1.055, 0>, scale=<0.904, 0.904, 0.904>)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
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

def gatehouse() -> GEOMETRY_BUNDLE:
    part0 = paint_wall(shape=reveal(wall=reveal(wall=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<-5.311, -1.946, 6.63>, scale=<6.628, 4.036, 3.75>).geometry, center=<-7.222, 0.316, 8.518>, size=<0.71328, 1.4935, 0.65>).geometry, center=<-4.423, -1.369, 8.531>, size=<0.8459, 0.358, 0.65>).geometry, center=<-7.22, -1.977, 8.53>, size=<0.902, 0.358, 0.65>).geometry)
    part1 = transform_geometry(geometry=saddle().geometry, translation=<-5.483, 0.093, 6.63>)
    part2 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.38, -0.55, 8.69>, scale=<0.48, 4.94, 0.51>).geometry)
    part3 = transform_geometry(geometry=casement().geometry, translation=<-7.222, 0.316, 8.518>, scale=<0.743, 1.03, 1>)
    part4 = transform_geometry(geometry=slit().geometry, translation=<-4.423, -1.369, 8.531>, scale=<0.769, 1, 1>)
    part5 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.38, 1.93, 8.69>, scale=<0.59, 0.15, 0.61>).geometry)
    part6 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.38, 2.01, 8.69>, scale=<0.29, 0.02, 0.32>).geometry)
    part7 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.38, -2.9, 8.69>, scale=<0.61, 0.24, 0.67>).geometry)
    part8 = transform_geometry(geometry=portal().geometry, translation=<-1.98, -3.012, 7.48>, rotation=<0, 1.5708, 0>, scale=<0.794, 1.022, 1>)
    part9 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.68, -3.102, 7.44>, scale=<0.72, 0.211, 1.78>).geometry)
    part10 = transform_geometry(geometry=slit().geometry, translation=<-7.22, -1.977, 8.53>, scale=<0.82, 1, 1>)
    part11 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<-7.054, 0.97, 6.63>, scale=<3.142, 1.845, 3.75>).geometry, center=<-7.222, 0.316, 8.518>, size=<0.71328, 1.4935, 0.65>).geometry)
    part12 = paint_trim(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-7.22, 1.146, 8.612>, scale=<1.49, 0.17, 0.264>).geometry)
    part13 = paint_sand(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-3.38, 2.168, 8.69>, scale=<0.155, 0.319, 0.155>).geometry)
    part14 = paint_night(shape=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-3.38, 2.33, 8.69>, scale=<0.093, 0.012, 0.093>).geometry)
    part15 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.917, -1.895, 7.14>, scale=<0.031, 2.113, 0.024>).geometry)
    part16 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.917, -1.895, 7.48>, scale=<0.031, 2.113, 0.024>).geometry)
    part17 = paint_shade(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-1.917, -1.895, 7.82>, scale=<0.031, 2.113, 0.024>).geometry)
    joined = join_geometry(items=[
        part4.geometry, part5.geometry, part6.geometry, part7.geometry, part8.geometry,
        part9.geometry, part10.geometry, part11.geometry, part12.geometry, part13.geometry,
        part14.geometry, part15.geometry, part16.geometry, part17.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry,
    ])
    return(geometry=joined.geometry)
end

def loggiaWing() -> GEOMETRY_BUNDLE:
    part0 = transform_geometry(geometry=archHead().geometry, translation=<-5.14, -5.635, 11.667>)
    part1 = transform_geometry(geometry=archHead().geometry, translation=<-1.82, -5.635, 11.667>)
    part2 = transform_geometry(geometry=archHead().geometry, translation=<-6.559, -5.635, 6.721>, rotation=<0, 1.5708, 0>)
    part3 = transform_geometry(geometry=archHead().geometry, translation=<-6.559, -5.635, 10.041>, rotation=<0, 1.5708, 0>)
    part4 = transform_geometry(geometry=archHead().geometry, translation=<-0.384, -5.635, 10.64>, rotation=<0, 1.5708, 0>, scale=<0.618, 1, 1>)
    part5 = transform_geometry(geometry=archHead().geometry, translation=<-0.384, -5.635, 8.604>, rotation=<0, 1.5708, 0>, scale=<0.613, 1, 1>)
    part6 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.725, -4.461, 8.38>, scale=<6.129, 2.461, 5.875>).geometry)
    part7 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.475, -3.13, 8.629>, scale=<6.794, 0.239, 6.539>).geometry)
    part8 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-3.475, -2.586, 11.79>, scale=<6.77, 0.86, 0.208>).geometry)
    part9 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-6.72, -2.586, 9.3>, scale=<0.212, 0.86, 5>).geometry)
    part10 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.23, -2.586, 9.3>, scale=<0.212, 0.86, 5>).geometry)
    part11 = transform_geometry(geometry=loggia().geometry, translation=<-3.472, -4.452, 11.842>)
    part12 = transform_geometry(geometry=loggia().geometry, translation=<-0.144, -4.452, 8.598>, rotation=<0, 1.5708, 0>, scale=<0.944, 1, 1>)
    part13 = transform_geometry(geometry=roundColumn().geometry, translation=<-6.559, -5.635, 11.667>)
    part14 = transform_geometry(geometry=roundColumn().geometry, translation=<-3.48, -5.635, 11.667>)
    part15 = transform_geometry(geometry=roundColumn().geometry, translation=<-0.384, -5.635, 11.667>)
    part16 = transform_geometry(geometry=roundColumn().geometry, translation=<-6.559, -5.635, 8.38>)
    part17 = transform_geometry(geometry=roundColumn().geometry, translation=<-6.559, -5.635, 5.28>)
    part18 = transform_geometry(geometry=gatehouse().geometry, translation=<0.103, 0, -0.57>)
    part19 = transform_geometry(geometry=roundColumn().geometry, translation=<-0.384, -5.635, 9.615>)
    part20 = transform_geometry(geometry=roundColumn().geometry, translation=<-0.384, -5.635, 7.59>)
    part21 = paint_wall(shape=reveal(wall=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.387, -6.75, 5.41>, scale=<0.65, 2.218, 3.552>).geometry, center=<-0.055, -6.595, 5.3>, size=<0.56, 0.733, 0.662>).geometry)
    part22 = paint_night(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.281, -6.595, 5.3>, scale=<0.045, 0.741, 0.676>).geometry)
    part23 = paint_sand(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.114, -6.971, 5.3>, scale=<0.308, 0.062, 0.76>).geometry)
    part24 = transform_geometry(geometry=brush().geometry, translation=<-2.23, -3.01, 11.31>, rotation=<0, 0.17, 0>, scale=<0.77, 0.852, 0.77>)
    part25 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.387, -6.74, 6.206>, scale=<0.656, 2.2, 0.15>).geometry)
    part26 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.36, -8.6, 4.385>, scale=<0.789, 5.99, 1.02>).geometry)
    part27 = paint_wall(shape=transform_geometry(geometry=cube(size=1).mesh, translation=<-0.41, -7.077, 7.395>, scale=<0.5, 2.64, 0.72>).geometry)
    joined = join_geometry(items=[
        part24.geometry, part25.geometry, part26.geometry, part27.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry, part4.geometry, part5.geometry,
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part19.geometry, part20.geometry,
        part21.geometry, part22.geometry, part23.geometry,
    ])
    return(geometry=joined.geometry)
end

def procession() -> GEOMETRY_BUNDLE:
    part0 = paradox()
    part1 = upstream()
    part2 = downstream()
    part3 = transform_geometry(geometry=outpour().geometry, translation=<6.75395, 3.3719, 6.32729>)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

# Castle assembly
cloisterPlacement = transform_geometry(geometry=cloister().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
westTowerPlacement = transform_geometry(geometry=westTower().geometry, translation=<0.85, -0.09649054726390546, -0.1004132133422528>, scale=<0.94, 1.125, 1.0>)
belfryPlacement = transform_geometry(geometry=belfry().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
eastGalleryPlacement = transform_geometry(geometry=eastGallery().geometry, translation=<0.7952376298093136, 0.0, -1.2786927346317847>, scale=<1.04, 1.125, 0.94>)
forecourtPlacement = transform_geometry(geometry=forecourt().geometry, translation=<0.25, 0.0, -0.43299999999999983>, scale=<0.821, 1.125, 1.18>)
loggiaWingPlacement = transform_geometry(geometry=loggiaWing().geometry, translation=<0.962, 0.3, 2.1>, scale=<0.81, 1.125, 1.0>)
processionPlacement = transform_geometry(geometry=procession().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
outerStairsPlacement = transform_geometry(geometry=outerStairs().geometry, translation=<-1.3052000000000001, 0.0, -0.9189020000000003>, scale=<1.013, 1.125, 0.923>)
castle = join_geometry(items=[
    cloisterPlacement.geometry, westTowerPlacement.geometry, belfryPlacement.geometry, eastGalleryPlacement.geometry, forecourtPlacement.geometry,
    loggiaWingPlacement.geometry, processionPlacement.geometry, outerStairsPlacement.geometry,
])
