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
ring_00 = spline_ring(geometry=creases.geometry, metric=surface.metric, points="2.309699,0.000000,0.956709; 2.057475,-0.445503,0.852234; 1.638043,-0.445503,0.678500; 1.385819,0.000000,0.574025; 1.638043,0.445503,0.678500; 2.057475,0.445503,0.852234", normal="-0.399472,-0.016898,0.916590", label="ring_00")
ring_01 = spline_ring(geometry=ring_00.geometry, metric=surface.metric, points="-2.309699,0.000000,0.956709; -2.057475,-0.445503,0.852234; -1.638043,-0.445503,0.678500; -1.385819,0.000000,0.574025; -1.638043,0.445503,0.678500; -2.057475,0.445503,0.852234", normal="-0.365657,-0.016898,-0.930596", label="ring_01")
