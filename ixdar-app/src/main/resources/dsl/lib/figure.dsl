from cloth import *

# Rest space, metres, Y up and +Z forward. The defaults match DSL-70's adult A pose.
# Both weights are evaluated before any movement. The limbs stay outside the support.
def section_weight(source: GEOMETRY_BUNDLE, center: VECTOR3, inv_radius: VECTOR3) -> FLOAT:
    pos = input_position(geometry=source)
    delta = vector_math(operation=SUBTRACT, a=pos.vector, b=center)
    local = vector_math(operation=MULTIPLY, a=delta.vector, b=inv_radius)
    square = vector_math(operation=DOT_PRODUCT, a=local.vector, b=local.vector)
    ramp = map_range(value=square.result, from_min=0.0, from_max=1.0, to_min=1.0, to_max=0.0, mode=SMOOTH_STEP, clamp=true)
    return(weight=ramp.result)
end

# Fractional gains, not circumferences. The upper support ends below the collar.
def torso_shape(source: GEOMETRY_BUNDLE, waist: FLOAT = 0.0, chest: FLOAT = 0.0, abdomen: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    mid = section_weight(source=source, center=<0.0,1.085,0.0>, inv_radius=<3.6,5.5,3.6>)
    upper = section_weight(source=source, center=<0.0,1.305,-0.025>, inv_radius=<4.3,5.7,3.5>)
    belly = section_weight(source=source, center=<0.0,1.08,0.12>, inv_radius=<5.0,5.5,7.5>)
    pos = input_position(geometry=source)
    across = vector_math(operation=MULTIPLY, a=pos.vector, b=<1.0,0.0,0.8>)
    gain = float_math(operation=ADD, a=mid.weight * waist, b=upper.weight * chest)
    shift = vector_math(operation=SCALE, a=across.vector, scale=gain.result)
    front = combine_xyz(x=0.0, y=0.0, z=belly.weight * abdomen)
    total = vector_math(operation=ADD, a=shift.vector, b=front.vector)
    moved = set_position(geometry=source, offset=total.vector)
    return(mesh=moved.geometry)
end

# Sew the DSL-70 pattern in rest space so both builds keep the same seams.
# Refit the open sheet to the chosen identity before giving it thickness.
def fitted_doublet(neutral: GEOMETRY_BUNDLE, person: GEOMETRY_BUNDLE, clearance: FLOAT = 0.021, shoulder: VECTOR3 = <0.165,1.422,-0.084>, wrist: VECTOR3 = <0.481,1.005,-0.027>) -> GEOMETRY_BUNDLE:
    pattern = doublet(body=neutral, under=neutral, shoulder=shoulder, wrist=wrist, ease=0.015)
    # Close short seam gaps. Each intentional cuff has 28 edges, the collar and hem have more.
    triangles = triangulate_mesh(geometry=pattern.sheet)
    sewn = repair_mesh(geometry=triangles.geometry, prune_exposed=false, unfold=false, max_hole_edges=27, min_shell_faces=0, strict=false)
    relaxed = smooth_mesh(geometry=sewn.geometry, passes=10, lambda=0.5, mu=0.0)
    refined = subdivision_surface(geometry=relaxed.geometry, levels=1)
    fitted = cloth_clear(sheet=refined.geometry, under=person, clearance=clearance)
    pressed = smooth_mesh(geometry=fitted.sheet, passes=8, lambda=0.5, mu=0.0)
    coat = cloth_finish(sheet=pressed.geometry, tag="doublet")
    return(mesh=coat.mesh, sheet=pressed.geometry)
end
