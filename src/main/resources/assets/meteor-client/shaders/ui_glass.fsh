#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D u_Texture;
layout(location = 0) in vec2 v_Local;
layout(location = 1) flat in vec2 v_Size;
layout(location = 2) flat in vec4 v_Radii;
layout(location = 3) flat in vec2 v_Parameters;
layout(location = 4) flat in vec4 v_Top;
layout(location = 5) flat in vec4 v_Bottom;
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
    // Projection-derived UVs also work with a downsampled scene texture.
    vec2 uv = v_ScreenUV;
    vec4 tint = mix(v_Top, v_Bottom, clamp(v_Local.y / v_Size.y, 0.0, 1.0));
    fragColor = vec4(texture(u_Texture, uv).rgb * tint.rgb, tint.a * coverage);
}
