#version 330
#extension GL_ARB_separate_shader_objects : require
// Raw-mask outline variant of NeoRaven's hand edge sampling (GPL-3.0).
// No dilation, blur or filled wash. One-pixel contour and a flowing fracture network.
layout(location=0) in vec2 uv;
layout(location=0) out vec4 color;
uniform sampler2D Sampler0;
layout(std140) uniform HandData {
    vec4 Sizes; vec4 Direction; vec4 Primary; vec4 Secondary; vec4 Motion; vec4 Options;
};
float coverage(vec2 p) { return smoothstep(.1,.8,texture(Sampler0,p).a); }
vec2 hash(vec2 p) {
    p=vec2(dot(p,vec2(127.1,311.7)),dot(p,vec2(269.5,183.3)));
    return fract(sin(p)*43758.5453);
}
// Whole-surface Voronoi fracture lines, anti-aliased in physical pixels. Stable random seeds,
// continuous drift/pulses, and separate local coordinates for the two held items.
float cracks(vec2 local,float t) {
    if(Motion.w<=0.0) return 0.0;
    vec2 p=local*vec2(9,11)*Motion.w;
    vec2 cell=floor(p),f=fract(p),nearest=vec2(0);
    float d1=10.0,d2=10.0;
    for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++) {
        vec2 offset=vec2(x,y),id=cell+offset;
        vec2 r=offset+.15+.7*hash(id)-f;
        float d=dot(r,r);
        if(d<d1) { d2=d1;d1=d;nearest=id; }
        else d2=min(d2,d);
    }
    float edge=sqrt(d2)-sqrt(d1);
    float seed=hash(nearest).x;
    // Every cell participates. Keep the network visible, then send brighter waves
    // along it; avoid switching whole random patches on/off or sliding the cracks.
    float pulse=.35+.65*smoothstep(.25,.85,.5+.5*sin(local.y*13.0+local.x*5.0-t*2.0+seed*3.0));
    return (1.0-smoothstep(0.0,max(fwidth(edge),.0001)*1.1,edge))*pulse;
}
void main() {
    float center=coverage(uv);
    if(center<=0.0 || Primary.a<=0.0) { color=vec4(0); return; }
    vec2 pixel=1.0/Sizes.xy;
    float inner=min(min(coverage(uv+vec2(pixel.x,0)),coverage(uv-vec2(pixel.x,0))),
                    min(coverage(uv+vec2(0,pixel.y)),coverage(uv-vec2(0,pixel.y))));
    float edge=max(0.0,center-inner);
    vec4 bounds=texture(Sampler0,uv).r<.5 ? Direction : Options;
    vec2 local=(uv-bounds.xy)/max(bounds.zw,vec2(.001));
    float t=Motion.x;
    float flow=.5+.5*sin(local.y*10.0+local.x*4.0-t*1.6);
    float fracture=cracks(local,t)*center;
    float alpha=max(edge*(.60+.40*flow),fracture*.8)*Primary.a;
    vec3 tint=mix(Primary.rgb,Secondary.rgb,flow*.75);
    tint=mix(tint,vec3(1),fracture*.25);
    color=vec4(tint,alpha);
}
