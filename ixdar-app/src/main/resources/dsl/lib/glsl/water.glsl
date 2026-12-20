// Still water: ripples a hand's breadth apart, nothing else.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

void surface(vec3 position, vec3 normal, int label, inout Surface s) {
    const float SIZE = 0.05;
    s.normal = raised(normal, 0.002 / SIZE * fractalRelief(position / SIZE, 3).xyz);
}
