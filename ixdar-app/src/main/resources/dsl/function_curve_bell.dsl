# A tube bent into a bell curve whose height is written with unary minus: exp(-(x-0.5)^2 * 24) (ticket DSL-147).
# The same bump written exp(0-pow(x-0.5,2)*24) gives the identical tube.
section = mesh_grid(u_tiles=1, v_tiles=1, u_tile_size=0.1, v_tile_size=0.1)
path_src = mesh_grid(u_tiles=16, v_tiles=1, u_tile_size=0.25, v_tile_size=0.04)
path_curve = mesh_to_curve(geometry=path_src.mesh, source=BOUNDARY)
path_fine = resample_curve(curve=path_curve.geometry, length=0.07)
bell = function_curve(expression="exp(-(x-0.5)^2*24)", resolution=128)
bent = curve_deform(curve=path_fine.geometry, closure=bell.closure, source_axis=X, target_axis=Z, from_min=-2.0, from_max=2.0, amplitude=1.5)
tube = curve_to_mesh(curve=bent.geometry, profile_face=section.mesh, fill_caps=true)
