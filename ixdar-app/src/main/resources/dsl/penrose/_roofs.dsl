from _materials import tileFinish, shadeFinish, slateFinish, trimFinish, inkFinish, sandFinish, wallFinish
from _openings import archReveal, lunette

def pantile() -> GEOMETRY_BUNDLE:
    tile = set_material(material=tileFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=7, start=<0, 0.234, -0.355>, handle_start=<0, 0.14, -0.191>, handle_end=<0, -0.163, 0.18>, end=<0, -0.234, 0.355>).geometry, radius=0.137, resolution=8, radius_closure=float_curve(points="0,0.7, 0.74,0.88, 0.9,1.04, 1,1.16").closure).geometry)
    return(geometry=tile.geometry)
end

def hip() -> GEOMETRY_BUNDLE:
    shadeBlock = set_material(geometry=cube().mesh, material=shadeFinish().material)
    tileRow1 = join_geometry(items=[
        transform_geometry(geometry=pantile().geometry, translation=<-0.125 + i * 0.25, 1.815, 0.25>).geometry for i in range(2)
    ])
    tileRow2 = join_geometry(items=[
        transform_geometry(geometry=pantile().geometry, translation=<-0.625 + i * 0.25, 1.485, 0.75>).geometry for i in range(6)
    ])
    tileRow3 = join_geometry(items=[
        transform_geometry(geometry=pantile().geometry, translation=<-1.125 + i * 0.25, 1.155, 1.25>).geometry for i in range(10)
    ])
    tileRow4 = join_geometry(items=[
        transform_geometry(geometry=pantile().geometry, translation=<-1.625 + i * 0.25, 0.825, 1.75>).geometry for i in range(14)
    ])
    tileRow5 = join_geometry(items=[
        transform_geometry(geometry=pantile().geometry, translation=<-2.125 + i * 0.25, 0.495, 2.25>).geometry for i in range(18)
    ])
    tileRow6 = join_geometry(items=[
        transform_geometry(geometry=pantile().geometry, translation=<-2.625 + i * 0.25, 0.165, 2.75>).geometry for i in range(22)
    ])
    joined = join_geometry(items=[
        tileRow1.geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, 1.691, 0.25>, rotation=<0.583, 0, 0>, scale=<0.62, 0.17, 0.64>).geometry,
        tileRow2.geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, 1.361, 0.75>, rotation=<0.583, 0, 0>, scale=<1.62, 0.17, 0.64>).geometry,
        tileRow3.geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, 1.031, 1.25>, rotation=<0.583, 0, 0>, scale=<2.62, 0.17, 0.64>).geometry,
        tileRow4.geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, 0.701, 1.75>, rotation=<0.583, 0, 0>, scale=<3.62, 0.17, 0.64>).geometry,
        tileRow5.geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, 0.371, 2.25>, rotation=<0.583, 0, 0>, scale=<4.62, 0.17, 0.64>).geometry,
        tileRow6.geometry,
        transform_geometry(geometry=shadeBlock.geometry, translation=<0, 0.041, 2.75>, rotation=<0.583, 0, 0>, scale=<5.62, 0.17, 0.64>).geometry,
        set_material(material=slateFinish().material, geometry=curve_to_mesh(curve=curve_bezier(resolution=1, start=<0, 2.09, 0>, handle_start=<0, 2.09, 0>, handle_end=<3.08, 0.02, 3.08>, end=<3.08, 0.02, 3.08>).geometry, radius=0.143, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def campanileRoof() -> GEOMETRY_BUNDLE:
    trimCoat = trimFinish()
    joined = join_geometry(items=[
        set_material(material=trimCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.104, 0>, scale=<6.2, 0.21, 6.2>).geometry).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 0, 0>).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 1.5708, 0>).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 3.14159, 0>).geometry,
        transform_geometry(geometry=hip().geometry, translation=<0, 0, 0>, rotation=<0, 4.71239, 0>).geometry,
        set_material(material=inkFinish().material, geometry=transform_geometry(geometry=cylinder(segments=12).mesh, translation=<0, 2.39, 0>, scale=<0.053, 0.731, 0.053>).geometry).geometry,
        set_material(material=trimCoat.material, geometry=transform_geometry(geometry=uv_sphere(segments=12, rings=8).mesh, translation=<0, 2.74, 0>, scale=<0.09, 0.149, 0.09>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def vaultCap() -> GEOMETRY_BUNDLE:
    sandCoat = sandFinish()
    joined = join_geometry(items=[
        set_material(material=sandCoat.material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, 0, 0>, scale=<3.4, 0.124, 3.57>).geometry).geometry,
        set_material(material=sandCoat.material, geometry=transform_geometry(geometry=bevel(geometry=cube().mesh, width=0.31, segments=6).geometry, translation=<0, -0.095, 0>, scale=<2.98, 1.67, 3.14>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def vault() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        set_material(material=wallFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry).geometry,
        vaultCap().geometry,
    ])
    return(geometry=joined.geometry)
end

def endVault() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        set_material(material=wallFinish().material, geometry=archReveal(wall=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry, center=<0, -1.205, 1.77>, size=<0.74, 0.67, 1>).geometry).geometry,
        vaultCap().geometry,
        transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>).geometry,
        transform_geometry(geometry=lunette().geometry, translation=<0, -1.205, 1.77>, scale=<0.74, 0.67, 1>).geometry,
    ])
    return(geometry=joined.geometry)
end

def sideVault() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        transform_geometry(geometry=lunette().geometry, translation=<1.668, -1.281, 0>, rotation=<0, 1.5708, 0>, scale=<0.76, 0.78, 1>).geometry,
        set_material(material=wallFinish().material, geometry=archReveal(wall=transform_geometry(geometry=cube().mesh, translation=<0, -1.27, 0>, scale=<3.32, 2.54, 3.53>).geometry, center=<1.668, -1.281, 0>, size=<0.76, 0.78, 1>, turn=<0, 1.570796, 0>).geometry).geometry,
        vaultCap().geometry,
    ])
    return(geometry=joined.geometry)
end

# Circular overlapping shingles. The exposed lower rim follows the disc beneath.
def scaleTile() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        set_material(material=slateFinish().material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<0, 0.012, 0>, scale=<0.247, 0.059, 0.201>).geometry).geometry,
        set_material(material=tileFinish().material, geometry=transform_geometry(geometry=cylinder(segments=20).mesh, translation=<-0.035, 0.049, 0>, scale=<0.231, 0.038, 0.194>).geometry).geometry,
    ])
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
    joined = join_geometry(items=[
        transform_geometry(geometry=even.geometry, translation=<2.95536, 0.27248, 0>, rotation=<0, 0, -0.00787>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<2.95536, 0.09424, 0>, scale=<0.243, 0.18848, 4.09>).geometry,
        transform_geometry(geometry=odd.geometry, translation=<3.19179, 0.25605, 0>, rotation=<0, 0, 0.06126>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<3.19179, 0.08603, 0>, scale=<0.243, 0.17205, 4.09>).geometry,
        transform_geometry(geometry=even.geometry, translation=<0.11821, 1.75105, 0>, rotation=<0, 0, -0.65755>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<0.11821, 0.83353, 0>, scale=<0.243, 1.66705, 4.09>).geometry,
        transform_geometry(geometry=odd.geometry, translation=<0.35464, 1.53748, 0>, rotation=<0, 0, -0.61928>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<0.35464, 0.72674, 0>, scale=<0.243, 1.45348, 4.09>).geometry,
        transform_geometry(geometry=even.geometry, translation=<0.59107, 1.34034, 0>, rotation=<0, 0, -0.57828>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<0.59107, 0.62817, 0>, scale=<0.243, 1.25634, 4.09>).geometry,
        transform_geometry(geometry=odd.geometry, translation=<0.8275, 1.15963, 0>, rotation=<0, 0, -0.53441>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<0.8275, 0.53781, 0>, scale=<0.243, 1.07563, 4.09>).geometry,
        transform_geometry(geometry=even.geometry, translation=<1.06393, 0.99534, 0>, rotation=<0, 0, -0.48755>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<1.06393, 0.45567, 0>, scale=<0.243, 0.91134, 4.09>).geometry,
        transform_geometry(geometry=odd.geometry, translation=<1.30036, 0.84748, 0>, rotation=<0, 0, -0.43759>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<1.30036, 0.38174, 0>, scale=<0.243, 0.76348, 4.09>).geometry,
        transform_geometry(geometry=even.geometry, translation=<1.53679, 0.71605, 0>, rotation=<0, 0, -0.38450>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<1.53679, 0.31603, 0>, scale=<0.243, 0.63205, 4.09>).geometry,
        transform_geometry(geometry=odd.geometry, translation=<1.77321, 0.60105, 0>, rotation=<0, 0, -0.32831>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<1.77321, 0.25853, 0>, scale=<0.243, 0.51705, 4.09>).geometry,
        transform_geometry(geometry=even.geometry, translation=<2.00964, 0.50248, 0>, rotation=<0, 0, -0.26911>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<2.00964, 0.20924, 0>, scale=<0.243, 0.41848, 4.09>).geometry,
        transform_geometry(geometry=odd.geometry, translation=<2.24607, 0.42034, 0>, rotation=<0, 0, -0.20711>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<2.24607, 0.16817, 0>, scale=<0.243, 0.33634, 4.09>).geometry,
        transform_geometry(geometry=even.geometry, translation=<2.4825, 0.35463, 0>, rotation=<0, 0, -0.14262>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<2.4825, 0.13531, 0>, scale=<0.243, 0.27063, 4.09>).geometry,
        transform_geometry(geometry=odd.geometry, translation=<2.71893, 0.30534, 0>, rotation=<0, 0, -0.07603>).geometry,
        transform_geometry(geometry=slateBlock.geometry, translation=<2.71893, 0.11067, 0>, scale=<0.243, 0.22134, 4.09>).geometry,
    ])
    return(geometry=joined.geometry)
end

def saddle() -> GEOMETRY_BUNDLE:
    sandCoat = sandFinish()
    slateCylinder = set_material(geometry=cylinder(segments=20).mesh, material=slateFinish().material)
    tileCylinder = set_material(geometry=cylinder(segments=20).mesh, material=tileFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -1.366>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, -1.064>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -0.762>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, -0.46>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -0.158>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 0.144>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, 0.446>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 0.748>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, 1.05>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 1.352>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, 1.654>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, 1.956>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=slope().geometry, translation=<0, 0, 0>, scale=<1.11, 1.52838, 1>).geometry,
        transform_geometry(geometry=slope().geometry, translation=<0, 1.81, 0>, rotation=<0, 3.14159, 0>, scale=<1, 0.55, 1>).geometry,
        set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, -2.113>, handle_start=<-1.2, 2.1818, -2.113>, handle_end=<-2.36, 1.964, -2.113>, end=<-3.49, 1.91725, -2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry).geometry,
        set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, -2.113>, handle_start=<1.332, 1.03318, -2.113>, handle_end=<2.6196, 0.42795, -2.113>, end=<3.8739, 0.29803, -2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry).geometry,
        set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, 2.113>, handle_start=<-1.2, 2.1818, 2.113>, handle_end=<-2.36, 1.964, 2.113>, end=<-3.49, 1.91725, 2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry).geometry,
        set_material(material=sandCoat.material, geometry=curve_to_mesh(curve=curve_bezier(resolution=10, start=<0, 2.8275, 2.113>, handle_start=<1.332, 1.03318, 2.113>, handle_end=<2.6196, 0.42795, 2.113>, end=<3.8739, 0.29803, 2.113>).geometry, radius=0.103, resolution=8, radius_closure=float_curve(points="0,1, 1,1").closure).geometry).geometry,
        transform_geometry(geometry=slateCylinder.geometry, translation=<0, 2.853, -1.97>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
        transform_geometry(geometry=tileCylinder.geometry, translation=<0, 2.853, -1.668>, rotation=<1.6668, 0, 0>, scale=<0.192, 0.334, 0.192>).geometry,
    ])
    return(geometry=joined.geometry)
end
