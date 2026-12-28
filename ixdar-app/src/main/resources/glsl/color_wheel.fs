#version 300 es
precision highp float;
in vec2 textureCoord;
in vec4 vertexColor;
out vec4 fragColor;
uniform float hue;

const float turn = 6.28318530718;

void main() {
    vec2 p = textureCoord * 2.0 - 1.0;
    float radius = length(p);
    float pixel = fwidth(p.x);
    float angle = radius > 0.0 ? atan(p.y, p.x) / turn : 0.0;
    vec3 ramp = abs(fract(angle + vec3(0.0, 2.0/3.0, 1.0/3.0)) * 6.0 - 3.0);
    vec3 spectrum = clamp(ramp - 1.0, 0.0, 1.0);
    vec3 rgb = mix(vertexColor.rgb, spectrum, smoothstep(0.48, 0.48 + pixel, radius));
    float separator = 1.0 - smoothstep(pixel * 0.5, pixel * 1.5, abs(radius - 0.48));
    rgb = mix(rgb, vec3(0.08), separator);
    vec2 marker = 0.74 * vec2(cos(turn * hue), sin(turn * hue));
    float outline = abs(distance(p, marker) - 0.15);
    rgb = mix(rgb, vec3(0.05), 1.0 - smoothstep(pixel, 2.0 * pixel, outline));
    rgb = mix(rgb, vec3(1.0), 1.0 - smoothstep(0.5 * pixel, pixel, outline));
    fragColor = vec4(rgb, 1.0 - smoothstep(1.0 - pixel, 1.0, radius));
}
