// The surface remains camera-independent. The viewer applies the ink after shadowing.
float paperTooth(vec2 p) {
    vec3 h = fract(p.xyx * vec3(0.1031, 0.11369, 0.13787));
    h += dot(h, h.yzx + 19.19);
    return fract((h.x + h.y) * h.z);
}

float inkGrain(vec2 p) {
    vec2 cell = floor(p);
    vec2 t = smoothstep(vec2(0.0), vec2(1.0), fract(p));
    return mix(mix(paperTooth(cell), paperTooth(cell + vec2(1, 0)), t.x),
               mix(paperTooth(cell + vec2(0, 1)), paperTooth(cell + vec2(1)), t.x), t.y) - 0.5;
}

Surface surface(vec3 position, vec3 normal, int label, Surface s) {
    s.roughness = 1.0;
    return s;
}

// Greasy crayon catches on high grains first. Pressure closes white gaps in the darks.
float printValue(vec3 pigment, float key, float sky, vec2 pixel) {
    mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
    vec2 p = rot * pixel;
    float tooth = inkGrain(p * 0.76);
    float fibre = inkGrain(rot * p * vec2(0.22, 0.87) + tooth * 0.33);
    float rub = inkGrain(p * 0.076 + fibre * 0.18);
    float speck = paperTooth(floor(pixel)) - 0.5;
    float paper = 0.917 + 0.019 * tooth + 0.014 * speck;
    float reflectance = sqrt(pigment.r);
    // The raking key picks out right-hand faces. Even a vertical wall gets
    // diffuse skylight until an eave, reveal or the gallery above cuts it off.
    float openSky = smoothstep(0.0, 0.18, sky);
    float bounce = mix(0.26, 0.51, smoothstep(0.0, 0.24, key + sky));
    float light = bounce + 0.58 * key + 0.155 * openSky;
    light = min(light, 1.025);
    float tone = reflectance * light + 0.052;
    tone = mix(tone, 0.97, smoothstep(0.73, 0.98, pigment.r));
    float load = clamp(1.04 - tone, 0.0, 1.0);
    // Short broken crayon strokes follow the diagonal sweep of the hand.
    float stroke = inkGrain(vec2(p.x * 0.097, p.y * 0.89 + 1.3 * rub + 0.2 * tooth));
    float grain = 0.32 * speck + 0.28 * tooth + 0.18 * fibre + 0.08 * rub + 0.235 * stroke;
    float deposit = smoothstep(0.20, 0.84, load + grain);
    return mix(paper, 0.075, mix(load, deposit, 0.18 + 0.105 * load));
}

vec3 studioLighting(Surface s, StudioLight light) {
    return vec3(printValue(s.baseColor, light.key, light.sky, light.pixel));
}
