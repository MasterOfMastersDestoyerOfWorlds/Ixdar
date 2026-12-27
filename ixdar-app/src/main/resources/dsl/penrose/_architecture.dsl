from _brooms import brush
from _materials import shadeFinish, trimFinish, sandFinish, wallFinish, slateFinish, nightFinish
from _openings import archHead, portal, reveal, window, casement, archedDoor, archReveal, lunette, slit
from _railings import rail, crossrail
from _roofs import campanileRoof, vault, sideVault, endVault, saddle

def roundColumn() -> GEOMETRY_BUNDLE:
    trimCoat = trimFinish()
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    trimCylinder = set_material(geometry=cylinder(segments=20).mesh, material=trimCoat.material)
    sandCylinder = set_material(geometry=cylinder(segments=20).mesh, material=sandFinish().material)
    part0 = set_material(material=wallFinish().material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, -4.11, 0>, scale=<0.355, 3.38, 0.29>).geometry)
    part1 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, -5.958, 0>, scale=<0.837, 0.487, 0.759>)
    part2 = set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -2.245, 0>, scale=<0.837, 0.222, 0.793>).geometry)
    part3 = transform_geometry(geometry=trimCylinder.geometry, translation=<0, -2.425, 0>, scale=<0.42, 0.167, 0.361>)
    part4 = transform_geometry(geometry=sandCylinder.geometry, translation=<0, -2.565, 0>, scale=<0.336, 0.124, 0.302>)
    part5 = transform_geometry(geometry=trimCylinder.geometry, translation=<0, -5.7, 0>, scale=<0.42, 0.167, 0.361>)
    part6 = transform_geometry(geometry=sandCylinder.geometry, translation=<0, -5.56, 0>, scale=<0.336, 0.124, 0.302>)
    part7 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, -6.259, 0>, scale=<0.904, 0.226, 0.814>)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry, part7.geometry,
    ])
    return(geometry=joined.geometry)
end

def bay() -> GEOMETRY_BUNDLE:
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    part0 = transform_geometry(geometry=wallBlock.geometry, translation=<-1.45, -4.13, 0>, scale=<0.42, 4.14, 0.65>)
    part1 = transform_geometry(geometry=trimBlock.geometry, translation=<-1.45, -6.05, 0>, scale=<0.55, 0.16, 0.78>)
    part2 = transform_geometry(geometry=trimBlock.geometry, translation=<-1.45, -2.17, 0>, scale=<0.55, 0.16, 0.78>)
    part3 = transform_geometry(geometry=trimBlock.geometry, translation=<-1.45, -2.36, 0>, scale=<0.55, 0.16, 0.78>)
    part4 = transform_geometry(geometry=shadeBlock.geometry, translation=<-1.45, -5.75, 0>, scale=<0.49, 0.62, 0.73>)
    part5 = transform_geometry(geometry=wallBlock.geometry, translation=<1.45, -4.13, 0>, scale=<0.42, 4.14, 0.65>)
    part6 = transform_geometry(geometry=trimBlock.geometry, translation=<1.45, -6.05, 0>, scale=<0.55, 0.16, 0.78>)
    part7 = transform_geometry(geometry=trimBlock.geometry, translation=<1.45, -2.17, 0>, scale=<0.55, 0.16, 0.78>)
    part8 = transform_geometry(geometry=trimBlock.geometry, translation=<1.45, -2.36, 0>, scale=<0.55, 0.16, 0.78>)
    part9 = transform_geometry(geometry=shadeBlock.geometry, translation=<1.45, -5.75, 0>, scale=<0.49, 0.62, 0.73>)
    part10 = transform_geometry(geometry=trimBlock.geometry, translation=<-1.45, -2.16, 0>, scale=<0.694, 0.166, 0.933>)
    part11 = transform_geometry(geometry=sandBlock.geometry, translation=<-1.45, -2.025, 0>, scale=<0.589, 0.118, 0.824>)
    part12 = transform_geometry(geometry=trimBlock.geometry, translation=<-1.45, -5.56, 0>, scale=<0.694, 0.166, 0.933>)
    part13 = transform_geometry(geometry=sandBlock.geometry, translation=<-1.45, -5.425, 0>, scale=<0.589, 0.118, 0.824>)
    part14 = transform_geometry(geometry=trimBlock.geometry, translation=<1.45, -2.16, 0>, scale=<0.694, 0.166, 0.933>)
    part15 = transform_geometry(geometry=sandBlock.geometry, translation=<1.45, -2.025, 0>, scale=<0.589, 0.118, 0.824>)
    part16 = transform_geometry(geometry=trimBlock.geometry, translation=<1.45, -5.56, 0>, scale=<0.694, 0.166, 0.933>)
    part17 = transform_geometry(geometry=sandBlock.geometry, translation=<1.45, -5.425, 0>, scale=<0.589, 0.118, 0.824>)
    part18 = archHead()
    joined = join_geometry(items=[
        part6.geometry, part7.geometry, part8.geometry, part9.geometry, part10.geometry,
        part11.geometry, part12.geometry, part13.geometry, part14.geometry, part15.geometry,
        part16.geometry, part17.geometry, part18.geometry, part0.geometry, part1.geometry,
        part2.geometry, part3.geometry, part4.geometry, part5.geometry,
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
    trimCoat = trimFinish()
    trimBlock = set_material(geometry=cube().mesh, material=trimCoat.material)
    trimCylinder = set_material(geometry=cylinder(segments=20).mesh, material=trimCoat.material)
    part0 = transform_geometry(geometry=trimBlock.geometry, translation=<0, 0, 0>, scale=<2.61, 0.189, 2.61>)
    part1 = transform_geometry(geometry=bay().geometry, translation=<0, 2.56, 0.932>, rotation=<0, 0, 0>, scale=<0.648, 0.414, 0.739>)
    part2 = transform_geometry(geometry=bay().geometry, translation=<0.932, 2.56, 0>, rotation=<0, 1.5708, 0>, scale=<0.648, 0.414, 0.739>)
    part3 = transform_geometry(geometry=bay().geometry, translation=<0, 2.56, -0.932>, rotation=<0, 3.14159, 0>, scale=<0.648, 0.414, 0.739>)
    part4 = transform_geometry(geometry=bay().geometry, translation=<-0.932, 2.56, 0>, rotation=<0, 4.71239, 0>, scale=<0.648, 0.414, 0.739>)
    part5 = transform_geometry(geometry=trimBlock.geometry, translation=<0, 2.64, 0>, scale=<2.61, 0.189, 2.61>)
    part6 = transform_geometry(geometry=bay().geometry, translation=<0, 4.432, 0.6524>, rotation=<0, 0, 0>, scale=<0.4536, 0.2898, 0.512>)
    part7 = transform_geometry(geometry=bay().geometry, translation=<0.6524, 4.432, 0>, rotation=<0, 1.5708, 0>, scale=<0.4536, 0.2898, 0.512>)
    part8 = transform_geometry(geometry=bay().geometry, translation=<0, 4.432, -0.6524>, rotation=<0, 3.14159, 0>, scale=<0.4536, 0.2898, 0.512>)
    part9 = transform_geometry(geometry=bay().geometry, translation=<-0.6524, 4.432, 0>, rotation=<0, 4.71239, 0>, scale=<0.4536, 0.2898, 0.512>)
    part10 = transform_geometry(geometry=campanileRoof().geometry, translation=<0, 4.521, 0>, scale=<0.392, 0.807, 0.392>)
    part11 = set_material(material=sandFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 4.422, 0>, scale=<1.965, 0.164, 1.965>).geometry)
    part12 = transform_geometry(geometry=trimCylinder.geometry, translation=<-0.082, 6.751, 0>, rotation=<0, 0, 0.312>, scale=<0.031, 0.335, 0.031>)
    part13 = transform_geometry(geometry=trimCylinder.geometry, translation=<0.082, 6.751, 0>, rotation=<0, 0, -0.312>, scale=<0.031, 0.335, 0.031>)
    joined = join_geometry(items=[
        part12.geometry, part13.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry, part4.geometry, part5.geometry, part6.geometry, part7.geometry,
        part8.geometry, part9.geometry, part10.geometry, part11.geometry,
    ])
    return(geometry=joined.geometry)
end

def terrace() -> GEOMETRY_BUNDLE:
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    part0 = set_material(material=wallFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.45, 0>, scale=<3.32, 0.9, 0.25>).geometry)
    part1 = set_material(material=trimFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, 0>, scale=<3.38, 0.115, 0.32>).geometry)
    part2 = transform_geometry(geometry=sandBlock.geometry, translation=<-1.58, -0.383, 0>, scale=<0.26, 1.12, 0.345>)
    part3 = transform_geometry(geometry=sandBlock.geometry, translation=<1.58, -0.383, 0>, scale=<0.26, 1.12, 0.345>)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

def cloister() -> GEOMETRY_BUNDLE:
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    part0 = transform_geometry(geometry=arcade().geometry, translation=<0.235, -1.77, 6.81>, scale=<0.986, 1.045, 1>)
    part1 = transform_geometry(geometry=arcade().geometry, translation=<6.21, -1.77, 0.155>, rotation=<0, 1.5708, 0>, scale=<1.018, 1.045, 1>)
    part2 = transform_geometry(geometry=arcade().geometry, translation=<-5, -1.77, 0.24>, rotation=<0, 1.5708, 0>, scale=<0.871, 1.045, 1>)
    part3 = transform_geometry(geometry=arcade().geometry, translation=<-0.2, -1.77, -6.424>, scale=<0.965, 1.045, 1>)
    part4 = transform_geometry(geometry=shadeBlock.geometry, translation=<0.19, -3.9, -2.35>, scale=<9.82, 0.32, 7.215>)
    part5 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, -2.245, -5.796>, scale=<11.03, 0.834, 0.31>)
    part6 = transform_geometry(geometry=trimBlock.geometry, translation=<0.29, -1.737, 6.81>, scale=<13.34, 0.199, 1.34>)
    part7 = transform_geometry(geometry=trimBlock.geometry, translation=<6.21, -1.737, 0>, scale=<1.34, 0.199, 13.95>)
    part8 = transform_geometry(geometry=vault().geometry, translation=<-5.369, 0.713, -10.239>)
    part9 = transform_geometry(geometry=vault().geometry, translation=<-2.049, 0.713, -10.239>)
    part10 = transform_geometry(geometry=vault().geometry, translation=<1.271, 0.713, -10.239>)
    part11 = transform_geometry(geometry=vault().geometry, translation=<4.591, 0.713, -10.239>)
    part12 = transform_geometry(geometry=shadeBlock.geometry, translation=<0.3, -2.87, -4.697>, scale=<9.061, 1.97, 0.16>)
    part13 = transform_geometry(geometry=trimBlock.geometry, translation=<0.3, -1.795, -4.6>, scale=<9.12, 0.145, 0.52>)
    part14 = transform_geometry(geometry=rail().geometry, translation=<-2.52, -1.72, -4.191>, scale=<2.91, 1, 1>)
    part15 = transform_geometry(geometry=wallBlock.geometry, translation=<-3.9, -2.7, -4.38>, scale=<0.334, 1.875, 0.264>)
    part16 = transform_geometry(geometry=rail().geometry, translation=<0.39, -1.72, -4.191>, scale=<2.91, 1, 1>)
    part17 = transform_geometry(geometry=wallBlock.geometry, translation=<-0.99, -2.7, -4.38>, scale=<0.334, 1.875, 0.264>)
    part18 = transform_geometry(geometry=rail().geometry, translation=<3.3, -1.72, -4.191>, scale=<2.91, 1, 1>)
    part19 = transform_geometry(geometry=wallBlock.geometry, translation=<1.92, -2.7, -4.38>, scale=<0.334, 1.875, 0.264>)
    part20 = transform_geometry(geometry=shadeBlock.geometry, translation=<0.2, -5.16, 1.18>, scale=<8.65, 6.1, 0.45>)
    part21 = transform_geometry(geometry=wallBlock.geometry, translation=<0.16, -2.381, -5.61>, scale=<8.27, 1.01, 0.2>)
    part22 = transform_geometry(geometry=shadeBlock.geometry, translation=<-3.83, -5.096, 3.864>, scale=<0.46, 6.228, 5.695>)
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
    trimCoat = trimFinish()
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    part0 = transform_geometry(geometry=wallBlock.geometry, translation=<-8.757, -1.71, -1.21>, scale=<4.76, 15.06, 6.18>)
    part1 = transform_geometry(geometry=campanileRoof().geometry, translation=<-8.757, 5.835, -1.21>, scale=<0.942, 1.045, 1.124>)
    part2 = transform_geometry(geometry=portal().geometry, translation=<-8.791, 3.398, 1.897>, scale=<0.77, 1, 1>)
    part3 = set_material(material=sandFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<-7.868, 3.307, 2.554>, scale=<4.7, 0.189, 1.34>).geometry)
    part4 = transform_geometry(geometry=rail().geometry, translation=<-7.868, 3.398, 3.169>, scale=<4.7, 1, 1>)
    part5 = transform_geometry(geometry=rail().geometry, translation=<-10.19, 3.398, 2.554>, rotation=<0, 1.5708, 0>, scale=<1.23, 1, 1>)
    part6 = transform_geometry(geometry=wallBlock.geometry, translation=<-8.757, 8.276, -1.21>, scale=<0.51, 0.497, 0.51>)
    part7 = set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<-8.757, 8.507, -1.21>, scale=<0.66, 0.084, 0.66>).geometry)
    part8 = set_material(material=slateFinish().material, geometry=transform_geometry(geometry=cone(segments=4).mesh, translation=<-8.757, 8.65, -1.21>, rotation=<0, 0.7854, 0>, scale=<0.47, 0.29, 0.47>).geometry)
    part9 = set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-8.757, 8.96, -1.21>, scale=<0.054, 0.439, 0.054>).geometry)
    joined = join_geometry(items=[
        part4.geometry, part5.geometry, part6.geometry, part7.geometry, part8.geometry,
        part9.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
    ])
    return(geometry=joined.geometry)
end

def eastBays() -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    part0 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<9.795, -7.62, -4.743>, scale=<1.69, 8.173, 8.16>).geometry, center=<10.096, -4.98, -0.64>, size=<0.96, 1.45, 0.65>).geometry)
    part1 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<10.841, -9.08025, -7.419>, scale=<0.402, 5.2525, 2.808>).geometry, center=<11.063, -8.3, -7.32>, size=<0.65, 1.7545, 0.8352>).geometry)
    part2 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<10.841, -9.08025, -4.71>, scale=<0.402, 5.2525, 2.61>).geometry, center=<11.063, -8.3, -4.71>, size=<0.65, 1.7545, 0.8352>).geometry)
    part3 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<10.841, -9.08025, -2.034>, scale=<0.402, 5.2525, 2.742>).geometry, center=<11.063, -8.3, -2.1>, size=<0.65, 1.7545, 0.8352>).geometry)
    part4 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<10.841, -4.99375, -7.419>, scale=<0.402, 2.9205, 2.808>).geometry, center=<11.063, -4.98, -7.32>, size=<0.65, 1.7545, 0.8352>).geometry)
    part5 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<10.841, -4.99375, -4.71>, scale=<0.402, 2.9205, 2.61>).geometry, center=<11.063, -4.98, -4.71>, size=<0.65, 1.7545, 0.8352>).geometry)
    part6 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<10.841, -4.99375, -2.034>, scale=<0.402, 2.9205, 2.742>).geometry, center=<11.063, -4.98, -2.1>, size=<0.65, 1.7545, 0.8352>).geometry)
    joined = join_geometry(items=[
        part6.geometry, part0.geometry, part1.geometry, part2.geometry, part3.geometry,
        part4.geometry, part5.geometry,
    ])
    return(geometry=joined.geometry)
end

def eastGallery() -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    part0 = transform_geometry(geometry=sideVault().geometry, translation=<7.41, 0.231, -6.928>, scale=<1.017, 1, 0.957>)
    part1 = transform_geometry(geometry=endVault().geometry, translation=<7.41, 0.231, -3.55>, scale=<1.017, 1, 0.957>)
    part2 = transform_geometry(geometry=bay().geometry, translation=<6.03, -2.748, -5.64>, rotation=<0, 1.5708, 0>, scale=<1, 1.02, 1>)
    part3 = transform_geometry(geometry=bay().geometry, translation=<6.03, -2.748, -2.32>, rotation=<0, 1.5708, 0>, scale=<1, 1.02, 1>)
    part4 = transform_geometry(geometry=sandBlock.geometry, translation=<8.21, -3.444, -4.853>, scale=<5.62, 0.382, 8.316>)
    part5 = eastBays()
    part6 = transform_geometry(geometry=terrace().geometry, translation=<10.896, -2.383, -7.557>, rotation=<0, 1.5708, 0>, scale=<0.82, 1, 1>)
    part7 = transform_geometry(geometry=terrace().geometry, translation=<10.896, -2.383, -4.845>, rotation=<0, 1.5708, 0>, scale=<0.82, 1, 1>)
    part8 = transform_geometry(geometry=terrace().geometry, translation=<10.896, -2.383, -2.133>, rotation=<0, 1.5708, 0>, scale=<0.82, 1, 1>)
    part9 = transform_geometry(geometry=terrace().geometry, translation=<6.666, -2.383, -0.78>, scale=<0.86, 1, 1>)
    part10 = transform_geometry(geometry=terrace().geometry, translation=<9.516, -2.383, -0.78>, scale=<0.86, 1, 1>)
    part11 = transform_geometry(geometry=wallBlock.geometry, translation=<6.619, -10.47, -4.885>, scale=<3.602, 2.752, 8.372>)
    part12 = transform_geometry(geometry=shadeBlock.geometry, translation=<5.592, -6.025, -4.987>, scale=<1.18, 6.367, 8.122>)
    part13 = transform_geometry(geometry=sandBlock.geometry, translation=<6.964, -9.038, -4.999>, scale=<3.58, 0.17, 8.536>)
    part14 = transform_geometry(geometry=wallBlock.geometry, translation=<7.41, -2.86, -5.24>, scale=<3.39, 1.105, 6.792>)
    part15 = transform_geometry(geometry=wallBlock.geometry, translation=<5.63, -2.209, -3.021>, scale=<0.31, 2.361, 5.31>)
    part16 = transform_geometry(geometry=wallBlock.geometry, translation=<4.351, -1.196, -6.534>, scale=<2.49, 2.623, 3.984>)
    part17 = transform_geometry(geometry=trimBlock.geometry, translation=<9.562, -6.454, -0.589>, scale=<3.089, 0.122, 0.218>)
    part18 = transform_geometry(geometry=trimBlock.geometry, translation=<11.037, -6.454, -4.768>, scale=<0.215, 0.122, 8.248>)
    part19 = transform_geometry(geometry=window().geometry, translation=<11.063, -4.98, -2.1>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part20 = transform_geometry(geometry=window().geometry, translation=<11.063, -4.98, -4.71>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part21 = transform_geometry(geometry=window().geometry, translation=<11.063, -4.98, -7.32>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part22 = transform_geometry(geometry=window().geometry, translation=<11.063, -8.3, -2.1>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part23 = transform_geometry(geometry=window().geometry, translation=<11.063, -8.3, -4.71>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part24 = transform_geometry(geometry=window().geometry, translation=<11.063, -8.3, -7.32>, rotation=<0, 1.5708, 0>, scale=<0.87, 1.21, 1>)
    part25 = transform_geometry(geometry=casement().geometry, translation=<10.096, -4.98, -0.64>)
    part26 = transform_geometry(geometry=archedDoor().geometry, translation=<10.096, -11.55, -0.643>, scale=<0.94, 1.205, 1>)
    part27 = transform_geometry(geometry=trimBlock.geometry, translation=<10.096, -11.62, -0.49>, scale=<1.58, 0.18, 0.65>)
    part28 = transform_geometry(geometry=shadeBlock.geometry, translation=<10.096, -10.427, -0.566>, scale=<0.911, 2.146, 0.079>)
    part29 = transform_geometry(geometry=wallBlock.geometry, translation=<10.096, -10.957, -0.514>, scale=<0.87, 0.042, 0.035>)
    part30 = transform_geometry(geometry=wallBlock.geometry, translation=<10.096, -10.427, -0.514>, scale=<0.87, 0.042, 0.035>)
    part31 = transform_geometry(geometry=wallBlock.geometry, translation=<10.096, -9.897, -0.514>, scale=<0.87, 0.042, 0.035>)
    part32 = set_material(material=wallCoat.material, geometry=archReveal(wall=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<7.171, -9.725, -0.027>, scale=<3.588, 4.15, 1.429>).geometry, center=<6.96, -9.465, 0.706>, size=<0.548, 1.21, 0.78>).geometry, center=<8.135, -9.465, 0.706>, size=<0.548, 1.21, 0.78>).geometry)
    part33 = transform_geometry(geometry=sandBlock.geometry, translation=<7.551, -7.596, -0.144>, scale=<2.952, 0.184, 1.835>)
    part34 = transform_geometry(geometry=lunette().geometry, translation=<6.96, -9.465, 0.706>, scale=<0.548, 1.21, 0.78>)
    part35 = transform_geometry(geometry=lunette().geometry, translation=<8.135, -9.465, 0.706>, scale=<0.548, 1.21, 0.78>)
    part36 = transform_geometry(geometry=bay().geometry, translation=<6.179, -3.551, -0.288>, scale=<0.557, 0.638, 1>)
    part37 = transform_geometry(geometry=bay().geometry, translation=<8.029, -3.551, -0.288>, scale=<0.557, 0.638, 1>)
    part38 = transform_geometry(geometry=sandBlock.geometry, translation=<7.45, -3.439, -0.612>, scale=<4.93, 0.349, 1.38>)
    part39 = transform_geometry(geometry=crossrail().geometry, translation=<7.96, -7.513, 0.584>, scale=<1.86, 1, 1>)
    part40 = transform_geometry(geometry=trimBlock.geometry, translation=<9.671, -3.428, -0.608>, scale=<2.615, 0.347, 1.373>)
    part41 = transform_geometry(geometry=shadeBlock.geometry, translation=<5.61, -1.375, -4.885>, scale=<0.25, 3.185, 7.05>)
    part42 = transform_geometry(geometry=sandBlock.geometry, translation=<5.61, 0.2, -4.885>, scale=<0.29, 0.17, 7.05>)
    part43 = transform_geometry(geometry=trimBlock.geometry, translation=<7.55, -9.5, 0.812>, scale=<2.48, 0.102, 0.249>)
    part44 = transform_geometry(geometry=crossrail().geometry, translation=<6.13, -7.513, 0.584>, scale=<1.8, 1, 1>)
    part45 = transform_geometry(geometry=sandBlock.geometry, translation=<5.86, -7.663, 0.082>, scale=<1.47, 0.21, 1.385>)
    part46 = transform_geometry(geometry=shadeBlock.geometry, translation=<7.48, -5.53, -2.91>, scale=<3.2, 4.24, 0.22>)
    part47 = transform_geometry(geometry=crossrail().geometry, translation=<5.32, -7.51, 1.49>, rotation=<0, 1.5708, 0>, scale=<1.86, 1, 1>)
    part48 = transform_geometry(geometry=sandBlock.geometry, translation=<5.355, -7.675, 1.56>, scale=<0.65, 0.28, 1.95>)
    part49 = transform_geometry(geometry=wallBlock.geometry, translation=<5.31, -1.1, -5.24>, scale=<0.9, 2.62, 6.8>)
    part50 = transform_geometry(geometry=sandBlock.geometry, translation=<5.31, 0.216, -5.24>, scale=<0.9, 0.115, 6.8>)
    part51 = transform_geometry(geometry=wallBlock.geometry, translation=<5.159, -4.762, -4.94>, scale=<1.24, 7.04, 6.58>)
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

def loggia() -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    wallCylinder = set_material(geometry=cylinder(segments=16).mesh, material=wallCoat.material)
    sandCylinder = set_material(geometry=cylinder(segments=16).mesh, material=sandFinish().material)
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    part0 = set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, -0.422>, scale=<6.04, 2, 0.055>).geometry)
    part1 = transform_geometry(geometry=wallCylinder.geometry, translation=<-0.9525, -0.257, 0.314>, scale=<0.157, 1.398, 0.159>)
    part2 = transform_geometry(geometry=sandCylinder.geometry, translation=<-0.9525, -0.865, 0.307>, scale=<0.248, 0.125, 0.24>)
    part3 = transform_geometry(geometry=sandCylinder.geometry, translation=<-0.9525, 0.354, 0.307>, scale=<0.248, 0.125, 0.24>)
    part4 = transform_geometry(geometry=wallCylinder.geometry, translation=<0.9525, -0.257, 0.314>, scale=<0.157, 1.398, 0.159>)
    part5 = transform_geometry(geometry=sandCylinder.geometry, translation=<0.9525, -0.865, 0.307>, scale=<0.248, 0.125, 0.24>)
    part6 = transform_geometry(geometry=sandCylinder.geometry, translation=<0.9525, 0.354, 0.307>, scale=<0.248, 0.125, 0.24>)
    part7 = transform_geometry(geometry=archHead().geometry, translation=<-1.905, 1.243, 0.096>, scale=<0.575, 0.508, 0.68>)
    part8 = transform_geometry(geometry=archHead().geometry, translation=<0, 1.243, 0.096>, scale=<0.575, 0.508, 0.68>)
    part9 = transform_geometry(geometry=archHead().geometry, translation=<1.905, 1.243, 0.096>, scale=<0.575, 0.508, 0.68>)
    part10 = transform_geometry(geometry=wallBlock.geometry, translation=<-2.96, 0, 0.09>, scale=<0.65, 2.43, 0.487>)
    part11 = transform_geometry(geometry=wallBlock.geometry, translation=<2.96, 0, 0.09>, scale=<0.65, 2.43, 0.487>)
    part12 = transform_geometry(geometry=wallBlock.geometry, translation=<0, -1.006, 0.07>, scale=<6.35, 0.43, 0.54>)
    part13 = set_material(material=trimFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.837, 0.1>, scale=<6.45, 0.115, 0.62>).geometry)
    joined = join_geometry(items=[
        part12.geometry, part13.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry, part4.geometry, part5.geometry, part6.geometry, part7.geometry,
        part8.geometry, part9.geometry, part10.geometry, part11.geometry,
    ])
    return(geometry=joined.geometry)
end

def cellar() -> GEOMETRY_BUNDLE:
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    part0 = transform_geometry(geometry=archedDoor().geometry, translation=<0, 0.908, 0>)
    part1 = transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.45, 0.164>, scale=<1.556, 0.9, 0.324>)
    part2 = transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.36, 0.474>, scale=<1.556, 0.72, 0.324>)
    part3 = transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.27, 0.784>, scale=<1.556, 0.54, 0.324>)
    part4 = transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.18, 1.094>, scale=<1.556, 0.36, 0.324>)
    part5 = transform_geometry(geometry=sandBlock.geometry, translation=<0, 0.09, 1.404>, scale=<1.556, 0.18, 0.324>)
    joined = join_geometry(items=[
        part4.geometry, part5.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry,
    ])
    return(geometry=joined.geometry)
end

def ground() -> GEOMETRY_BUNDLE:
    paving = transform_geometry(geometry=cube().mesh, translation=<0.872, -11.754, 1.225>, scale=<37.5, 0.08, 29.2>)
    paper = set_material(geometry=paving.geometry, name="ground", base_color=<0.1,0.1,0.1>, glsl="penrose_ground.glsl")
    return(geometry=paper.geometry)
end

def basementBays() -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    part0 = set_material(material=wallCoat.material, geometry=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<3.825, -10.079, 3.785>, scale=<2.85, 3.518, 11.19>).geometry, center=<3.42, -10.917, 9.402>, size=<1.195, 1.38, 1>).geometry)
    part1 = set_material(material=wallCoat.material, geometry=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<6.675, -10.079, 3.785>, scale=<2.85, 3.518, 11.19>).geometry, center=<6.367, -10.917, 9.402>, size=<1.195, 1.38, 1>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def forecourt() -> GEOMETRY_BUNDLE:
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    part0 = transform_geometry(geometry=wallBlock.geometry, translation=<3.785, -9.823, -3.733>, scale=<3.692, 4.026, 4.614>)
    part1 = basementBays()
    part2 = transform_geometry(geometry=sandBlock.geometry, translation=<5.25, -8.32, 3.8>, scale=<5.85, 0.22, 11.3>)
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
    part13 = transform_geometry(geometry=wallBlock.geometry, translation=<1.61, -10.075, 1.83>, scale=<1.615, 3.682, 10.7>)
    part14 = transform_geometry(geometry=sandBlock.geometry, translation=<1.61, -8.315, 2.24>, scale=<1.625, 0.21, 9.96>)
    part15 = transform_geometry(geometry=wallBlock.geometry, translation=<1.513, -10.039, 7.263>, scale=<1.79, 3.58, 0.49>)
    part16 = transform_geometry(geometry=sandBlock.geometry, translation=<1.513, -8.316, 7.263>, scale=<1.79, 0.211, 0.55>)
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

def gatehouse() -> GEOMETRY_BUNDLE:
    nightCoat = nightFinish()
    sandCoat = sandFinish()
    wallCoat = wallFinish()
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    part0 = set_material(material=wallCoat.material, geometry=reveal(wall=reveal(wall=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-5.311, -1.946, 6.63>, scale=<6.628, 4.036, 3.75>).geometry, center=<-7.222, 0.316, 8.518>, size=<0.71328, 1.4935, 0.65>).geometry, center=<-4.423, -1.369, 8.531>, size=<0.8459, 0.358, 0.65>).geometry, center=<-7.22, -1.977, 8.53>, size=<0.902, 0.358, 0.65>).geometry)
    part1 = transform_geometry(geometry=saddle().geometry, translation=<-5.483, 0.093, 6.63>)
    part2 = set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<-3.38, -0.55, 8.69>, scale=<0.48, 4.94, 0.51>).geometry)
    part3 = transform_geometry(geometry=casement().geometry, translation=<-7.222, 0.316, 8.518>, scale=<0.743, 1.03, 1>)
    part4 = transform_geometry(geometry=slit().geometry, translation=<-4.423, -1.369, 8.531>, scale=<0.769, 1, 1>)
    part5 = transform_geometry(geometry=trimBlock.geometry, translation=<-3.38, 1.93, 8.69>, scale=<0.59, 0.15, 0.61>)
    part6 = set_material(material=nightCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<-3.38, 2.01, 8.69>, scale=<0.29, 0.02, 0.32>).geometry)
    part7 = transform_geometry(geometry=trimBlock.geometry, translation=<-3.38, -2.9, 8.69>, scale=<0.61, 0.24, 0.67>)
    part8 = transform_geometry(geometry=portal().geometry, translation=<-1.98, -3.012, 7.48>, rotation=<0, 1.5708, 0>, scale=<0.794, 1.022, 1>)
    part9 = transform_geometry(geometry=trimBlock.geometry, translation=<-1.68, -3.102, 7.44>, scale=<0.72, 0.211, 1.78>)
    part10 = transform_geometry(geometry=slit().geometry, translation=<-7.22, -1.977, 8.53>, scale=<0.82, 1, 1>)
    part11 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-7.054, 0.97, 6.63>, scale=<3.142, 1.845, 3.75>).geometry, center=<-7.222, 0.316, 8.518>, size=<0.71328, 1.4935, 0.65>).geometry)
    part12 = transform_geometry(geometry=trimBlock.geometry, translation=<-7.22, 1.146, 8.612>, scale=<1.49, 0.17, 0.264>)
    part13 = set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-3.38, 2.168, 8.69>, scale=<0.155, 0.319, 0.155>).geometry)
    part14 = set_material(material=nightCoat.material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-3.38, 2.33, 8.69>, scale=<0.093, 0.012, 0.093>).geometry)
    part15 = transform_geometry(geometry=shadeBlock.geometry, translation=<-1.917, -1.895, 7.14>, scale=<0.031, 2.113, 0.024>)
    part16 = transform_geometry(geometry=shadeBlock.geometry, translation=<-1.917, -1.895, 7.48>, scale=<0.031, 2.113, 0.024>)
    part17 = transform_geometry(geometry=shadeBlock.geometry, translation=<-1.917, -1.895, 7.82>, scale=<0.031, 2.113, 0.024>)
    joined = join_geometry(items=[
        part4.geometry, part5.geometry, part6.geometry, part7.geometry, part8.geometry,
        part9.geometry, part10.geometry, part11.geometry, part12.geometry, part13.geometry,
        part14.geometry, part15.geometry, part16.geometry, part17.geometry, part0.geometry,
        part1.geometry, part2.geometry, part3.geometry,
    ])
    return(geometry=joined.geometry)
end

def loggiaWing() -> GEOMETRY_BUNDLE:
    wallCoat = wallFinish()
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    part0 = transform_geometry(geometry=archHead().geometry, translation=<-5.14, -5.635, 11.667>)
    part1 = transform_geometry(geometry=archHead().geometry, translation=<-1.82, -5.635, 11.667>)
    part2 = transform_geometry(geometry=archHead().geometry, translation=<-6.559, -5.635, 6.721>, rotation=<0, 1.5708, 0>)
    part3 = transform_geometry(geometry=archHead().geometry, translation=<-6.559, -5.635, 10.041>, rotation=<0, 1.5708, 0>)
    part4 = transform_geometry(geometry=archHead().geometry, translation=<-0.384, -5.635, 10.64>, rotation=<0, 1.5708, 0>, scale=<0.618, 1, 1>)
    part5 = transform_geometry(geometry=archHead().geometry, translation=<-0.384, -5.635, 8.604>, rotation=<0, 1.5708, 0>, scale=<0.613, 1, 1>)
    part6 = transform_geometry(geometry=wallBlock.geometry, translation=<-3.725, -4.461, 8.38>, scale=<6.129, 2.461, 5.875>)
    part7 = transform_geometry(geometry=sandBlock.geometry, translation=<-3.475, -3.13, 8.629>, scale=<6.794, 0.239, 6.539>)
    part8 = transform_geometry(geometry=wallBlock.geometry, translation=<-3.475, -2.586, 11.79>, scale=<6.77, 0.86, 0.208>)
    part9 = transform_geometry(geometry=wallBlock.geometry, translation=<-6.72, -2.586, 9.3>, scale=<0.212, 0.86, 5>)
    part10 = transform_geometry(geometry=wallBlock.geometry, translation=<-0.23, -2.586, 9.3>, scale=<0.212, 0.86, 5>)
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
    part21 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-0.387, -6.75, 5.41>, scale=<0.65, 2.218, 3.552>).geometry, center=<-0.055, -6.595, 5.3>, size=<0.56, 0.733, 0.662>).geometry)
    part22 = set_material(material=nightFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<-0.281, -6.595, 5.3>, scale=<0.045, 0.741, 0.676>).geometry)
    part23 = transform_geometry(geometry=sandBlock.geometry, translation=<-0.114, -6.971, 5.3>, scale=<0.308, 0.062, 0.76>)
    part24 = transform_geometry(geometry=brush().geometry, translation=<-2.23, -3.01, 11.31>, rotation=<0, 0.17, 0>, scale=<0.77, 0.852, 0.77>)
    part25 = transform_geometry(geometry=wallBlock.geometry, translation=<-0.387, -6.74, 6.206>, scale=<0.656, 2.2, 0.15>)
    part26 = transform_geometry(geometry=wallBlock.geometry, translation=<-0.36, -8.6, 4.385>, scale=<0.789, 5.99, 1.02>)
    part27 = transform_geometry(geometry=wallBlock.geometry, translation=<-0.41, -7.077, 7.395>, scale=<0.5, 2.64, 0.72>)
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
