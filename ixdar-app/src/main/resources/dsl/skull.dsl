# Skull — Procedural recreation via displacement + boolean carving
# Reference: /Users/acw28/Blends/exports/Skull.obj (497K verts)
# Dimensions: X=2.12, Y=2.95, Z=2.77, centroid=(0, -0.12, 0.17)

# ── Parameters ────────────────────────────────────────────────────────
subdivisions = input_int(name="subdivisions", default=6, min=4, max=8)

# ── Base cranium: UV sphere stretched to ellipsoid ────────────────────
# Cranium roughly semi-axes: X=1.05, Y=1.3 (taller), Z=1.1
base = uv_sphere(radius=1.0, segments=64, rings=48)
cranium = transform_geometry(geometry=base.mesh, translation=<0.0, -0.12, 0.0>, scale=<1.05, 1.35, 1.2>)

# ── Displacement: shape the skull profile ─────────────────────────────
pos = input_position(geometry=cranium.geometry)
pos_xyz = separate_xyz(vector=pos.position)
nrm = input_normal(geometry=cranium.geometry)

# Normalize coordinates to [-1, 1] range relative to skull center
nx = float_math(operation=DIVIDE, a=pos_xyz.x, b=1.1)
ny = float_math(operation=DIVIDE, a=pos_xyz.y + 0.12, b=1.4)
nz = float_math(operation=DIVIDE, a=pos_xyz.z - 0.17, b=1.3)

# --- Jaw extension: push downward for vertices below Y=-0.5 ---
jaw_gate = float_math(operation=MAXIMUM, a=-0.5 - ny.result, b=0.0)
# Jaw narrows in X and tapers in Z (front-heavy)
jaw_nx_abs = float_math(operation=ABSOLUTE, a=nx.result)
jaw_x_taper = float_math(operation=SUBTRACT, a=1.0, b=jaw_nx_abs.result * 0.6)
jaw_x_taper_c = float_math(operation=MAXIMUM, a=jaw_x_taper.result, b=0.0)
jaw_z_bias = float_math(operation=ADD, a=0.5, b=nz.result * 0.3)
jaw_z_bias_c = float_math(operation=MAXIMUM, a=jaw_z_bias.result, b=0.0)
jaw_push = float_math(operation=MULTIPLY, a=jaw_gate.result, b=jaw_x_taper_c.result * jaw_z_bias_c.result)

# --- Brow ridge: slight forward bulge above eyes ---
brow_y_gate = float_math(operation=MAXIMUM, a=ny.result - 0.15, b=0.0)
brow_y_upper_c = float_math(operation=MAXIMUM, a=0.35 - ny.result, b=0.0)
brow_z_front = float_math(operation=MAXIMUM, a=nz.result, b=0.0)
brow_push = float_math(operation=MULTIPLY, a=brow_y_gate.result * brow_y_upper_c.result, b=brow_z_front.result * 0.15)

# --- Cheekbone prominence: lateral bulge at mid-face ---
cheek_y_dist = float_math(operation=ABSOLUTE, a=ny.result - -0.1)
cheek_y_gate = float_math(operation=MAXIMUM, a=0.25 - cheek_y_dist.result, b=0.0)
cheek_x_abs = float_math(operation=ABSOLUTE, a=nx.result)
cheek_x_gate = float_math(operation=MAXIMUM, a=cheek_x_abs.result - 0.3, b=0.0)
cheek_z_front = float_math(operation=MAXIMUM, a=nz.result, b=0.0)
cheek_xz = float_math(operation=MULTIPLY, a=cheek_x_gate.result, b=cheek_z_front.result * 0.2)

# --- Back of skull: flatten slightly ---
back_gate = float_math(operation=MAXIMUM, a=-0.5 - nz.result, b=0.0)

# --- Temporal narrowing: skull narrows at temples ---
temple_y_dist = float_math(operation=ABSOLUTE, a=ny.result - 0.1)
temple_y_gate = float_math(operation=MAXIMUM, a=0.3 - temple_y_dist.result, b=0.0)
temple_x_abs = float_math(operation=ABSOLUTE, a=nx.result)
temple_x_gate = float_math(operation=MAXIMUM, a=temple_x_abs.result - 0.5, b=0.0)
temple_push = float_math(operation=MULTIPLY, a=temple_y_gate.result, b=temple_x_gate.result * -0.15)

# --- Combine displacement as Y offset (jaw) + normal offset (features) ---
f1 = float_math(operation=ADD, a=back_gate.result * 0.1, b=temple_push.result)
f2 = float_math(operation=ADD, a=cheek_y_gate.result * cheek_xz.result, b=f1.result)
feature_disp = float_math(operation=ADD, a=brow_push.result, b=f2.result)
nrm_xyz = separate_xyz(vector=nrm.normal)
disp_y = float_math(operation=ADD, a=jaw_push.result * -0.8, b=nrm_xyz.y * feature_disp.result)
displacement = combine_xyz(x=nrm_xyz.x * feature_disp.result, y=disp_y.result, z=nrm_xyz.z * feature_disp.result)
shaped_skull = set_position(geometry=cranium.geometry, offset=displacement.vector)

# ── Boolean carving: eye sockets ──────────────────────────────────────
eye_ball = uv_sphere(radius=0.28, segments=24, rings=16)
left_eye = transform_geometry(geometry=eye_ball.mesh, translation=<-0.38, 0.0, 0.95>)
right_eye = transform_geometry(geometry=eye_ball.mesh, translation=<0.38, 0.0, 0.95>)
skull_minus_left = mesh_boolean(mesh_a=shaped_skull.geometry, mesh_b=left_eye.geometry, operation=DIFFERENCE)
skull_minus_eyes = mesh_boolean(mesh_a=skull_minus_left.geometry, mesh_b=right_eye.geometry, operation=DIFFERENCE)

# ── Boolean carving: nasal cavity ─────────────────────────────────────
nose_ball = uv_sphere(radius=0.15, segments=16, rings=12)
nose_shape = transform_geometry(geometry=nose_ball.mesh, translation=<0.0, -0.25, 1.0>, scale=<0.7, 1.3, 1.0>)
skull_carved = mesh_boolean(mesh_a=skull_minus_eyes.geometry, mesh_b=nose_shape.geometry, operation=DIFFERENCE)

# ── Tag regions for per-region quality metrics ────────────────────────
skull_tagged = label_geometry(geometry=skull_carved.geometry, labels="skull,cranium,face")
