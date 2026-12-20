# Synthetic torso. Change the scale to refit the shoulder markers and measuring tape.
ball = icosphere(radius=1.0, subdivisions=3)
torso = transform_geometry(geometry=ball.mesh, scale=<0.95,1.22,0.55>)
# Bind a waist ring on the same surface that carries the shoulder landmarks.
surface = surface_metric(geometry=torso.geometry)
waist = spline_ring(geometry=surface.geometry, metric=surface.metric, points="0.95,0,0; 0,0,0.55; -0.95,0,0; 0,0,-0.55", label="waist")
tape = sample_surface_anchors(surface=waist.geometry, anchors="right_shoulder,558,102,382,387,0.16292655,0.16521252,0.67186093;r3,274,76,279,278,0.28998008,0.67983918,0.03018075;r2,284,74,281,278,0.17293573,0.71982875,0.10723551;r1,308,22,292,280,0.3279939,0.34403917,0.32796693;sternum,302,78,286,291,0.16963753,0.12655737,0.7038051;l1,289,47,286,173,0.2965487,0.01006153,0.69338977;l2,28,45,175,172,0.16630147,0.68781624,0.14588229;l3,52,13,188,174,0.32795447,0.3119155,0.36013003;left_shoulder,46,50,181,187,0.17619508,0.08791878,0.73588614")
pin = icosphere(radius=0.052, subdivisions=2)
marks = instance_on_points(points=tape.points, instance=pin.mesh)
beads = realize_instances(geometry=marks.geometry)
line = curve_to_mesh(curve=tape.points, radius=0.021)
guide = join_geometry(a=line.geometry, b=beads.mesh)
example = join_geometry(a=waist.geometry, b=guide.geometry)
