# Cherry blossom petal — elliptical XZ silhouette, stem rounding, midrib, margin lobes,
# tip crown, cup, solidify.
# x_shape = clip grid x to petal half-width profile along z; offsets = x_shape - original x.

petal_width = input_float(name="petal_width", default=0.38, min=0.1, max=1.0)
petal_length = input_float(name="petal_length", default=0.54, min=0.2, max=2.0)
cup_amount = input_float(name="cup_amount", default=0.095, min=0.0, max=0.5)
notch_depth = input_float(name="notch_depth", default=0.028, min=0.0, max=0.1)
midrib_height = input_float(name="midrib_height", default=0.035, min=0.0, max=0.2)
margin_lobes = input_float(name="margin_lobes", default=0.06, min=0.0, max=0.3)
subdivisions = input_int(name="subdivisions", default=4, min=1, max=8)

base_grid = mesh_grid(u_tiles=24, v_tiles=24, u_total_size=petal_width.result, v_total_size=petal_length.result)
subdivided = subdivision_surface(mesh=base_grid.mesh, levels=subdivisions.result, smooth=false)

pos = input_position(geometry=subdivided.geometry)
separated = separate_xyz(vector=pos.position)

half_width = float_math(operation=DIVIDE, a=petal_width.result, b=2.0)

z_shifted = float_math(operation=ADD, a=separated.z, b=petal_length.result / 2.0)
z_normalized = float_math(operation=DIVIDE, a=z_shifted.result, b=petal_length.result)

sil_zn = float_math(operation=DIVIDE, a=z_normalized.result - 0.31, b=0.78)
sil_one = float_math(operation=SUBTRACT, a=1.0, b=sil_zn.result * sil_zn.result)
sil_radicand = float_math(operation=MAXIMUM, a=sil_one.result, b=0.0)
sil_sqrt = float_math(operation=SQRT, a=sil_radicand.result, b=0.0)
width_cap = float_math(operation=MAXIMUM, a=half_width.result * sil_sqrt.result, b=petal_width.result * 0.128)

abs_x0 = float_math(operation=MAXIMUM, a=separated.x, b=separated.x * -1.0)
abs_safe = float_math(operation=MAXIMUM, a=abs_x0.result, b=0.0001)
cap_ratio = float_math(operation=MINIMUM, a=width_cap.result / abs_safe.result, b=1.0)
x_shape = float_math(operation=MULTIPLY, a=separated.x, b=cap_ratio.result)

x_normalized = float_math(operation=DIVIDE, a=x_shape.result * x_shape.result, b=half_width.result * half_width.result)
x_norm_clamped = float_math(operation=MINIMUM, a=x_normalized.result, b=1.0)
side_variation = float_math(operation=MAXIMUM, a=1.0 - x_normalized.result, b=0.0)

stem_open = float_math(operation=SUBTRACT, a=1.0, b=z_normalized.result)
stem_open_sq = float_math(operation=MULTIPLY, a=stem_open.result, b=stem_open.result)
base_x_shrink = float_math(operation=MULTIPLY, a=stem_open_sq.result * x_norm_clamped.result, b=0.14)
x_plan = float_math(operation=MULTIPLY, a=x_shape.result, b=1.0 - base_x_shrink.result)


base_z_pull = float_math(operation=MULTIPLY, a=stem_open_sq.result * x_norm_clamped.result, b=petal_length.result)
z_stem_round = float_math(operation=NEGATE, a=base_z_pull.result * 0.036)

edge_weight = float_math(operation=SUBTRACT, a=1.0, b=side_variation.result)
flutter_sin = float_math(operation=SINE, a=z_normalized.result * 3.14159265, b=0.0)
flutter_z = float_math(operation=MULTIPLY, a=flutter_sin.result * edge_weight.result, b=petal_length.result)

cup_phase = float_math(operation=MULTIPLY, a=z_normalized.result, b=3.14159265 * 0.5)
sin_cup = float_math(operation=SINE, a=cup_phase.result, b=0.0)
edge_waist = float_math(operation=POWER, a=side_variation.result, b=1.3)
cup_body = float_math(operation=MULTIPLY, a=sin_cup.result * side_variation.result, b=edge_waist.result)

heart_mask = float_math(operation=MULTIPLY, a=stem_open_sq.result, b=1.0 - x_normalized.result)
heart_y = float_math(operation=MULTIPLY, a=heart_mask.result * petal_length.result, b=0.01)

# === Midrib: pronounced ridge along centerline (x=0), fading toward tip ===
midrib_falloff = float_math(operation=MAXIMUM, a=1.0 - x_norm_clamped.result, b=0.0)
midrib_profile = float_math(operation=POWER, a=midrib_falloff.result, b=3.0)
midrib_z_fade = float_math(operation=MAXIMUM, a=1.0 - z_normalized.result, b=0.0)
midrib_y_scaled = float_math(operation=MULTIPLY, a=midrib_profile.result * midrib_z_fade.result, b=midrib_height.result)

# === Margin lobes: float_curve-driven edge undulation ===
# x_norm_for_curve: map x_normalized [0..1] to [-1..1] for the curve
x_norm_signed = float_math(operation=SUBTRACT, a=x_normalized.result * 2.0, b=1.0)
margin_curve = float_curve(points="-1,0,-0.5,0.2,0,0.35,0.5,0.2,1,0")
margin_eval = evaluate_closure(closure=margin_curve.closure, value=x_norm_signed.result)
margin_shaped = float_math(operation=MULTIPLY, a=margin_eval.result, b=z_normalized.result * z_normalized.result)

abs_x = float_math(operation=MAXIMUM, a=x_shape.result, b=x_shape.result * -1.0)
notch_factor_raw = float_math(operation=SUBTRACT, a=1.0, b=abs_x.result / half_width.result)
notch_factor = float_math(operation=MAXIMUM, a=notch_factor_raw.result, b=0.0)

notch_depth_shape = float_math(operation=MULTIPLY, a=notch_factor.result, b=z_normalized.result * z_normalized.result)

edge_droop = float_math(operation=MULTIPLY, a=z_normalized.result * edge_weight.result, b=petal_length.result * 0.05)

y_displacement_raw = float_math(operation=SUBTRACT, a=cup_body.result * cup_amount.result, b=notch_depth_shape.result * notch_depth.result)
y_displacement_with_heart = float_math(operation=ADD, a=y_displacement_raw.result - edge_droop.result, b=heart_y.result)

arch_shape = float_math(operation=MULTIPLY, a=z_normalized.result * z_normalized.result, b=side_variation.result)
arch_delta = float_math(operation=MULTIPLY, a=arch_shape.result, b=petal_length.result * 0.078)
z_arch_pull = float_math(operation=NEGATE, a=arch_delta.result)

tip_z_gate = float_math(operation=MAXIMUM, a=z_normalized.result - 0.76, b=0.0)
tip_region_clamped = float_math(operation=MINIMUM, a=tip_z_gate.result / 0.24, b=1.0)
tip_crown_z = float_math(operation=MULTIPLY, a=tip_region_clamped.result * side_variation.result, b=petal_length.result)

z_with_flutter = float_math(operation=ADD, a=z_arch_pull.result + z_stem_round.result, b=flutter_z.result * 0.007)
z_longitudinal = float_math(operation=ADD, a=z_with_flutter.result, b=tip_crown_z.result * 0.042)

# Margin lobes add outward X push at tip (sign-preserving: push away from center)
margin_x_sign_b = float_math(operation=MINIMUM, a=separated.x * 100.0, b=1.0)
margin_x_sign = float_math(operation=MAXIMUM, a=margin_x_sign_b.result, b=-1.0)
margin_x_push = float_math(operation=MULTIPLY, a=margin_shaped.result * margin_lobes.result, b=margin_x_sign.result)
x_taper_with_margin = float_math(operation=ADD, a=x_plan.result - separated.x, b=margin_x_push.result)
xz_pull = combine_xyz(x=x_taper_with_margin.result, y=0.0, z=z_longitudinal.result)
y_only = combine_xyz(x=0.0, y=y_displacement_with_heart.result + midrib_y_scaled.result, z=0.0)
displacement = vector_math(operation=ADD, a=xz_pull.vector, b=y_only.vector)

petal_surface = set_position(geometry=subdivided.geometry, offset=displacement.vector)
petal_thickness = input_float(name="petal_thickness", default=0.011, min=0.0, max=0.08)
petal = solidify_mesh(geometry=petal_surface.geometry, thickness=petal_thickness.result)
