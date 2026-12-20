# One flat pattern fitted to two different torso widths.
from lib.fit_round import *

def fitted_example(width: FLOAT) -> GEOMETRY_BUNDLE:
    sphere_base = sphere(size=1.0, resolution=32)
    welded = merge_by_distance(geometry=sphere_base.mesh, distance=0.0001)
    sizes = combine_xyz(x=width, y=1.35, z=0.85)
    torso = transform_geometry(geometry=welded.geometry, scale=sizes.vector)
    sheet = mesh_grid(u_tiles=36, v_tiles=22, u_total_size=0.95, v_total_size=0.7)
    upright = transform_geometry(geometry=sheet.mesh, rotation=<1.5707963, 0.0, 0.0>)
    bent = lay_on(geometry=upright.geometry, target=torso.geometry, lift=0.045, unroll=0.42)
    shell = solidify_mesh(geometry=bent.mesh, thickness=0.018)
    assembled = join_geometry(a=torso.geometry, b=shell.geometry)
    return(mesh=assembled.geometry)
end

narrow = fitted_example(width=0.8)
wide = fitted_example(width=1.2)
right = transform_geometry(geometry=wide.mesh, translation=<1.45, 0.0, 0.0>)
result = join_geometry(a=narrow.mesh, b=right.geometry)
