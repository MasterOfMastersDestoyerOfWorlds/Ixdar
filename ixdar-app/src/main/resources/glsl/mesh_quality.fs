#version 300 es
precision highp float;

in vec3 Normal;
in vec3 ViewPosition;
in vec2 TexCoords;
in float vScalar;
uniform mat4 view;
uniform float qualityMode;
out vec4 FragColor;

void main() {
    if (qualityMode < 1.5) {
        vec3 reflected = reflect(normalize(ViewPosition), normalize(mat3(view) * Normal));
        float phase = 32.0 * reflected.x;
        float width = max(fwidth(phase), 0.01);
        float stripe = smoothstep(-width, width, sin(phase));
        FragColor = vec4(vec3(mix(0.055, 0.98, stripe)), 1.0);
        return;
    }
    // Bend in model diameters, seam angle in degrees, or scaled Jacobian loss.
    float heat = qualityMode < 2.5 ? log2(1.0 + TexCoords.x) / 6.0
               : qualityMode < 3.5 ? TexCoords.y / 12.0 : vScalar;
    vec3 cold = vec3(0.05, 0.15, 0.39);
    vec3 warm = vec3(0.14, 0.85, 0.78);
    vec3 hot = vec3(1.0, 0.24, 0.05);
    vec3 color = mix(cold, warm, smoothstep(0.0, 0.5, heat));
    FragColor = vec4(mix(color, hot, smoothstep(0.5, 1.0, heat)), 1.0);
}
