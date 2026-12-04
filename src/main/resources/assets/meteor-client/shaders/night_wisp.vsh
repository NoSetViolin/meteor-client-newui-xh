#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec2 Position;
layout(location=1) in vec2 Texture;
layout(location=2) in vec4 Color;
layout(location=0) out vec2 texCoord;
layout(location=1) out vec4 vertexColor;
void main() {
    gl_Position=vec4(Position,0,1);
    texCoord=Texture;
    vertexColor=Color;
}
