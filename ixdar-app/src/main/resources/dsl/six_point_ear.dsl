# look: clay
# A-D is the rim. B-C and F-E bound the two flat faces.
baseLoop = circle_curve(radius=1, resolution=6, start_angle=-90, end_angle=270)
ratios = combine_xyz(x=0.057, y=1, z=0.125)
attachment = transform_geometry(geometry=baseLoop.curve, scale=ratios.vector)
turns = float_curve(values=".818 .889 .889")
ear = profile_network(boundaries=attachment.geometry, sweeps=turns.closure)
final = profile_loft(network=ear.network, samples=32)
