# Ring fit, one ring nearest both grooves: a torus about the y axis, its tube pinched in two
# cross-sections 60 degrees apart, at +x and a sixth of the way round toward +z. One ring is
# drawn midway between them and so is the nearer ring to both; the other is drawn far round the
# torus. A fit should leave one ring in each groove.
carrier = torus(major_radius=2.0, minor_radius=0.5, major_segments=160, minor_segments=40, triangulate=true)

pos = input_position(geometry=carrier.mesh)
xyz = separate_xyz(vector=pos.position)
rho2 = float_math(operation=ADD, a=xyz.x * xyz.x, b=xyz.z * xyz.z)
rho = float_math(operation=SQRT, a=rho2.result)
# Unit direction from the axis, and the vector from the tube's centre circle (radius 2).
ux = float_math(operation=DIVIDE, a=xyz.x, b=rho.result)
uz = float_math(operation=DIVIDE, a=xyz.z, b=rho.result)
tx = float_math(operation=SUBTRACT, a=xyz.x, b=ux.result * 2.0)
tz = float_math(operation=SUBTRACT, a=xyz.z, b=uz.result * 2.0)

# --- Groove at +x: 1 at its bottom, 0 from 0.15 along the unit circle away ---
a_dx = float_math(operation=SUBTRACT, a=ux.result, b=1.0)
a_d2 = float_math(operation=ADD, a=a_dx.result * a_dx.result, b=uz.result * uz.result)
a_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=a_d2.result * 44.444444).result, b=0.0)

# --- Groove 60 degrees round from +x toward +z ---
b_dx = float_math(operation=SUBTRACT, a=ux.result, b=0.5)
b_dz = float_math(operation=SUBTRACT, a=uz.result, b=0.866025)
b_d2 = float_math(operation=ADD, a=b_dx.result * b_dx.result, b=b_dz.result * b_dz.result)
b_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=b_d2.result * 44.444444).result, b=0.0)
pinch = float_math(operation=MAXIMUM, a=a_s.result * a_s.result, b=b_s.result * b_s.result)

# --- Pinch the tube toward its centre circle by up to 0.3 of its radius ---
depth = float_math(operation=MULTIPLY, a=pinch.result, b=-0.3)
displacement = combine_xyz(x=tx.result * depth.result, y=xyz.y * depth.result, z=tz.result * depth.result)
grooved = set_position(geometry=carrier.mesh, offset=displacement.vector)
surface = surface_metric(geometry=grooved.geometry)
creases = surface_creases(geometry=surface.geometry)
# 30 degrees round: midway between the grooves.
ring_00 = spline_ring(geometry=creases.geometry, metric=surface.metric, points="2.165064,0.000000,1.250000; 1.928634,-0.445503,1.113498; 1.535467,-0.445503,0.886502; 1.299038,0.000000,0.750000; 1.535467,0.445503,0.886502; 1.928634,0.445503,1.113498", normal="-0.499928,-0.016898,0.865902", label="ring_00")
# 200 degrees round: 140 from the nearer groove.
ring_01 = spline_ring(geometry=ring_00.geometry, metric=surface.metric, points="-2.349232,0.000000,-0.855050; -2.092691,-0.445503,-0.761677; -1.666079,-0.445503,-0.606403; -1.409539,0.000000,-0.513030; -1.666079,0.445503,-0.606403; -2.092691,0.445503,-0.761677", normal="0.341971,-0.016898,-0.939558", label="ring_01")
