# Fractions run from the minimum corner to the maximum. Offsets use model units.
def bounds_anchor(geometry: GEOMETRY_BUNDLE, at: VECTOR3 = <0.5, 0.5, 0.5>, offset: VECTOR3 = <0, 0, 0>) -> VECTOR3:
    box = bound_box(geometry=geometry)
    span = vector_math(operation=SUBTRACT, a=box.max, b=box.min)
    fraction = vector_math(operation=MULTIPLY, a=span.vector, b=at)
    anchor = vector_math(operation=ADD, a=box.min + fraction.vector, b=offset)
    return(point=anchor.vector, span=span.vector)
end

# Keep whole removable fittings out of the masonry boolean, even when both use stone.
def buildMasonry(parts: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    loose = input_label(geometry=parts, label="fitting", domain=POINT)
    fixed = boolean_math(a=loose.value, operation=NOT)
    stock = delete_geometry(geometry=parts, selection=loose.value)
    fittings = delete_geometry(geometry=parts, selection=fixed.value)
    stone = mesh_boolean(mesh_a=stock.geometry, operation=BATCH_UNION)
    joined = join_geometry(items=[stone.geometry, fittings.geometry])
    return(geometry=joined.geometry, masonry=stone.geometry, fittings=fittings.geometry)
end
