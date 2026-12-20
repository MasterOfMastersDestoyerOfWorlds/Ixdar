// Overlapping round dents, as a hammer leaves: one per unit, each a bowl 0 at its middle, rising with
// the square of the distance to a soft ridge where it meets the next. The height is in w, its slope
// in xyz.
#include "lib/glsl/shuffle.glsl"

vec4 dentRelief(vec3 p) {
    const float RIDGE_SHARPNESS = 14.0;
    vec3 corner = floor(p);
    ivec3 cell = ivec3(corner);
    vec3 f = p - corner;
    float total = 0.0;
    vec3 slope = vec3(0.0);
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                int hash = shuffled(cell + ivec3(x, y, z));
                vec3 middle = vec3(x, y, z) + vec3(hash, PERMUTATION[hash],
                        PERMUTATION[(hash + 128) & 255]) / 255.0;
                vec3 away = f - middle;
                float weight = exp(-RIDGE_SHARPNESS * dot(away, away));
                total += weight;
                slope += weight * 2.0 * away;
            }
        }
    }
    total = max(total, 1e-30);
    return vec4(slope / total, -log(total) / RIDGE_SHARPNESS);
}
