from lib.figure import *
from lib.face import *
grid = mesh_grid(u_tiles=2, v_tiles=2, u_tile_size=0.1, v_tile_size=0.1)
rest = transform_geometry(geometry=grid.mesh, translation=<0,1.643,0.128>)
split = triangulate_mesh(geometry=rest.geometry)
torso = torso_shape(source=split.geometry, waist=0.1, chest=0.1)
first = angular_face(source=torso.mesh)
second = broad_face(source=torso.mesh)
