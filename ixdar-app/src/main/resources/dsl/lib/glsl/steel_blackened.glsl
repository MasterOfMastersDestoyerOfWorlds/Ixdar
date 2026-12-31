// Blackened plate steel: overlapping shallow hammer dents, the blacking rubbed a little thin on the
// ridges between them, over a fine patchy grain.
#include "lib/glsl/fractal.glsl"
#include "lib/glsl/hammer.glsl"
#include "lib/glsl/raised.glsl"

const float HAMMER = 0.014;        // metres between hammer blows
const float HAMMER_DEPTH = 0.0014; // metres a dent one HAMMER across would sink
const float GRAIN = 0.003;
const float GRAIN_DEPTH = 0.00002;

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    // The blows drift off a regular grid, as a hand does.
    vec3 drift = 0.25 * fractalRelief(position / (4.0 * HAMMER), 2).xyz;
    vec4 dents = dentRelief(position / HAMMER + drift);
    vec4 grain = fractalRelief(position / GRAIN, 3);
    float patches = fractal(position / (6.0 * HAMMER), 3);
    float ridge = smoothstep(0.1, 0.5, dents.w);
    s.baseColor *= mix(0.95, 1.15, ridge) * (1.0 + 0.25 * grain.w + 0.5 * patches);
    s.roughness *= mix(1.03, 0.94, ridge) * (1.0 + 0.4 * grain.w + 0.5 * patches);
    s.normal = raised(normal, HAMMER_DEPTH / HAMMER * dents.xyz + GRAIN_DEPTH / GRAIN * grain.xyz);
    return s;
}
