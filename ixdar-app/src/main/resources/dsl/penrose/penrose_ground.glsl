// The footprint dissolves into the active paper beyond the buildings.

void surface(vec3 position, vec3 normal, int label, inout Surface s) {
    s.roughness = 1.0;
}

vec3 studioLighting(Surface s, StudioLight light) {
    if (light.normal.y < 0.5) discard;
    // Keep contact dark and lose distant silhouettes in the paper.
    vec2 visibility = shadowVisibility(8.0, 14.0);
    vec2 margin = abs(light.position.xz - vec2(1.0, 1.0)) / vec2(16.0, 17.0);
    float feather = 1.0 - smoothstep(0.74, 0.99, max(margin.x, margin.y));
    vec3 h = fract(floor(light.pixel).xyx * vec3(0.1031, 0.11369, 0.13787));
    h += dot(h, h.yzx + 19.19);
    float tooth = fract((h.x + h.y) * h.z) - 0.5;
    float shade = dot(vec2(0.17, 0.25), clamp(1.0 - visibility, 0.0, 1.0));
    float coverage = feather * (0.064 + shade) * (1.0 + 0.38 * tooth);
    return mix(light.background, s.baseColor, coverage);
}
