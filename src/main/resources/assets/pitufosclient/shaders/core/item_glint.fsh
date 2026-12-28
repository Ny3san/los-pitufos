#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0;

out vec4 fragColor;

const float TAU = 6.2831853;

void main() {
    // Sampler0 is a 1x1 accent-colour texture: sample once to get the tint
    vec3 accent = texture(Sampler0, vec2(0.5)).rgb;

    // texCoord0 is already scrolled by TextureMat (vanilla glint animation)
    vec2 uv = texCoord0;

    // Two diagonal waves at different speeds for a clean flowing pattern
    float wave1 = sin((uv.x + uv.y) * 12.0) * 0.5 + 0.5;
    float wave2 = sin((uv.x * 0.7 - uv.y * 1.3) * 8.0 + 1.5) * 0.5 + 0.5;

    // Combine into a soft streak pattern
    float pattern = wave1 * 0.6 + wave2 * 0.4;
    pattern = smoothstep(0.25, 0.75, pattern);

    // Subtle brightness variation along the edge
    float edge = smoothstep(0.0, 0.3, pattern) * smoothstep(1.0, 0.7, pattern);
    vec3 color = accent * (pattern * 0.8 + edge * 0.4);

    float fade = (1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd,
        FogRenderDistanceStart, FogRenderDistanceEnd)) * GlintAlpha;

    fragColor = vec4(color * fade, pattern * 0.9) * ColorModulator;
}
