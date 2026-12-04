#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec2 texCoord;
layout(location=1) in float alpha;
layout(location=2) flat in float handSide;
layout(location=0) out vec4 color;
uniform sampler2D u_Texture;
void main() {
    float a=texture(u_Texture,texCoord).a*alpha;
    if(a<.1) discard;
    color=vec4(handSide,1,1,a);
}
