// Oiled oak: grain-sized patches of darker, rougher wood.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    const float SIZE = 0.006;
    vec4 grain = fractalRelief(position / SIZE, 3);
    s.baseColor *= 1.0 + 0.35 * grain.w;
    s.roughness *= 1.0 + 0.3 * grain.w;
    s.normal = raised(normal, 0.0002 / SIZE * grain.xyz);
    return s;
}
