# Single-view reconstruction. Use the Paper palette.
# Perspective orbit 1.04, 0.72, distance 49, FOV 49 degrees.
# Target (1.868071, -4.119137, 1.5).

from _placement import bounds_anchor, buildMasonry
from _apprentice import apprentice
from _architecture import cloister, westTower, belfry, eastGallery, forecourt, loggiaWing
from _brooms import downstream
from _stairs import flightStock, paradox
from _water import outpour

def outerStairs() -> GEOMETRY_BUNDLE:
    landing = <8.1, -8.21, 5.474>
    stairs = flightStock()
    feet = landing + stairs.second + <0, 0, 0.658>
    wizard = transform_geometry(geometry=apprentice().geometry, translation=feet, rotation=<0, 1.055, 0>, scale=<0.904, 0.904, 0.904>)
    crown = bounds_anchor(geometry=wizard.geometry, at=<0.56, 1, 0.47>, offset=<0, 0.52, 0>)
    joined = join_geometry(items=[transform_geometry(geometry=stairs.geometry, translation=landing).geometry, label_geometry(geometry=wizard.geometry, labels="fitting").geometry])
    return(geometry=joined.geometry, target=crown.point)
end

def procession(riseScale: FLOAT = 1) -> GEOMETRY_BUNDLE:
    stairs = paradox(riseScale=riseScale)
    outer = downstream(riseScale=riseScale)
    joined = join_geometry(items=[stairs.geometry, label_geometry(geometry=outer.geometry, labels="fitting").geometry])
    return(geometry=joined.geometry, lip=outer.overflow)
end

def waterfall() -> GEOMETRY_BUNDLE:
    walk = procession()
    flight = outerStairs()
    upperScale = <0.821, 1.125, 0.927>
    lowerScale = <1.013, 1.125, 0.923>
    offset = <-1.3052, 0, -0.918902>
    source = vector_math(operation=MULTIPLY, a=walk.lip, b=upperScale)
    aim = vector_math(operation=MULTIPLY, a=flight.target, b=lowerScale)
    spill = outpour(target=aim.vector + offset - source.vector)
    joined = join_geometry(items=[
        transform_geometry(geometry=walk.geometry, scale=upperScale).geometry,
        transform_geometry(geometry=label_geometry(geometry=spill.geometry, labels="fitting").geometry, translation=source.vector).geometry,
        transform_geometry(geometry=flight.geometry, translation=offset, scale=lowerScale).geometry,
    ])
    return(geometry=joined.geometry)
end

# Castle assembly
cloisterPlacement = transform_geometry(geometry=cloister().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
westTowerPlacement = transform_geometry(geometry=westTower().geometry, translation=<0.85, -0.09649054726390546, -0.1004132133422528>, scale=<0.94, 1.125, 1.0>)
belfryPlacement = transform_geometry(geometry=belfry().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
eastGalleryPlacement = transform_geometry(geometry=eastGallery().geometry, translation=<0.7952376298093136, 0.0, -1.2786927346317847>, scale=<1.04, 1.125, 0.94>)
forecourtPlacement = transform_geometry(geometry=forecourt().geometry, translation=<0.25, 0.0, -0.43299999999999983>, scale=<0.821, 1.125, 1.18>)
loggiaWingPlacement = transform_geometry(geometry=loggiaWing().geometry, translation=<0.962, 0.3, 2.1>, scale=<0.81, 1.125, 1.0>)
action = waterfall()
parts = join_geometry(items=[
    cloisterPlacement.geometry, westTowerPlacement.geometry, belfryPlacement.geometry, eastGalleryPlacement.geometry, forecourtPlacement.geometry,
    loggiaWingPlacement.geometry, action.geometry,
])
castle = buildMasonry(parts=parts.geometry)
