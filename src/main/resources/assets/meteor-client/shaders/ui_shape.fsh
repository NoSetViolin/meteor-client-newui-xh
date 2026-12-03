#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_Local;
layout(location = 1) flat in vec2 v_Size;
layout(location = 2) flat in vec4 v_Radii;
layout(location = 3) flat in vec2 v_Parameters;
layout(location = 4) flat in vec4 v_Top;
layout(location = 5) flat in vec4 v_Bottom;
layout(location = 0) out vec4 fragColor;

float distanceToSurface() {
    vec2 p = v_Local - v_Size * 0.5;
    float radius = p.y < 0.0
        ? (p.x < 0.0 ? v_Radii.x : v_Radii.y)
        : (p.x < 0.0 ? v_Radii.w : v_Radii.z);
    vec2 q = abs(p) - v_Size * 0.5 + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

void main() {
    float d = distanceToSurface();
    float aa = max(fwidth(d), 0.75);
    float coverage;
    if (v_Parameters.x < 0.0) {
        float sigma = max(v_Parameters.y, 0.5);
        float outside = max(d, 0.0);
        coverage = exp(-0.5 * outside * outside / (sigma * sigma));
    } else {
        coverage = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
        if (v_Parameters.x > 0.0)
            coverage *= smoothstep(-aa * 0.5, aa * 0.5, d + v_Parameters.x);
    }
    vec4 color = mix(v_Top, v_Bottom, clamp(v_Local.y / v_Size.y, 0.0, 1.0));
    fragColor = vec4(color.rgb, color.a * coverage);
}
