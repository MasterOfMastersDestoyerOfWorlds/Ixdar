# Complete outfits on the stand-in mannequin (DSL-69), built from the garment groups of lib/cloth.dsl.
# Each takes the body mesh and the arm angle the body was made with, so the sleeves follow its arms.
#   from lib.outfits import *
#   outfit = mp_outfit(body=body.mesh, arm_angle=0.45)

from mannequin import *
from cloth import *

# A Member of Parliament's garments, each returned on its own: breeches, plain black doublet,
# falling band and a cloak, `lace_holes` opening the band to lace, `slashes` slashing the doublet
# and `tears` tearing every garment (the frozen damned of Cocytus), all zero for the plain outfit.
# They are dressed inside out: each garment is worn over the body and the open sheets of every
# garment already on, so none passes through another, and the cloak falls over all of them.
def mp_outfit_parts(body: GEOMETRY_BUNDLE, arm_angle: FLOAT = 0.45, lace_holes: FLOAT = 0.0, slashes: FLOAT = 0.0, tears: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    shoulder = arm_joint(arm_angle=arm_angle, reach=-0.04)
    wrist = arm_joint(arm_angle=arm_angle, reach=0.56)
    legwear = breeches(body=body, tears=tears)
    with_breeches = join_geometry(a=body, b=legwear.sheet)
    coat = banded_doublet(body=body, under=with_breeches.geometry, shoulder=shoulder.point, wrist=wrist.point, slashes=slashes, lace_holes=lace_holes, tears=tears)
    with_doublet = join_geometry(a=with_breeches.geometry, b=coat.doublet_sheet)
    with_band = join_geometry(a=with_doublet.geometry, b=coat.band_sheet)
    cape = cloak(body=with_band.geometry, tears=tears, ease=0.03)
    return(breeches=legwear.mesh, doublet=coat.doublet_mesh, band=coat.band_mesh, cloak=cape.mesh)
end

# The same outfit as one mesh.
def mp_outfit(body: GEOMETRY_BUNDLE, arm_angle: FLOAT = 0.45, lace_holes: FLOAT = 0.0, slashes: FLOAT = 0.0, tears: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    parts = mp_outfit_parts(body=body, arm_angle=arm_angle, lace_holes=lace_holes, slashes=slashes, tears=tears)
    a = join_geometry(a=parts.doublet, b=parts.band)
    b = join_geometry(a=a.geometry, b=parts.breeches)
    c = join_geometry(a=b.geometry, b=parts.cloak)
    return(mesh=c.geometry)
end
