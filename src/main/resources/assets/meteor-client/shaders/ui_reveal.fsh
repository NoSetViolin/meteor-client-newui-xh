#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D u_Texture;
layout(std140) uniform RevealData {
    vec4 u_Reveal; // Circle center in menu-local pixels, radius, reserved.
};
layout(location = 0) in vec2 v_Local;
layout(location = 1) flat in vec2 v_Size;
layout(location = 2) flat in vec4 v_Radii;
layout(location = 3) flat in vec2 v_Parameters;
layout(location = 4) flat in vec4 v_Top;
layout(location = 5) flat in vec4 v_Bottom;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 p = v_Local - v_Size * 0.5;
    float corner = p.y < 0.0
        ? (p.x < 0.0 ? v_Radii.x : v_Radii.y)
        : (p.x < 0.0 ? v_Radii.w : v_Radii.z);
    vec2 q = abs(p) - v_Size * 0.5 + corner;
    float surface = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - corner;
    float surfaceAA = max(fwidth(surface), 0.75);
    float coverage = 1.0 - smoothstep(-surfaceAA * 0.5, surfaceAA * 0.5, surface);
    float circle = length(v_Local - u_Reveal.xy) - u_Reveal.z;
    float circleAA = max(fwidth(circle), 1.25);
    coverage *= smoothstep(-circleAA, circleAA, circle);
    // Keep the old menu only outside the growing circle; the new menu is underneath.
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(u_Texture, 0));
    fragColor = vec4(texture(u_Texture, uv).rgb, coverage * v_Top.a);
}
