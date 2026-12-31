// Brass or gilt: worn smooth and dull by turns over a few millimetres.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    const float SIZE = 0.003;
    vec4 wear = fractalRelief(position / SIZE, 3);
    s.baseColor *= 1.0 + 0.15 * wear.w;
    s.roughness *= 1.0 + 0.5 * wear.w;
    s.normal = raised(normal, 0.00005 / SIZE * wear.xyz);
    return s;
}
