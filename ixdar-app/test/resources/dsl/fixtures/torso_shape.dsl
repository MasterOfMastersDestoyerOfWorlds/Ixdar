from lib.figure import *
grid = mesh_grid(u_tiles=2, v_tiles=2, u_tile_size=0.1, v_tile_size=0.1)
rest = transform_geometry(geometry=grid.mesh, translation=<0,1.085,0>)
neutral = torso_shape(source=rest.geometry)
lean = torso_shape(source=rest.geometry, waist=-0.1)
broad = torso_shape(source=rest.geometry, waist=0.1)
