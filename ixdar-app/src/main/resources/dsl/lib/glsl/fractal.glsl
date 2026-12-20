// Layers of noise, each twice as fine and half as strong as the last, in [-1, 1]: the natural-looking
// mottling of stone, grain and grass. fractalRelief has the slope in xyz and the height in w.
#include "lib/glsl/noise.glsl"

vec4 fractalRelief(vec3 p, int octaves) {
    vec4 sum = vec4(0.0);
    float total = 0.0;
    float amplitude = 1.0;
    float frequency = 1.0;
    for (int octave = 0; octave < octaves; octave++) {
        vec4 layer = noiseRelief(p * frequency + float(octave) + 0.5);
        sum += amplitude * vec4(layer.xyz * frequency, layer.w);
        total += amplitude;
        amplitude *= 0.5;
        frequency *= 2.0;
    }
    return sum / total;
}

float fractal(vec3 p, int octaves) {
    return fractalRelief(p, octaves).w;
}
