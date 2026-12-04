#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec2 texCoord;
layout(location=1) in vec4 vertexColor;
layout(location=0) out vec4 color;
layout(std140) uniform AuroraData {
    mat4 Inverse; mat4 ViewProjection;
    vec4 Base; vec4 Primary; vec4 Secondary; vec4 Params;
};
void main() {
    float v=texCoord.y;
    float stripe=.48+.30*sin(texCoord.x*57.0)+.22*sin(texCoord.x*139.0+sin(texCoord.x*17.0));
    float alpha=vertexColor.a*Base.a*Primary.a;
    if(v<0.0) {
        float edge=1.0-abs((-v-1.0)*2.0-1.0);
        color=vec4(mix(Primary.rgb,vec3(1),.25),alpha*edge*.8);
    } else {
        color=vec4(mix(Primary.rgb,Secondary.rgb,v),alpha*stripe*.75);
    }
}
