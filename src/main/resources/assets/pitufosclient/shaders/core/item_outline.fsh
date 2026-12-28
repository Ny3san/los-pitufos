#version 330

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec3 lineColor;

out vec4 fragColor;

void main() {
    if (texture(Sampler0, texCoord0).a < 0.1) discard;
    fragColor = vec4(lineColor, 1.0);
}
