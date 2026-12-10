# DSL-69 demo: the stand-in mannequin wearing an MP's outfit (black doublet, falling band,
# breeches, cloak), every garment a swept sheet fitted to the body. See cromwell_movie/dsl/plans/cloth.md.
from lib.mannequin import *
from lib.outfits import *

body = mannequin(arm_angle=0.45)
outfit = mp_outfit(body=body.mesh, arm_angle=0.45)
dressed = join_geometry(a=body.mesh, b=outfit.mesh)
