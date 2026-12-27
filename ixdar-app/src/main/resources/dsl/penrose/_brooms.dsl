from _materials import honeyFinish, oakFinish, ironFinish, surfFinish, redFinish, goldFinish, strawFinish
from _path import stairPath, projectedTarget
from _water import ribbon, spray

# pail
def pail() -> GEOMETRY_BUNDLE:
    ironCoat = ironFinish()
    honeyCoat = honeyFinish()
    honeyBlock = set_material(geometry=cube().mesh, material=honeyCoat.material)
    oakBlock = set_material(geometry=cube().mesh, material=oakFinish().material)
    ironRing = set_material(geometry=torus(major_radius=0.3, minor_radius=0.033, major_segments=16, minor_segments=6).mesh, material=ironCoat.material)
    joined = join_geometry(items=[
        set_material(material=honeyCoat.material, geometry=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 0, 0>, scale=<0.29, 0.62, 0.29>).geometry).geometry,
        transform_geometry(geometry=honeyBlock.geometry, translation=<0, 0, 0.278>, rotation=<0, 0, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=oakBlock.geometry, translation=<0.139, 0, 0.24076>, rotation=<0, 0.5236, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=honeyBlock.geometry, translation=<0.24076, 0, 0.139>, rotation=<0, 1.0472, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=oakBlock.geometry, translation=<0.278, 0, 0>, rotation=<0, 1.5708, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=honeyBlock.geometry, translation=<0.24076, 0, -0.139>, rotation=<0, 2.0944, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=oakBlock.geometry, translation=<0.139, 0, -0.24076>, rotation=<0, 2.61799, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=honeyBlock.geometry, translation=<0, 0, -0.278>, rotation=<0, 3.14159, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=oakBlock.geometry, translation=<-0.139, 0, -0.24076>, rotation=<0, 3.66519, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=honeyBlock.geometry, translation=<-0.24076, 0, -0.139>, rotation=<0, 4.18879, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=oakBlock.geometry, translation=<-0.278, 0, 0>, rotation=<0, 4.71239, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=honeyBlock.geometry, translation=<-0.24076, 0, 0.139>, rotation=<0, 5.23599, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=oakBlock.geometry, translation=<-0.139, 0, 0.24076>, rotation=<0, 5.75959, 0>, scale=<0.143, 0.61, 0.034>).geometry,
        transform_geometry(geometry=ironRing.geometry, translation=<0, -0.24, 0>).geometry,
        transform_geometry(geometry=ironRing.geometry, translation=<0, 0.2, 0>).geometry,
        transform_geometry(geometry=ironRing.geometry, translation=<0, 0.31, 0>).geometry,
        set_material(material=surfFinish().material, geometry=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 0.314, 0>, scale=<0.28, 0.018, 0.28>).geometry).geometry,
        set_material(material=ironCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.36, minor_radius=0.024, major_segments=16, minor_segments=6).mesh, translation=<0, 0.22, 0>, rotation=<1.5708, 0, 0>).geometry).geometry,
    ])
    return(geometry=joined.geometry)
end

# brush
def brush() -> GEOMETRY_BUNDLE:
    oakCoat = oakFinish()
    redCoat = redFinish()
    goldCone = set_material(geometry=cone(segments=16).mesh, material=goldFinish().material)
    strawCone = set_material(geometry=cone(segments=16).mesh, material=strawFinish().material)
    honeySphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=honeyFinish().material)
    oakSphere = set_material(geometry=uv_sphere(segments=12, rings=8).mesh, material=oakCoat.material)
    pailCenter = <0.88, 1.76, 0>
    bindings = join_geometry(items=[
        set_material(material=redCoat.material, geometry=transform_geometry(geometry=torus(major_radius=0.19 - i * 0.0352, minor_radius=0.041, major_segments=16, minor_segments=6).mesh, translation=<0, 0.55 + i * 0.08, 0>).geometry).geometry for i in range(3)
    ])
    joined = join_geometry(items=[
        transform_geometry(geometry=goldCone.geometry, translation=<0, 0.44, 0>, scale=<0.45, 0.88, 0.37>).geometry,
        transform_geometry(geometry=goldCone.geometry, translation=<0, 0.34, 0.24>, rotation=<-0.38, 0, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<0.11715, 0.34, 0.21623>, rotation=<-0.38, 0.4488, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<0.21109, 0.34, 0.14964>, rotation=<-0.38, 0.8976, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=goldCone.geometry, translation=<0.26323, 0.34, 0.05341>, rotation=<-0.38, 1.3464, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<0.26323, 0.34, -0.05341>, rotation=<-0.38, 1.7952, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<0.21109, 0.34, -0.14964>, rotation=<-0.38, 2.24399, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=goldCone.geometry, translation=<0.11715, 0.34, -0.21623>, rotation=<-0.38, 2.69279, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<0, 0.34, -0.24>, rotation=<-0.38, 3.14159, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<-0.11715, 0.34, -0.21623>, rotation=<-0.38, 3.59039, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=goldCone.geometry, translation=<-0.21109, 0.34, -0.14964>, rotation=<-0.38, 4.03919, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<-0.26323, 0.34, -0.05341>, rotation=<-0.38, 4.48799, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<-0.26323, 0.34, 0.05341>, rotation=<-0.38, 4.93679, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=goldCone.geometry, translation=<-0.21109, 0.34, 0.14964>, rotation=<-0.38, 5.38559, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        transform_geometry(geometry=strawCone.geometry, translation=<-0.11715, 0.34, 0.21623>, rotation=<-0.38, 5.83439, 0>, scale=<0.116, 0.68, 0.112>).geometry,
        set_material(material=oakCoat.material, geometry=transform_geometry(geometry=cylinder(segments=16).mesh, translation=<0, 1.52, 0>, rotation=<0, 0, -0.09>, scale=<0.081, 1.94, 0.081>).geometry).geometry,
        transform_geometry(geometry=honeySphere.geometry, translation=<-0.087, 2.46, 0>, scale=<0.082, 0.12, 0.083>).geometry,
        bindings.geometry,
        transform_geometry(geometry=oakSphere.geometry, translation=<0.18, 1.68, -0.11>, rotation=<0, 0, -0.84>, scale=<0.075, 0.34, 0.083>).geometry,
        transform_geometry(geometry=honeySphere.geometry, translation=<0.53, 1.92, -0.22>, rotation=<0, 0, 0.21>, scale=<0.29, 0.068, 0.07>).geometry,
        transform_geometry(geometry=oakSphere.geometry, translation=<0.77, 1.98, -0.22>, scale=<0.093, 0.12, 0.094>).geometry,
        transform_geometry(geometry=oakSphere.geometry, translation=<0.18, 1.68, 0.11>, rotation=<0, 0, -0.84>, scale=<0.075, 0.34, 0.083>).geometry,
        transform_geometry(geometry=honeySphere.geometry, translation=<0.53, 1.92, 0.22>, rotation=<0, 0, 0.21>, scale=<0.29, 0.068, 0.07>).geometry,
        transform_geometry(geometry=oakSphere.geometry, translation=<0.77, 1.98, 0.22>, scale=<0.093, 0.12, 0.094>).geometry,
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

def upstream(riseScale: FLOAT = 1) -> GEOMETRY_BUNDLE:
    path = stairPath(lane=1, riseScale=riseScale)
    bellFoot = path.bell + <0, 0.1, 0>
    across = projectedTarget(foot=path.back1, shift=path.depthGap)
    back1 = carrier(foot=path.back1, target=path.back2, size=0.67353, arc=0.90353)
    back2 = carrier(foot=path.back2, target=path.back3, size=0.615, arc=0.70979)
    back3 = carrier(foot=path.back3, target=path.back4, size=0.67407, arc=0.51296)
    back4 = carrier(foot=path.back4, target=bellFoot, size=0.66794, arc=0.61727)
    bell = carrier(foot=bellFoot, target=path.east1, size=0.61558, arc=0.83439)
    east1 = carrier(foot=path.east1, target=path.east2, size=0.67903, arc=0.75531)
    east2 = carrier(foot=path.east2, target=path.east3, size=0.66193, arc=0.53062)
    east3 = carrier(foot=path.east3, target=path.east4, size=0.6172, arc=0.61349)
    east4 = carrier(foot=path.east4, target=path.nearRight, size=0.68326, arc=0.80419)
    nearRight = carrier(foot=path.nearRight, target=path.front1, size=0.65567, arc=0.72459)
    front1 = carrier(foot=path.front1, target=path.front2, size=0.61981, arc=0.48671)
    front2 = carrier(foot=path.front2, target=path.front3, size=0.68666, arc=0.49035)
    front3 = carrier(foot=path.front3, target=path.front4, size=0.64934, arc=0.73936)
    front4 = carrier(foot=path.front4, target=path.nearLeft, size=0.62335, arc=0.76398)
    nearLeft = carrier(foot=path.nearLeft, target=path.west1, size=0.68912, arc=0.49328)
    west1 = carrier(foot=path.west1, target=path.west2, size=0.64311, arc=0.41911)
    west2 = carrier(foot=path.west2, target=path.west3, size=0.62771, arc=0.6542)
    west3 = carrier(foot=path.west3, target=path.west4, size=0.69058, arc=0.73956)
    west4 = carrier(foot=path.west4, target=path.seam, size=0.63716, arc=0.54448)
    seam = carrier(foot=path.seam, target=across.foot, size=0.63277, arc=0.49894)
    lane = join_geometry(items=[
        back1.geometry, back2.geometry, back3.geometry, back4.geometry, bell.geometry,
        east1.geometry, east2.geometry, east3.geometry, east4.geometry, nearRight.geometry,
        front1.geometry, front2.geometry, front3.geometry, front4.geometry, nearLeft.geometry,
        west1.geometry, west2.geometry, west3.geometry, west4.geometry, seam.geometry,
    ])
    return(geometry=lane.geometry)
end
