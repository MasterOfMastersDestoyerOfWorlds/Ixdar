# Hair Tubes (Narayan 2023), Fig. 3 left. Reconstructed side profile, round sections.
from lib.hair import *
spine = curve_through_points(points="-0.66,1.50,0; -0.21,1.60,0; 0.28,1.32,0; 0.62,0.75,0; 0.78,0.04,0; 0.69,-0.62,0; 0.34,-1.10,0; -0.16,-1.30,0; -0.31,-1.46,0; -0.30,-1.67,0", resolution=8)
fine = resample_curve(curve=spine.geometry, mode=COUNT, count=64)
width = float_curve(points="0,0.29, 0.12,0.39, 0.28,0.54, 0.50,0.52, 0.69,0.39, 0.82,0.22, 0.92,0.09, 1,0.065")
lock = curve_to_mesh(curve=fine.geometry, radius=1.0, radius_closure=width.closure, resolution=24, fill_caps=false)
fibers = tube_to_curves(geometry=lock.geometry, count=200, sections=72, seed=3)
even = resample_curve(curve=fibers.curves, mode=COUNT, count=72)
drawn = hair_lock(curves=even.geometry)
source = transform_geometry(geometry=lock.geometry, translation=<-2.5,0,0>)
preview = join_geometry(a=source.geometry, b=drawn.geometry)
