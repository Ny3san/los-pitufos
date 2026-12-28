#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

// One pixel: rgb is the colour, alpha the intensity.
uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0; // one unit is about one item, x also carries the flow
in vec3 viewPos;

out vec4 fragColor;

const float TAU = 6.2831853;

void main() {
    vec4 tint = texture(Sampler0, vec2(0.5));

    float sweep = (fract((texCoord0.x + texCoord0.y) * 0.5) - 0.5) / 0.12;
    float band = exp(-sweep * sweep);
    float wave = 0.5 + 0.5 * sin(TAU * (texCoord0.x - texCoord0.y));

    // The vertex format has no normal: take it from the surface itself.
    vec3 normal = normalize(cross(dFdx(viewPos), dFdy(viewPos)));
    float rim = 1.0 - abs(dot(normal, normalize(viewPos)));

    float glow = 0.08 + 0.12 * wave + 0.6 * band + 0.4 * rim * rim;
    vec3 color = mix(tint.rgb, vec3(1.0), band * 0.2) * glow * tint.a;

    float fade = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(color * fade, 0.0) * ColorModulator;
}
