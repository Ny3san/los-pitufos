#version 330

#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color; // alpha is which of the 8 ways this copy moves

out vec2 texCoord0;
out vec3 lineColor;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    float distance = length(view.xyz);
    gl_Position = ProjMat * view;
    // only the depth goes behind the item: moving the corners themselves bends the texture between them
    vec4 behind = ProjMat * vec4(view.xyz * (1.0 + 0.12 / distance), 1.0);
    gl_Position.z = behind.z / behind.w * gl_Position.w;

    float angle = round(Color.a * 255.0 / 32.0) * 0.78539816;
    float pixels = max(1.0, ScreenSize.y / 540.0 * clamp(3.0 / distance, 0.3, 1.0));
    gl_Position.xy += vec2(cos(angle), sin(angle)) * pixels * 2.0 / ScreenSize * gl_Position.w;
    texCoord0 = UV0;
    lineColor = Color.rgb;
}
