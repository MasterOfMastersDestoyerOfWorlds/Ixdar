# Fur and hair as def groups (MESH-99), built from general nodes: scatter_points places the roots,
# curve_bezier draws one strand curve (curl is its shape), curve_to_mesh with a radius_profile tapers
# it into a tube or flattens it into a ribbon, and instance_on_points copies it onto the roots,
# standing along each surface normal and scaled by a random per-point length jitter.
#   from lib.hair import *
#   fur = hair(surface=base.mesh, count=4000, length=0.14, length_jitter=0.4, curl=0.2, seed=3)
#   furred = join_geometry(a=base.mesh, b=fur.geometry)
# Left out: clumping (pulling strands toward the nearest guide strand) has no general operation yet;
# it needs a way to move points toward the nearest of a chosen subset of points.

# One strand curve of unit height up +Y, bowed sideways into an S by `curl` (a fraction of its length).
def strand_curve(length: FLOAT = 0.2, curl: FLOAT = 0.0, points: INT = 6) -> GEOMETRY_BUNDLE:
    bow = float_math(operation="MULTIPLY", a=length, b=curl)
    back = float_math(operation="NEGATE", a=bow.result)
    third = float_math(operation="MULTIPLY", a=length, b=0.3333333)
    two_thirds = float_math(operation="MULTIPLY", a=length, b=0.6666667)
    first = combine_xyz(x=bow.result, y=third.result, z=0.0)
    second = combine_xyz(x=back.result, y=two_thirds.result, z=0.0)
    top = combine_xyz(x=0.0, y=length, z=0.0)
    path = curve_bezier(resolution=points, start=<0.0, 0.0, 0.0>, handle_start=first.vector, handle_end=second.vector, end=top.vector)
    return(curve=path.geometry)
end

# The radius profile of a taper: radius at the root, `tip` times it at the end of the strand.
def strand_taper(length: FLOAT = 0.2, radius: FLOAT = 0.005, tip: FLOAT = 0.0, curl: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    reach = float_math(operation="ADD", a=1.0, b=curl)
    far = float_math(operation="MULTIPLY", a=length, b=reach.result)
    end_radius = float_math(operation="MULTIPLY", a=radius, b=tip)
    taper = curve_bezier(resolution=1, start=<radius, 0.0, 0.0>, end=combine_xyz(x=end_radius.result, y=far.result, z=0.0).vector)
    return(curve=taper.geometry)
end

# A round strand: a tapered tube of `sides` sides along the strand curve, standing on +Y.
def hair_strand(length: FLOAT = 0.2, radius: FLOAT = 0.005, tip: FLOAT = 0.0, curl: FLOAT = 0.0, sides: INT = 4, points: INT = 6) -> GEOMETRY_BUNDLE:
    path = strand_curve(length=length, curl=curl, points=points)
    taper = strand_taper(length=length, radius=radius, tip=tip, curl=curl)
    tube = curve_to_mesh(curve=path.curve, radius_profile=taper.curve, resolution=sides)
    return(mesh=tube.geometry)
end

# A flat strand: the same taper drawn with a cross-section of width twice the radius and a hair's thickness.
def hair_ribbon(length: FLOAT = 0.2, radius: FLOAT = 0.005, tip: FLOAT = 0.0, curl: FLOAT = 0.0, points: INT = 6) -> GEOMETRY_BUNDLE:
    path = strand_curve(length=length, curl=curl, points=points)
    taper = strand_taper(length=length, radius=radius, tip=tip, curl=curl)
    diamond = circle_curve(radius=1.0, resolution=4)
    upright = transform_geometry(geometry=diamond.geometry, rotation=<1.5707964, 0.0, 0.0>)
    flat = transform_geometry(geometry=upright.geometry, scale=<1.0, 0.1, 1.0>)
    strip = curve_to_mesh(curve=path.curve, profile_curve=flat.geometry, radius_profile=taper.curve)
    return(mesh=strip.geometry)
end

# Fur over `surface`: `count` tapered tubes standing along the surface normal, each shortened by up to
# `length_jitter` of its length at random.
def hair(surface: GEOMETRY_BUNDLE, count: INT = 500, length: FLOAT = 0.2, length_jitter: FLOAT = 0.0, curl: FLOAT = 0.0, radius: FLOAT = 0.005, tip: FLOAT = 0.0, sides: INT = 4, points: INT = 6, seed: INT = 0) -> GEOMETRY_BUNDLE:
    roots = scatter_points(surface=surface, count=count, seed=seed)
    strand = hair_strand(length=length, radius=radius, tip=tip, curl=curl, sides=sides, points=points)
    lowest = float_math(operation="SUBTRACT", a=1.0, b=length_jitter)
    shorten = random_value(mode="FLOAT", domain="POINT", geometry=roots.geometry, min=lowest.result, max=1.0, seed=seed)
    stand = align_rotation_to_vector(vector=roots.normal)
    fur = instance_on_points(points=roots.geometry, instance=strand.mesh, rotation=stand.rotation, uniform_scale=shorten.float_out)
    return(geometry=fur.geometry)
end

# Give a bundle of open fibers thickness, tapering each toward its last point.
def hair_lock(curves: GEOMETRY_BUNDLE, radius: FLOAT = 0.004, sides: INT = 4) -> GEOMETRY_BUNDLE:
    taper = float_curve(points="0,1, 0.75,0.85, 1,0.1")
    swept = curve_to_mesh(curve=curves, radius=radius, radius_closure=taper.closure, resolution=sides, fill_caps=false)
    return(geometry=swept.geometry)
end

# Reconstruct a lock from a center path and a radius ramp before sampling the mesh.
def lock_envelope(path: STRING, profile: STRING, stations: INT = 40, sides: INT = 12, width: FLOAT = 1.0) -> GEOMETRY_BUNDLE:
    guide = curve_through_points(points=path, resolution=8)
    sampled = resample_curve(curve=guide.geometry, mode=COUNT, count=stations)
    envelope_width = float_curve(points=profile)
    skin = curve_to_mesh(curve=sampled.geometry, radius=width, radius_closure=envelope_width.closure, resolution=sides, fill_caps=false)
    return(mesh=skin.geometry)
end

# The path describes the silhouette only. The strands use the resulting surface.
def groom_lock(path: STRING, profile: STRING, seed: INT, count: INT = 48, sections: INT = 40, radius: FLOAT = 0.009, strays: FLOAT = 0.04, ripple: FLOAT = 0.08, clumps: INT = 0, taper: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    shape = lock_envelope(path=path, profile=profile, stations=sections)
    fibers = tube_to_curves(geometry=shape.mesh, count=count, sections=sections, seed=seed, strays=strays, ripple=ripple, clumps=clumps, clump_taper=taper)
    drawn = hair_lock(curves=fibers.curves, radius=radius, sides=3)
    return(geometry=drawn.geometry, curves=fibers.curves)
end

# Curl a swept lock about Y. The quadratic envelope pins the root and its tangent.
def curl_lock(path: STRING, seed: INT, width: FLOAT = 0.12, curl: FLOAT = 0.08, turns: FLOAT = 2.0, phase: FLOAT = 0.0, count: INT = 320, sections: INT = 64, guides: INT = 8, strength: FLOAT = 0.37, variation: FLOAT = 0.033, trim: FLOAT = 0.21) -> GEOMETRY_BUNDLE:
    tube = lock_envelope(path=path, stations=sections, width=width, sides=12, profile="0,0.63, 0.16,0.95, 0.4,0.84, 0.76,1, 0.91,0.86, 1,0.62")
    # An uncapped sweep stores each ring consecutively. Move all twelve corners together.
    index = input_vertex_index(geometry=tube.mesh)
    ring = float_math(operation="DIVIDE", a=index.result, b=12)
    fraction = float_math(operation="FRACT", a=ring.result)
    station = float_math(operation="SUBTRACT", a=ring.result, b=fraction.result)
    last = float_math(operation="SUBTRACT", a=sections, b=1)
    t = float_math(operation="DIVIDE", a=station.result, b=last.result)
    angle = float_math(operation="MULTIPLY", a=turns, b=6.2831853)
    arc = float_math(operation="MULTIPLY", a=t.result, b=angle.result)
    theta = float_math(operation="ADD", a=arc.result, b=phase)
    ramp = float_math(operation="MULTIPLY", a=t.result, b=t.result)
    reach = float_math(operation="MULTIPLY", a=ramp.result, b=curl)
    x = float_math(operation="MULTIPLY", a=reach.result, b=float_math(operation="COSINE", a=theta.result).result)
    z = float_math(operation="MULTIPLY", a=reach.result, b=float_math(operation="SINE", a=theta.result).result)
    shift = combine_xyz(x=x.result, y=0, z=z.result)
    bent = set_position(geometry=tube.mesh, offset=shift.vector)
    groom = style_tubes(geometry=bent.geometry, count=count, sections=sections, seed=seed, guides=guides, strength=strength, amplitude=variation, strays=0.055, lift=0.85, trim=trim)
    return(curves=groom.curves, tube=bent.geometry)
end

# The open child meshes can be split again or sampled independently.
def split_tube(geometry: GEOMETRY_BUNDLE, count: INT = 4, sections: INT = 40, taper: FLOAT = 0.3, seed: INT = 0) -> GEOMETRY_BUNDLE:
    split = tube_to_curves(geometry=geometry, per_island=true, count=1, clumps=count, sections=sections, seed=seed, clump_taper=taper)
    return(geometry=split.bundles)
end

# Seeded XYZ displacement along each strand. The root stays on its attachment point.
def noise_curves(curves: GEOMETRY_BUNDLE, amplitude: FLOAT = 0.01, frequency: FLOAT = 6.0, seed: INT = 0) -> GEOMETRY_BUNDLE:
    varied = curve_deform(curve=curves, amplitude=amplitude, noise_frequency=frequency, noise_seed=seed)
    return(geometry=varied.geometry)
end

# Distribute strands and guides independently on every input island. Two bands of
# variation are independent of the tube shape and preserve the first point.
def style_tubes(geometry: GEOMETRY_BUNDLE, count: INT = 64, sections: INT = 48, seed: INT = 0, guides: INT = 3, strength: FLOAT = 0.62, amplitude: FLOAT = 0.025, strays: FLOAT = 0.05, lift: FLOAT = 2.2, trim: FLOAT = 0.0) -> GEOMETRY_BUNDLE:
    outside = float_curve(points="0,0, 0.55,0, 0.8,0.36, 1,1")
    fibers = tube_to_curves(geometry=geometry, per_island=true, count=count, sections=sections, seed=seed, strays=strays, stray_weight=outside.closure, stray_lift=lift)
    paths = tube_to_curves(geometry=geometry, per_island=true, count=guides, sections=sections, seed=seed)
    gathered = clump_curves(curves=fibers.curves, guides=paths.curves, strength=strength, power=0.8, trim=trim, seed=seed)
    waves = noise_curves(curves=gathered.geometry, amplitude=amplitude, frequency=4.0, seed=seed)
    fine_scale = float_math(operation="MULTIPLY", a=amplitude, b=0.35)
    fly = noise_curves(curves=waves.geometry, amplitude=fine_scale.result, frequency=16.0, seed=seed)
    return(curves=fly.geometry, guides=paths.curves, roots=fibers.curves, grouped=gathered.geometry)
end

# Model a broad lock once, then evaluate every child as its own tube.
def layered_lock(path: STRING, profile: STRING, seed: INT, cells: INT = 4, count: INT = 96, sections: INT = 76, radius: FLOAT = 0.004, taper: FLOAT = 0.42, strength: FLOAT = 0.58, amplitude: FLOAT = 0.052, strays: FLOAT = 0.06) -> GEOMETRY_BUNDLE:
    envelope = lock_envelope(path=path, profile=profile, stations=sections, sides=16)
    parts = split_tube(geometry=envelope.mesh, count=cells, sections=sections, taper=taper, seed=seed)
    groom = style_tubes(geometry=parts.geometry, count=count, sections=sections, seed=seed, strength=strength, amplitude=amplitude, strays=strays)
    swept = hair_lock(curves=groom.curves, radius=radius, sides=3)
    return(geometry=swept.geometry, curves=groom.curves, parts=parts.geometry, guides=groom.guides)
end
