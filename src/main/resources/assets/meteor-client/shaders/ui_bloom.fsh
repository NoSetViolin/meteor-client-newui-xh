#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 color;

uniform sampler2D u_Texture;
uniform sampler2D u_Mask;

void main() {
    vec3 glow = texture(u_Texture, uv).rgb;
    float outside = 1.0 - texture(u_Mask, uv).a;
    color = vec4(glow * outside, 0.0);
}
