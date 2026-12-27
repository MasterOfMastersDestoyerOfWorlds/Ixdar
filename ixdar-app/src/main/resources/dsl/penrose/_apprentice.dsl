from _materials import paint_honey, paint_ink, paint_red, paint_gold, paint_peach, paint_foam, paint_rose, paint_blue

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
