#version 330
#extension GL_ARB_separate_shader_objects : require

precision highp float;

layout (location = 0) in vec2 uv;
layout (location = 0) out vec4 color;

uniform sampler2D u_Texture;
uniform sampler2D u_Depth;

layout(std140) uniform NightData {
    mat4 InvViewProjection;
    vec4 Camera; // wrapped world xyz, depth available
    vec4 Grading; // strength (including fade), exposure stops, tint, blue -> violet
    vec4 Fog; // sky darkness, density (0 disables), start, end
    vec4 Detail; // variation, zero-to-one clip Z, Aurora mode, reserved
};

// Periodic lattice keeps small coordinates even at the world border. Both noise
// octaves tile at the CPU's 16384-block wrap without a visible seam.
float hash(vec3 p) {
    p = mod(p, 256.0);
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
            mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
            mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

void main() {
    vec4 scene = texture(u_Texture, uv);
    float amount = Grading.x;
    if (amount <= 0.0) {
        color = scene;
        return;
    }

    float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
    float warm = smoothstep(0.06, 0.4, scene.r - scene.b);
    float highlight = smoothstep(0.5, 0.95, max(scene.r, max(scene.g, scene.b)));
    float protection = highlight * mix(0.35, 0.85, warm);
    vec3 graded = scene.rgb * exp2(Grading.y * amount * (1.0 - protection));
    vec3 cool = mix(vec3(0.65, 0.76, 1.12), vec3(0.89, 0.65, 1.12), Grading.w);
    float tint = Grading.z * amount * (1.0 - protection) * (1.0 - 0.35 * luminance);
    // Multiplicative tint preserves black and texture contrast.
    graded *= mix(vec3(1.0), cool, tint);

    if (Camera.w > 0.5) {
        float depth = texture(u_Depth, uv).r;
        bool sky = depth <= 0.0000001; // reversed Z clear value is zero
        float clipZ = Detail.y > 0.5 ? depth : depth * 2.0 - 1.0;
        vec4 reconstructed = InvViewProjection * vec4(uv * 2.0 - 1.0, clipZ, 1.0);
        vec3 relative = reconstructed.xyz / max(abs(reconstructed.w), 0.000001);
        // White mist is composited after grading: the blue-violet hue only affects the scene.
        vec3 fogColor = vec3(0.82, 0.84, 0.86);

        if (sky) {
            vec3 nightSky = mix(vec3(0.055, 0.073, 0.14), vec3(0.085, 0.06, 0.15), Grading.w);
            graded = mix(graded, nightSky, Fog.x * amount * (1.0 - 0.7 * highlight));
            graded *= 1.0 - Fog.x * amount * 0.45 * (1.0 - highlight);
            if (Fog.y > 0.0) {
                float horizon = 1.0 - smoothstep(0.0, Detail.z > 0.5 ? 0.16 : 0.4, abs(normalize(relative).y));
                float horizonVeil = min(0.985, 1.0 - exp2(-3.0 * Fog.y));
                horizonVeil = 1.0 - pow(1.0 - horizonVeil, amount);
                graded = mix(graded, fogColor, horizon * horizonVeil);
            }
        } else if (Fog.y > 0.0) {
            float distance = length(relative);
            float ramp = max(0.0, distance - Fog.z) / max(Fog.w - Fog.z, 1.0);
            if (ramp > 0.0) {
                float density = 1.0;
                if (Detail.x > 0.0) {
                    vec3 p = Camera.xyz + relative;
                    float patches = 0.8 * noise(p / 64.0) + 0.2 * noise(p / 16.0);
                    density = mix(1.0, mix(0.35, 1.75, patches), Detail.x);
                }
                float veil = min(0.985, 1.0 - exp2(-3.0 * ramp * ramp * Fog.y * density));
                // Strength controls density, but distant fog still has enough presence at the default.
                veil = 1.0 - pow(1.0 - veil, amount);
                graded = mix(graded, fogColor, veil);
            }
        }
    }
    color = vec4(clamp(graded, 0.0, 1.0), scene.a);
}
