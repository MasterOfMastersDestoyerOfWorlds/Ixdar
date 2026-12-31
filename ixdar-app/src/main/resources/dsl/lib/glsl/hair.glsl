// Dark hair: strands a couple of millimetres wide, lighter and darker.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    const float SIZE = 0.002;
    vec4 strands = fractalRelief(position / SIZE, 3);
    s.baseColor *= 1.0 + 0.3 * strands.w;
    s.normal = raised(normal, 0.0001 / SIZE * strands.xyz);
    return s;
}
