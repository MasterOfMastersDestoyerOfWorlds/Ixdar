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
    leftFingers = join_geometry(items=[
        transform_geometry(geometry=foamSphere.geometry, translation=<-0.754 - i * 0.105, 0.410 + i * 0.039, 0.024>, rotation=<0, 0, -0.256 + i * 0.32>, scale=<0.055, 0.148, 0.064>).geometry for i in range(3)
    ])
    rightFingers = join_geometry(items=[
        transform_geometry(geometry=foamSphere.geometry, translation=<0.754 + i * 0.105, 0.410 + i * 0.039, 0.024>, rotation=<0, 0, 0.256 - i * 0.32>, scale=<0.055, 0.148, 0.064>).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        transform_geometry(geometry=honeySphere.geometry, translation=<-0.354, 0.15, 0.16>, rotation=<0, 0, -0.1>, scale=<0.335, 0.16, 0.48>).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<-0.512, 1.99, -0.09>, scale=<0.337, 0.342, 0.15>).geometry,
        transform_geometry(geometry=honeySphere.geometry, translation=<0.354, 0.15, 0.16>, rotation=<0, 0, 0.1>, scale=<0.335, 0.16, 0.48>).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0.512, 1.99, -0.09>, scale=<0.337, 0.342, 0.15>).geometry,
        set_material(material=redCoat.material, geometry=transform_geometry(geometry=cone(segments=16).mesh, translation=<0, 0.78, 0>, scale=<0.745, 1.48, 0.55>).geometry).geometry,
        transform_geometry(geometry=redSphere.geometry, translation=<0, 0.958, 0>, scale=<0.432, 0.412, 0.337>).geometry,
        set_material(material=goldCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.376, minor_radius=0.044, major_segments=16, minor_segments=6).mesh, translation=<0, 0.795, 0>).geometry).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.57, 0>, scale=<0.556, 0.546, 0.49>).geometry,
        transform_geometry(geometry=peachSphere.geometry, translation=<-0.155, 1.61, 0.394>, rotation=<0, 0, 0.2>, scale=<0.238, 0.334, 0.14>).geometry,
        transform_geometry(geometry=peachSphere.geometry, translation=<-0.258, 1.42, 0.385>, scale=<0.219, 0.174, 0.134>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<-0.112, 1.648, 0.522>, rotation=<0, 0, 0.1>, scale=<0.103, 0.193, 0.061>).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<-0.107, 1.609, 0.58>, scale=<0.052, 0.1, 0.033>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<-0.107, 1.659, 0.611>, scale=<0.017, 0.023, 0.009>).geometry,
        transform_geometry(geometry=redSphere.geometry, translation=<-0.474, 0.900, 0>, rotation=<0, 0, 0.98>, scale=<0.234, 0.411, 0.27>).geometry,
        transform_geometry(geometry=redSphere.geometry, translation=<-0.704, 0.752, 0>, rotation=<0, 0, 0.99>, scale=<0.276, 0.154, 0.314>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<-0.835, 0.585, 0.02>, rotation=<0, 0, 0.36>, scale=<0.18, 0.208, 0.114>).geometry,
        leftFingers.geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<-0.695, 0.578, 0.113>, rotation=<0, 0, -0.61>, scale=<0.069, 0.139, 0.061>).geometry,
        transform_geometry(geometry=peachSphere.geometry, translation=<0.155, 1.61, 0.394>, rotation=<0, 0, -0.2>, scale=<0.238, 0.334, 0.14>).geometry,
        transform_geometry(geometry=peachSphere.geometry, translation=<0.258, 1.42, 0.385>, scale=<0.219, 0.174, 0.134>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<0.112, 1.648, 0.522>, rotation=<0, 0, -0.1>, scale=<0.103, 0.193, 0.061>).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0.107, 1.609, 0.58>, scale=<0.052, 0.1, 0.033>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<0.107, 1.659, 0.611>, scale=<0.017, 0.023, 0.009>).geometry,
        transform_geometry(geometry=redSphere.geometry, translation=<0.474, 0.900, 0>, rotation=<0, 0, -0.98>, scale=<0.234, 0.411, 0.27>).geometry,
        transform_geometry(geometry=redSphere.geometry, translation=<0.704, 0.752, 0>, rotation=<0, 0, -0.99>, scale=<0.276, 0.154, 0.314>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<0.835, 0.585, 0.02>, rotation=<0, 0, -0.36>, scale=<0.18, 0.208, 0.114>).geometry,
        rightFingers.geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<0.695, 0.578, 0.113>, rotation=<0, 0, 0.61>, scale=<0.069, 0.139, 0.061>).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.287, 0.472>, scale=<0.165, 0.152, 0.066>).geometry,
        set_material(material=roseFinish().material, geometry=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 1.217, 0.519>, scale=<0.104, 0.055, 0.038>).geometry).geometry,
        transform_geometry(geometry=peachSphere.geometry, translation=<0, 1.436, 0.544>, scale=<0.292, 0.13, 0.206>).geometry,
        transform_geometry(geometry=inkSphere.geometry, translation=<0, 1.506, 0.727>, scale=<0.14, 0.095, 0.099>).geometry,
        transform_geometry(geometry=foamSphere.geometry, translation=<-0.04, 1.549, 0.81>, scale=<0.036, 0.017, 0.013>).geometry,
        set_material(material=blueCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.437, minor_radius=0.082, major_segments=16, minor_segments=6).mesh, translation=<0, 2.003, 0>, rotation=<0, 0, -0.132>).geometry).geometry,
        transform_geometry(geometry=blueCone.geometry, translation=<0.109, 2.46, 0>, rotation=<0, 0, -0.237>, scale=<0.446, 1.02, 0.437>).geometry,
        transform_geometry(geometry=blueCone.geometry, translation=<0.376, 2.904, 0>, rotation=<0, 0, -1.12>, scale=<0.148, 0.556, 0.155>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.09405, 2.37647, 0.31092>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.03094, 2.40407, 0.30036>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.03673, 2.39285, 0.30465>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.08829, 2.34624, 0.32249>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.10799, 2.27848, 0.34843>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.08982, 2.21027, 0.37455>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.03931, 2.16244, 0.39285>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.02808, 2.14961, 0.39777>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.09179, 2.17569, 0.38778>, scale=<0.037, 0.039, 0.032>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.272, 2.436, 0.185>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.272, 2.436, 0.185>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.272, 2.436, 0.185>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.24, 2.16, 0.273>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.24, 2.16, 0.273>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<-0.24, 2.16, 0.273>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.18, 2.72, 0.15>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.18, 2.72, 0.15>, rotation=<0, 0, 1.0472>, scale=<0.024, 0.091, 0.022>).geometry,
        transform_geometry(geometry=goldSphere.geometry, translation=<0.18, 2.72, 0.15>, rotation=<0, 0, 2.0944>, scale=<0.024, 0.091, 0.022>).geometry,
    ])
    return(geometry=joined.geometry)
end
