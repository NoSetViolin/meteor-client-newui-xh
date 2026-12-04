/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.renderer.FixedUniformStorage;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import org.jspecify.annotations.NonNull;

import java.nio.ByteBuffer;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Low-saturation RGB emission, blurred and composited outside the combined card mask. */
final class HudBorderRenderer implements AutoCloseable {
    private final UiShapeRenderer shapes = new UiShapeRenderer();
    private final UiBackdrop bloom = new UiBackdrop(4);
    private GpuTextureView emission;
    private FixedUniformStorage<BorderData> uniforms;

    void begin() {
        shapes.begin();
    }

    void card(double x, double y, double width, double height, double radius, double thickness) {
        shapes.rectangle(x, y, width, height, 0, radius, radius, 0, thickness, 1, Color.WHITE, Color.WHITE);
    }

    void end() {
        shapes.end();
        var target = mc.gameRenderer.mainRenderTarget().getColorTextureView();
        if (emission == null || emission.getWidth(0) != target.getWidth(0) || emission.getHeight(0) != target.getHeight(0)) {
            close();
            var texture = RenderSystem.getDevice().createTexture("HUD RGB emission", 15, GpuFormat.RGBA8_UNORM,
                Math.max(1, target.getWidth(0)), Math.max(1, target.getHeight(0)), 1, 1);
            try {
                emission = RenderSystem.getDevice().createTextureView(texture);
                uniforms = new FixedUniformStorage<>("Meteor - HUD RGB Border UBO", 16, 1);
            } catch (RuntimeException e) {
                if (emission == null) texture.close();
                close();
                throw e;
            }
        }

        uniforms.clear();
        float phase = (System.nanoTime() % 6_000_000_000L) / 6_000_000_000.0f;
        var uniform = uniforms.write(new BorderData(phase));
        shapes.renderRgbBorderEmission(emission, uniform);
        bloom.capture(emission, 0.65);
        MeshRenderer.begin()
            .attachments(target, null)
            .pipeline(MeteorRenderPipelines.UI_BLOOM)
            .fullscreen()
            .sampler("u_Texture", bloom.texture(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .sampler("u_Mask", emission, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .end();
    }

    @Override
    public void close() {
        bloom.close();
        if (emission != null) {
            var texture = emission.texture();
            emission.close();
            texture.close();
            emission = null;
        }
        if (uniforms != null) uniforms.close();
        uniforms = null;
    }

    private record BorderData(float phase) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putVec4(phase, 0, 0, 0);
        }
    }
}
