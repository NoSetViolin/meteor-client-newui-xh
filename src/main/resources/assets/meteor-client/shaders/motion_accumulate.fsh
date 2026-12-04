#version 330
#extension GL_ARB_separate_shader_objects : require
precision highp float;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 color;
uniform sampler2D u_Texture;
uniform sampler2D u_History;
layout(std140) uniform MotionData {
    mat4 InvViewProjection;
    mat4 PreviousViewProjection;
    vec4 CameraDelta;
    vec4 Screen;
    vec4 Options; // z: time-correct history retention
};
void main() {
    vec4 current = texture(u_Texture, uv);
    // Branch before sampling: first frames never read uninitialized history.
    if (Options.z <= 0.0) { color = current; return; }
    color = mix(current, texture(u_History, uv), Options.z);
}
