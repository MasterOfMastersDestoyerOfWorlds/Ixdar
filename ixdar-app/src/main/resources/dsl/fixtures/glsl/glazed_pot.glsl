// Celadon glaze over unglazed clay, one function for the whole pot: the foot is bare clay, the body
// is glazed down to a wandering edge.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/raised.glsl"

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    vec4 clay = fractalRelief(position / 0.01, 4);
    s.baseColor = vec3(0.35, 0.16, 0.08) * (1.0 + 0.4 * clay.w);
    s.roughness = 0.9;
    s.normal = raised(normal, 0.04 * clay.xyz);
    float edge = -0.04 + 0.03 * fractal(position / 0.05, 2);
    if (label == LABEL_body && position.y > edge) {
        float pooled = smoothstep(0.02, 0.0, position.y - edge);
        s.baseColor = mix(vec3(0.25, 0.45, 0.32), vec3(0.06, 0.2, 0.13), pooled);
        s.roughness = 0.12;
        s.normal = raised(normal, 0.02 * fractalRelief(position / 0.04, 2).xyz);
    }
    return s;
}
