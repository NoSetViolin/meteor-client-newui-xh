#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec3 Position;
layout(location=1) in vec2 Texture;
layout(location=2) in vec4 Color;
layout(location=0) out vec2 texCoord;
layout(location=1) out vec4 vertexColor;
layout(std140) uniform AuroraData {
    mat4 Inverse; mat4 ViewProjection;
    vec4 Base; vec4 Primary; vec4 Secondary; vec4 Params;
};
void main() {
    // A direction at infinity: camera translation cannot move or shrink the sky.
    gl_Position=ViewProjection*vec4(Position,0.0);
    gl_Position.z=Params.y>.5 ? 0.0 : -gl_Position.w;
    texCoord=Texture; vertexColor=Color;
}
