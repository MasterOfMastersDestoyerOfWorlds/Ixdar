// Smooth random bumps, the same values as Ixdar's noise nodes. Divide the position by a size to set
// how big the bumps are. noiseRelief is a height in w and, in xyz, how fast it climbs along each
// axis, which raised() in raised.glsl turns into relief.
#include "lib/glsl/shuffle.glsl"

const vec3 NOISE_GRADIENTS[12] = vec3[12](
        vec3(1, 1, 0), vec3(-1, 1, 0), vec3(1, -1, 0), vec3(-1, -1, 0),
        vec3(1, 0, 1), vec3(-1, 0, 1), vec3(1, 0, -1), vec3(-1, 0, -1),
        vec3(0, 1, 1), vec3(0, -1, 1), vec3(0, 1, -1), vec3(0, -1, -1));

vec4 noiseCorner(ivec3 cell, vec3 offset) {
    vec3 gradient = NOISE_GRADIENTS[shuffled(cell) % 12];
    return vec4(gradient, dot(gradient, offset));
}

// GradientNoise.value, in [-1, 1], one feature per unit, with its slope.
vec4 noiseRelief(vec3 p) {
    vec3 corner = floor(p);
    ivec3 cell = ivec3(corner) & 255;
    vec3 f = p - corner;
    vec3 fade = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec3 fadeSlope = 30.0 * f * f * (f - 1.0) * (f - 1.0);
    vec4 c000 = noiseCorner(cell, f);
    vec4 c100 = noiseCorner(cell + ivec3(1, 0, 0), f - vec3(1, 0, 0));
    vec4 c010 = noiseCorner(cell + ivec3(0, 1, 0), f - vec3(0, 1, 0));
    vec4 c110 = noiseCorner(cell + ivec3(1, 1, 0), f - vec3(1, 1, 0));
    vec4 c001 = noiseCorner(cell + ivec3(0, 0, 1), f - vec3(0, 0, 1));
    vec4 c101 = noiseCorner(cell + ivec3(1, 0, 1), f - vec3(1, 0, 1));
    vec4 c011 = noiseCorner(cell + ivec3(0, 1, 1), f - vec3(0, 1, 1));
    vec4 c111 = noiseCorner(cell + ivec3(1, 1, 1), f - vec3(1, 1, 1));
    vec4 x00 = mix(c000, c100, fade.x);
    vec4 x10 = mix(c010, c110, fade.x);
    vec4 x01 = mix(c001, c101, fade.x);
    vec4 x11 = mix(c011, c111, fade.x);
    vec4 low = mix(x00, x10, fade.y);
    vec4 high = mix(x01, x11, fade.y);
    vec4 relief = mix(low, high, fade.z);
    vec3 acrossCell = vec3(
            mix(mix(c100.w - c000.w, c110.w - c010.w, fade.y),
                    mix(c101.w - c001.w, c111.w - c011.w, fade.y), fade.z),
            mix(x10.w - x00.w, x11.w - x01.w, fade.z),
            high.w - low.w);
    return vec4(relief.xyz + fadeSlope * acrossCell, clamp(relief.w, -1.0, 1.0));
}

float noise(vec3 p) {
    return noiseRelief(p).w;
}
