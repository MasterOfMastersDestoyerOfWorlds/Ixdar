# Standalone regression model for the Charles groom, with no external files.
from lib.hair import *
from lib.charles5 import *

sphere = uv_sphere(radius=1.0, segments=96, rings=64)
head = transform_geometry(geometry=sphere.mesh, translation=<0,0.10,-0.025>, scale=<0.505,0.73,0.665>)
groom = charles_groom(head=head.geometry)
