// Summer grass seen as turf: patches of lighter and darker green over tufty relief.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    const float SIZE = 0.03;
    vec4 tufts = fractalRelief(position / SIZE, 4);
    s.baseColor *= 1.0 + 0.4 * tufts.w;
    s.roughness *= 1.0 + 0.1 * tufts.w;
    s.normal = raised(normal, 0.003 / SIZE * tufts.xyz);
    return s;
}
