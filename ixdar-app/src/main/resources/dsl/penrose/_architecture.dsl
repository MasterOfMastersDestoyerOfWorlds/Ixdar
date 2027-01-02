from _brooms import brush
from _materials import shadeFinish, trimFinish, sandFinish, wallFinish, slateFinish, nightFinish
from _openings import archHead, portal, reveal, window, casement, archedDoor, archReveal, lunette, slit
from _railings import rail, crossrail
from _roofs import campanileRoof, vault, sideVault, endVault, saddle

def roundColumn() -> GEOMETRY_BUNDLE:
    trimCoat = trimFinish()
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    trimCylinder = set_material(geometry=cylinder(segments=18).mesh, material=trimCoat.material)
    sandCylinder = set_material(geometry=cylinder(segments=18).mesh, material=sandFinish().material)
    joined = join_geometry(items=[
        set_material(material=wallFinish().material, geometry=transform_geometry(geometry=cylinder(segments=18).mesh, translation=<0, -4.11, 0>, scale=<0.355, 3.38, 0.29>).geometry).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, -5.958, 0>, scale=<0.837, 0.487, 0.759>).geometry,
        set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -2.245, 0>, scale=<0.837, 0.222, 0.793>).geometry).geometry,
        transform_geometry(geometry=trimCylinder.geometry, translation=<0, -2.425, 0>, scale=<0.42, 0.167, 0.361>).geometry,
        transform_geometry(geometry=sandCylinder.geometry, translation=<0, -2.565, 0>, scale=<0.378, 0.133, 0.318>).geometry,
        transform_geometry(geometry=trimCylinder.geometry, translation=<0, -5.7, 0>, scale=<0.42, 0.167, 0.361>).geometry,
        transform_geometry(geometry=sandCylinder.geometry, translation=<0, -5.56, 0>, scale=<0.378, 0.133, 0.318>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, -6.259, 0>, scale=<0.904, 0.226, 0.814>).geometry,
    ])
    return(geometry=joined.geometry)
end

def pier(x: FLOAT) -> GEOMETRY_BUNDLE:
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=trimBlock.geometry, translation=<x, -2.16, 0>, scale=<0.7, 0.178, 0.94>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<x, -2.025, 0>, scale=<0.589, 0.118, 0.824>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<x, -5.56, 0>, scale=<0.7, 0.178, 0.94>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<x, -5.425, 0>, scale=<0.589, 0.118, 0.824>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<x, -4.13, 0>, scale=<0.43, 4.14, 0.65>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<x, -6.05, 0>, scale=<0.58, 0.16, 0.79>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<x, -2.17, 0>, scale=<0.58, 0.16, 0.79>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<x, -2.36, 0>, scale=<0.58, 0.16, 0.79>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<x, -5.75, 0>, scale=<0.51, 0.64, 0.74>).geometry,
    ])
    return(geometry=joined.geometry)
end

def bay() -> GEOMETRY_BUNDLE:
    piers = join_geometry(items=[pier(x=(2 * i - 1) * 1.45).geometry for i in range(2)])
    joined = join_geometry(items=[piers.geometry, archHead().geometry])
    return(geometry=joined.geometry)
end

def arcade() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        transform_geometry(geometry=bay().geometry, translation=<-4.98 + i * 3.32, 0, 0>).geometry for i in range(4)
    ])
    return(geometry=joined.geometry)
end

def tower() -> GEOMETRY_BUNDLE:
    trimCoat = trimFinish()
    trimBlock = set_material(geometry=cube().mesh, material=trimCoat.material)
    trimCylinder = set_material(geometry=cylinder(segments=20).mesh, material=trimCoat.material)
    joined = join_geometry(items=[
        label_geometry(geometry=transform_geometry(geometry=trimCylinder.geometry, translation=<-0.082, 6.751, 0>, rotation=<0, 0, 0.312>, scale=<0.031, 0.335, 0.031>).geometry, labels="fitting").geometry,
        label_geometry(geometry=transform_geometry(geometry=trimCylinder.geometry, translation=<0.082, 6.751, 0>, rotation=<0, 0, -0.312>, scale=<0.031, 0.335, 0.031>).geometry, labels="fitting").geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0, 0, 0>, scale=<2.61, 0.189, 2.61>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<0, 2.56, 0.96>, rotation=<0, 0, 0>, scale=<0.648, 0.414, 0.739>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<0.96, 2.56, 0>, rotation=<0, 1.5708, 0>, scale=<0.648, 0.414, 0.739>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<0, 2.56, -0.96>, rotation=<0, 3.14159, 0>, scale=<0.648, 0.414, 0.739>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<-0.96, 2.56, 0>, rotation=<0, 4.71239, 0>, scale=<0.648, 0.414, 0.739>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0, 2.64, 0>, scale=<2.61, 0.189, 2.61>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<0, 4.432, 0.665>, rotation=<0, 0, 0>, scale=<0.4536, 0.2898, 0.512>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<0.665, 4.432, 0>, rotation=<0, 1.5708, 0>, scale=<0.4536, 0.2898, 0.512>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<0, 4.432, -0.665>, rotation=<0, 3.14159, 0>, scale=<0.4536, 0.2898, 0.512>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<-0.665, 4.432, 0>, rotation=<0, 4.71239, 0>, scale=<0.4536, 0.2898, 0.512>).geometry,
        transform_geometry(geometry=campanileRoof().geometry, translation=<0, 4.521, 0>, scale=<0.392, 0.807, 0.392>).geometry,
        set_material(material=sandFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 4.422, 0>, scale=<1.965, 0.164, 1.965>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def terrace() -> GEOMETRY_BUNDLE:
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    joined = join_geometry(items=[
        set_material(material=wallFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.45, 0>, scale=<3.35, 0.9, 0.25>).geometry).geometry,
        set_material(material=trimFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, 0>, scale=<3.38, 0.115, 0.32>).geometry).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<-1.56, -0.383, 0>, scale=<0.28, 1.12, 0.36>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<1.56, -0.383, 0>, scale=<0.28, 1.12, 0.36>).geometry,
    ])
    return(geometry=joined.geometry)
end

def balconyBay(center: FLOAT, width: FLOAT, pier: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    railing = transform_geometry(geometry=rail().geometry, translation=<center, -1.72, -5.281>, scale=<width, 1, 1>)
    support = transform_geometry(geometry=pier, translation=<center - width / 2 + 0.075, -2.7, -5.47>, scale=<0.334, 1.875, 0.282>)
    pair = join_geometry(items=[railing.geometry, support.geometry])
    return(geometry=pair.geometry)
end

def cloister(balconyWidth: FLOAT = 8.73) -> GEOMETRY_BUNDLE:
    bayWidth = balconyWidth / 3
    # The vaulted passage sits on the forecourt level, above the exterior paving.
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    floor = transform_geometry(geometry=trimBlock.geometry, translation=<0.4, -8.325, 0.15>, scale=<11.9, 0.29, 13.96>)
    ceiling = transform_geometry(geometry=wallBlock.geometry, translation=<0.4, -2.02, 5.92>, scale=<11.9, 0.3, 2.42>)
    sideCeiling = transform_geometry(geometry=wallBlock.geometry, translation=<5.325, -2.02, -1.06>, scale=<2.05, 0.3, 11.54>)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    vaults = join_geometry(items=[
        transform_geometry(geometry=vault().geometry, translation=<-5.369 + i * 3.32, 0.713, -10.239>).geometry for i in range(4)
    ])
    balcony = join_geometry(items=[
        balconyBay(center=0.39 + (i - 1) * bayWidth, width=bayWidth, pier=wallBlock.geometry).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        balcony.geometry, floor.geometry, ceiling.geometry, sideCeiling.geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<0.16, -2.381, -5.61>, scale=<8.27, 1.01, 0.2>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<-3.83, -5.096, 3.864>, scale=<0.46, 6.228, 5.695>).geometry,
        transform_geometry(geometry=arcade().geometry, translation=<0.235, -1.77, 6.81>, scale=<0.986, 1.045, 1>).geometry,
        transform_geometry(geometry=arcade().geometry, translation=<6.21, -1.77, 0.155>, rotation=<0, 1.57079633, 0>, scale=<1.018, 1.045, 1>).geometry,
        transform_geometry(geometry=arcade().geometry, translation=<-5, -1.77, 0.24>, rotation=<0, 1.5708, 0>, scale=<0.871, 1.045, 1>).geometry,
        transform_geometry(geometry=arcade().geometry, translation=<-0.2, -1.77, -6.424>, scale=<0.965, 1.045, 1>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0.19, -3.9, -2.35>, scale=<9.82, 0.32, 7.215>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, -2.245, -5.796>, scale=<11.03, 0.834, 0.31>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0.29, -1.737, 6.81>, scale=<13.34, 0.199, 1.34>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<6.21, -1.737, 0>, scale=<1.34, 0.199, 13.95>).geometry,
        vaults.geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<-1.95, -2.85625, -5.8035>, scale=<balconyWidth + 4.831, 1.9975, 0.193>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0.3, -1.795, -5.69>, scale=<balconyWidth + 0.39, 0.145, 0.54>).geometry,
    ])
    return(geometry=joined.geometry)
end

def belfry() -> GEOMETRY_BUNDLE:
    belfry = transform_geometry(geometry=tower().geometry, translation=<5.6, 1.46, -7.2>, scale=<1.1, 1.187, 1.1>)
    return(geometry=belfry.geometry)
end

def westTower() -> GEOMETRY_BUNDLE:
    trimCoat = trimFinish()
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=rail().geometry, translation=<-7.868, 3.398, 3.169>, scale=<4.7, 1, 1>).geometry,
        transform_geometry(geometry=rail().geometry, translation=<-10.19, 3.398, 2.554>, rotation=<0, 1.5708, 0>, scale=<1.23, 1, 1>).geometry,
        label_geometry(geometry=transform_geometry(geometry=wallBlock.geometry, translation=<-8.757, 8.276, -1.21>, scale=<0.51, 0.497, 0.51>).geometry, labels="fitting").geometry,
        label_geometry(geometry=set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<-8.757, 8.507, -1.21>, scale=<0.66, 0.084, 0.66>).geometry).geometry, labels="fitting").geometry,
        label_geometry(geometry=set_material(material=slateFinish().material, geometry=transform_geometry(geometry=cone(segments=4).mesh, translation=<-8.757, 8.65, -1.21>, rotation=<0, 0.7854, 0>, scale=<0.47, 0.29, 0.47>).geometry).geometry, labels="fitting").geometry,
        label_geometry(geometry=set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-8.757, 8.96, -1.21>, scale=<0.054, 0.439, 0.054>).geometry).geometry, labels="fitting").geometry,
        set_material(material=wallFinish().material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-8.757, -1.71, -1.19>, scale=<4.76, 15.06, 6.14>).geometry, center=<-8.791, 4.536, 1.88>, size=<0.977, 2.31, 0.75>).geometry).geometry,
        transform_geometry(geometry=campanileRoof().geometry, translation=<-8.757, 5.835, -1.21>, scale=<0.942, 1.045, 1.124>).geometry,
        transform_geometry(geometry=portal().geometry, translation=<-8.791, 3.398, 1.615>, scale=<0.77, 1, 1>).geometry,
        set_material(material=sandFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<-7.868, 3.307, 2.554>, scale=<4.7, 0.189, 1.34>).geometry).geometry,
        # Stop the abutment under the high landing, clear of the sightline to the low flight.
        transform_geometry(geometry=wallBlock.geometry, translation=<-6.04, 0.77, -0.275>, scale=<0.79, 5.28, 3.85>).geometry,
    ])
    return(geometry=joined.geometry)
end

# End panels include extra masonry beyond the regular window grid.
def eastPanel(center: VECTOR3, width: FLOAT, height: FLOAT, offset: VECTOR3) -> GEOMETRY_BUNDLE:
    panel = transform_geometry(geometry=cube().mesh, translation=center + offset, scale=<0.402, height + 0.008, width + 0.012>)
    recess = reveal(wall=panel.geometry, center=center, size=<0.65, 1.7545, 0.8352>)
    surface = set_material(material=wallFinish().material, geometry=recess.geometry)
    return(geometry=surface.geometry)
end

def eastBays(front: FLOAT, pitch: FLOAT, extension: FLOAT, upper: FLOAT, lower: FLOAT) -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    joined = join_geometry(items=[
        eastPanel(center=<11.063, upper, front>, width=pitch + 0.132, height=2.9205, offset=<-0.222, -0.01375, 0.066>).geometry,
        set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<9.795, -7.62, -4.743 - extension / 2>, scale=<1.69, 8.173, 8.16 + extension>).geometry, center=<10.096, upper, -0.64>, size=<0.96, 1.45, 0.65>).geometry).geometry,
        eastPanel(center=<11.063, lower, front - 2 * pitch>, width=pitch + 0.198, height=5.2525, offset=<-0.222, -0.78025, -0.099>).geometry,
        eastPanel(center=<11.063, lower, front - pitch>, width=pitch, height=5.2525, offset=<-0.222, -0.78025, 0>).geometry,
        eastPanel(center=<11.063, lower, front>, width=pitch + 0.132, height=5.2525, offset=<-0.222, -0.78025, 0.066>).geometry,
        eastPanel(center=<11.063, upper, front - 2 * pitch>, width=pitch + 0.198, height=2.9205, offset=<-0.222, -0.01375, -0.099>).geometry,
        eastPanel(center=<11.063, upper, front - pitch>, width=pitch, height=2.9205, offset=<-0.222, -0.01375, 0>).geometry,
    ])
    return(geometry=joined.geometry)
end

# Hold the front facade fixed. Each of three bays contributes the same extra depth.
def eastGallery(terraceWidth: FLOAT = 2.712) -> GEOMETRY_BUNDLE:
    extra = terraceWidth - 2.712
    extension = 3 * extra
    pitch = terraceWidth - 0.102
    front = -2.1 - extra / 2
    upper = -4.98
    lower = upper - 3.32
    roofPitch = 3.378 + extension / 2
    roofScale = 0.957 * roofPitch / 3.378
    wallCoat = wallFinish()
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    terraces = join_geometry(items=[
        transform_geometry(geometry=terrace().geometry, translation=<10.896, -2.383, -0.777 - (2.5 - i) * terraceWidth>, rotation=<0, 1.5708, 0>, scale=<0.82 + extra / 3.32, 1, 1>).geometry for i in range(3)
    ])
    upperWindows = join_geometry(items=[
        transform_geometry(geometry=window().geometry, translation=<11.063, upper, front - i * pitch>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>).geometry for i in range(3)
    ])
    lowerWindows = join_geometry(items=[
        transform_geometry(geometry=window().geometry, translation=<11.063, lower, front - i * pitch>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>).geometry for i in range(3)
    ])
    rungs = join_geometry(items=[
        transform_geometry(geometry=wallBlock.geometry, translation=<10.096, -10.957 + i * 0.53, -0.514>, scale=<0.87, 0.042, 0.035>).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        transform_geometry(geometry=trimBlock.geometry, translation=<9.671, -3.428, -0.608>, scale=<2.615, 0.347, 1.373>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<7.55, -9.5, 0.812>, scale=<2.48, 0.102, 0.249>).geometry,
        transform_geometry(geometry=crossrail().geometry, translation=<6.13, -7.513, 0.584>, scale=<1.8, 1, 1>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<5.86, -7.663, 0.082>, scale=<1.47, 0.21, 1.385>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<7.48, -5.53, -2.91>, scale=<3.2, 4.24, 0.22>).geometry,
        transform_geometry(geometry=crossrail().geometry, translation=<5.32, -7.51, 1.49>, rotation=<0, 1.5708, 0>, scale=<1.86, 1, 1>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<5.355, -7.675, 1.56>, scale=<0.65, 0.28, 1.95>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<5.159, -4.762, -4.94 - extension / 2>, scale=<1.24, 7.04, 6.58 + extension>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<5.838, -1.907, -1.033>, scale=<2.31, 0.224, 1.535>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<5.838, -2.637, -1.033>, scale=<2.31, 1.236, 1.535>).geometry,
        transform_geometry(geometry=sideVault().geometry, translation=<6.37, 0.231, -6.928 - extension * 0.75>, scale=<1.017, 1, roofScale>).geometry,
        transform_geometry(geometry=endVault().geometry, translation=<6.37, 0.231, -3.55 - extension * 0.25>, scale=<1.017, 1, roofScale>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<6.03, -2.748, -5.64 - extension * 0.75>, rotation=<0, 1.5708, 0>, scale=<1 + extension / 6.64, 1.02, 1>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<6.03, -2.748, -2.32 - extension * 0.25>, rotation=<0, 1.5708, 0>, scale=<1 + extension / 6.64, 1.02, 1>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<8.21, -3.444, -4.853 - extension / 2>, scale=<5.62, 0.382, 8.316 + extension>).geometry,
        eastBays(front=front, pitch=pitch, extension=extension, upper=upper, lower=lower).geometry,
        terraces.geometry,
        transform_geometry(geometry=terrace().geometry, translation=<6.666, -2.383, -0.78>, scale=<0.86, 1, 1>).geometry,
        transform_geometry(geometry=terrace().geometry, translation=<9.516, -2.383, -0.78>, scale=<0.86, 1, 1>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<6.619, -10.47, -4.885 - extension / 2>, scale=<3.602, 2.752, 8.372 + extension>).geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<5.592, -6.025, -4.987 - extension / 2>, scale=<1.18, 6.367, 8.122 + extension>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<6.964, -9.038, -4.999 - extension / 2>, scale=<3.58, 0.17, 8.536 + extension>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<6.37, -2.86, -5.24 - extension / 2>, scale=<3.39, 1.105, 6.792 + extension>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<9.562, -6.454, -0.589>, scale=<3.089, 0.122, 0.218>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<11.037, -6.454, -4.768 - extension / 2>, scale=<0.215, 0.122, 8.248 + extension>).geometry,
        upperWindows.geometry,
        lowerWindows.geometry,
        transform_geometry(geometry=casement().geometry, translation=<10.096, upper, -0.64>).geometry,
        transform_geometry(geometry=archedDoor().geometry, translation=<10.096, -11.55, -0.643>, scale=<0.94, 1.205, 1>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<10.096, -11.62, -0.49>, scale=<1.58, 0.18, 0.65>).geometry,
        label_geometry(geometry=transform_geometry(geometry=shadeBlock.geometry, translation=<10.096, -10.427, -0.566>, scale=<0.911, 2.146, 0.079>).geometry, labels="fitting").geometry,
        label_geometry(geometry=rungs.geometry, labels="fitting").geometry,
        set_material(material=wallCoat.material, geometry=archReveal(wall=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<7.171, -9.725, -0.027>, scale=<3.588, 4.15, 1.429>).geometry, center=<6.96, -9.465, 0.706>, size=<0.548, 1.21, 0.78>).geometry, center=<8.135, -9.465, 0.706>, size=<0.548, 1.21, 0.78>).geometry).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<7.551, -7.596, -0.144>, scale=<2.952, 0.184, 1.835>).geometry,
        transform_geometry(geometry=lunette().geometry, translation=<6.96, -9.465, 0.706>, scale=<0.548, 1.21, 0.78>).geometry,
        transform_geometry(geometry=lunette().geometry, translation=<8.135, -9.465, 0.706>, scale=<0.548, 1.21, 0.78>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<6.179, -3.551, -0.288>, scale=<0.557, 0.638, 1>).geometry,
        transform_geometry(geometry=bay().geometry, translation=<8.029, -3.551, -0.288>, scale=<0.557, 0.638, 1>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<7.45, -3.439, -0.612>, scale=<4.93, 0.349, 1.38>).geometry,
        transform_geometry(geometry=crossrail().geometry, translation=<7.96, -7.513, 0.584>, scale=<1.86, 1, 1>).geometry,
    ])
    return(geometry=joined.geometry)
end

def loggia(spacing: FLOAT = 1.905) -> GEOMETRY_BUNDLE:
    halfBay = spacing / 2
    span = 3 * spacing
    jamb = span / 2 + 0.1025
    wallCoat = wallFinish()
    wallCylinder = set_material(geometry=cylinder(segments=16).mesh, material=wallCoat.material)
    sandCylinder = set_material(geometry=cylinder(segments=16).mesh, material=sandFinish().material)
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    arches = join_geometry(items=[
        transform_geometry(geometry=archHead().geometry, translation=<(i - 1) * spacing, 1.243, 0.096>, scale=<0.575 * spacing / 1.905, 0.508, 0.68>).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        transform_geometry(geometry=wallBlock.geometry, translation=<0, -1.006, 0.07>, scale=<span + 0.635, 0.43, 0.54>).geometry,
        set_material(material=trimFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.837, 0.1>, scale=<span + 0.735, 0.115, 0.62>).geometry).geometry,
        label_geometry(geometry=set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, -0.422>, scale=<span + 0.325, 2, 0.055>).geometry).geometry, labels="fitting").geometry,
        transform_geometry(geometry=wallCylinder.geometry, translation=<-halfBay, -0.257, 0.314>, scale=<0.157, 1.398, 0.159>).geometry,
        transform_geometry(geometry=sandCylinder.geometry, translation=<-halfBay, -0.865, 0.307>, scale=<0.248, 0.125, 0.24>).geometry,
        transform_geometry(geometry=sandCylinder.geometry, translation=<-halfBay, 0.354, 0.307>, scale=<0.248, 0.125, 0.24>).geometry,
        transform_geometry(geometry=wallCylinder.geometry, translation=<halfBay, -0.257, 0.314>, scale=<0.157, 1.398, 0.159>).geometry,
        transform_geometry(geometry=sandCylinder.geometry, translation=<halfBay, -0.865, 0.307>, scale=<0.248, 0.125, 0.24>).geometry,
        transform_geometry(geometry=sandCylinder.geometry, translation=<halfBay, 0.354, 0.307>, scale=<0.248, 0.125, 0.24>).geometry,
        arches.geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<-jamb, 0, 0.09>, scale=<0.65, 2.43, 0.487>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<jamb, 0, 0.09>, scale=<0.65, 2.43, 0.487>).geometry,
    ])
    return(geometry=joined.geometry)
end

def cellar() -> GEOMETRY_BUNDLE:
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    steps = join_geometry(items=[
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.45 - i * 0.09, 0.164 + i * 0.31>, scale=<1.556, 0.9 - i * 0.18, 0.324>).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.18, 1.094>, scale=<1.556, 0.36, 0.324>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.09, 1.404>, scale=<1.556, 0.18, 0.324>).geometry,
        transform_geometry(geometry=archedDoor().geometry, translation=<0, 0.908, 0>).geometry,
        steps.geometry,
    ])
    return(geometry=joined.geometry)
end

def ground() -> GEOMETRY_BUNDLE:
    paving = transform_geometry(geometry=cube().mesh, translation=<0.872, -11.754, 1.225>, scale=<37.5, 0.08, 29.2>)
    paper = set_material(geometry=paving.geometry, name="ground", base_color=<0.975, 0.975, 0.975>, glsl="penrose_ground.glsl")
    return(geometry=label_geometry(geometry=paper.geometry, labels="fitting").geometry)
end

def basementBays() -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    joined = join_geometry(items=[
        set_material(material=wallCoat.material, geometry=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<3.825, -10.079, 3.785>, scale=<2.85, 3.518, 11.19>).geometry, center=<3.42, -10.917, 9.402>, size=<1.195, 1.38, 1>).geometry).geometry,
        set_material(material=wallCoat.material, geometry=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<6.675, -10.079, 3.785>, scale=<2.85, 3.518, 11.19>).geometry, center=<6.367, -10.917, 9.402>, size=<1.195, 1.38, 1>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def forecourt() -> GEOMETRY_BUNDLE:
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    paving = set_material(geometry=cube().mesh, material=trimFinish().material)
    railings = join_geometry(items=[
        transform_geometry(geometry=crossrail().geometry, translation=<3.35 + i * 1.9, -8.21, 9.38>, scale=<1.9, 1, 1>).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        transform_geometry(geometry=crossrail().geometry, translation=<8.05, -8.21, -0.7>, rotation=<0, 1.5708, 0>, scale=<2.23, 1, 1>).geometry,
        transform_geometry(geometry=crossrail().geometry, translation=<8.05, -8.21, 7.16>, rotation=<0, 1.5708, 0>, scale=<1.45, 1, 1>).geometry,
        transform_geometry(geometry=crossrail().geometry, translation=<8.05, -8.21, 8.635>, rotation=<0, 1.5708, 0>, scale=<1.49, 1, 1>).geometry,
        transform_geometry(geometry=lunette().geometry, translation=<3.42, -10.917, 9.402>, scale=<1.195, 1.38, 1>).geometry,
        transform_geometry(geometry=lunette().geometry, translation=<6.367, -10.917, 9.402>, scale=<1.195, 1.38, 1>).geometry,
        transform_geometry(geometry=cellar().geometry, translation=<8.085, -11.836, 8.2>, rotation=<0, 1.5708, 0>, scale=<0.92, 1, 1>).geometry,
        ground().geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<1.61, -10.075, 1.83>, scale=<1.615, 3.682, 10.7>).geometry,
        transform_geometry(geometry=paving.geometry, translation=<1.61, -8.315, 2.24>, scale=<1.625, 0.21, 9.96>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<1.513, -10.039, 7.263>, scale=<1.79, 3.58, 0.49>).geometry,
        transform_geometry(geometry=paving.geometry, translation=<1.513, -8.316, 7.263>, scale=<1.79, 0.211, 0.55>).geometry,
        transform_geometry(geometry=crossrail().geometry, translation=<1.56, -8.21, 7.263>, scale=<1.74, 1, 1>).geometry,
        transform_geometry(geometry=crossrail().geometry, translation=<2.418, -8.21, 8.326>, rotation=<0, 1.5708, 0>, scale=<2.115, 1, 1>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<3.785, -9.823, -3.733>, scale=<3.692, 4.026, 4.614>).geometry,
        basementBays().geometry,
        transform_geometry(geometry=paving.geometry, translation=<5.25, -8.32, 3.8>, scale=<5.85, 0.22, 11.3>).geometry,
        railings.geometry,
    ])
    return(geometry=joined.geometry)
end

def gatehouse() -> GEOMETRY_BUNDLE:
    nightCoat = nightFinish()
    sandCoat = sandFinish()
    wallCoat = wallFinish()
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    bars = join_geometry(items=[
        transform_geometry(geometry=shadeBlock.geometry, translation=<-2.232, -1.895, 7.14 + i * 0.34>, scale=<0.031, 2.113, 0.024>).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        transform_geometry(geometry=slit().geometry, translation=<-4.423, -1.369, 8.531>, scale=<0.769, 1, 1>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<-3.38, 1.93, 8.69>, scale=<0.59, 0.15, 0.61>).geometry,
        set_material(material=nightCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<-3.38, 2.01, 8.69>, scale=<0.29, 0.02, 0.32>).geometry).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<-3.38, -2.93, 8.69>, scale=<0.94, 0.18, 0.97>).geometry,
        set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cone(segments=4).mesh, translation=<-3.38, -2.615, 8.69>, rotation=<0, 0.785398, 0>, scale=<0.665, 0.47, 0.665>).geometry).geometry,
        transform_geometry(geometry=portal().geometry, translation=<-2.251, -3.012, 7.48>, rotation=<0, 1.5708, 0>, scale=<0.794, 1.022, 1>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<-1.68, -3.102, 7.44>, scale=<0.72, 0.211, 1.78>).geometry,
        transform_geometry(geometry=slit().geometry, translation=<-7.22, -1.977, 8.53>, scale=<0.82, 1, 1>).geometry,
        set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-3.38, 2.168, 8.69>, scale=<0.155, 0.319, 0.155>).geometry).geometry,
        set_material(material=nightCoat.material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-3.38, 2.33, 8.69>, scale=<0.093, 0.012, 0.093>).geometry).geometry,
        label_geometry(geometry=bars.geometry, labels="fitting").geometry,
        set_material(material=wallCoat.material, geometry=reveal(wall=reveal(wall=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-5.311, -1.9355, 6.63>, scale=<6.628, 4.057, 3.75>).geometry, center=<-2.011, -1.876, 7.48>, size=<0.75, 2.29, 0.984>).geometry, center=<-4.423, -1.369, 8.531>, size=<0.8459, 0.358, 0.65>).geometry, center=<-7.22, -1.977, 8.53>, size=<0.902, 0.358, 0.65>).geometry).geometry,
        transform_geometry(geometry=saddle().geometry, translation=<-5.311, 0.093, 6.63>).geometry,
        set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<-3.38, -0.38, 8.69>, scale=<0.48, 4.52, 0.51>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def loggiaWing() -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=label_geometry(geometry=brush().geometry, labels="fitting").geometry, translation=<-2.23, -3.01, 11.31>, rotation=<0, 0.17, 0>, scale=<0.77, 0.852, 0.77>).geometry,
        transform_geometry(geometry=archHead().geometry, translation=<-5.14, -5.635, 11.667>).geometry,
        transform_geometry(geometry=archHead().geometry, translation=<-1.82, -5.635, 11.667>).geometry,
        transform_geometry(geometry=archHead().geometry, translation=<-6.559, -5.635, 6.721>, rotation=<0, 1.5708, 0>).geometry,
        transform_geometry(geometry=archHead().geometry, translation=<-6.559, -5.635, 10.041>, rotation=<0, 1.5708, 0>).geometry,
        transform_geometry(geometry=archHead().geometry, translation=<-0.384, -5.635, 10.64>, rotation=<0, 1.5708, 0>, scale=<0.618, 1, 1>).geometry,
        transform_geometry(geometry=archHead().geometry, translation=<-0.384, -5.635, 8.604>, rotation=<0, 1.5708, 0>, scale=<0.613, 1, 1>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<-3.725, -4.461, 8.38>, scale=<6.129, 2.461, 5.875>).geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<-3.475, -3.13, 8.629>, scale=<6.794, 0.253, 6.539>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<-3.475, -2.416, 11.79>, scale=<6.77, 1.2, 0.208>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<-6.72, -2.416, 9.3>, scale=<0.212, 1.2, 5>).geometry,
        transform_geometry(geometry=wallBlock.geometry, translation=<-0.23, -2.416, 9.3>, scale=<0.212, 1.2, 5>).geometry,
        transform_geometry(geometry=loggia().geometry, translation=<-3.472, -4.452, 11.842>).geometry,
        transform_geometry(geometry=loggia().geometry, translation=<-0.144, -4.452, 8.598>, rotation=<0, 1.5708, 0>, scale=<0.944, 1, 1>).geometry,
        transform_geometry(geometry=roundColumn().geometry, translation=<-6.559, -5.635, 11.667>).geometry,
        transform_geometry(geometry=roundColumn().geometry, translation=<-3.48, -5.635, 11.667>).geometry,
        transform_geometry(geometry=roundColumn().geometry, translation=<-0.384, -5.635, 11.667>).geometry,
        transform_geometry(geometry=roundColumn().geometry, translation=<-6.559, -5.635, 8.38>).geometry,
        transform_geometry(geometry=roundColumn().geometry, translation=<-6.559, -5.635, 5.28>).geometry,
        transform_geometry(geometry=gatehouse().geometry, translation=<0.103, 0, -0.57>).geometry,
        transform_geometry(geometry=roundColumn().geometry, translation=<-0.384, -5.635, 9.615>).geometry,
        transform_geometry(geometry=roundColumn().geometry, translation=<-0.384, -5.635, 7.59>).geometry,
        set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-0.392, -8.7825, 5.61>, scale=<0.65, 6.295, 3.948>).geometry, center=<-0.055, -6.595, 5.3>, size=<0.56, 0.733, 0.662>).geometry).geometry,
        label_geometry(geometry=set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<-0.281, -6.595, 5.3>, scale=<0.045, 0.741, 0.676>).geometry).geometry, labels="fitting").geometry,
        transform_geometry(geometry=sandBlock.geometry, translation=<-0.114, -6.971, 5.3>, scale=<0.308, 0.062, 0.76>).geometry,
    ])
    return(geometry=joined.geometry)
end
