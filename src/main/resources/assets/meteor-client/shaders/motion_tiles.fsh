#version 330
#extension GL_ARB_separate_shader_objects : require
precision highp float;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 color;
uniform sampler2D u_Texture;
layout(std140) uniform MotionData {
    mat4 InvViewProjection;
    mat4 PreviousViewProjection;
    vec4 CameraDelta;
    vec4 Screen;
    vec4 Options;
};
void main() {
    int size = int(Options.y);
    ivec2 tileCount = (ivec2(Screen.xy) + ivec2(size - 1)) / size;
    ivec2 start = ivec2(uv * vec2(tileCount)) * size;
    vec2 best = vec2(0.0);
    float bestSpeed = 0.0;
    for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
        ivec2 p = start + ivec2(x, y);
        if (any(greaterThanEqual(p, ivec2(Screen.xy)))) continue;
        vec2 v = texelFetch(u_Texture, p, 0).xy;
        float speed = dot(v * Screen.xy, v * Screen.xy);
        if (speed > bestSpeed) { best = v; bestSpeed = speed; }
    }
    color = vec4(best, 0.0, 0.0);
}
