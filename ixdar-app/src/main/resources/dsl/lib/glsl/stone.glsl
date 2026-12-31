// Weathered grey stone: mottled, with rough relief about two centimetres across.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    const float SIZE = 0.02;
    vec4 weathering = fractalRelief(position / SIZE, 4);
    s.baseColor *= 1.0 + 0.3 * weathering.w;
    s.roughness *= 1.0 + 0.1 * weathering.w;
    s.normal = raised(normal, 0.002 / SIZE * weathering.xyz);
    return s;
}
