#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform BorderData {
    vec4 u_Border;
};

layout(location = 0) in vec2 v_Local;
layout(location = 1) flat in vec2 v_Size;
layout(location = 2) flat in vec4 v_Radii;
layout(location = 3) flat in vec2 v_Parameters;
layout(location = 4) flat in vec4 v_Top;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 p = v_Local - v_Size * 0.5;
    float radius = p.y < 0.0
        ? (p.x < 0.0 ? v_Radii.x : v_Radii.y)
        : (p.x < 0.0 ? v_Radii.w : v_Radii.z);
    vec2 q = abs(p) - v_Size * 0.5 + radius;
    float d = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
    float aa = max(fwidth(d), 0.75);
    float outer = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
    float inner = smoothstep(-aa * 0.5, aa * 0.5, d + v_Parameters.x);
    vec2 direction = p / max(v_Size * 0.5, vec2(0.5));
    float hue = atan(direction.y, direction.x) / 6.28318530718 + u_Border.x;
    vec3 rainbow = clamp(abs(fract(hue + vec3(0.0, 0.666666667, 0.333333333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
    vec3 rgb = mix(vec3(1.0), rainbow, 0.26);
    // RGB holds premultiplied edge emission; alpha masks the complete card interior.
    fragColor = vec4(rgb * outer * inner * v_Top.a, outer * v_Top.a);
}
