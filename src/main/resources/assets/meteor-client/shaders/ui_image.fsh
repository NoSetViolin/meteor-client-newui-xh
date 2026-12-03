#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D u_Texture;
layout(std140) uniform ImageData {
    vec4 u_UvRegion;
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
    float radius = p.y < 0.0
        ? (p.x < 0.0 ? v_Radii.x : v_Radii.y)
        : (p.x < 0.0 ? v_Radii.w : v_Radii.z);
    vec2 q = abs(p) - v_Size * 0.5 + radius;
    float d = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
    float aa = max(fwidth(d), 0.75);
    float coverage = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
    vec2 uv = mix(u_UvRegion.xy, u_UvRegion.zw, clamp(v_Local / v_Size, 0.0, 1.0));
    vec4 source = texture(u_Texture, uv);
    fragColor = vec4(source.rgb * v_Top.rgb, source.a * v_Top.a * coverage);
}
