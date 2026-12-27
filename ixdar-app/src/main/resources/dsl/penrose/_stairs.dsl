from _path import stairPath
from _placement import bounds_anchor
from _materials import trimFinish, sandFinish, shadeFinish, wallFinish
from _openings import reveal, window, slit, casement
from _railings import rail, ironwork, crossrail

# Level slab with a projecting nose and a vertical riser. The railing never pitches.
def tread() -> GEOMETRY_BUNDLE:
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    joined = join_geometry(items=[
        transform_geometry(geometry=trimBlock.geometry, translation=<0, -0.097, -1.21>, scale=<1, 0.19, 0.25>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0, -0.097, 1.21>, scale=<1, 0.19, 0.25>).geometry,
        set_material(material=sandFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<0, -0.061, 0>, scale=<1, 0.122, 2.6>).geometry).geometry,
        set_material(material=shadeFinish().material, geometry=transform_geometry(geometry=cube().mesh, translation=<-0.496, -0.15, 0>, scale=<0.018, 0.086, 2.6>).geometry).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<-0.48, -0.017, 0>, scale=<0.052, 0.039, 2.616>).geometry,
        transform_geometry(geometry=rail().geometry, translation=<0, 0, -1.235>).geometry,
        transform_geometry(geometry=rail().geometry, translation=<0, 0, 1.235>).geometry,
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

def winders(riseScale: FLOAT) -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        transform_geometry(geometry=turnSlab0().geometry, translation=<0, -0.105 * riseScale, 0>).geometry,
        transform_geometry(geometry=ironwork().geometry, translation=<-0.6175, -0.105 * riseScale, -1.235>, scale=<1.24, 1, 1>).geometry,
        transform_geometry(geometry=turnSlab1().geometry, translation=<0, -0.035 * riseScale, 0>).geometry,
        transform_geometry(geometry=ironwork().geometry, translation=<0.6175, -0.035 * riseScale, -1.235>, scale=<1.24, 1, 1>).geometry,
        transform_geometry(geometry=turnSlab2().geometry, translation=<0, 0.035 * riseScale, 0>).geometry,
        transform_geometry(geometry=ironwork().geometry, translation=<1.235, 0.035 * riseScale, -0.6175>, rotation=<0, -1.5708, 0>, scale=<1.24, 1, 1>).geometry,
        transform_geometry(geometry=turnSlab3().geometry, translation=<0, 0.105 * riseScale, 0>).geometry,
        transform_geometry(geometry=ironwork().geometry, translation=<1.235, 0.105 * riseScale, 0.6175>, rotation=<0, -1.5708, 0>, scale=<1.24, 1, 1>).geometry,
    ])
    return(geometry=joined.geometry)
end

# Keep the arcade datum fixed while the support follows its tread.
def support(stock: GEOMETRY_BUNDLE, deck: VECTOR3, width: FLOAT, depth: FLOAT, shift: VECTOR3 = <0, 0, 0>, base: FLOAT = -1.8575, gap: FLOAT = 0.1075) -> GEOMETRY_BUNDLE:
    location = separate_xyz(vector=deck)
    height = location.y - gap - base
    block = transform_geometry(geometry=stock, translation=<location.x, base + height / 2, location.z> + shift, scale=<width, height, depth>)
    return(geometry=block.geometry)
end

# Four straight treads per flight. Each near turn fans around its inner post.
def paradox(riseScale: FLOAT = 1) -> GEOMETRY_BUNDLE:
    path = stairPath(riseScale=riseScale)
    back2Opening = path.back2 + <0.271, -1.623, 2.398>
    back3Opening = path.back3 + <-0.349, -1.623, 2.398>
    back4Opening = path.back4 + <-0.969, -1.623, 2.398>
    east2Opening = path.east2 + <1.31, -1.89, 0>
    east3Opening = path.east3 + <1.31, -1.89, 0>
    east4Opening = path.east4 + <1.31, -1.89, 0>
    nearRightFrontOpening = path.nearRight + <-0.37, -2.18, 1.31>
    nearRightSideOpening = path.nearRight + <1.31, -2.015, 0>
    front2Opening = path.front2 + <0.10325, -2.092, 1.31>
    front4Opening = path.front4 + <0.15425, -1.214, 1.31>

    wallCoat = wallFinish()
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    sandBlock = set_material(geometry=cube().mesh, material=sandFinish().material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    back1Deck = transform_geometry(geometry=tread().geometry, translation=path.back1, scale=<path.firstRun, 1, 1>)
    back1Wall = support(stock=wallBlock.geometry, deck=path.back1, width=path.firstRun, depth=2.6)
    back2Deck = transform_geometry(geometry=tread().geometry, translation=path.back2, scale=<path.backRun, 1, 1>)
    back2Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.back2, width=2.03, depth=3.69, shift=<0.271, 0, 0.545>).geometry, center=back2Opening, size=<1.1712, 2.0155, 0.65>).geometry)
    back3Deck = transform_geometry(geometry=tread().geometry, translation=path.back3, scale=<path.backRun, 1, 1>)
    back3Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.back3, width=2.03, depth=3.69, shift=<-0.349, 0, 0.545>).geometry, center=back3Opening, size=<1.1712, 2.0155, 0.65>).geometry)
    back4Deck = transform_geometry(geometry=tread().geometry, translation=path.back4, scale=<path.backRun, 1, 1>)
    back4Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.back4, width=2.03, depth=3.69, shift=<-0.969, 0, 0.545>).geometry, center=back4Opening, size=<1.1712, 2.0155, 0.65>).geometry)
    bellWall = support(stock=wallBlock.geometry, deck=path.bell, width=2.6, depth=2.6, base=-1.79, gap=0.07)
    bellDeck = transform_geometry(geometry=sandBlock.geometry, translation=path.bell + <0, -0.06, 0>, scale=<2.6, 0.12, 2.6>)
    bellEndRail = transform_geometry(geometry=rail().geometry, translation=path.bell + <1.235, 0, 0>, rotation=<0, -1.5708, 0>, scale=<2.5, 1, 1>)
    bellSideRail = transform_geometry(geometry=rail().geometry, translation=path.bell + <0, 0, -1.235>, rotation=<0, 0, 0>, scale=<2.5, 1, 1>)
    east1Deck = transform_geometry(geometry=tread().geometry, translation=path.east1, rotation=<0, -1.5708, 0>, scale=<path.eastRun, 1, 1>)
    east1Wall = support(stock=wallBlock.geometry, deck=path.east1, width=2.6, depth=path.eastRun)
    east2Deck = transform_geometry(geometry=tread().geometry, translation=path.east2, rotation=<0, -1.5708, 0>, scale=<path.eastRun, 1, 1>)
    east2Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.east2, width=2.6, depth=path.eastRun).geometry, center=east2Opening, size=<0.65, 0.4654, 1.177>).geometry)
    east3Deck = transform_geometry(geometry=tread().geometry, translation=path.east3, rotation=<0, -1.5708, 0>, scale=<path.eastRun, 1, 1>)
    east3Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.east3, width=2.6, depth=path.eastRun).geometry, center=east3Opening, size=<0.65, 0.4654, 1.177>).geometry)
    east4Deck = transform_geometry(geometry=tread().geometry, translation=path.east4, rotation=<0, -1.5708, 0>, scale=<path.eastRun, 1, 1>)
    east4Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.east4, width=2.6, depth=path.eastRun).geometry, center=east4Opening, size=<0.65, 1.9865, 1.056>).geometry)
    nearRightWall = set_material(material=wallCoat.material, geometry=reveal(wall=reveal(wall=support(stock=cube().mesh, deck=path.nearRight, width=2.6, depth=2.6, base=-1.84, gap=0.19).geometry, center=nearRightFrontOpening, size=<1.239, 1.697, 0.65>).geometry, center=nearRightSideOpening, size=<0.65, 1.58, 1.03776>).geometry)
    nearRightDeck = transform_geometry(geometry=winders(riseScale=riseScale).geometry, translation=path.nearRight, rotation=<0, -1.5708, 0>)
    front1Deck = transform_geometry(geometry=tread().geometry, translation=path.front1, rotation=<0, 3.14159, 0>, scale=<path.frontRun, 1, 1>)
    front1Wall = support(stock=wallBlock.geometry, deck=path.front1, width=path.frontRun, depth=2.6)
    front2Deck = transform_geometry(geometry=tread().geometry, translation=path.front2, rotation=<0, 3.14159, 0>, scale=<path.frontRun, 1, 1>)
    front2Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.front2, width=path.frontRun, depth=2.6).geometry, center=front2Opening, size=<1.2864, 2.2765, 0.65>).geometry)
    front3Deck = transform_geometry(geometry=tread().geometry, translation=path.front3, rotation=<0, 3.14159, 0>, scale=<path.frontRun, 1, 1>)
    front3Wall = support(stock=wallBlock.geometry, deck=path.front3, width=path.frontRun, depth=2.6)
    front4Deck = transform_geometry(geometry=tread().geometry, translation=path.front4, rotation=<0, 3.14159, 0>, scale=<path.frontRun, 1, 1>)
    front4Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.front4, width=path.frontRun, depth=2.6).geometry, center=front4Opening, size=<1.276, 0.45824, 0.65>).geometry)
    nearLeftWall = support(stock=wallBlock.geometry, deck=path.nearLeft, width=2.6, depth=2.6, base=-1.84, gap=0.19)
    nearLeftDeck = transform_geometry(geometry=winders(riseScale=riseScale).geometry, translation=path.nearLeft, rotation=<0, 3.14159, 0>)
    west1Deck = transform_geometry(geometry=tread().geometry, translation=path.west1, rotation=<0, 1.5708, 0>, scale=<path.westRun, 1, 1>)
    west1Wall = support(stock=wallBlock.geometry, deck=path.west1, width=2.6, depth=path.westRun)
    west2Deck = transform_geometry(geometry=tread().geometry, translation=path.west2, rotation=<0, 1.5708, 0>, scale=<path.westRun, 1, 1>)
    west2Wall = support(stock=wallBlock.geometry, deck=path.west2, width=2.6, depth=path.westRun)
    west3Deck = transform_geometry(geometry=tread().geometry, translation=path.west3, rotation=<0, 1.5708, 0>, scale=<path.westRun, 1, 1>)
    west3Wall = support(stock=wallBlock.geometry, deck=path.west3, width=2.6, depth=path.westRun)
    west4Deck = transform_geometry(geometry=tread().geometry, translation=path.west4, rotation=<0, 1.5708, 0>, scale=<path.westRun, 1, 1>)
    west4Wall = support(stock=wallBlock.geometry, deck=path.west4, width=2.6, depth=path.westRun)
    back1Bridge = support(stock=wallBlock.geometry, deck=path.bridge, width=2.6, depth=path.depthGap - 2.6, base=-1.755, gap=0.045)
    seamWall = support(stock=wallBlock.geometry, deck=path.seam, width=2.59, depth=2.59, base=-1.79, gap=0.07)
    seamDeck = transform_geometry(geometry=sandBlock.geometry, translation=path.seam + <0, -0.06, 0>, scale=<2.6, 0.12, 2.6>)
    seamSideRail = transform_geometry(geometry=rail().geometry, translation=path.seam + <-1.235, 0, 0>, rotation=<0, 1.5708, 0>, scale=<2.49, 1, 1>)
    seamEndRail = transform_geometry(geometry=rail().geometry, translation=path.seam + <0, 0, -1.235>, scale=<2.49, 1, 1>)
    back2OpeningFrame = transform_geometry(geometry=window().geometry, translation=back2Opening, scale=<1.22, 1.39, 1>)
    back3OpeningFrame = transform_geometry(geometry=window().geometry, translation=back3Opening, scale=<1.22, 1.39, 1>)
    back4OpeningFrame = transform_geometry(geometry=window().geometry, translation=back4Opening, scale=<1.22, 1.39, 1>)
    east2OpeningFrame = transform_geometry(geometry=slit().geometry, translation=east2Opening, rotation=<0, 1.5708, 0>, scale=<1.07, 1.3, 1>)
    east3OpeningFrame = transform_geometry(geometry=slit().geometry, translation=east3Opening, rotation=<0, 1.5708, 0>, scale=<1.07, 1.3, 1>)
    east4OpeningFrame = transform_geometry(geometry=window().geometry, translation=east4Opening, rotation=<0, 1.5708, 0>, scale=<1.1, 1.37, 1>)
    nearRightFrontOpeningFrame = transform_geometry(geometry=casement().geometry, translation=nearRightFrontOpening, scale=<1.29, 1.17, 1>)
    nearRightSideOpeningFrame = transform_geometry(geometry=casement().geometry, translation=nearRightSideOpening, rotation=<0, 1.5708, 0>, scale=<1.081, 1.09, 1>)
    front2OpeningFrame = transform_geometry(geometry=window().geometry, translation=front2Opening, scale=<1.34, 1.57, 1>)
    front4OpeningFrame = transform_geometry(geometry=slit().geometry, translation=front4Opening, scale=<1.16, 1.28, 1>)
    back2Trim = transform_geometry(geometry=trimBlock.geometry, translation=back2Opening + <0, 1.469, -0.554>, scale=<2.03, 0.117, 1.13>)
    back3Trim = transform_geometry(geometry=trimBlock.geometry, translation=back3Opening + <0, 1.469, -0.554>, scale=<2.03, 0.117, 1.13>)
    back4Trim = transform_geometry(geometry=trimBlock.geometry, translation=back4Opening + <0, 1.469, -0.554>, scale=<2.03, 0.117, 1.13>)
    back4Return = support(stock=wallBlock.geometry, deck=path.back4, width=1.32, depth=3.69, shift=<0.665, 0, 0.545>)
    back2Return = support(stock=wallBlock.geometry, deck=path.back2, width=0.588, depth=2.6, shift=<-1.035, 0, 0>)
    joined = join_geometry(items=[
        back3Trim.geometry, back4Trim.geometry, back4Return.geometry, back2Return.geometry, back1Deck.geometry,
        back1Wall.geometry, back2Deck.geometry, back2Wall.geometry, back3Deck.geometry, back3Wall.geometry,
        back4Deck.geometry, back4Wall.geometry, bellWall.geometry, bellDeck.geometry, bellEndRail.geometry,
        bellSideRail.geometry, east1Deck.geometry, east1Wall.geometry, east2Deck.geometry, east2Wall.geometry,
        east3Deck.geometry, east3Wall.geometry, east4Deck.geometry, east4Wall.geometry, nearRightWall.geometry,
        nearRightDeck.geometry, front1Deck.geometry, front1Wall.geometry, front2Deck.geometry, front2Wall.geometry,
        front3Deck.geometry, front3Wall.geometry, front4Deck.geometry, front4Wall.geometry, nearLeftWall.geometry,
        nearLeftDeck.geometry, west1Deck.geometry, west1Wall.geometry, west2Deck.geometry, west2Wall.geometry,
        west3Deck.geometry, west3Wall.geometry, west4Deck.geometry, west4Wall.geometry, back1Bridge.geometry,
        seamWall.geometry, seamDeck.geometry, seamSideRail.geometry, seamEndRail.geometry, back2OpeningFrame.geometry,
        back3OpeningFrame.geometry, back4OpeningFrame.geometry, east2OpeningFrame.geometry, east3OpeningFrame.geometry, east4OpeningFrame.geometry,
        nearRightFrontOpeningFrame.geometry, nearRightSideOpeningFrame.geometry, front2OpeningFrame.geometry, front4OpeningFrame.geometry, back2Trim.geometry,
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
