#version 300 es
precision highp float;
in vec2 textureCoord;
out vec4 fragColor;
uniform sampler2D innerTexture;
void main() {
    fragColor = texture(innerTexture, textureCoord);
}
