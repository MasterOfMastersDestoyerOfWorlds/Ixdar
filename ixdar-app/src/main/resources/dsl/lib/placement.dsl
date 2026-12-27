# Fractions run from the minimum corner to the maximum. Offsets use model units.
def bounds_anchor(geometry: GEOMETRY_BUNDLE, at: VECTOR3 = <0.5, 0.5, 0.5>, offset: VECTOR3 = <0, 0, 0>) -> VECTOR3:
    box = bound_box(geometry=geometry)
    span = vector_math(operation=SUBTRACT, a=box.max, b=box.min)
    fraction = vector_math(operation=MULTIPLY, a=span.vector, b=at)
    anchor = vector_math(operation=ADD, a=box.min + fraction.vector, b=offset)
    return(point=anchor.vector, span=span.vector)
end
