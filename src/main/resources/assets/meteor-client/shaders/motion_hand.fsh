#version 330
#extension GL_ARB_separate_shader_objects : require
precision highp float;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 color;
uniform sampler2D u_Texture;
uniform sampler2D u_Velocity;
uniform sampler2D u_Tiles;
layout(std140) uniform MotionData {
    mat4 InvViewProjection;
    mat4 PreviousViewProjection;
    vec4 CameraDelta;
    vec4 Screen;
    vec4 Options;
};
void main() {
    vec4 center = texture(u_Texture, uv);
    vec4 own = texture(u_Velocity, uv);
    vec2 velocity = own.xy;
    float speed = length(velocity * Screen.xy);
    // Unknown geometry and stationary hands stay sharp, even beside a moving hand.
    if (CameraDelta.w <= 0.0 || (center.a > 0.01 && (own.z < 0.5 || speed < 0.25))) {
        color = center;
        return;
    }
    // Expand motion support beyond the current silhouette, without expanding its opaque mask.
    if (center.a <= 0.01) {
        ivec2 tile = ivec2(uv * Screen.xy) / int(Options.y);
        ivec2 tileCount = textureSize(u_Tiles, 0);
        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
            ivec2 p = tile + ivec2(x, y);
            if (any(lessThan(p, ivec2(0))) || any(greaterThanEqual(p, tileCount))) continue;
            vec2 candidate = texelFetch(u_Tiles, p, 0).xy;
            float candidateSpeed = length(candidate * Screen.xy);
            if (candidateSpeed > speed) { velocity = candidate; speed = candidateSpeed; }
        }
    }
    if (speed < 0.25) { color = center; return; }
    vec4 sum = center;
    for (int i = 1; i < 20; i++) {
        if (i >= int(Screen.w)) break;
        float t = float(i) / (Screen.w - 1.0);
        vec2 sampleUv = uv + velocity * t;
        if (any(lessThan(sampleUv, vec2(0.0))) || any(greaterThan(sampleUv, vec2(1.0)))) continue;
        vec4 motion = texture(u_Velocity, sampleUv);
        // Only gather geometry whose own backwards trajectory reaches this pixel.
        if (motion.z < 0.5 || length((motion.xy - velocity) * Screen.xy * t) > 2.0) continue;
        sum += texture(u_Texture, sampleUv);
    }
    // Zero-coverage samples count too: this is a premultiplied exposure, not color dilation.
    color = sum / Screen.w;
}
