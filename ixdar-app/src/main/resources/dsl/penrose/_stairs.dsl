from _path import stairPath
from _placement import bounds_anchor, buildMasonry
from _materials import trimFinish, sandFinish, wallFinish
from _openings import reveal, window, slit, casement, portal, sash
from _railings import rail, ironwork, ornaments, crossrail

# Level slab with a projecting nose and a vertical riser. The railing never pitches.
def tread(at: VECTOR3, run: FLOAT, yaw: FLOAT = 0, curbRise: FLOAT = 0, halfRise: FLOAT = 0.03, railExtension: FLOAT = 0, railBays: FLOAT = 2) -> GEOMETRY_BUNDLE:
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    wallBlock = set_material(geometry=cube().mesh, material=wallFinish().material)
    # The broom stands on the lower landing. A shorter step takes the remaining rise.
    lower = transform_geometry(geometry=trimBlock.geometry, translation=<-0.167, -0.061, 0>, scale=<0.67, 0.122, 2.19>)
    upper = transform_geometry(geometry=trimBlock.geometry, translation=<0.333, (halfRise - 0.122) / 2, 0>, scale=<0.338, 0.122 + halfRise, 2.19>)
    joined = join_geometry(items=[
        transform_geometry(geometry=wallBlock.geometry, translation=<0, (curbRise - 0.122) / 2, -1.195>, scale=<1.002, 0.126 + curbRise, 0.216>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0, curbRise + 0.038, -1.215>, scale=<1.002, 0.084, 0.25>).geometry,
        transform_geometry(geometry=trimBlock.geometry, translation=<0, -0.021, 1.195>, scale=<1.002, 0.202, 0.216>).geometry,
        lower.geometry, upper.geometry,
        transform_geometry(geometry=rail(bays=railBays).geometry, translation=<0, 0.08 + curbRise, -1.195>).geometry,
        transform_geometry(geometry=rail(bays=railBays).geometry, translation=<railExtension / (2 * run), 0.08, 1.195>, scale=<1 + railExtension / run, 1, 1>).geometry,
    ])
    placed = transform_geometry(geometry=joined.geometry, translation=at, rotation=<0, yaw, 0>, scale=<run, 1, 1>)
    return(geometry=placed.geometry)
end

# Only the horizontal top gets paving. The outside edge continues the facade.
def pavedStep(stone: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    masonry = set_material(geometry=stone, material=wallFinish().material)
    position = input_position(geometry=masonry.geometry)
    point = separate_xyz(vector=position.position)
    top = compare(a=point.y, b=0, mode=EQUAL)
    finished = set_material(geometry=masonry.geometry, domain=POINT, selection=top.value, material=trimFinish().material)
    return(geometry=finished.geometry)
end

def turnSlab0(riseScale: FLOAT) -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<0, 0, -1.3>)
    rim = curve_bezier(resolution=1, start=<0, 0, -1.3>, end=<-1.3, 0, -1.3>)
    loop = join_curves(curve_a=spoke.curve, curve_b=rim.curve, close=true)
    face = fill_curve(curves=loop.curve)
    stone = solidify_mesh(geometry=face.mesh, thickness=0.19 - 0.105 * riseScale)
    treadTop = pavedStep(stone=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab1(riseScale: FLOAT) -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, -1.3>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, -1.3>, end=<0, 0, -1.3>)
    loop = join_curves(curve_a=spoke.curve, curve_b=rim.curve, close=true)
    face = fill_curve(curves=loop.curve)
    stone = solidify_mesh(geometry=face.mesh, thickness=0.19 - 0.035 * riseScale)
    treadTop = pavedStep(stone=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab2(riseScale: FLOAT) -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, 0>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, 0>, end=<1.3, 0, -1.3>)
    loop = join_curves(curve_a=spoke.curve, curve_b=rim.curve, close=true)
    face = fill_curve(curves=loop.curve)
    stone = solidify_mesh(geometry=face.mesh, thickness=0.19 + 0.035 * riseScale)
    treadTop = pavedStep(stone=stone.geometry)
    return(geometry=treadTop.geometry)
end

def turnSlab3(riseScale: FLOAT) -> GEOMETRY_BUNDLE:
    spoke = curve_bezier(resolution=1, start=<-1.3, 0, 1.3>, end=<1.3, 0, 1.3>)
    rim = curve_bezier(resolution=1, start=<1.3, 0, 1.3>, end=<1.3, 0, 0>)
    loop = join_curves(curve_a=spoke.curve, curve_b=rim.curve, close=true)
    face = fill_curve(curves=loop.curve)
    stone = solidify_mesh(geometry=face.mesh, thickness=0.19 + 0.105 * riseScale)
    treadTop = pavedStep(stone=stone.geometry)
    return(geometry=treadTop.geometry)
end

def cornerRail(length: FLOAT = 1.3, shift: FLOAT = 0) -> GEOMETRY_BUNDLE:
    edge = transform_geometry(geometry=cube().mesh, translation=<shift, 0.036, -0.02>, scale=<length + 0.006, 0.088, 0.25>)
    coping = set_material(geometry=edge.geometry, material=trimFinish().material)
    fence = transform_geometry(geometry=ironwork(bays=1, trim=ornaments().geometry).geometry, translation=<0, 0.08, 0>, scale=<1.3, 1, 1>)
    joined = join_geometry(items=[coping.geometry, fence.geometry])
    return(geometry=joined.geometry)
end

def winders(riseScale: FLOAT) -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        transform_geometry(geometry=turnSlab0(riseScale=riseScale).geometry, translation=<0, -0.105 * riseScale, 0>).geometry,
        transform_geometry(geometry=cornerRail().geometry, translation=<-0.65, -0.105 * riseScale, -1.195>).geometry,
        transform_geometry(geometry=turnSlab1(riseScale=riseScale).geometry, translation=<0, -0.035 * riseScale, 0>).geometry,
        transform_geometry(geometry=cornerRail(length=1.09, shift=-0.105).geometry, translation=<0.65, -0.035 * riseScale, -1.195>).geometry,
        transform_geometry(geometry=turnSlab2(riseScale=riseScale).geometry, translation=<0, 0.035 * riseScale, 0>).geometry,
        transform_geometry(geometry=cornerRail(length=1.34, shift=-0.02).geometry, translation=<1.195, 0.035 * riseScale, -0.65>, rotation=<0, -1.5708, 0>).geometry,
        transform_geometry(geometry=turnSlab3(riseScale=riseScale).geometry, translation=<0, 0.105 * riseScale, 0>).geometry,
        transform_geometry(geometry=cornerRail().geometry, translation=<1.195, 0.105 * riseScale, 0.65>, rotation=<0, -1.5708, 0>).geometry,
    ])
    return(geometry=joined.geometry)
end

# Keep the arcade datum fixed while the support follows its tread.
def support(stock: GEOMETRY_BUNDLE, deck: VECTOR3, width: FLOAT, depth: FLOAT, shift: VECTOR3 = <0, 0, 0>, base: FLOAT = -1.8575, gap: FLOAT = 0.122) -> GEOMETRY_BUNDLE:
    location = separate_xyz(vector=deck)
    height = location.y - gap - base + 0.012
    block = transform_geometry(geometry=stock, translation=<location.x, base + height / 2, location.z> + shift, scale=<width + 0.008, height, depth + 0.008>)
    return(geometry=block.geometry)
end

# Four straight treads per flight. Each near turn fans around its inner post.
def paradox(riseScale: FLOAT = 1) -> GEOMETRY_BUNDLE:
    path = stairPath(riseScale=riseScale)
    back2Opening = path.back2 + <0.271, -1.623, 1.308>
    back3Opening = path.back3 + <-0.349, -1.623, 1.308>
    back4Opening = path.back4 + <-0.969, -1.623, 1.308>
    east2Opening = path.east2 + <1.31, -1.48 - 0.92 * riseScale, 0>
    east3Opening = path.east3 + <1.31, -0.86 - 1.08 * riseScale, 0>
    east4Opening = east3Opening + <0, 0, path.eastRun>
    nearRightFrontOpening = path.nearRight + <-0.37, -2.18, 1.31>
    nearRightSideOpening = east4Opening + <0, 0, path.eastRun>
    front2Opening = path.front2 + <0.10325, -2.092, 1.31>
    front4Opening = path.front4 + <0.15425, -1.214, 1.31>

    wallCoat = wallFinish()
    wallBlock = set_material(geometry=cube().mesh, material=wallCoat.material)
    trimBlock = set_material(geometry=cube().mesh, material=trimFinish().material)
    overlap = path.cut / 2
    back1Deck = tread(railBays=10, at=path.back1 - <overlap, 0, 0>, run=path.firstRun + path.cut, halfRise=0.075 * riseScale)
    back1Wall = support(stock=wallBlock.geometry, deck=path.back1 - <overlap, 0, 0>, width=path.firstRun + path.cut, depth=2.6, shift=<0, 0, 0>)
    back2Deck = tread(railBays=5, at=path.back2, run=path.backRun, halfRise=0.075 * riseScale)
    back2Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.back2, width=2.03, depth=2.6, shift=<0.271, 0, 0>).geometry, center=back2Opening, size=<1.1712, 2.0155, 0.65>).geometry)
    back3Deck = tread(railBays=5, at=path.back3, run=path.backRun, halfRise=0.075 * riseScale)
    back3Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.back3, width=2.03, depth=2.6, shift=<-0.349, 0, 0>).geometry, center=back3Opening, size=<1.1712, 2.0155, 0.65>).geometry)
    back4Deck = tread(railBays=5, at=path.back4, run=path.backRun, halfRise=0.075 * riseScale)
    back4Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.back4, width=2.03, depth=2.6, shift=<-0.969, 0, 0>).geometry, center=back4Opening, size=<1.1712, 2.0155, 0.65>).geometry)
    bellWall = support(stock=wallBlock.geometry, deck=path.bell, width=2.6, depth=2.6, base=-1.79, gap=0.07)
    bellDeck = transform_geometry(geometry=trimBlock.geometry, translation=path.bell + <0, -0.06, 0>, scale=<2.6, 0.12, 2.6>)
    bellEndRail = transform_geometry(geometry=rail().geometry, translation=path.bell + <1.235, 0, 0>, rotation=<0, -1.5708, 0>, scale=<2.5, 1, 1>)
    bellSideRail = transform_geometry(geometry=rail(bays=5).geometry, translation=path.bell + <0, 0, -1.235>, rotation=<0, 0, 0>, scale=<2.5, 1, 1>)
    east1Deck = tread(at=path.east1, run=path.eastRun, yaw=-1.5708, halfRise=0.08 * riseScale)
    east1Wall = support(stock=wallBlock.geometry, deck=path.east1, width=2.6, depth=path.eastRun)
    east2Deck = tread(at=path.east2, run=path.eastRun, yaw=-1.5708, halfRise=0.08 * riseScale)
    east2Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.east2, width=2.6, depth=path.eastRun).geometry, center=east2Opening, size=<0.72, 2.36, 1.25>).geometry)
    east3Deck = tread(at=path.east3, run=path.eastRun, yaw=-1.5708, halfRise=0.08 * riseScale)
    east3Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.east3, width=2.6, depth=path.eastRun).geometry, center=east3Opening, size=<0.65, 1.58, 1.03776>).geometry)
    east4Deck = tread(at=path.east4, run=path.eastRun, yaw=-1.5708, halfRise=0.08 * riseScale)
    east4Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.east4, width=2.6, depth=path.eastRun).geometry, center=east4Opening, size=<0.65, 1.58, 1.03776>).geometry)
    nearRightWall = set_material(material=wallCoat.material, geometry=reveal(wall=reveal(wall=support(stock=cube().mesh, deck=path.nearRight, width=2.6, depth=2.6, base=-1.84, gap=0.19).geometry, center=nearRightFrontOpening, size=<1.239, 1.697, 0.65>).geometry, center=nearRightSideOpening, size=<0.65, 1.58, 1.03776>).geometry)
    nearRightDeck = transform_geometry(geometry=winders(riseScale=riseScale).geometry, translation=path.nearRight, rotation=<0, -1.5708, 0>)
    front1Deck = tread(at=path.front1, run=path.frontRun, yaw=3.14159, curbRise=0.27 * riseScale, halfRise=0.135 * riseScale)
    front1Wall = support(stock=wallBlock.geometry, deck=path.front1, width=path.frontRun, depth=2.6)
    front2Deck = tread(at=path.front2, run=path.frontRun, yaw=3.14159, halfRise=0.135 * riseScale)
    front2Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.front2, width=path.frontRun, depth=2.6).geometry, center=front2Opening, size=<1.2864, 2.2765, 0.65>).geometry)
    front3Deck = tread(at=path.front3, run=path.frontRun, yaw=3.14159, curbRise=0.27 * riseScale, halfRise=0.135 * riseScale)
    front3Wall = support(stock=wallBlock.geometry, deck=path.front3, width=path.frontRun, depth=2.6)
    front4Deck = tread(at=path.front4, run=path.frontRun, yaw=3.14159, halfRise=0.135 * riseScale)
    front4Wall = set_material(material=wallCoat.material, geometry=reveal(wall=support(stock=cube().mesh, deck=path.front4, width=path.frontRun, depth=2.6).geometry, center=front4Opening, size=<1.276, 0.45824, 0.65>).geometry)
    nearLeftWall = support(stock=wallBlock.geometry, deck=path.nearLeft, width=2.6, depth=2.6, base=-1.84, gap=0.19)
    nearLeftDeck = transform_geometry(geometry=winders(riseScale=riseScale).geometry, translation=path.nearLeft, rotation=<0, 3.14159, 0>)
    west1Deck = tread(railBays=3, at=path.west1, run=path.westRun, yaw=1.5708, halfRise=0.03 * riseScale)
    west1Wall = support(stock=wallBlock.geometry, deck=path.west1, width=2.6, depth=path.westRun)
    west2Deck = tread(railBays=3, at=path.west2, run=path.westRun, yaw=1.5708, halfRise=0.03 * riseScale)
    west2Wall = support(stock=wallBlock.geometry, deck=path.west2, width=2.6, depth=path.westRun)
    west3Deck = tread(railBays=3, at=path.west3, run=path.westRun, yaw=1.5708, halfRise=0.03 * riseScale)
    west3Wall = support(stock=wallBlock.geometry, deck=path.west3, width=2.6, depth=path.westRun)
    # Follow the landing cut from its corner to the inset rail centreline.
    reach = (1.3 - 1.195) * 2.6 / path.cut
    west4Deck = tread(railBays=3, at=path.west4, run=path.westRun, yaw=1.5708, halfRise=0.03 * riseScale, railExtension=reach)
    west4Wall = support(stock=wallBlock.geometry, deck=path.west4, width=2.6, depth=path.westRun)
    # Trim the landing and its support together so the return rail stays visible.
    outerEdge = curve_bezier(start=<-1.3, 0, -1.3>, end=<-1.3, 0, 1.3>, resolution=1)
    cutEdge = curve_bezier(start=<1.3, 0, 1.3>, end=<1.3 - path.cut, 0, -1.3>, resolution=1)
    perimeter = join_curves(curve_a=outerEdge.curve, curve_b=cutEdge.curve, close=true)
    plan = fill_curve(curves=perimeter.curve)
    level = separate_xyz(vector=path.seam)
    slab = solidify_mesh(geometry=plan.mesh, thickness=0.12)
    masonry = solidify_mesh(geometry=plan.mesh, thickness=level.y + 1.67)
    seamWall = set_material(geometry=transform_geometry(geometry=masonry.geometry, translation=path.seam - <0, 0.12, 0>).geometry, material=wallCoat.material)
    seamDeck = set_material(geometry=transform_geometry(geometry=slab.geometry, translation=path.seam).geometry, material=trimFinish().material)
    seamSideRail = transform_geometry(geometry=rail(bays=5).geometry, translation=path.seam + <-1.235, 0, 0>, rotation=<0, 1.5708, 0>, scale=<2.49, 1, 1>)
    endWidth = 1.235 + 1.3 - path.cut * (1.3 + 1.235) / 2.6
    seamEndRail = transform_geometry(geometry=rail().geometry, translation=path.seam + <endWidth / 2 - 1.235, 0, -1.235>, scale=<endWidth, 1, 1>)
    back2OpeningFrame = transform_geometry(geometry=window().geometry, translation=back2Opening, scale=<1.22, 1.39, 1>)
    back3OpeningFrame = transform_geometry(geometry=window().geometry, translation=back3Opening, scale=<1.22, 1.39, 1>)
    back4OpeningFrame = transform_geometry(geometry=window().geometry, translation=back4Opening, scale=<1.22, 1.39, 1>)
    east2OpeningFrame = transform_geometry(geometry=portal().geometry, translation=east2Opening + <-0.243, -1.17, 0>, rotation=<0, 1.5708, 0>)
    east3OpeningFrame = transform_geometry(geometry=sash().geometry, translation=east3Opening, rotation=<0, 1.5708, 0>, scale=<1.081, 1.09, 1>)
    east4OpeningFrame = transform_geometry(geometry=sash().geometry, translation=east4Opening, rotation=<0, 1.5708, 0>, scale=<1.081, 1.09, 1>)
    sharedSill = transform_geometry(geometry=trimBlock.geometry, translation=east4Opening + <-0.044, -0.794, 0>, scale=<0.51, 0.135, path.eastRun * 3 - 0.09>)
    nearRightFrontOpeningFrame = transform_geometry(geometry=casement().geometry, translation=nearRightFrontOpening, scale=<1.29, 1.17, 1>)
    nearRightSideOpeningFrame = transform_geometry(geometry=sash().geometry, translation=nearRightSideOpening, rotation=<0, 1.5708, 0>, scale=<1.081, 1.09, 1>)
    front2OpeningFrame = transform_geometry(geometry=window().geometry, translation=front2Opening, scale=<1.34, 1.57, 1>)
    front4OpeningFrame = transform_geometry(geometry=slit().geometry, translation=front4Opening, scale=<1.16, 1.28, 1>)
    back1Trim = transform_geometry(geometry=trimBlock.geometry, translation=path.back1 + <0.2905 - overlap, -0.154, 1.3>, scale=<path.firstRun + path.cut + 0.581, 0.14, 0.17>)
    back2Trim = transform_geometry(geometry=trimBlock.geometry, translation=back2Opening + <0, 1.469, -0.008>, scale=<2.03, 0.14, 0.17>)
    back3Trim = transform_geometry(geometry=trimBlock.geometry, translation=back3Opening + <0, 1.469, -0.008>, scale=<2.03, 0.14, 0.17>)
    back4Trim = transform_geometry(geometry=trimBlock.geometry, translation=back4Opening + <0, 1.469, -0.008>, scale=<2.03, 0.14, 0.17>)
    back4Return = support(stock=wallBlock.geometry, deck=path.back4, width=1.32, depth=2.6, shift=<0.665, 0, 0>)
    back2Return = support(stock=wallBlock.geometry, deck=path.back2, width=0.581, depth=2.6, shift=<-1.0345, 0, 0>)
    joined = join_geometry(items=[
        back1Trim.geometry, back3Trim.geometry, back4Trim.geometry, back4Return.geometry, back2Return.geometry, back1Deck.geometry,
        back1Wall.geometry, back2Deck.geometry, back2Wall.geometry, back3Deck.geometry, back3Wall.geometry,
        back4Deck.geometry, back4Wall.geometry, bellWall.geometry, bellDeck.geometry, bellEndRail.geometry,
        bellSideRail.geometry, east1Deck.geometry, east1Wall.geometry, east2Deck.geometry, east2Wall.geometry,
        east3Deck.geometry, east3Wall.geometry, east4Deck.geometry, east4Wall.geometry, nearRightWall.geometry,
        nearRightDeck.geometry, front1Deck.geometry, front1Wall.geometry, front2Deck.geometry, front2Wall.geometry,
        front3Deck.geometry, front3Wall.geometry, front4Deck.geometry, front4Wall.geometry, nearLeftWall.geometry,
        nearLeftDeck.geometry, west1Deck.geometry, west1Wall.geometry, west2Deck.geometry, west2Wall.geometry,
        west3Deck.geometry, west3Wall.geometry, west4Deck.geometry, west4Wall.geometry,
        seamWall.geometry, seamDeck.geometry, seamSideRail.geometry, seamEndRail.geometry, back2OpeningFrame.geometry,
        back3OpeningFrame.geometry, back4OpeningFrame.geometry, east2OpeningFrame.geometry, east3OpeningFrame.geometry, east4OpeningFrame.geometry,
        nearRightFrontOpeningFrame.geometry, nearRightSideOpeningFrame.geometry, sharedSill.geometry, front2OpeningFrame.geometry, front4OpeningFrame.geometry, back2Trim.geometry,
    ])
    return(geometry=joined.geometry)
end

def stairStep(index: FLOAT, run: FLOAT, rise: FLOAT, width: FLOAT, depth: FLOAT) -> GEOMETRY_BUNDLE:
    height = depth - index * rise
    clearWidth = width - 0.423
    # Let each riser key into the previous step below its walking surface.
    joint = float_math(operation=MINIMUM, a=index * run, b=0.008)
    block = transform_geometry(geometry=cube().mesh, translation=<0, -height / 2, 0>, scale=<run + joint.result, height, clearWidth>)
    stone = pavedStep(stone=block.geometry)
    center = <(index + 0.5) * run - joint.result / 2, -index * rise, 0>
    step = transform_geometry(geometry=stone.geometry, translation=center)
    return(geometry=step.geometry)
end

def stairRail(origin: VECTOR3, length: FLOAT, rise: FLOAT) -> GEOMETRY_BUNDLE:
    railing = transform_geometry(geometry=crossrail().geometry, translation=origin, scale=<length, 0.879, 1>)
    height = 2 * rise + 0.12
    wall = transform_geometry(geometry=cube().mesh, translation=origin - <0, 0.059 + height / 2, 0>, scale=<length, height, 0.305>)
    coping = transform_geometry(geometry=cube().mesh, translation=origin - <0, 0.02812, 0>, scale=<length, 0.07384, 0.35>)
    side = join_geometry(items=[railing.geometry, set_material(material=wallFinish().material, geometry=wall.geometry).geometry, set_material(material=sandFinish().material, geometry=coping.geometry).geometry])
    return(geometry=side.geometry)
end

def railBay(index: FLOAT, run: FLOAT, rise: FLOAT, width: FLOAT) -> GEOMETRY_BUNDLE:
    length = 3 * run
    center = <(index + 0.5) * length, 0.03955 - index * 3 * rise, 0>
    inset = <0, 0, width / 2 - 0.065>
    left = stairRail(origin=center - inset, length=length, rise=rise)
    right = stairRail(origin=center + inset, length=length, rise=rise)
    both = join_geometry(items=[left.geometry, right.geometry])
    return(geometry=both.geometry)
end

def flightStock(run: FLOAT = 0.476, rise: FLOAT = 0.300618, width: FLOAT = 5.77) -> GEOMETRY_BUNDLE:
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
    edge = bounds_anchor(geometry=steps.geometry, at=<0, 1, 0.5>, offset=<0, 0, 0>)
    return(geometry=flight.geometry, second=edge.point + <1.5 * run, -rise, 0>)
end

def descent(run: FLOAT = 0.476, rise: FLOAT = 0.300618, width: FLOAT = 5.77) -> GEOMETRY_BUNDLE:
    stock = flightStock(run=run, rise=rise, width=width)
    built = buildMasonry(parts=stock.geometry)
    return(geometry=built.geometry, masonry=built.masonry, second=stock.second)
end
