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

// In: the shape of the players. Soft: the same, blurred.
void main() {
    vec2 texel = STROKE / InSize;
    float inside = texture(InSampler, texCoord).a;
    vec4 soft = texture(SoftSampler, texCoord);
    float around = 0.0;
    for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
            around = max(around, texture(InSampler, texCoord + texel * normalize(vec2(x, y) + 1e-6)).a);
    float line = clamp(around - inside, 0.0, 1.0);
    float aura = (1.0 - inside) * AURA * clamp(soft.a * 2.0, 0.0, 1.0);
    float body = inside * (FILL + RIM * (1.0 - soft.a));
    fragColor = vec4(soft.rgb, max(line * 0.95, aura + body));
}
