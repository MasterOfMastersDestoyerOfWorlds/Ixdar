# DSL-69 demo: the cloth recipes of lib/cloth.dsl on the stand-in mannequin, three sheets side by
# side: a yoke blended into a flared skirt (cloth_blend), a sheet with a piped hem (cloth_pipe), and
# two half sleeves sewn into one (cloth_seam).
from lib.mannequin import *
from lib.sweep import *
from lib.cloth import *

body = mannequin(arm_angle=0.3)

wide = sweep_tube(start=<0.0, 0.8, 0.0>, end=<0.0, 1.4, 0.0>, ring=0.4, depth=0.7, profile="0,1.2,0.5,1.0,1,0.4", segments=48, closed_ends=false, spacing=0.03)
height = separate_xyz(vector=input_position(geometry=wide.mesh).position)
yoke_weight = float_math(operation=MINIMUM, a=float_math(operation=MAXIMUM, a=(height.y - 0.95) / 0.3, b=0.0).result, b=1.0)
yoke = cloth_blend(sheet=wide.mesh, body=body.mesh, weight=yoke_weight.result, ease=0.015)
yoke_shell = cloth_loose(sheet=yoke.sheet, thickness=0.004, label="yoke")

hemmed = sweep_tube(start=<0.0, 0.9, 0.0>, end=<0.0, 1.3, 0.0>, ring=0.3, depth=0.7, profile="0,1,1,0.7", segments=40, closed_ends=false, spacing=0.03)
hem = cloth_pipe(sheet=hemmed.mesh, radius=0.008)
hemmed_shell = cloth_loose(sheet=hemmed.mesh, thickness=0.004, label="hemmed")
hemmed_all = join_geometry(a=hemmed_shell.mesh, b=hem.mesh)

left_half = sweep_tube(start=<0.0, 0.9, 0.0>, end=<0.0, 1.1, 0.0>, ring=0.2, depth=0.7, profile="0,1,1,1", segments=40, closed_ends=false, spacing=0.03)
right_half = sweep_tube(start=<0.0, 1.1, 0.0>, end=<0.0, 1.3, 0.0>, ring=0.2, depth=0.7, profile="0,1,1,1", segments=40, closed_ends=false, spacing=0.03)
sewn = cloth_seam(a=left_half.mesh, b=right_half.mesh)
sewn_shell = cloth_loose(sheet=sewn.sheet, thickness=0.004, label="sewn")

yoke_placed = transform_geometry(geometry=yoke_shell.mesh, translation=<-1.0, 0.0, 0.0>)
hemmed_placed = transform_geometry(geometry=hemmed_all.geometry, translation=<0.0, 0.0, 0.0>)
sewn_placed = transform_geometry(geometry=sewn_shell.mesh, translation=<1.0, 0.0, 0.0>)
pair = join_geometry(a=yoke_placed.geometry, b=hemmed_placed.geometry)
recipes = join_geometry(a=pair.geometry, b=sewn_placed.geometry)
