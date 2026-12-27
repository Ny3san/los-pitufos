#version 330

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform AuraConfig {
    vec2 Direction;
};

in vec2 texCoord;

out vec4 fragColor;

const int REACH = 10;

// Gauss blur. The colour is weighted with its alpha, so the empty screen does not darken it.
void main() {
    vec2 texel = Direction / InSize;
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int i = -REACH; i <= REACH; i++) {
        float weight = exp(-float(i * i) / 32.0);
        vec4 color = texture(InSampler, texCoord + texel * float(i));
        sum += vec4(color.rgb * color.a, color.a) * weight;
        total += weight;
    }
    fragColor = vec4(sum.a > 0.0 ? sum.rgb / sum.a : vec3(0.0), sum.a / total);
}
