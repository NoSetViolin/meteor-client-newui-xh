#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec2 texCoord;
layout(location=1) in vec4 vertexColor;
layout(location=0) out vec4 color;
void main() {
    float r=dot(texCoord,texCoord);
    float a=max(0.0,(exp(-r*4.8)-exp(-4.8))/(1.0-exp(-4.8)));
    color=vec4(vertexColor.rgb,vertexColor.a*a);
}
