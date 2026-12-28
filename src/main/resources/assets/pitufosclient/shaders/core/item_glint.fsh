#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec3 accent = texture(Sampler0, vec2(0.5)).rgb;

    // texCoord0 scrolls via TextureMat (vanilla glint animation)
    vec2 uv = texCoord0;

    // thin diagonal highlight streak
    float streak = uv.x + uv.y * 0.6;
    float band = smoothstep(0.42, 0.50, fract(streak)) * smoothstep(0.58, 0.50, fract(streak));

    // secondary softer streak at a different angle
    float streak2 = uv.x * 0.8 - uv.y * 0.5 + 0.3;
    float band2 = smoothstep(0.44, 0.50, fract(streak2)) * smoothstep(0.56, 0.50, fract(streak2));

    float pattern = max(band, band2 * 0.6);

    vec3 color = accent * pattern * 1.2;

    float fade = (1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd,
        FogRenderDistanceStart, FogRenderDistanceEnd)) * GlintAlpha;

    fragColor = vec4(color * fade, pattern * 0.7) * ColorModulator;
}
