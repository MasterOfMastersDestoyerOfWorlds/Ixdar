// Skin: pore-sized relief and a faint change of tone.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    const float SIZE = 0.002;
    vec4 pores = fractalRelief(position / SIZE, 3);
    s.baseColor *= 1.0 + 0.08 * pores.w;
    s.roughness *= 1.0 + 0.2 * pores.w;
    s.normal = raised(normal, 0.00003 / SIZE * pores.xyz);
    return s;
}
