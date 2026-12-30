#version 330

uniform sampler2D InSampler;
uniform sampler2D SoftSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 SoftSize;
};

in vec2 texCoord;

out vec4 fragColor;

const float STROKE = 2.0, AURA = 0.55, FILL = 0.10, RIM = 0.30;
// see aura_blur.fsh
const float AT[5] = float[](1.4765797, 3.4455295, 5.4148988, 7.3849121, 9.3557749);
const float WEIGHT[5] = float[](0.18626516, 0.13693996, 0.07871009, 0.03536742, 0.01242248);

// In: the shape of the players. Soft: the same, blurred from left to right.
void main() {
    vec4 soft = texture(SoftSampler, texCoord) * 0.1005898;
    for (int i = 0; i < 5; i++) {
        vec2 off = vec2(0.0, AT[i] / SoftSize.y);
        soft += (texture(SoftSampler, texCoord + off) + texture(SoftSampler, texCoord - off)) * WEIGHT[i];
    }
    if (soft.a == 0.0) { // most of the screen
        fragColor = vec4(0.0);
        return;
    }
    float inside = textureLod(InSampler, texCoord, 0.0).a, around = inside;
    if (inside < 1.0) {
        vec2 texel = STROKE / InSize;
        for (int x = -1; x <= 1; x++)
            for (int y = -1; y <= 1; y++)
                if (x != 0 || y != 0) around = max(around, textureLod(InSampler, texCoord + texel * normalize(vec2(x, y)), 0.0).a);
    }
    float line = clamp(around - inside, 0.0, 1.0);
    float aura = (1.0 - inside) * AURA * clamp(soft.a * 2.0, 0.0, 1.0);
    float body = inside * (FILL + RIM * (1.0 - soft.a));
    fragColor = vec4(soft.rgb / soft.a, max(line * 0.95, aura + body));
}
