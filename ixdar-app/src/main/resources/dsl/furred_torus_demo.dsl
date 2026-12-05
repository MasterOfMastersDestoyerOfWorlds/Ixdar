# MESH-99: fur from lib/hair.dsl (scatter_points, then a tapered strand instanced on each point) over a torus.
from lib.hair import *

torus_base = torus(major_radius=1.0, minor_radius=0.35, major_segments=64, minor_segments=32)
fur = hair(surface=torus_base.mesh, count=6000, length=0.14, length_jitter=0.4, curl=0.2, radius=0.004, sides=4, points=5, seed=3)
furred = join_geometry(a=torus_base.mesh, b=fur.geometry)
