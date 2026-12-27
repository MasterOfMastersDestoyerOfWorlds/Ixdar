from _materials import tileFinish, shadeFinish, slateFinish, trimFinish, inkFinish, sandFinish, wallFinish
from _openings import archReveal, lunette

def pantile() -> GEOMETRY_BUNDLE:
    part0 = set_material(material=tileFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=7, start=<0, 0.234, -0.355>, handle_start=<0, 0.14, -0.191>, handle_end=<0, -0.163, 0.18>, end=<0, -0.234, 0.355>).geometry, radius=0.137, resolution=8, radius_closure=float_curve(points="0,0.7, 0.74,0.88, 0.9,1.04, 1,1.16").closure).geometry)
    return(geometry=part0.geometry)
end

def hip() -> GEOMETRY_BUNDLE:
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    part0 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 1.815, 0.25>)
    part1 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 1.815, 0.25>)
    part2 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, 1.691, 0.25>, rotation=<0.583, 0, 0>, scale=<0.62, 0.17, 0.64>)
    part3 = transform_geometry(geometry=pantile().geometry, translation=<-0.625, 1.485, 0.75>)
    part4 = transform_geometry(geometry=pantile().geometry, translation=<-0.375, 1.485, 0.75>)
    part5 = transform_geometry(geometry=pantile().geometry, translation=<-0.125, 1.485, 0.75>)
    part6 = transform_geometry(geometry=pantile().geometry, translation=<0.125, 1.485, 0.75>)
    part7 = transform_geometry(geometry=pantile().geometry, translation=<0.375, 1.485, 0.75>)
    part8 = transform_geometry(geometry=pantile().geometry, translation=<0.625, 1.485, 0.75>)
    part9 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, 1.361, 0.75>, rotation=<0.583, 0, 0>, scale=<1.62, 0.17, 0.64>)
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
    part20 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, 1.031, 1.25>, rotation=<0.583, 0, 0>, scale=<2.62, 0.17, 0.64>)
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
    part35 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, 0.701, 1.75>, rotation=<0.583, 0, 0>, scale=<3.62, 0.17, 0.64>)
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
    part54 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, 0.371, 2.25>, rotation=<0.583, 0, 0>, scale=<4.62, 0.17, 0.64>)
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
    part77 = transform_geometry(geometry=shadeBlock.geometry, translation=<0, 0.041, 2.75>, rotation=<0.583, 0, 0>, scale=<5.62, 0.17, 0.64>)
    part78 = set_material(material=slateFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=1, start=<0, 2.09, 0>, handle_start=<0, 2.09, 0>, handle_end=<3.08, 0.02, 3.08>, end=<3.08, 0.02, 3.08>).geometry, radius=0.143, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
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
    trimCoat = trimFinish()
    part0 = set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.104, 0>, scale=<6.2, 0.21, 6.2>).geometry)
    part1 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0>)
    part2 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 1.5708, 0>)
    part3 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 3.14159, 0>)
    part4 = transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 4.71239, 0>)
    part5 = set_material(material=inkFinish().material, geometry=transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0, 2.39, 0>, scale=<0.053, 0.731, 0.053>).geometry)
    part6 = set_material(material=trimCoat.material, geometry=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 2.74, 0>, scale=<0.09, 0.149, 0.09>).geometry)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry,
    ])
    return(geometry=joined.geometry)
end

def vaultCap() -> GEOMETRY_BUNDLE:
    sandCoat = sandFinish()
    part0 = set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, 0>, scale=<3.4, 0.124, 3.57>).geometry)
    part1 = set_material(material=sandCoat.material, geometry=transform_geometry(geometry=bevel(geometry=cube().mesh, width=0.31, segments=6).geometry, translation=<0, -0.095, 0>, scale=<2.98, 1.67, 3.14>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def vault() -> GEOMETRY_BUNDLE:
    part0 = set_material(material=wallFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry)
    part1 = vaultCap()
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

def endVault() -> GEOMETRY_BUNDLE:
    part0 = set_material(material=wallFinish().material, geometry=archReveal(wall=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry, center=<0, -1.205, 1.77>, size=<0.74, 0.67, 1>).geometry)
    part1 = vaultCap()
    part2 = transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>)
    part3 = transform_geometry(geometry=lunette().geometry, translation=<0, -1.205, 1.77>, scale=<0.74, 0.67, 1>)
    joined = join_geometry(items=[part0.geometry, part1.geometry, part2.geometry, part3.geometry])
    return(geometry=joined.geometry)
end

def sideVault() -> GEOMETRY_BUNDLE:
    part0 = set_material(material=wallFinish().material, geometry=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry)
    part1 = vaultCap()
    part2 = transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>)
    joined = join_geometry(items=[part2.geometry, part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

# Circular overlapping shingles. The exposed lower rim follows the disc beneath.
def scaleTile() -> GEOMETRY_BUNDLE:
    part0 = set_material(material=slateFinish().material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 0.012, 0>, scale=<0.247, 0.059, 0.201>).geometry)
    part1 = set_material(material=tileFinish().material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-0.035, 0.049, 0>, scale=<0.231, 0.038, 0.194>).geometry)
    joined = join_geometry(items=[part0.geometry, part1.geometry])
    return(geometry=joined.geometry)
end

# Each successive course shifts by half a disc and follows the saddle tangent.
def slope() -> GEOMETRY_BUNDLE:
    slateBlock = set_material(geometry=cube().mesh, material=slateFinish().material)
    tile = scaleTile()
    pitch = 0.374
    even = join_geometry(items=[
        transform_geometry(geometry=tile.geometry, translation=<0, 0, (i - 5) * pitch>).geometry for i in range(11)
    ])
    odd = join_geometry(items=[
        transform_geometry(geometry=tile.geometry, translation=<0, 0, (i - 4.5) * pitch>).geometry for i in range(10)
    ])
    part0 = transform_geometry(geometry=even.geometry, translation=<0.11821, 1.75105, 0>, rotation=<0, 0, -0.65755>)
    part1 = transform_geometry(geometry=slateBlock.geometry, translation=<0.11821, 0.83353, 0>, scale=<0.243, 1.66705, 4.09>)
    part2 = transform_geometry(geometry=odd.geometry, translation=<0.35464, 1.53748, 0>, rotation=<0, 0, -0.61928>)
    part3 = transform_geometry(geometry=slateBlock.geometry, translation=<0.35464, 0.72674, 0>, scale=<0.243, 1.45348, 4.09>)
    part4 = transform_geometry(geometry=even.geometry, translation=<0.59107, 1.34034, 0>, rotation=<0, 0, -0.57828>)
    part5 = transform_geometry(geometry=slateBlock.geometry, translation=<0.59107, 0.62817, 0>, scale=<0.243, 1.25634, 4.09>)
    part6 = transform_geometry(geometry=odd.geometry, translation=<0.8275, 1.15963, 0>, rotation=<0, 0, -0.53441>)
    part7 = transform_geometry(geometry=slateBlock.geometry, translation=<0.8275, 0.53781, 0>, scale=<0.243, 1.07563, 4.09>)
    part8 = transform_geometry(geometry=even.geometry, translation=<1.06393, 0.99534, 0>, rotation=<0, 0, -0.48755>)
    part9 = transform_geometry(geometry=slateBlock.geometry, translation=<1.06393, 0.45567, 0>, scale=<0.243, 0.91134, 4.09>)
    part10 = transform_geometry(geometry=odd.geometry, translation=<1.30036, 0.84748, 0>, rotation=<0, 0, -0.43759>)
    part11 = transform_geometry(geometry=slateBlock.geometry, translation=<1.30036, 0.38174, 0>, scale=<0.243, 0.76348, 4.09>)
    part12 = transform_geometry(geometry=even.geometry, translation=<1.53679, 0.71605, 0>, rotation=<0, 0, -0.38450>)
    part13 = transform_geometry(geometry=slateBlock.geometry, translation=<1.53679, 0.31603, 0>, scale=<0.243, 0.63205, 4.09>)
    part14 = transform_geometry(geometry=odd.geometry, translation=<1.77321, 0.60105, 0>, rotation=<0, 0, -0.32831>)
    part15 = transform_geometry(geometry=slateBlock.geometry, translation=<1.77321, 0.25853, 0>, scale=<0.243, 0.51705, 4.09>)
    part16 = transform_geometry(geometry=even.geometry, translation=<2.00964, 0.50248, 0>, rotation=<0, 0, -0.26911>)
    part17 = transform_geometry(geometry=slateBlock.geometry, translation=<2.00964, 0.20924, 0>, scale=<0.243, 0.41848, 4.09>)
    part18 = transform_geometry(geometry=odd.geometry, translation=<2.24607, 0.42034, 0>, rotation=<0, 0, -0.20711>)
    part19 = transform_geometry(geometry=slateBlock.geometry, translation=<2.24607, 0.16817, 0>, scale=<0.243, 0.33634, 4.09>)
    part20 = transform_geometry(geometry=even.geometry, translation=<2.4825, 0.35463, 0>, rotation=<0, 0, -0.14262>)
    part21 = transform_geometry(geometry=slateBlock.geometry, translation=<2.4825, 0.13531, 0>, scale=<0.243, 0.27063, 4.09>)
    part22 = transform_geometry(geometry=odd.geometry, translation=<2.71893, 0.30534, 0>, rotation=<0, 0, -0.07603>)
    part23 = transform_geometry(geometry=slateBlock.geometry, translation=<2.71893, 0.11067, 0>, scale=<0.243, 0.22134, 4.09>)
    part24 = transform_geometry(geometry=even.geometry, translation=<2.95536, 0.27248, 0>, rotation=<0, 0, -0.00787>)
    part25 = transform_geometry(geometry=slateBlock.geometry, translation=<2.95536, 0.09424, 0>, scale=<0.243, 0.18848, 4.09>)
    part26 = transform_geometry(geometry=odd.geometry, translation=<3.19179, 0.25605, 0>, rotation=<0, 0, 0.06126>)
    part27 = transform_geometry(geometry=slateBlock.geometry, translation=<3.19179, 0.08603, 0>, scale=<0.243, 0.17205, 4.09>)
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
    sandCoat = sandFinish()
    slateCylinder = set_material(geometry=cylinder(segments=20).mesh, material=slateFinish().material)
    tileCylinder = set_material(geometry=cylinder(segments=20).mesh, material=tileFinish().material)
    part0 = transform_geometry(geometry=slope().geometry, translation=<0, 0, 0>, scale=<1.11, 1.52838, 1>)
    part1 = transform_geometry(geometry=slope().geometry, translation=<0, 1.81, 0>, rotation=<0, 3.14159, 0>, scale=<1, 0.55, 1>)
    part2 = set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, -2.113>, handle_start=<-1.2, 2.1818, -2.113>, handle_end=<-2.36, 1.964, -2.113>, end=<-3.49, 1.91725, -2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part3 = set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, -2.113>, handle_start=<1.332, 1.03318, -2.113>, handle_end=<2.6196, 0.42795, -2.113>, end=<3.8739, 0.29803, -2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part4 = set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, 2.113>, handle_start=<-1.2, 2.1818, 2.113>, handle_end=<-2.36, 1.964, 2.113>, end=<-3.49, 1.91725, 2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part5 = set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, 2.113>, handle_start=<1.332, 1.03318, 2.113>, handle_end=<2.6196, 0.42795, 2.113>, end=<3.8739, 0.29803, 2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry)
    part6 = transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -1.97>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part7 = transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, -1.668>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part8 = transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -1.366>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part9 = transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, -1.064>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part10 = transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -0.762>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part11 = transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, -0.46>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part12 = transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -0.158>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part13 = transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 0.144>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part14 = transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, 0.446>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part15 = transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 0.748>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part16 = transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, 1.05>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part17 = transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 1.352>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part18 = transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, 1.654>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    part19 = transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 1.956>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>)
    joined = join_geometry(items=[
        part8.geometry, part9.geometry, part10.geometry, part11.geometry, part12.geometry,
        part13.geometry, part14.geometry, part15.geometry, part16.geometry, part17.geometry,
        part18.geometry, part19.geometry, part0.geometry, part1.geometry, part2.geometry,
        part3.geometry, part4.geometry, part5.geometry, part6.geometry, part7.geometry,
    ])
    return(geometry=joined.geometry)
end
