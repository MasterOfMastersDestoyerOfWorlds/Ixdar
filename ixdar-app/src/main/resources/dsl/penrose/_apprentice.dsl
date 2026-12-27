from _materials import honeyFinish, inkFinish, redFinish, peachFinish, foamFinish, blueFinish, goldFinish, roseFinish

# apprentice
def apprentice() -> GEOMETRY_BUNDLE:
    goldCoat = goldFinish()
    blueCoat = blueFinish()
    redCoat = redFinish()
    honeySphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=honeyFinish().material)
    inkSphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=inkFinish().material)
    redSphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=redCoat.material)
    peachSphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=peachFinish().material)
    foamSphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=foamFinish().material)
    blueCone = set_material(geometry=cone(segments=16).mesh, material=blueCoat.material)
    goldSphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=goldCoat.material)
    part0 = transform_geometry(geometry=honeySphere.geometry, translation=<-0.354, 0.15, 0.16>, rotation=<0, 0, -0.1>, scale=<0.335, 0.16, 0.48>)
    part1 = transform_geometry(geometry=inkSphere.geometry, translation=<-0.512, 1.99, -0.09>, scale=<0.337, 0.342, 0.15>)
    part2 = transform_geometry(geometry=honeySphere.geometry, translation=<0.354, 0.15, 0.16>, rotation=<0, 0, 0.1>, scale=<0.335, 0.16, 0.48>)
    part3 = transform_geometry(geometry=inkSphere.geometry, translation=<0.512, 1.99, -0.09>, scale=<0.337, 0.342, 0.15>)
    part4 = set_material(material=redCoat.material, geometry=transform_geometry(geometry=cone(segments=16).mesh, translation=<0, 0.78, 0>, scale=<0.745, 1.48, 0.55>).geometry)
    part5 = transform_geometry(geometry=redSphere.geometry, translation=<0, 0.958, 0>, scale=<0.432, 0.412, 0.337>)
    part6 = set_material(material=goldCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.376, minor_radius=0.044, major_segments=16, minor_segments=6).mesh, translation=<0, 0.795, 0>).geometry)
    part7 = transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.57, 0>, scale=<0.556, 0.546, 0.49>)
    part8 = transform_geometry(geometry=peachSphere.geometry, translation=<-0.155, 1.61, 0.394>, rotation=<0, 0, 0.2>, scale=<0.238, 0.334, 0.14>)
    part9 = transform_geometry(geometry=peachSphere.geometry, translation=<-0.258, 1.42, 0.385>, scale=<0.219, 0.174, 0.134>)
    part10 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.112, 1.648, 0.522>, rotation=<0, 0, 0.1>, scale=<0.103, 0.193, 0.061>)
    part11 = transform_geometry(geometry=inkSphere.geometry, translation=<-0.107, 1.609, 0.58>, scale=<0.052, 0.1, 0.033>)
    part12 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.107, 1.659, 0.611>, scale=<0.017, 0.023, 0.009>)
    part13 = transform_geometry(geometry=redSphere.geometry, translation=<-0.474, 0.900, 0>, rotation=<0, 0, 0.98>, scale=<0.234, 0.411, 0.27>)
    part14 = transform_geometry(geometry=redSphere.geometry, translation=<-0.704, 0.752, 0>, rotation=<0, 0, 0.99>, scale=<0.276, 0.154, 0.314>)
    part15 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.835, 0.585, 0.02>, rotation=<0, 0, 0.36>, scale=<0.18, 0.208, 0.114>)
    part16 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.754, 0.410, 0.024>, rotation=<0, 0, -0.256>, scale=<0.055, 0.148, 0.064>)
    part17 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.859, 0.449, 0.024>, rotation=<0, 0, 0.064>, scale=<0.055, 0.148, 0.064>)
    part18 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.964, 0.488, 0.024>, rotation=<0, 0, 0.384>, scale=<0.055, 0.148, 0.064>)
    part19 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.695, 0.578, 0.113>, rotation=<0, 0, -0.61>, scale=<0.069, 0.139, 0.061>)
    part20 = transform_geometry(geometry=peachSphere.geometry, translation=<0.155, 1.61, 0.394>, rotation=<0, 0, -0.2>, scale=<0.238, 0.334, 0.14>)
    part21 = transform_geometry(geometry=peachSphere.geometry, translation=<0.258, 1.42, 0.385>, scale=<0.219, 0.174, 0.134>)
    part22 = transform_geometry(geometry=foamSphere.geometry, translation=<0.112, 1.648, 0.522>, rotation=<0, 0, -0.1>, scale=<0.103, 0.193, 0.061>)
    part23 = transform_geometry(geometry=inkSphere.geometry, translation=<0.107, 1.609, 0.58>, scale=<0.052, 0.1, 0.033>)
    part24 = transform_geometry(geometry=foamSphere.geometry, translation=<0.107, 1.659, 0.611>, scale=<0.017, 0.023, 0.009>)
    part25 = transform_geometry(geometry=redSphere.geometry, translation=<0.474, 0.900, 0>, rotation=<0, 0, -0.98>, scale=<0.234, 0.411, 0.27>)
    part26 = transform_geometry(geometry=redSphere.geometry, translation=<0.704, 0.752, 0>, rotation=<0, 0, -0.99>, scale=<0.276, 0.154, 0.314>)
    part27 = transform_geometry(geometry=foamSphere.geometry, translation=<0.835, 0.585, 0.02>, rotation=<0, 0, -0.36>, scale=<0.18, 0.208, 0.114>)
    part28 = transform_geometry(geometry=foamSphere.geometry, translation=<0.754, 0.410, 0.024>, rotation=<0, 0, 0.256>, scale=<0.055, 0.148, 0.064>)
    part29 = transform_geometry(geometry=foamSphere.geometry, translation=<0.859, 0.449, 0.024>, rotation=<0, 0, -0.064>, scale=<0.055, 0.148, 0.064>)
    part30 = transform_geometry(geometry=foamSphere.geometry, translation=<0.964, 0.488, 0.024>, rotation=<0, 0, -0.384>, scale=<0.055, 0.148, 0.064>)
    part31 = transform_geometry(geometry=foamSphere.geometry, translation=<0.695, 0.578, 0.113>, rotation=<0, 0, 0.61>, scale=<0.069, 0.139, 0.061>)
    part32 = transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.287, 0.472>, scale=<0.165, 0.152, 0.066>)
    part33 = set_material(material=roseFinish().material, geometry=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 1.217, 0.519>, scale=<0.104, 0.055, 0.038>).geometry)
    part34 = transform_geometry(geometry=peachSphere.geometry, translation=<0, 1.436, 0.544>, scale=<0.292, 0.13, 0.206>)
    part35 = transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.506, 0.727>, scale=<0.14, 0.095, 0.099>)
    part36 = transform_geometry(geometry=foamSphere.geometry, translation=<-0.04, 1.549, 0.81>, scale=<0.036, 0.017, 0.013>)
    part37 = set_material(material=blueCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.437, minor_radius=0.082, major_segments=16, minor_segments=6).mesh, translation=<0, 2.003, 0>, rotation=<0, 0, -0.132>).geometry)
    part38 = transform_geometry(geometry=blueCone.geometry, translation=<0.109, 2.46, 0>, rotation=<0, 0, -0.237>, scale=<0.446, 1.02, 0.437>)
    part39 = transform_geometry(geometry=blueCone.geometry, translation=<0.376, 2.904, 0>, rotation=<0, 0, -1.12>, scale=<0.148, 0.556, 0.155>)
    part40 = transform_geometry(geometry=goldSphere.geometry, translation=<0.09405, 2.37647, 0.31092>, scale=<0.037, 0.039, 0.032>)
    part41 = transform_geometry(geometry=goldSphere.geometry, translation=<0.03094, 2.40407, 0.30036>, scale=<0.037, 0.039, 0.032>)
    part42 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.03673, 2.39285, 0.30465>, scale=<0.037, 0.039, 0.032>)
    part43 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.08829, 2.34624, 0.32249>, scale=<0.037, 0.039, 0.032>)
    part44 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.10799, 2.27848, 0.34843>, scale=<0.037, 0.039, 0.032>)
    part45 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.08982, 2.21027, 0.37455>, scale=<0.037, 0.039, 0.032>)
    part46 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.03931, 2.16244, 0.39285>, scale=<0.037, 0.039, 0.032>)
    part47 = transform_geometry(geometry=goldSphere.geometry, translation=<0.02808, 2.14961, 0.39777>, scale=<0.037, 0.039, 0.032>)
    part48 = transform_geometry(geometry=goldSphere.geometry, translation=<0.09179, 2.17569, 0.38778>, scale=<0.037, 0.039, 0.032>)
    part49 = transform_geometry(geometry=goldSphere.geometry, translation=<0.272, 2.436, 0.185>, scale=<0.024, 0.091, 0.022>)
    part50 = transform_geometry(geometry=goldSphere.geometry, translation=<0.272, 2.436, 0.185>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>)
    part51 = transform_geometry(geometry=goldSphere.geometry, translation=<0.272, 2.436, 0.185>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>)
    part52 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.24, 2.16, 0.273>, scale=<0.024, 0.091, 0.022>)
    part53 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.24, 2.16, 0.273>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>)
    part54 = transform_geometry(geometry=goldSphere.geometry, translation=<-0.24, 2.16, 0.273>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>)
    part55 = transform_geometry(geometry=goldSphere.geometry, translation=<0.18, 2.72, 0.15>, scale=<0.024, 0.091, 0.022>)
    part56 = transform_geometry(geometry=goldSphere.geometry, translation=<0.18, 2.72, 0.15>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>)
    part57 = transform_geometry(geometry=goldSphere.geometry, translation=<0.18, 2.72, 0.15>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>)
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
