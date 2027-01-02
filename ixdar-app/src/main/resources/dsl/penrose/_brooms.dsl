from _materials import honeyFinish, oakFinish, ironFinish, surfFinish, redFinish, goldFinish, strawFinish
from _path import stairPath, projectedTarget
from _water import ribbon, spray

def radial(stock: GEOMETRY_BUNDLE, angle: FLOAT, radii: VECTOR3, tilt: FLOAT, size: VECTOR3) -> GEOMETRY_BUNDLE:
    lateral = float_math(operation=SINE, a=angle)
    depth = float_math(operation=COSINE, a=angle)
    placed = transform_geometry(geometry=stock, translation=<radii.x * lateral.result, radii.y, radii.z * depth.result>, rotation=<tilt, angle, 0>, scale=size)
    return(geometry=placed.geometry)
end

def stavePair(index: FLOAT, honey: GEOMETRY_BUNDLE, oak: GEOMETRY_BUNDLE) -> GEOMETRY_BUNDLE:
    step = 3.14159265 / 6
    ring = <0.278, 0, 0.278>
    size = <0.143, 0.61, 0.034>
    pair = join_geometry(items=[
        radial(stock=honey, angle=2 * index * step, radii=ring, tilt=0, size=size).geometry,
        radial(stock=oak, angle=(2 * index + 1) * step, radii=ring, tilt=0, size=size).geometry,
    ])
    return(geometry=pair.geometry)
end

def pail() -> GEOMETRY_BUNDLE:
    ironCoat = ironFinish()
    honeyCoat = honeyFinish()
    honeyBlock = set_material(geometry=cube().mesh, material=honeyCoat.material)
    oakBlock = set_material(geometry=cube().mesh, material=oakFinish().material)
    ironRing = set_material(geometry=torus(major_radius=0.3, minor_radius=0.033, major_segments=16, minor_segments=6).mesh, material=ironCoat.material)
    staves = join_geometry(items=[
        stavePair(index=i, honey=honeyBlock.geometry, oak=oakBlock.geometry).geometry for i in range(6)
    ])
    joined = join_geometry(items=[
        set_material(material=honeyCoat.material, geometry=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 0, 0>, scale=<0.29, 0.62, 0.29>).geometry).geometry,
        staves.geometry,
        transform_geometry(geometry=ironRing.geometry, translation=<0, -0.24, 0>).geometry,
        transform_geometry(geometry=ironRing.geometry, translation=<0, 0.2, 0>).geometry,
        transform_geometry(geometry=ironRing.geometry, translation=<0, 0.31, 0>).geometry,
        set_material(material=surfFinish().material, geometry=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 0.314, 0>, scale=<0.28, 0.018, 0.28>).geometry).geometry,
        set_material(material=ironCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.36, minor_radius=0.024, major_segments=16, minor_segments=6).mesh, translation=<0, 0.22, 0>, rotation=<1.5708, 0, 0>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

def bristles(index: FLOAT, phase: FLOAT) -> GEOMETRY_BUNDLE:
    angle = (index + phase) * 0.698132
    across = float_math(operation=SINE, a=angle)
    forward = float_math(operation=COSINE, a=angle)
    radialAxis = <across.result, 0, forward.result>
    root = <0, 0.624, 0> + radialAxis * 0.095
    foot = <0.041, 0.026, 0> + radialAxis * (0.354 + 0.031 * forward.result)
    fibers = curve_bezier(start=root, handle_start=root + radialAxis * 0.039 - <0, 0.215, 0>, handle_end=foot + <0.042, 0.158, 0> - radialAxis * 0.075, end=foot, resolution=6)
    tuft = curve_to_mesh(curve=fibers.curve, radius=0.072, resolution=6, radius_closure=float_curve(points="0,0.35, 0.58,0.88, 0.89,1, 1,0.57").closure)
    return(geometry=tuft.mesh)
end

# Bowed elbows wrap the pail, with three bent fingers closing over either side.
def grasp(side: FLOAT) -> GEOMETRY_BUNDLE:
    arm = curve_through_points(points="0.025,1.46,0; 0.16,1.69,0.19; 0.31,1.78,0.31; 0.49,1.92,0.33; 0.72,1.95,0.275", resolution=5)
    limb = curve_to_mesh(curve=arm.curve, radius=0.081, resolution=10, radius_closure=float_curve(points="0,1.35, 0.38,0.8, 0.51,1.15, 0.81,0.76, 1,1.18").closure)
    curl = curve_through_points(points="0.68,1.96,0.28; 0.75,2.005,0.303; 0.834,2.01,0.268; 0.86,1.97,0.222", resolution=4)
    grip = curve_to_mesh(curve=curl.curve, radius=0.036, resolution=8, radius_closure=float_curve(points="0,1.15, 0.85,1, 1,0.45").closure)
    fingers = join_geometry(items=[transform_geometry(geometry=grip.mesh, translation=<0, (i - 1) * 0.061, 0>).geometry for i in range(3)])
    wood = set_material(geometry=limb.mesh, material=oakFinish().material)
    knuckles = set_material(geometry=fingers.geometry, material=honeyFinish().material)
    posed = transform_geometry(geometry=join_geometry(items=[wood.geometry, knuckles.geometry]).geometry, scale=<1, 1, side>)
    return(geometry=posed.geometry)
end

def brush() -> GEOMETRY_BUNDLE:
    oakCoat = oakFinish()
    redCoat = redFinish()
    spine = curve_through_points(points="0,0.57,0; -0.07,1.01,0; 0.026,1.48,0; 0.012,1.87,0; -0.13,2.31,0; -0.095,2.56,0", resolution=5)
    shaft = curve_to_mesh(curve=spine.curve, radius=0.094, resolution=14, radius_closure=float_curve(points="0,1.25, 0.21,0.86, 0.46,1.28, 0.6,0.98, 0.82,0.81, 0.94,1.17, 1,0.36").closure)
    pailCenter = <0.88, 1.76, 0>
    bindings = join_geometry(items=[
        set_material(material=redCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.19 - i * 0.0352, minor_radius=0.041, major_segments=16, minor_segments=6).mesh, translation=<0, 0.55 + i * 0.08, 0>).geometry).geometry for i in range(3)
    ])
    core = curve_bezier(start=<0, 0.66, 0>, handle_start=<0, 0.39, 0>, handle_end=<0.09, 0.23, 0>, end=<0.04, 0.031, 0>, resolution=8)
    brushHead = curve_to_mesh(curve=core.curve, radius=0.314, resolution=16, radius_closure=float_curve(points="0,0.31, 0.3,0.53, 0.78,0.91, 1,1").closure)
    light = join_geometry(items=[bristles(index=i, phase=0).geometry for i in range(9)])
    dark = join_geometry(items=[bristles(index=i, phase=0.5).geometry for i in range(9)])
    straw = join_geometry(items=[brushHead.mesh, dark.geometry])
    joined = join_geometry(items=[
        set_material(geometry=straw.geometry, material=strawFinish().material).geometry,
        set_material(geometry=light.geometry, material=goldFinish().material).geometry,
        set_material(material=oakCoat.material, geometry=shaft.mesh).geometry,
        bindings.geometry, grasp(side=1).geometry, grasp(side=-1).geometry,
        transform_geometry(geometry=pail().geometry, translation=pailCenter, rotation=<0, 0, -2.05>).geometry,
    ])
    return(geometry=joined.geometry, lip=pailCenter + <0.23, -0.14, 0>)
end

# One bucket tips toward the apprentice while still feeding the next broom.
def carrier(foot: VECTOR3, target: VECTOR3, size: FLOAT, arc: FLOAT, turn: FLOAT = 0) -> GEOMETRY_BUNDLE:
    broom = brush()
    rim = separate_xyz(vector=broom.lip)
    direction = separate_xyz(vector=target - foot)
    bearing = float_math(operation=ATAN2, a=-direction.z, b=direction.x)
    yaw = bearing.result + turn
    forward = float_math(operation=COSINE, a=yaw)
    across = float_math(operation=SINE, a=yaw)
    lip = foot + <rim.x * forward.result, rim.y, -rim.x * across.result> * size
    body = transform_geometry(geometry=broom.geometry, translation=foot, rotation=<0, yaw, 0>, scale=<size, size, size>)

    impact = target + <0, 0.86, 0>
    delta = separate_xyz(vector=impact - lip)
    horizontal = vector_math(operation=ADD, a=<delta.x, 0, delta.z>)
    reach = vector_math(operation=ADD, a=impact - lip)
    tilt = float_math(operation=ATAN2, a=delta.y, b=horizontal.result)
    heading = float_math(operation=ATAN2, a=-delta.z, b=delta.x)
    stream = transform_geometry(geometry=ribbon().geometry, rotation=<0, 0, tilt.result>, scale=<reach.result, arc, 1>)
    pour = transform_geometry(geometry=stream.geometry, translation=lip, rotation=<0, heading.result, 0>)
    splash = transform_geometry(geometry=spray().geometry, translation=foot + <0, 0.86, 0>, rotation=<0, yaw, 0>, scale=<0.71, 0.79, 0.71>)
    action = join_geometry(items=[body.geometry, pour.geometry, splash.geometry])
    return(geometry=action.geometry, lip=lip, impact=impact)
end

def downstream(riseScale: FLOAT = 1) -> GEOMETRY_BUNDLE:
    path = stairPath(lane=-1, riseScale=riseScale)
    bellFoot = path.bell + <0, 0.1, 0>
    across = projectedTarget(foot=path.seam, shift=-path.depthGap)
    back1 = carrier(foot=path.back1, target=across.foot, size=0.67353, arc=0.9568)
    back2 = carrier(foot=path.back2, target=path.back1, size=0.66852, arc=0.73676)
    back3 = carrier(foot=path.back3, target=path.back2, size=0.61548, arc=0.51882)
    back4 = carrier(foot=path.back4, target=path.back3, size=0.67856, arc=0.65277)
    bell = carrier(foot=bellFoot, target=path.back4, size=0.66255, arc=0.89858)
    east1 = carrier(foot=path.east1, target=bellFoot, size=0.61699, arc=0.79381)
    east2 = carrier(foot=path.east2, target=path.east1, size=0.68287, arc=0.52853)
    east3 = carrier(foot=path.east3, target=path.east2, size=0.65631, arc=0.60959)
    east4 = carrier(foot=path.east4, target=path.east3, size=0.61951, arc=0.85075)
    nearRight = carrier(foot=path.nearRight, target=path.east4, size=0.68636, arc=0.8899, turn=-1.264451)
    front1 = carrier(foot=path.front1, target=path.nearRight, size=0.64998, arc=0.55594)
    front2 = carrier(foot=path.front2, target=path.front1, size=0.62295, arc=0.49671)
    front3 = carrier(foot=path.front3, target=path.front2, size=0.68892, arc=0.73541)
    front4 = carrier(foot=path.front4, target=path.front3, size=0.64373, arc=0.76431)
    nearLeft = carrier(foot=path.nearLeft, target=path.front4, size=0.62723, arc=0.59636)
    west1 = carrier(foot=path.west1, target=path.nearLeft, size=0.69048, arc=0.50908)
    west2 = carrier(foot=path.west2, target=path.west1, size=0.63774, arc=0.6532)
    west3 = carrier(foot=path.west3, target=path.west2, size=0.63223, arc=0.74539)
    west4 = carrier(foot=path.west4, target=path.west3, size=0.691, arc=0.51894)
    seam = carrier(foot=path.seam, target=path.west4, size=0.63217, arc=0.49667)
    lane = join_geometry(items=[
        back1.geometry, back2.geometry, back3.geometry, back4.geometry, bell.geometry,
        east1.geometry, east2.geometry, east3.geometry, east4.geometry, nearRight.geometry,
        front1.geometry, front2.geometry, front3.geometry, front4.geometry, nearLeft.geometry,
        west1.geometry, west2.geometry, west3.geometry, west4.geometry, seam.geometry,
    ])
    return(geometry=lane.geometry, overflow=nearRight.lip)
end
