/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.renderer.FixedUniformStorage;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import org.jspecify.annotations.NonNull;

import java.nio.ByteBuffer;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Independent backdrop chain shared by the menu and status-bar renderers. */
final class UiBackdrop implements AutoCloseable {
    // Both paths reach eighth resolution; only the final reconstruction size differs.
    private final GpuTextureView[] buffers;
    private final int downsample;
    private FixedUniformStorage<BlurData> uniforms;
    private GpuBufferSlice[] slices;
    private double previousStrength = Double.NaN;
    private boolean ready;

    UiBackdrop() {
        this(2);
    }

    UiBackdrop(int downsample) {
        if (downsample != 2 && downsample != 4) throw new IllegalArgumentException("Backdrop downsample must be 2 or 4");
        this.downsample = downsample;
        buffers = new GpuTextureView[downsample == 4 ? 2 : 3];
    }

    GpuTextureView texture() {
        return ready ? buffers[0] : null;
    }

    void capture(double strength) {
        capture(mc.gameRenderer.mainRenderTarget().getColorTextureView(), strength);
    }

    void capture(GpuTextureView source, double strength) {
        ready = false;
        int width = Math.max(1, source.getWidth(0) / downsample);
        int height = Math.max(1, source.getHeight(0) / downsample);
        if (buffers[0] == null || buffers[0].getWidth(0) != width || buffers[0].getHeight(0) != height) {
            close();
            try {
                for (int i = 0; i < buffers.length; i++) {
                    var texture = RenderSystem.getDevice().createTexture("UI backdrop " + i, 15, GpuFormat.RGBA8_UNORM,
                        Math.max(1, width >> i), Math.max(1, height >> i), 1, 1);
                    try {
                        buffers[i] = RenderSystem.getDevice().createTextureView(texture);
                    } catch (RuntimeException e) {
                        texture.close();
                        throw e;
                    }
                }
                uniforms = new FixedUniformStorage<>("Meteor - UI Backdrop UBO", 16, buffers.length);
            } catch (RuntimeException e) {
                close();
                throw e;
            }
        }
        if (previousStrength != strength) {
            BlurData[] data = new BlurData[buffers.length];
            for (int i = 0; i < data.length; i++) {
                data[i] = new BlurData(0.5f / buffers[i].getWidth(0), 0.5f / buffers[i].getHeight(0), (float) (2 * strength));
            }
            uniforms.clear();
            slices = uniforms.writeAll(data);
            previousStrength = strength;
        }

        render(buffers[0], source, MeteorRenderPipelines.BLUR_DOWN, slices[0]);
        for (int i = 1; i < buffers.length; i++) render(buffers[i], buffers[i - 1], MeteorRenderPipelines.BLUR_DOWN, slices[i]);
        for (int i = buffers.length - 1; i > 0; i--) render(buffers[i - 1], buffers[i], MeteorRenderPipelines.BLUR_UP, slices[i - 1]);
        ready = true;
    }

    private void render(GpuTextureView target, GpuTextureView source, RenderPipeline pipeline, GpuBufferSlice uniform) {
        MeshRenderer.begin()
            .attachments(target, null)
            .pipeline(pipeline)
            .fullscreen()
            .uniform("BlurData", uniform)
            .sampler("u_Texture", source, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .end();
    }

    @Override
    public void close() {
        ready = false;
        for (int i = 0; i < buffers.length; i++) {
            if (buffers[i] == null) continue;
            var texture = buffers[i].texture();
            buffers[i].close();
            texture.close();
            buffers[i] = null;
        }
        if (uniforms != null) uniforms.close();
        uniforms = null;
        slices = null;
        previousStrength = Double.NaN;
    }

    private record BlurData(float x, float y, float offset) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putVec2(x, y).putFloat(offset);
        }
    }
}
