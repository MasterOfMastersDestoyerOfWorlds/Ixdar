# Shallow sculpt sphere: a unit-diameter sphere with features a few percent of its radius deep,
# for judging how well a shading mode reads shallow relief.
# Features: a nose ridge on +Z, two eye sockets above it, and an equatorial crease all round.

raw = sphere(size=1.0, resolution=256)
# The primitive emits each quad with its own corners; welding gives smooth vertex normals.
base = merge_by_distance(geometry=raw.mesh, distance=0.0001)

pos = input_position(geometry=base.geometry)
xyz = separate_xyz(vector=pos.position)
# Unit direction components (the sphere's radius is 0.5).
ux = float_math(operation=MULTIPLY, a=xyz.x, b=2.0)
uy = float_math(operation=MULTIPLY, a=xyz.y, b=2.0)
uz = float_math(operation=MULTIPLY, a=xyz.z, b=2.0)
front = float_math(operation=MAXIMUM, a=uz.result, b=0.0)

# --- Nose ridge: narrow in x, long in y, front hemisphere only ---
nose_x = float_math(operation=DIVIDE, a=ux.result, b=0.12)
nose_y = float_math(operation=DIVIDE, a=uy.result + 0.05, b=0.32)
nose_t2 = float_math(operation=ADD, a=nose_x.result * nose_x.result, b=nose_y.result * nose_y.result)
nose_s = float_math(operation=MAXIMUM, a=1.0 - nose_t2.result, b=0.0)
nose_front = float_math(operation=MULTIPLY, a=nose_s.result * nose_s.result, b=front.result)

# --- Eye sockets: round dimples at (+-0.3, 0.28) on the front ---
eye_ax = float_math(operation=ABSOLUTE, a=ux.result)
eye_dx = float_math(operation=DIVIDE, a=eye_ax.result - 0.3, b=0.16)
eye_dy = float_math(operation=DIVIDE, a=uy.result - 0.28, b=0.16)
eye_t2 = float_math(operation=ADD, a=eye_dx.result * eye_dx.result, b=eye_dy.result * eye_dy.result)
eye_s = float_math(operation=MAXIMUM, a=1.0 - eye_t2.result, b=0.0)
eye_front = float_math(operation=MULTIPLY, a=eye_s.result * eye_s.result, b=front.result)

# --- Equatorial crease: a narrow groove round the whole sphere ---
crease_y = float_math(operation=DIVIDE, a=uy.result, b=0.06)
crease_s_raw = float_math(operation=SUBTRACT, a=1.0, b=crease_y.result * crease_y.result)
crease_s = float_math(operation=MAXIMUM, a=crease_s_raw.result, b=0.0)
crease = float_math(operation=MULTIPLY, a=crease_s.result * crease_s.result, b=-0.007)

# --- Displace along the radial direction ---
face_relief = float_math(operation=ADD, a=nose_front.result * 0.022, b=eye_front.result * -0.016)
relief = float_math(operation=ADD, a=face_relief.result, b=crease.result)
displacement = combine_xyz(x=ux.result * relief.result, y=uy.result * relief.result, z=uz.result * relief.result)
sculpted = set_position(geometry=base.geometry, offset=displacement.vector)
