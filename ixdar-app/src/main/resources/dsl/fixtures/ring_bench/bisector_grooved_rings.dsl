# Ring fit, bisector, grooved rings: a torus about the y axis with one groove running all the way
# round its outside and two across its tube, at +z and at -x. A ring stands in each groove across;
# the bisector joining them is drawn beside the groove along the outside; a fit should move it
# into the groove, ends and all.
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

# --- Groove along the outside of the torus: 1 at its bottom, 0 from 0.3 round the tube away ---
l_t2 = float_math(operation=MULTIPLY, a=2.5 - rho.result, b=11.111111)
l_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=l_t2.result).result, b=0.0)

# --- Groove across the tube at +z: 0 from 0.3 along the torus away ---
a_dz = float_math(operation=SUBTRACT, a=uz.result, b=1.0)
a_d2 = float_math(operation=ADD, a=a_dz.result * a_dz.result, b=float_math(operation=MULTIPLY, a=ux.result, b=ux.result).result)
a_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=a_d2.result * 44.444444).result, b=0.0)

# --- Groove across the tube at -x ---
b_dx = float_math(operation=ADD, a=ux.result, b=1.0)
b_d2 = float_math(operation=ADD, a=b_dx.result * b_dx.result, b=float_math(operation=MULTIPLY, a=uz.result, b=uz.result).result)
b_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=b_d2.result * 44.444444).result, b=0.0)
across = float_math(operation=MAXIMUM, a=a_s.result * a_s.result, b=b_s.result * b_s.result)
pinch = float_math(operation=MAXIMUM, a=l_s.result * l_s.result, b=across.result)

# --- Pinch the tube toward its centre circle by up to 0.3 of its radius ---
depth = float_math(operation=MULTIPLY, a=pinch.result, b=-0.3)
displacement = combine_xyz(x=tx.result * depth.result, y=xyz.y * depth.result, z=tz.result * depth.result)
grooved = set_position(geometry=carrier.mesh, offset=displacement.vector)
surface = surface_metric(geometry=grooved.geometry)
creases = surface_creases(geometry=surface.geometry)
ring_00 = spline_ring(geometry=creases.geometry, metric=surface.metric, points="0.000000,0.000000,2.350000; 0.000000,0.311852,2.158897; 0.000000,0.311852,1.841103; 0.000000,-0.311852,1.841103; 0.000000,-0.311852,2.158897", normal="0.981626,-0.035999,-0.187387", label="ring_00")
ring_01 = spline_ring(geometry=ring_00.geometry, metric=surface.metric, points="-2.350000,0.000000,0.000000; -2.158897,0.311852,0.000000; -1.841103,0.311852,0.000000; -1.841103,-0.311852,0.000000; -2.158897,-0.311852,0.000000", normal="0.187387,-0.035999,0.981626", label="ring_01")
ring_02 = spline_cut(geometry=ring_01.geometry, metric=surface.metric, points="0.000000,0.345691,2.054752; -0.824495,0.475528,1.990506; -1.523468,0.475528,1.523468; -1.990506,0.475528,0.824495; -2.054752,0.345691,0.000000", ends="ring_00; ring_01", label="ring_02")
