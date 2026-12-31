# Stand-in base body for garment work (DSL-69): a plain adult-male mannequin, 1.8 high, standing on
# y=0 and facing +Z, built from swept tubes and joint balls. It is a placeholder for the film's
# nude bald base body: garments in lib/cloth.dsl take the body mesh as an input and fit it by
# shrinkwrap, and take the limb joints as vectors, so a replacement body only has to supply a mesh
# and the same joint points (the body plan's part labels, once they exist).
#   from lib.mannequin import *
#   body = mannequin(arm_angle=0.45)

from sweep import *

# A point on the left arm's straight axis, `reach` from the shoulder at (0.2, 1.42, 0), the arm
# hanging `arm_angle` radians out from vertical (0 hangs straight, 1.5708 is a T-pose).
def arm_joint(arm_angle: FLOAT = 0.45, reach: FLOAT = 0.3) -> VECTOR3:
    s = float_math(operation=SINE, a=arm_angle, b=0.0)
    c = float_math(operation=COSINE, a=arm_angle, b=0.0)
    p = combine_xyz(x=0.2 + reach * s.result, y=1.42 - reach * c.result, z=0.0)
    return(point=p.vector)
end

# A ball of `radius` at `center`, to round off a joint where two tubes meet.
def joint_ball(center: VECTOR3 = <0.0, 0.0, 0.0>, radius: FLOAT = 0.05) -> GEOMETRY_BUNDLE:
    ball = uv_sphere(radius=radius, segments=20, rings=12)
    placed = transform_geometry(geometry=ball.mesh, translation=center)
    return(mesh=placed.geometry)
end

# The left arm and leg (x > 0) of the mannequin as one closed surface, its parts unioned.
def mannequin_left_side(arm_angle: FLOAT = 0.45) -> GEOMETRY_BUNDLE:
    shoulder = arm_joint(arm_angle=arm_angle, reach=0.0)
    elbow = arm_joint(arm_angle=arm_angle, reach=0.3)
    wrist = arm_joint(arm_angle=arm_angle, reach=0.56)
    fingers = arm_joint(arm_angle=arm_angle, reach=0.75)
    upper = sweep_tube(start=shoulder.point, end=elbow.point, ring=0.05, profile="0,1,1,0.8")
    fore = sweep_tube(start=elbow.point, end=wrist.point, ring=0.04, profile="0,1,0.3,1.05,1,0.7")
    hand = sweep_tube(start=wrist.point, end=fingers.point, ring=0.04, depth=0.4, profile="0,0.9,0.5,1.1,1,0.6")
    thigh = sweep_tube(start=<0.09, 0.93, 0.0>, end=<0.09, 0.5, 0.0>, ring=0.085, profile="0,1,0.2,1.05,1,0.68")
    calf = sweep_tube(start=<0.09, 0.5, 0.0>, end=<0.09, 0.09, 0.0>, ring=0.058, profile="0,1,0.3,1.08,1,0.6")
    foot = sweep_tube(start=<0.09, 0.05, -0.06>, end=<0.09, 0.04, 0.2>, ring=0.04, depth=1.0, profile="0,1.1,0.6,1,1,0.7")
    s_ball = joint_ball(center=shoulder.point, radius=0.055)
    e_ball = joint_ball(center=elbow.point, radius=0.04)
    w_ball = joint_ball(center=wrist.point, radius=0.035)
    h_ball = joint_ball(center=<0.09, 0.93, 0.0>, radius=0.085)
    k_ball = joint_ball(center=<0.09, 0.5, 0.0>, radius=0.058)
    a_ball = joint_ball(center=<0.09, 0.09, 0.0>, radius=0.05)
    j1 = mesh_boolean(mesh_a=upper.mesh, mesh_b=fore.mesh, operation=UNION)
    j2 = mesh_boolean(mesh_a=j1.geometry, mesh_b=hand.mesh, operation=UNION)
    j3 = mesh_boolean(mesh_a=j2.geometry, mesh_b=thigh.mesh, operation=UNION)
    j4 = mesh_boolean(mesh_a=j3.geometry, mesh_b=calf.mesh, operation=UNION)
    j5 = mesh_boolean(mesh_a=j4.geometry, mesh_b=foot.mesh, operation=UNION)
    j6 = mesh_boolean(mesh_a=j5.geometry, mesh_b=s_ball.mesh, operation=UNION)
    j7 = mesh_boolean(mesh_a=j6.geometry, mesh_b=e_ball.mesh, operation=UNION)
    j8 = mesh_boolean(mesh_a=j7.geometry, mesh_b=w_ball.mesh, operation=UNION)
    j9 = mesh_boolean(mesh_a=j8.geometry, mesh_b=h_ball.mesh, operation=UNION)
    j10 = mesh_boolean(mesh_a=j9.geometry, mesh_b=k_ball.mesh, operation=UNION)
    j11 = mesh_boolean(mesh_a=j10.geometry, mesh_b=a_ball.mesh, operation=UNION)
    return(mesh=j11.geometry)
end

# The whole mannequin: torso, neck, head and the mirrored left side, tagged by region.
def mannequin(arm_angle: FLOAT = 0.45) -> GEOMETRY_BUNDLE:
    torso = sweep_tube(start=<0.0, 0.92, 0.0>, end=<0.0, 1.47, 0.0>, ring=0.17, depth=0.65, profile="0,1.05,0.3,0.85,0.7,1.1,0.9,1.15,1,0.55", segments=28)
    neck = sweep_tube(start=<0.0, 1.45, 0.0>, end=<0.0, 1.63, 0.0>, ring=0.055, profile="0,1,1,0.95")
    skull = uv_sphere(radius=1.0, segments=24, rings=16)
    head_shape = transform_geometry(geometry=skull.mesh, scale=<0.095, 0.12, 0.105>, translation=<0.0, 1.69, 0.01>)
    side = mannequin_left_side(arm_angle=arm_angle)
    both = mirror_geometry(geometry=side.mesh, axis=X, merge_distance=0.0)
    position = input_position(geometry=both.geometry)
    axes = separate_xyz(vector=position.position)
    left = compare(a=axes.x, b=0.0, mode=GREATER)
    right_side = delete_geometry(geometry=both.geometry, selection=left.value, domain=POINT)
    a = mesh_boolean(mesh_a=torso.mesh, mesh_b=neck.mesh, operation=UNION)
    b = mesh_boolean(mesh_a=a.geometry, mesh_b=head_shape.geometry, operation=UNION)
    c = mesh_boolean(mesh_a=b.geometry, mesh_b=side.mesh, operation=UNION)
    d = mesh_boolean(mesh_a=c.geometry, mesh_b=right_side.geometry, operation=UNION)
    return(mesh=d.geometry)
end
