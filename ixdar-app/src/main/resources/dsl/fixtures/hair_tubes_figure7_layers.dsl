# Recursive test. Three cells split in two, each with its own guides.
from lib.hair import *
shell = lock_envelope(path="0,2,0; 0.32,0,0; 0,-2,0", profile="0,0.38, 1,0.29", stations=24)
primary = split_tube(geometry=shell.mesh, count=3, sections=24, taper=0.22, seed=9)
secondary = split_tube(geometry=primary.geometry, count=2, sections=24, taper=0.44, seed=17)
styled = style_tubes(geometry=secondary.geometry, count=40, sections=32, seed=42)
drawn = hair_lock(curves=styled.curves, radius=0.007, sides=3)
left = transform_geometry(geometry=primary.geometry, translation=<-2.6,0,0>)
middle = transform_geometry(geometry=secondary.geometry, translation=<-1.3,0,0>)
layers = join_geometry(a=left.geometry, b=middle.geometry)
preview = join_geometry(a=layers.geometry, b=drawn.geometry)
