#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec4 Position;
layout(location=1) in vec4 Previous;
layout(location=2) in vec2 Texture;
layout(location=3) in vec2 Coverage;
layout(location=0) out vec2 texCoord;
layout(location=1) out float alpha;
layout(location=2) flat out float handSide;
void main() {
    gl_Position=Position;
    texCoord=Texture;
    alpha=Coverage.x;
    handSide=Coverage.y;
}
