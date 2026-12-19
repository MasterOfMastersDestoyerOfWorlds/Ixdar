# Two builds share one rest body. Swap either facial identity independently.
from lib.figure import *
from lib.face import *
from lib.mannequin import *

rest = mannequin(arm_angle=0.45)
lean = torso_shape(source=rest.mesh, waist=-0.095, chest=0.095, abdomen=-0.008)
full = torso_shape(source=rest.mesh, waist=0.105, chest=0.045, abdomen=0.017)
left = angular_face(source=lean.mesh)
right = broad_face(source=full.mesh)
first = fitted_doublet(neutral=rest.mesh, person=left.mesh, shoulder=<0.183,1.456,0>, wrist=<0.444,0.916,0>)
second = fitted_doublet(neutral=rest.mesh, person=right.mesh, shoulder=<0.183,1.456,0>, wrist=<0.444,0.916,0>)
one = join_geometry(a=left.mesh, b=first.mesh)
two = join_geometry(a=right.mesh, b=second.mesh)
pair = join_geometry(a=one.geometry, b=transform_geometry(geometry=two.geometry, translation=<1.22,0,0>).geometry)
