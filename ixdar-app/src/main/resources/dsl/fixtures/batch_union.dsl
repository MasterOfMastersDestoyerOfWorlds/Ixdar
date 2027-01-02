# Two separated clusters of overlapping leaves, with one label per source.
def leaf(x: FLOAT, y: FLOAT, name: STRING) -> GEOMETRY_BUNDLE:
    sphere = icosphere(radius=1.0, subdivisions=2)
    body = transform_geometry(geometry=sphere.mesh, scale=<0.45, 1.0, 0.18>, translation=<x, y, 0.0>)
    marked = label_geometry(geometry=body.geometry, labels=name)
    return(geometry=marked.geometry)
end

left = leaf(x=-2.0, y=0.0, name="left")
second = leaf(x=-1.52, y=0.38, name="second")
third = leaf(x=-1.04, y=0.42, name="third")
fourth = leaf(x=-0.56, y=0.1, name="fourth")
fifth = leaf(x=0.56, y=0.1, name="fifth")
sixth = leaf(x=1.04, y=0.42, name="sixth")
seventh = leaf(x=1.52, y=0.38, name="seventh")
right = leaf(x=2.0, y=0.0, name="right")

pair_a = join_geometry(a=left.geometry, b=second.geometry)
pair_b = join_geometry(a=third.geometry, b=fourth.geometry)
pair_c = join_geometry(a=fifth.geometry, b=sixth.geometry)
pair_d = join_geometry(a=seventh.geometry, b=right.geometry)
first = join_geometry(a=pair_a.geometry, b=pair_b.geometry)
last = join_geometry(a=pair_c.geometry, b=pair_d.geometry)
leaves = join_geometry(a=first.geometry, b=last.geometry)
# Give the joined stock UVs so the batch also exercises corner interpolation.
stock = checker_material(geometry=leaves.geometry, tile_size=0.15)
final = mesh_boolean(mesh_a=stock.geometry, operation="BATCH_UNION")
