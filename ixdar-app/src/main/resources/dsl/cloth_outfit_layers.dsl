# DSL-69 demo: the layers of the MP outfit side by side on the stand-in mannequin: the bare body,
# the doublet with falling band and breeches, then the cloak over all of it.
from lib.mannequin import *
from lib.outfits import *

body = mannequin(arm_angle=0.3)
parts = mp_outfit_parts(body=body.mesh, arm_angle=0.3)

under = join_geometry(a=parts.doublet, b=parts.band)
under_all = join_geometry(a=under.geometry, b=parts.breeches)
clothed = join_geometry(a=body.mesh, b=under_all.geometry)
cloaked = join_geometry(a=clothed.geometry, b=parts.cloak)

bare_figure = transform_geometry(geometry=body.mesh, translation=<-1.2, 0.0, 0.0>)
clothed_figure = transform_geometry(geometry=clothed.geometry, translation=<0.0, 0.0, 0.0>)
cloaked_figure = transform_geometry(geometry=cloaked.geometry, translation=<1.2, 0.0, 0.0>)
pair = join_geometry(a=bare_figure.geometry, b=clothed_figure.geometry)
layers = join_geometry(a=pair.geometry, b=cloaked_figure.geometry)
