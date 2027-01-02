# DSL-69 demo: the garment variants the film needs, each the same groups with other parameters on
# the stand-in mannequin. Left to right: the plain MP outfit, a Cavalier in a slashed silk doublet
# (slashes cut over a shirt layer, itself the doublet group at a tighter fit) with a lace falling
# band, and a frozen damned of Cocytus in the plain outfit torn.
from lib.mannequin import *
from lib.outfits import *
from lib.cloth import *

body = mannequin(arm_angle=0.3)
shoulder = arm_joint(arm_angle=0.3, reach=-0.04)
wrist = arm_joint(arm_angle=0.3, reach=0.56)

plain = mp_outfit(body=body.mesh, arm_angle=0.3)

breeches_worn = breeches(body=body.mesh)
with_breeches = join_geometry(a=body.mesh, b=breeches_worn.sheet)
shirt = doublet(body=body.mesh, under=with_breeches.geometry, shoulder=shoulder.point, wrist=wrist.point, ease=0.004, thickness=0.002, label="shirt")
with_shirt = join_geometry(a=with_breeches.geometry, b=shirt.sheet)
silk = doublet(body=body.mesh, under=with_shirt.geometry, shoulder=shoulder.point, wrist=wrist.point, ease=0.012, slashes=0.3, slits=14, label="slashed_silk")
with_silk = join_geometry(a=with_shirt.geometry, b=silk.sheet)
lace = falling_band(under=with_silk.geometry, rim_height=1.5, lace_holes=0.5, label="lace_band")
cavalier_a = join_geometry(a=shirt.mesh, b=silk.mesh)
cavalier_b = join_geometry(a=cavalier_a.geometry, b=lace.mesh)
cavalier_c = join_geometry(a=cavalier_b.geometry, b=breeches_worn.mesh)

torn = mp_outfit(body=body.mesh, arm_angle=0.3, tears=0.3)

plain_figure = join_geometry(a=body.mesh, b=plain.mesh)
cavalier_figure = join_geometry(a=body.mesh, b=cavalier_c.geometry)
damned_figure = join_geometry(a=body.mesh, b=torn.mesh)
plain_placed = transform_geometry(geometry=plain_figure.geometry, translation=<-1.3, 0.0, 0.0>)
damned_placed = transform_geometry(geometry=damned_figure.geometry, translation=<1.3, 0.0, 0.0>)
left_two = join_geometry(a=plain_placed.geometry, b=cavalier_figure.geometry)
variants = join_geometry(a=left_two.geometry, b=damned_placed.geometry)
