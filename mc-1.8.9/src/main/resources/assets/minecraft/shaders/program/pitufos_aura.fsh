#version 120

uniform sampler2D DiffuseSampler;
uniform sampler2D SoftSampler;

varying vec2 texCoord;
varying vec2 oneTexel;

const float STROKE = 2.0, AURA = 0.55, FILL = 0.10, RIM = 0.30;

// Diffuse: the shape of the players. Soft: the same, blurred.
void main() {
    float inside = texture2D(DiffuseSampler, texCoord).a;
    vec4 soft = texture2D(SoftSampler, texCoord);
    float around = 0.0;
    for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
            around = max(around, texture2D(DiffuseSampler, texCoord + STROKE * oneTexel * normalize(vec2(x, y) + 1e-6)).a);
    float line = clamp(around - inside, 0.0, 1.0);
    float aura = (1.0 - inside) * AURA * clamp(soft.a * 2.0, 0.0, 1.0);
    float body = inside * (FILL + RIM * (1.0 - soft.a));
    gl_FragColor = vec4(soft.rgb, max(line * 0.95, aura + body));
}
