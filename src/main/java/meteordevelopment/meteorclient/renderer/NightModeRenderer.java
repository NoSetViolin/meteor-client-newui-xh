/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.MixinPlugin;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.NightMode;
import meteordevelopment.meteorclient.systems.modules.render.NoRender;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.NonNull;

import java.nio.ByteBuffer;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** One scene copy and one grading/fog pass, before overlays and the hand depth clear. */
public final class NightModeRenderer implements AutoCloseable {
    private static final double NOISE_PERIOD = 16384;
    private final Data data = new Data();
    private GpuTextureView sceneCopy;
    private FixedUniformStorage<Data> uniforms;
    private ClientLevel level;
    private long previousTime;
    private float fade;
    private double drift;

    /** Preserve world depth if vanilla draws always-on-top debug gizmos before our pass. */
    public boolean needsWorldDepth() {
        Modules modules = Modules.get();
        if (modules == null) return false;
        NightMode settings = modules.get(NightMode.class);
        return settings != null && (fade > 0 || settings.isActive() && settings.strength.get() > 0)
            && !(MixinPlugin.isIrisPresent && RenderUtils.isShaderPackInUse());
    }

    public void render(Matrix4fc projection, CameraRenderState camera) {
        if (mc.level != level) {
            close();
            level = mc.level;
        }
        Modules modules = Modules.get();
        if (mc.level == null || modules == null) return;
        NightMode settings = modules.get(NightMode.class);
        if (settings == null) return;

        long now = System.nanoTime();
        float dt = previousTime == 0 ? 0 : (float) Math.min((now - previousTime) * 1e-9, 0.1);
        previousTime = now;
        float target = settings.isActive() && settings.strength.get() > 0 ? 1 : 0;
        fade = target > fade ? Math.min(target, fade + dt / 0.3f) : Math.max(target, fade - dt / 0.3f);
        if (fade <= 0) {
            releaseBuffers();
            return;
        }

        var targetBuffer = mc.gameRenderer.mainRenderTarget();
        var source = targetBuffer.getColorTextureView();
        var depth = targetBuffer.getDepthTextureView();
        if (source == null || source.getWidth(0) == 0 || source.getHeight(0) == 0) return;
        boolean shaderPack = MixinPlugin.isIrisPresent && RenderUtils.isShaderPackInUse();
        boolean useDepth = depth != null && !shaderPack;
        boolean atmosphere = camera.fogType == FogType.ATMOSPHERIC || camera.fogType == FogType.NONE;
        boolean useFog = useDepth && atmosphere && mc.level.dimension() == Level.OVERWORLD
            && settings.fog.get() && !modules.get(NoRender.class).noFog()
            && !camera.entityRenderState.doesMobEffectBlockSky;

        Profiler.get().push("meteor_night_mode");
        try {
            ensureBuffers(source);
            // This is the exact projection used to draw the world, including hurt/view bob and nausea.
            data.inverseViewProjection.set(projection).mul(camera.viewRotationMatrix).invert();
            drift = (drift + dt * settings.fogSpeed.get()) % (NOISE_PERIOD * 2);
            data.x = wrap(camera.pos.x + drift);
            data.y = wrap(camera.pos.y);
            data.z = wrap(camera.pos.z + drift * 0.5);
            data.depth = useDepth ? 1 : 0;
            data.strength = settings.strength.get().floatValue() * fade * fade * (3 - 2 * fade);
            boolean aurora = settings.mode.get() == NightMode.Mode.Aurora && !shaderPack;
            data.exposure = (aurora ? settings.auroraExposure : settings.exposure).get().floatValue();
            data.tint = aurora ? 0 : settings.tint.get().floatValue();
            data.hue = settings.hue.get().floatValue();
            data.skyDarkness = aurora ? 0 : settings.skyDarkness.get().floatValue();
            data.aurora = aurora ? 1 : 0;
            data.fog = useFog ? settings.fogDensity.get().floatValue() : 0;
            // A high chunk view distance must not push all visible fog beyond the scene.
            float distance = Math.max(16, Math.min(mc.options.getEffectiveRenderDistance() * 16,
                settings.fogDistance.get().floatValue()));
            data.start = distance * settings.fogStart.get().floatValue();
            data.end = distance * 0.85f;
            data.variation = settings.fogVariation.get().floatValue();
            // Minecraft 26.4 uses reversed Z. The device can expose either clip-space Z convention.
            data.zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1 : 0;
            uniforms.clear();
            var uniform = uniforms.write(data);
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

            MeshRenderer.begin()
                .attachments(sceneCopy, null)
                .pipeline(MeteorRenderPipelines.NIGHT_MODE_COPY)
                .fullscreen()
                .sampler("u_Texture", source, sampler)
                .end();
            MeshRenderer.begin()
                // The depth image is sampled, never attached to this render pass.
                .attachments(source, null)
                .pipeline(MeteorRenderPipelines.NIGHT_MODE)
                .fullscreen()
                .uniform("NightData", uniform)
                .sampler("u_Texture", sceneCopy, sampler)
                .sampler("u_Depth", useDepth ? depth : sceneCopy, sampler)
                .end();
        } finally {
            Profiler.get().pop();
        }
    }

    private static float wrap(double position) {
        return (float) (position - Math.floor(position / NOISE_PERIOD) * NOISE_PERIOD);
    }

    private void ensureBuffers(GpuTextureView source) {
        if (sceneCopy != null && sceneCopy.getWidth(0) == source.getWidth(0)
            && sceneCopy.getHeight(0) == source.getHeight(0)
            && sceneCopy.texture().getFormat() == source.texture().getFormat()) return;
        releaseBuffers();
        try {
            var texture = RenderSystem.getDevice().createTexture("NightMode scene", 15,
                source.texture().getFormat(), source.getWidth(0), source.getHeight(0), 1, 1);
            try {
                sceneCopy = RenderSystem.getDevice().createTextureView(texture);
            } catch (RuntimeException e) {
                texture.close();
                throw e;
            }
            uniforms = new FixedUniformStorage<>("Meteor - NightMode UBO", 128, 1);
        } catch (RuntimeException e) {
            releaseBuffers();
            throw e;
        }
    }

    private void releaseBuffers() {
        if (sceneCopy != null) {
            var texture = sceneCopy.texture();
            sceneCopy.close();
            texture.close();
            sceneCopy = null;
        }
        if (uniforms != null) {
            uniforms.close();
            uniforms = null;
        }
    }

    @Override
    public void close() {
        releaseBuffers();
        level = null;
        previousTime = 0;
        fade = 0;
        drift = 0;
    }

    private static final class Data implements DynamicGpuDataStorage.DynamicGpuData {
        private final Matrix4f inverseViewProjection = new Matrix4f();
        private float x, y, z, depth, strength, exposure, tint, hue;
        private float skyDarkness, fog, start, end, variation, zeroToOne, aurora;

        @Override
        public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer)
                .putMat4f(inverseViewProjection)
                .putVec4(x, y, z, depth)
                .putVec4(strength, exposure, tint, hue)
                .putVec4(skyDarkness, fog, start, end)
                .putVec4(variation, zeroToOne, aurora, 0);
        }
    }
}
