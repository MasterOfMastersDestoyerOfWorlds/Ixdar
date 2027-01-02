# Camera eye for the header pose, in local coordinates before the procession scale.
def printEye() -> VECTOR3:
    eye = combine_xyz(x=24.989593, y=25.05841, z=35.889602)
    return(position=eye.vector)
end

# Local coordinates before the procession scale. Positive lane walks inside.
# The high west landing and the low back tread are separate in depth.
def stairPath(lane: FLOAT = 0, riseScale: FLOAT = 1) -> VECTOR3:
    half = 1.3
    east = 5.6
    west = -4.35
    back = -7.2
    front = 6.1
    offset = lane * 0.588
    diagonal = lane * 0.41578
    backRun = 2.65
    eastRun = (front - back - 2 * half) / 4
    frontRun = (east - west - 2 * half) / 4
    base = 0.86
    backRise = 0.15 * riseScale
    eastRise = 0.16 * riseScale
    frontRise = 0.27 * riseScale
    westRise = 0.06 * riseScale
    bellHeight = base + 4 * backRise
    rightHeight = bellHeight + 5 * eastRise
    leftHeight = rightHeight + 0.21 * riseScale + 3 * frontRise + 0.18 * riseScale
    westStart = leftHeight + 0.13 * riseScale
    highLevel = westStart + 4.5 * westRise

    # The inside edge of the high landing and the start of the low flight
    # lie on the same ray. Solve for their depth and length by similar triangles.
    eye = separate_xyz(vector=printEye().position)
    depthGap = (eye.z - back) * (highLevel - base) / (eye.y - base)
    high = back + depthGap
    # Both ends of the cut share an azimuth from the print eye.
    cut = 2 * half * (eye.x - west - half) / (eye.z - high - half)
    westRun = (front - high - 2 * half) / 4
    setback = (eye.x - west - half) * (highLevel - base) / (eye.y - highLevel)
    firstRun = east - half - 3 * backRun - (west + half - setback)

    back1 = combine_xyz(x=east - half - 3 * backRun - firstRun / 2, y=base, z=back + offset)
    back2 = combine_xyz(x=east - half - 2.5 * backRun, y=base + backRise, z=back + offset)
    back3 = combine_xyz(x=east - half - 1.5 * backRun, y=base + 2 * backRise, z=back + offset)
    back4 = combine_xyz(x=east - half - 0.5 * backRun, y=base + 3 * backRise, z=back + offset)
    bell = combine_xyz(x=east - lane * 0.39, y=bellHeight, z=back + lane * 0.39)
    east1 = combine_xyz(x=east - offset, y=bellHeight + eastRise, z=back + half + 0.5 * eastRun)
    east2 = combine_xyz(x=east - offset, y=bellHeight + 2 * eastRise, z=back + half + 1.5 * eastRun)
    east3 = combine_xyz(x=east - offset, y=bellHeight + 3 * eastRise, z=back + half + 2.5 * eastRun)
    east4 = combine_xyz(x=east - offset, y=bellHeight + 4 * eastRise, z=back + half + 3.5 * eastRun)
    nearRight = combine_xyz(x=east - diagonal, y=rightHeight, z=front - diagonal)
    front1 = combine_xyz(x=east - half - 0.5 * frontRun, y=rightHeight + 0.21 * riseScale, z=front - offset)
    front2 = combine_xyz(x=east - half - 1.5 * frontRun, y=rightHeight + 0.21 * riseScale + frontRise, z=front - offset)
    front3 = combine_xyz(x=east - half - 2.5 * frontRun, y=rightHeight + 0.21 * riseScale + 2 * frontRise, z=front - offset)
    front4 = combine_xyz(x=east - half - 3.5 * frontRun, y=rightHeight + 0.21 * riseScale + 3 * frontRise, z=front - offset)
    nearLeft = combine_xyz(x=west + diagonal, y=leftHeight, z=front - diagonal)
    west1 = combine_xyz(x=west + offset, y=westStart, z=front - half - 0.5 * westRun)
    west2 = combine_xyz(x=west + offset, y=westStart + westRise, z=front - half - 1.5 * westRun)
    west3 = combine_xyz(x=west + offset, y=westStart + 2 * westRise, z=front - half - 2.5 * westRun)
    west4 = combine_xyz(x=west + offset, y=westStart + 3 * westRise, z=front - half - 3.5 * westRun)
    seam = combine_xyz(x=west + diagonal, y=highLevel, z=high + diagonal)
    return(
        back1=back1.vector, back2=back2.vector, back3=back3.vector, back4=back4.vector,
        bell=bell.vector, east1=east1.vector, east2=east2.vector, east3=east3.vector,
        east4=east4.vector, nearRight=nearRight.vector, front1=front1.vector, front2=front2.vector,
        front3=front3.vector, front4=front4.vector, nearLeft=nearLeft.vector, west1=west1.vector,
        west2=west2.vector, west3=west3.vector, west4=west4.vector, seam=seam.vector,
        cut=cut, depthGap=depthGap, firstRun=firstRun, backRun=backRun, eastRun=eastRun, frontRun=frontRun, westRun=westRun,
    )
end

# Move only the impact along the viewing ray to cross the false join.
def projectedTarget(foot: VECTOR3, shift: FLOAT) -> VECTOR3:
    camera = printEye()
    ray = foot + <0, 0.86, 0> - camera.position
    axis = separate_xyz(vector=ray)
    return(foot=foot + ray * (shift / axis.z))
end
