#version 330
#extension GL_ARB_separate_shader_objects : require
precision highp float;
layout(location = 0) in vec4 Position;
layout(location = 1) in vec4 Previous;
layout(location = 2) in vec2 Texture;
layout(location = 3) in vec2 Coverage;
layout(location = 0) out vec4 currentClip;
layout(location = 1) out vec4 previousClip;
layout(location = 2) out vec2 texCoord;
layout(location = 3) out float alpha;
void main() {
    gl_Position = Position;
    currentClip = Position;
    previousClip = Previous;
    texCoord = Texture;
    alpha = Coverage.x;
}
