#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec2 uv;
layout(location=0) out vec4 color;
layout(std140) uniform AuroraData {
    mat4 Inverse; mat4 ViewProjection;
    vec4 Base; vec4 Primary; vec4 Secondary; vec4 Params;
};
// Direction-space drifting noise, adapted from NeoRaven onyx_sky.fsh (GPL-3.0).
float hash(vec3 p) {
    p=fract(p*.3183099+.1)*17.0;
    return fract(p.x*p.y*p.z*(p.x+p.y+p.z));
}
float noise(vec3 p) {
    vec3 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);
    return mix(mix(mix(hash(i),hash(i+vec3(1,0,0)),f.x),
                   mix(hash(i+vec3(0,1,0)),hash(i+vec3(1,1,0)),f.x),f.y),
               mix(mix(hash(i+vec3(0,0,1)),hash(i+vec3(1,0,1)),f.x),
                   mix(hash(i+vec3(0,1,1)),hash(i+vec3(1,1,1)),f.x),f.y),f.z);
}
void main() {
    vec4 p=Inverse*vec4(uv*2.0-1.0,Params.y>.5 ? .001 : -.998,1);
    vec3 dir=normalize(p.xyz);
    float t=Secondary.a;
    float n=noise(dir*2.4+vec3(t*.006,t*.002,0));
    float n2=noise(dir*4.8+vec3(n*.8)+vec3(1.7,9.2,3.3)+t*.005);
    vec3 sky=mix(Base.rgb*.72,mix(Base.rgb,vec3(1),.32),n*.65+n2*.35);
    float horizon=1.0-smoothstep(0.0,.16,abs(dir.y));
    sky=mix(sky,vec3(.82,.84,.86),horizon*Params.x);
    color=vec4(sky,min(1.0,Base.a*1.54));
}
