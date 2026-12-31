# Ring fit, two grooves: a torus about the y axis, its tube pinched in two cross-sections, at +x
# and at -x. The rings are drawn off the grooves for a fit to move.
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
uz2 = float_math(operation=MULTIPLY, a=uz.result, b=uz.result)

# --- Groove at +x: 1 at its bottom, 0 from 0.3 along the torus away ---
a_dx = float_math(operation=SUBTRACT, a=ux.result, b=1.0)
a_d2 = float_math(operation=ADD, a=a_dx.result * a_dx.result, b=uz2.result)
a_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=a_d2.result * 44.444444).result, b=0.0)

# --- Groove at -x ---
b_dx = float_math(operation=ADD, a=ux.result, b=1.0)
b_d2 = float_math(operation=ADD, a=b_dx.result * b_dx.result, b=uz2.result)
b_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=b_d2.result * 44.444444).result, b=0.0)
pinch = float_math(operation=MAXIMUM, a=a_s.result * a_s.result, b=b_s.result * b_s.result)

# --- Pinch the tube toward its centre circle by up to 0.3 of its radius ---
depth = float_math(operation=MULTIPLY, a=pinch.result, b=-0.3)
displacement = combine_xyz(x=tx.result * depth.result, y=xyz.y * depth.result, z=tz.result * depth.result)
grooved = set_position(geometry=carrier.mesh, offset=displacement.vector)
surface = surface_metric(geometry=grooved.geometry)
creases = surface_creases(geometry=surface.geometry)
ring_00 = spline_ring(geometry=creases.geometry, metric=surface.metric, points="1.767767,0.000000,1.767767; 1.574723,-0.445503,1.574723; 1.253704,-0.445503,1.253704; 1.060660,0.000000,1.060660; 1.253704,0.445503,1.253704; 1.574723,0.445503,1.574723", normal="-0.719828,-0.016898,0.693946", label="ring_00")
ring_01 = spline_ring(geometry=ring_00.geometry, metric=surface.metric, points="0.487726,0.000000,2.451963; 0.434465,-0.445503,2.184204; 0.345896,-0.445503,1.738937; 0.292635,0.000000,1.471178; 0.345896,0.445503,1.738937; 0.434465,0.445503,2.184204", normal="-0.984052,-0.016898,0.177079", label="ring_01")
