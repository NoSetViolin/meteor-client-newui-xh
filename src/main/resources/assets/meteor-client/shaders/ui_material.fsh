#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D u_Texture;
layout(location = 0) in vec2 v_Local;
layout(location = 1) flat in vec2 v_Size;
layout(location = 2) flat in vec4 v_Radii;
layout(location = 3) flat in vec2 v_Parameters; // Border width, whole-surface opacity.
layout(location = 4) flat in vec4 v_Top;        // Gray tint and its opacity.
layout(location = 5) flat in vec4 v_Bottom;     // Border color and its opacity.
layout(location = 6) noperspective in vec2 v_ScreenUV;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 p = v_Local - v_Size * 0.5;
    float radius = p.y < 0.0
        ? (p.x < 0.0 ? v_Radii.x : v_Radii.y)
        : (p.x < 0.0 ? v_Radii.w : v_Radii.z);
    vec2 q = abs(p) - v_Size * 0.5 + radius;
    float d = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
    float aa = max(fwidth(d), 0.75);
    float coverage = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
    vec3 color = mix(texture(u_Texture, v_ScreenUV).rgb, v_Top.rgb, v_Top.a);
    float border = v_Parameters.x > 0.0 ? smoothstep(-aa * 0.5, aa * 0.5, d + v_Parameters.x) : 0.0;
    color = mix(color, v_Bottom.rgb, border * v_Bottom.a);
    fragColor = vec4(color, coverage * v_Parameters.y);
}
