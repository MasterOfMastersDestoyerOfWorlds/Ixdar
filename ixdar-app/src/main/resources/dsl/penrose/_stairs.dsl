from _placement import bounds_anchor
from _materials import trimFinish, sandFinish, shadeFinish, wallFinish
from _openings import reveal, window, slit, casement
from _railings import rail, ironwork, crossrail

# Level slab with a projecting nose and a vertical riser. The railing never pitches.
def tread() -> GEOMETRY_BUNDLE:
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    part0 = transform_geometry(geometry=trimBlock.geometry, translation=<0, -0.097, -1.21>, scale=<1, 0.19, 0.25>)
    part1 = transform_geometry(geometry=trimBlock.geometry, translation=<0, -0.097, 1.21>, scale=<1, 0.19, 0.25>)
    part2 = set_material(material=sandFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.061, 0>, scale=<1, 0.122, 2.6>).geometry)
    part3 = set_material(material=shadeFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<-0.496, -0.15, 0>, scale=<0.018, 0.086, 2.6>).geometry)
    part4 = transform_geometry(geometry=trimBlock.geometry, translation=<-0.48, -0.017, 0>, scale=<0.052, 0.039, 2.616>)
    part5 = transform_geometry(geometry=rail().geometry, translation=<0, 0, -1.235>)
    part6 = transform_geometry(geometry=rail().geometry, translation=<0, 0, 1.235>)
    joined = join_geometry(items=[
        part0.geometry, part1.geometry, part2.geometry, part3.geometry, part4.geometry,
        part5.geometry, part6.geometry,
    ])
    return(geometry=joined.geometry)
end

def turnSlab0() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<0, 0, -1.3>)
    rim = curve_bezier(resolution=1, start=<0, 0, -1.3>, end=<-1.3, 0, -1.3>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = set_material(material=sandFinish().material, geometry=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab1() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, -1.3>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, -1.3>, end=<0, 0, -1.3>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = set_material(material=sandFinish().material, geometry=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab2() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, 0>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, 0>, end=<1.3, 0, -1.3>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = set_material(material=sandFinish().material, geometry=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab3() -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, 1.3>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, 1.3>, end=<1.3, 0, 0>)
    loop = join_curves(curve_a=spoke.geometry, curve_b=rim.geometry, close=true)
    face = fill_curve(curves=loop.geometry)
    stone = solidify_mesh(geometry=face.geometry, thickness=0.35)
    treadTop = set_material(material=sandFinish().material, geometry=stone.geometry)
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
    wallCoat = wallFinish()
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    part0 = transform_geometry(geometry=tread().geometry, translation=<-5.33408, 0.86, -7.2>, scale=<3.36816, 1, 1>)
    part1 = transform_geometry(geometry=wallBlock.geometry, translation=<-5.33408, -0.5525, -7.2>, scale=<3.36816, 2.61, 2.6>)
    part2 = transform_geometry(geometry=tread().geometry, translation=<-2.325, 1.01, -7.2>, scale=<2.65, 1, 1>)
    part3 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-2.054, -0.4775, -6.655>, scale=<2.03, 2.76, 3.69>).geometry, center=<-2.054, -0.613, -4.802>, size=<1.1712, 2.0155, 0.65>).geometry)
    part4 = transform_geometry(geometry=tread().geometry, translation=<0.325, 1.16, -7.2>, scale=<2.65, 1, 1>)
    part5 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-0.024, -0.4025, -6.655>, scale=<2.03, 2.91, 3.69>).geometry, center=<-0.024, -0.463, -4.802>, size=<1.1712, 2.0155, 0.65>).geometry)
    part6 = transform_geometry(geometry=tread().geometry, translation=<2.975, 1.31, -7.2>, scale=<2.65, 1, 1>)
    part7 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<2.006, -0.3275, -6.655>, scale=<2.03, 3.06, 3.69>).geometry, center=<2.006, -0.313, -4.802>, size=<1.1712, 2.0155, 0.65>).geometry)
    part8 = transform_geometry(geometry=wallBlock.geometry, translation=<5.6, -0.2, -7.2>, scale=<2.6, 3.18, 2.6>)
    part9 = transform_geometry(geometry=sandBlock.geometry, translation=<5.6, 1.4, -7.2>, scale=<2.6, 0.12, 2.6>)
    part10 = transform_geometry(geometry=rail().geometry, translation=<6.835, 1.46, -7.2>, rotation=<0, -1.5708, 0>, scale=<2.5, 1, 1>)
    part11 = transform_geometry(geometry=rail().geometry, translation=<5.6, 1.46, -8.435>, rotation=<0, 0, 0>, scale=<2.5, 1, 1>)
    part12 = transform_geometry(geometry=tread().geometry, translation=<5.6, 1.62, -4.5625>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part13 = transform_geometry(geometry=wallBlock.geometry, translation=<5.6, -0.1725, -4.5625>, scale=<2.6, 3.37, 2.675>)
    part14 = transform_geometry(geometry=tread().geometry, translation=<5.6, 1.78, -1.8875>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part15 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<5.6, -0.0925, -1.8875>, scale=<2.6, 3.53, 2.675>).geometry, center=<6.91, -0.11, -1.8875>, size=<0.65, 0.4654, 1.177>).geometry)
    part16 = transform_geometry(geometry=tread().geometry, translation=<5.6, 1.94, 0.7875>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part17 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<5.6, -0.0125, 0.7875>, scale=<2.6, 3.69, 2.675>).geometry, center=<6.91, 0.05, 0.7875>, size=<0.65, 0.4654, 1.177>).geometry)
    part18 = transform_geometry(geometry=tread().geometry, translation=<5.6, 2.1, 3.4625>, rotation=<0, -1.5708, 0>, scale=<2.675, 1, 1>)
    part19 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<5.6, 0.0675, 3.4625>, scale=<2.6, 3.85, 2.675>).geometry, center=<6.91, 0.21, 3.4625>, size=<0.65, 1.9865, 1.056>).geometry)
    part20 = set_material(material=wallCoat.material, geometry=reveal(wall=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<5.6, 0.115, 6.1>, scale=<2.6, 3.91, 2.6>).geometry, center=<5.23, 0.08, 7.41>, size=<1.239, 1.697, 0.65>).geometry, center=<6.91, 0.245, 6.1>, size=<0.65, 1.58, 1.03776>).geometry)
    part21 = transform_geometry(geometry=winders().geometry, translation=<5.6, 2.26, 6.1>, rotation=<0, -1.5708, 0>)
    part22 = transform_geometry(geometry=tread().geometry, translation=<3.38125, 2.47, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part23 = transform_geometry(geometry=wallBlock.geometry, translation=<3.38125, 0.2525, 6.1>, scale=<1.8375, 4.22, 2.6>)
    part24 = transform_geometry(geometry=tread().geometry, translation=<1.54375, 2.74, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part25 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<1.54375, 0.3875, 6.1>, scale=<1.8375, 4.49, 2.6>).geometry, center=<1.647, 0.648, 7.41>, size=<1.2864, 2.2765, 0.65>).geometry)
    part26 = transform_geometry(geometry=tread().geometry, translation=<-0.29375, 3.01, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part27 = transform_geometry(geometry=wallBlock.geometry, translation=<-0.29375, 0.5225, 6.1>, scale=<1.8375, 4.76, 2.6>)
    part28 = transform_geometry(geometry=tread().geometry, translation=<-2.13125, 3.28, 6.1>, rotation=<0, 3.14159, 0>, scale=<1.8375, 1, 1>)
    part29 = set_material(material=wallCoat.material, geometry=reveal(wall=transform_geometry(geometry=cube().mesh, translation=<-2.13125, 0.6575, 6.1>, scale=<1.8375, 5.03, 2.6>).geometry, center=<-1.977, 2.066, 7.41>, size=<1.276, 0.45824, 0.65>).geometry)
    part30 = transform_geometry(geometry=wallBlock.geometry, translation=<-4.35, 0.715, 6.1>, scale=<2.6, 5.11, 2.6>)
    part31 = transform_geometry(geometry=winders().geometry, translation=<-4.35, 3.46, 6.1>, rotation=<0, 3.14159, 0>)
    part32 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.59, 4.13025>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part33 = transform_geometry(geometry=wallBlock.geometry, translation=<-4.35, 0.8125, 4.13025>, scale=<2.6, 5.34, 1.33949>)
    part34 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.65, 2.79076>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part35 = transform_geometry(geometry=wallBlock.geometry, translation=<-4.35, 0.8425, 2.79076>, scale=<2.6, 5.4, 1.33949>)
    part36 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.71, 1.45127>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part37 = transform_geometry(geometry=wallBlock.geometry, translation=<-4.35, 0.8725, 1.45127>, scale=<2.6, 5.46, 1.33949>)
    part38 = transform_geometry(geometry=tread().geometry, translation=<-4.35, 3.77, 0.11178>, rotation=<0, 1.5708, 0>, scale=<1.33949, 1, 1>)
    part39 = transform_geometry(geometry=wallBlock.geometry, translation=<-4.35, 0.9025, 0.11178>, scale=<2.6, 5.52, 1.33949>)
    part40 = transform_geometry(geometry=wallBlock.geometry, translation=<-4.35, -0.47, -4.52898>, scale=<2.6, 2.57, 2.74204>)
    part41 = transform_geometry(geometry=wallBlock.geometry, translation=<-4.35, 1, -1.85796>, scale=<2.59, 5.58, 2.59>)
    part42 = transform_geometry(geometry=sandBlock.geometry, translation=<-4.35, 3.8, -1.85796>, scale=<2.6, 0.12, 2.6>)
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
    part55 = transform_geometry(geometry=trimBlock.geometry, translation=<-2.054, 0.856, -5.356>, scale=<2.03, 0.117, 1.13>)
    part56 = transform_geometry(geometry=trimBlock.geometry, translation=<-0.024, 1.006, -5.356>, scale=<2.03, 0.117, 1.13>)
    part57 = transform_geometry(geometry=trimBlock.geometry, translation=<2.006, 1.156, -5.356>, scale=<2.03, 0.117, 1.13>)
    part58 = transform_geometry(geometry=wallBlock.geometry, translation=<3.64, -0.3275, -6.655>, scale=<1.32, 3.06, 3.69>)
    part59 = transform_geometry(geometry=wallBlock.geometry, translation=<-3.36, -0.4775, -7.2>, scale=<0.588, 2.76, 2.6>)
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

def stairStep(index: FLOAT, run: FLOAT, rise: FLOAT, width: FLOAT, depth: FLOAT) -> GEOMETRY_BUNDLE:
    height = depth - index * rise
    center = <(index + 0.5) * run, height / 2 - depth, 0>
    block = transform_geometry(geometry=cube().mesh, translation=center, scale=<run, height, width>)
    thickness = 0.11075
    tread = bounds_anchor(geometry=block.geometry, at=<0.5, 1, 0.5>, offset=<0, -thickness / 2, 0>)
    slab = transform_geometry(geometry=cube().mesh, translation=tread.point, scale=<run + 0.01, thickness, width + 0.025>)
    step = join_geometry(items=[set_material(material=wallFinish().material, geometry=block.geometry).geometry, set_material(material=trimFinish().material, geometry=slab.geometry).geometry])
    return(geometry=step.geometry)
end

def stairRail(origin: VECTOR3, length: FLOAT) -> GEOMETRY_BUNDLE:
    railing = transform_geometry(geometry=crossrail().geometry, translation=origin, scale=<length, 0.879, 1>)
    wall = transform_geometry(geometry=cube().mesh, translation=origin - <0, 0.39115, 0>, scale=<length, 0.78231, 0.293>)
    coping = transform_geometry(geometry=cube().mesh, translation=origin - <0, 0.02812, 0>, scale=<length + 0.012, 0.07384, 0.35>)
    side = join_geometry(items=[railing.geometry, set_material(material=wallFinish().material, geometry=wall.geometry).geometry, set_material(material=sandFinish().material, geometry=coping.geometry).geometry])
    return(geometry=side.geometry)
end

def railBay(index: FLOAT, run: FLOAT, rise: FLOAT, width: FLOAT) -> GEOMETRY_BUNDLE:
    length = 3 * run
    center = <(index + 0.5) * length, 0.03955 - index * 3 * rise, 0>
    inset = <0, 0, width / 2 - 0.065>
    left = stairRail(origin=center - inset, length=length)
    right = stairRail(origin=center + inset, length=length)
    both = join_geometry(items=[left.geometry, right.geometry])
    return(geometry=both.geometry)
end

def descent(run: FLOAT = 0.476, rise: FLOAT = 0.300618, width: FLOAT = 5.77) -> GEOMETRY_BUNDLE:
    bays = 4
    count = 3 * bays
    depth = count * rise + 0.021974
    steps = join_geometry(items=[
        stairStep(index=i, run=run, rise=rise, width=width, depth=depth).geometry for i in range(count)
    ])
    rails = join_geometry(items=[
        railBay(index=i, run=run, rise=rise, width=width).geometry for i in range(bays)
    ])
    flight = join_geometry(items=[steps.geometry, rails.geometry])
    return(geometry=flight.geometry)
end
