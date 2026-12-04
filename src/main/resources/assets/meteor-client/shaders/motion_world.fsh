#version 330
#extension GL_ARB_separate_shader_objects : require
precision highp float;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 color;
uniform sampler2D u_Texture;
uniform sampler2D u_Depth;
layout(std140) uniform MotionData {
    mat4 InvViewProjection;
    mat4 PreviousViewProjection;
    vec4 CameraDelta; // xyz in camera-relative world coordinates, exposure / frame time
    vec4 Screen; // width, height, maximum radius in pixels, samples
    vec4 Options; // zero-to-one depth, tile size
};

void main() {
    vec4 center = texture(u_Texture, uv);
    if (CameraDelta.w <= 0.0) { color = center; return; }
    float depth = texture(u_Depth, uv).r;
    bool sky = depth <= 0.0000001;
    float clipZ = Options.x > 0.5 ? depth : depth * 2.0 - 1.0;
    vec4 point = InvViewProjection * vec4(uv * 2.0 - 1.0, clipZ, 1.0);
    // Infinite sky directions rotate but never acquire translational parallax.
    if (sky) point.w = 0.0;
    vec4 old = PreviousViewProjection * vec4(point.xyz + CameraDelta.xyz * point.w, point.w);
    if (old.w <= 0.000001) { color = center; return; }
    vec2 velocity = (uv - (old.xy / old.w * 0.5 + 0.5)) * CameraDelta.w;
    float speed = length(velocity * Screen.xy);
    velocity *= min(1.0, Screen.z / max(speed, 0.000001));
    if (speed < 0.25) { color = center; return; }
    vec3 sum = center.rgb;
    float weight = 1.0;
    for (int i = 1; i < 20; i++) {
        if (i >= int(Screen.w)) break;
        vec2 sampleUv = uv + velocity * (float(i) / (Screen.w - 1.0));
        if (any(lessThan(sampleUv, vec2(0.0))) || any(greaterThan(sampleUv, vec2(1.0)))) continue;
        float sampleDepth = texture(u_Depth, sampleUv).r;
        // Reject sky/geometry boundaries and strong relative reversed-depth discontinuities.
        if ((sampleDepth <= 0.0000001) != sky) continue;
        if (!sky && abs(sampleDepth - depth) > max(depth * 0.1, 0.000001)) continue;
        sum += texture(u_Texture, sampleUv).rgb;
        weight += 1.0;
    }
    color = vec4(sum / weight, center.a);
}
