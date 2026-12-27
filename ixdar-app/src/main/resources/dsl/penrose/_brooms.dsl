from _materials import paint_honey, paint_oak, paint_iron, paint_surf, paint_gold, paint_straw, paint_red
from _water import ribbon, spray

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
