# Raised peaks with a pinned valley, on a closed sphere.
ball = icosphere(radius=1.0, subdivisions=5)
peaks = deform_handles(geometry=ball.mesh, handles="-0.5,0.866,0;0,1,0;0.5,0.866,0", offsets="-0.14,0.55,0;0,0,0;0.14,0.55,0", radius=1.05)
