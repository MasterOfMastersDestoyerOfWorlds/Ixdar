// The normal of a surface raised by a height that climbs this fast: slope is height per unit of
// position, the xyz of a relief times its depth over its size.
vec3 raised(vec3 normal, vec3 slope) {
    return normalize(normal - (slope - normal * dot(slope, normal)));
}
