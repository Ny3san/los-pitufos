#version 330

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

in vec2 texCoord;

out vec4 fragColor;

// Half of a Gauss blur, exp(-i * i / 32) over 10 pixels to each side; aura.fsh has the other half. A linear sample between
// two pixels reads both with their weights at once. The input is empty or opaque, so its colour comes weighted with its alpha.
const float AT[5] = float[](1.4765797, 3.4455295, 5.4148988, 7.3849121, 9.3557749);
const float WEIGHT[5] = float[](0.18626516, 0.13693996, 0.07871009, 0.03536742, 0.01242248);

void main() {
    vec4 sum = texture(InSampler, texCoord) * 0.1005898;
    for (int i = 0; i < 5; i++) {
        vec2 off = vec2(AT[i] / InSize.x, 0.0);
        sum += (texture(InSampler, texCoord + off) + texture(InSampler, texCoord - off)) * WEIGHT[i];
    }
    fragColor = sum;
}
