#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 Position;
layout(location = 1) in vec2 Local;
layout(location = 2) in vec2 Size;
layout(location = 3) in vec4 Radii;
layout(location = 4) in vec2 Parameters;
layout(location = 5) in vec4 ColorTop;
layout(location = 6) in vec4 ColorBottom;

layout(std140) uniform MeshData {
    mat4 u_Proj;
    mat4 u_ModelView;
};

layout(location = 0) out vec2 v_Local;
layout(location = 1) flat out vec2 v_Size;
layout(location = 2) flat out vec4 v_Radii;
layout(location = 3) flat out vec2 v_Parameters;
layout(location = 4) flat out vec4 v_Top;
layout(location = 5) flat out vec4 v_Bottom;
layout(location = 6) noperspective out vec2 v_ScreenUV;

void main() {
    gl_Position = u_Proj * u_ModelView * vec4(Position, 0.0, 1.0);
    v_ScreenUV = gl_Position.xy / gl_Position.w * 0.5 + 0.5;
    v_Local = Local;
    v_Size = Size;
    v_Radii = Radii;
    v_Parameters = Parameters;
    v_Top = ColorTop;
    v_Bottom = ColorBottom;
}
