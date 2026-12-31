# Ring fit, slanted ring: a torus about the y axis, its tube pinched in two cross-sections 30
# degrees apart, 15 either side of +x. One ring is drawn slanted between them: the three anchors
# on the outside of the tube stand 4 degrees from the groove toward -z, the three on the inside 4
# degrees from the groove toward +z.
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
dx = float_math(operation=SUBTRACT, a=ux.result, b=0.965926)
dx2 = float_math(operation=MULTIPLY, a=dx.result, b=dx.result)

# --- Groove 15 degrees round from +x toward -z: 1 at its bottom, 0 from 0.15 away ---
a_dz = float_math(operation=ADD, a=uz.result, b=0.258819)
a_d2 = float_math(operation=ADD, a=dx2.result, b=a_dz.result * a_dz.result)
a_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=a_d2.result * 44.444444).result, b=0.0)

# --- Groove 15 degrees round from +x toward +z ---
b_dz = float_math(operation=SUBTRACT, a=uz.result, b=0.258819)
b_d2 = float_math(operation=ADD, a=dx2.result, b=b_dz.result * b_dz.result)
b_s = float_math(operation=MAXIMUM, a=float_math(operation=SUBTRACT, a=1.0, b=b_d2.result * 44.444444).result, b=0.0)
pinch = float_math(operation=MAXIMUM, a=a_s.result * a_s.result, b=b_s.result * b_s.result)

# --- Pinch the tube toward its centre circle by up to 0.3 of its radius ---
depth = float_math(operation=MULTIPLY, a=pinch.result, b=-0.3)
displacement = combine_xyz(x=tx.result * depth.result, y=xyz.y * depth.result, z=tz.result * depth.result)
grooved = set_position(geometry=carrier.mesh, offset=displacement.vector)
surface = surface_metric(geometry=grooved.geometry)
creases = surface_creases(geometry=surface.geometry)
ring_00 = spline_ring(geometry=creases.geometry, metric=surface.metric, points="2.454068,0.000000,-0.477022; 2.186079,-0.445503,-0.424931; 1.740430,-0.445503,0.338305; 1.472441,0.000000,0.286213; 1.740430,0.445503,0.338305; 2.186079,0.445503,-0.424931", normal="-0.613727,-0.016898,-0.789337", label="ring_00")
