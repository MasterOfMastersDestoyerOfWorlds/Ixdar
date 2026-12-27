# Single-view reconstruction. Use the Paper palette.
# Perspective orbit 1.04, 0.72, distance 49, FOV 59.233634 degrees.
# Target (1.868071, -4.119137, 1.5).

from _apprentice import apprentice
from _architecture import cloister, westTower, belfry, eastGallery, forecourt, loggiaWing
from _brooms import upstream, downstream
from _stairs import descent, paradox
from _water import outpour

def outerStairs() -> GEOMETRY_BUNDLE:
    joined = join_geometry(items=[
        transform_geometry(geometry=descent().geometry, translation=<8.1, -8.21, 5.474>).geometry,
        transform_geometry(geometry=apprentice().geometry, translation=<8.915, -8.51, 6.132>, rotation=<0, 1.055, 0>, scale=<0.904, 0.904, 0.904>).geometry,
    ])
    return(geometry=joined.geometry)
end

def procession(riseScale: FLOAT = 1) -> GEOMETRY_BUNDLE:
    stairs = paradox(riseScale=riseScale)
    inner = upstream(riseScale=riseScale)
    outer = downstream(riseScale=riseScale)
    spill = transform_geometry(geometry=outpour().geometry, translation=outer.overflow)
    joined = join_geometry(items=[stairs.geometry, inner.geometry, outer.geometry, spill.geometry])
    return(geometry=joined.geometry)
end

# Castle assembly
cloisterPlacement = transform_geometry(geometry=cloister().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
westTowerPlacement = transform_geometry(geometry=westTower().geometry, translation=<0.85, -0.09649054726390546, -0.1004132133422528>, scale=<0.94, 1.125, 1.0>)
belfryPlacement = transform_geometry(geometry=belfry().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
eastGalleryPlacement = transform_geometry(geometry=eastGallery().geometry, translation=<0.7952376298093136, 0.0, -1.2786927346317847>, scale=<1.04, 1.125, 0.94>)
forecourtPlacement = transform_geometry(geometry=forecourt().geometry, translation=<0.25, 0.0, -0.43299999999999983>, scale=<0.821, 1.125, 1.18>)
loggiaWingPlacement = transform_geometry(geometry=loggiaWing().geometry, translation=<0.962, 0.3, 2.1>, scale=<0.81, 1.125, 1.0>)
processionPlacement = transform_geometry(geometry=procession().geometry, translation=<0.0, 0.0, 0.0>, scale=<0.821, 1.125, 0.927>)
outerStairsPlacement = transform_geometry(geometry=outerStairs().geometry, translation=<-1.3052000000000001, 0.0, -0.9189020000000003>, scale=<1.013, 1.125, 0.923>)
castle = join_geometry(items=[
    cloisterPlacement.geometry, westTowerPlacement.geometry, belfryPlacement.geometry, eastGalleryPlacement.geometry, forecourtPlacement.geometry,
    loggiaWingPlacement.geometry, processionPlacement.geometry, outerStairsPlacement.geometry,
])
