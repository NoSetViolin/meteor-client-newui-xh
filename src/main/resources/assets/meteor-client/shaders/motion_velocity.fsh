#version 330
#extension GL_ARB_separate_shader_objects : require
precision highp float;
layout(location = 0) in vec4 currentClip;
layout(location = 1) in vec4 previousClip;
layout(location = 2) in vec2 texCoord;
layout(location = 3) in float alpha;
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
    if (texture(u_Texture, texCoord).a * alpha < 0.1) discard;
    vec2 velocity = vec2(0.0);
    if (currentClip.w > 0.000001 && previousClip.w > 0.000001) {
        velocity = (currentClip.xy / currentClip.w - previousClip.xy / previousClip.w) * (0.5 * CameraDelta.w);
        velocity *= min(1.0, Screen.z / max(length(velocity * Screen.xy), 0.000001));
    }
    color = vec4(velocity, 1.0, 0.0);
}
