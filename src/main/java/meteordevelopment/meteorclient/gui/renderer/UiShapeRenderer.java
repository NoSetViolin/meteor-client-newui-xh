/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
package meteordevelopment.meteorclient.gui.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.renderer.MeshBuilder;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import meteordevelopment.meteorclient.gui.renderer.packer.TextureRegion;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import org.jspecify.annotations.NonNull;

import org.joml.Matrix4f;

import java.nio.ByteBuffer;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Batched, resolution-independent rounded surfaces, strokes and Gaussian shadows. */
public final class UiShapeRenderer {
    private final MeshBuilder mesh = new MeshBuilder(MeteorRenderPipelines.UI_SHAPE);
    private static DynamicGpuDataStorage<ImageData> imageStorage;

    public void begin() { mesh.begin(); }
    public void end() { mesh.end(); }
    public void setAlpha(double alpha) { mesh.alpha = alpha; }

    public static void flipFrame() {
        if (imageStorage != null) imageStorage.endFrame();
    }

    public void render(GpuTextureView texture, TextureRegion image) {
        render(texture, image, false);
    }

    public void render(GpuTextureView texture, TextureRegion image, boolean material) {
        var pipeline = image != null ? MeteorRenderPipelines.UI_IMAGE
            : material ? MeteorRenderPipelines.UI_MATERIAL
            : texture == null ? MeteorRenderPipelines.UI_SHAPE : MeteorRenderPipelines.UI_GLASS;
        var renderer = MeshRenderer.begin()
            .attachments(mc.gameRenderer.mainRenderTarget())
            .pipeline(pipeline)
            .mesh(mesh)
            .sampler("u_Texture", texture, texture == null ? null : RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        if (image != null) {
            if (imageStorage == null) imageStorage = new DynamicGpuDataStorageMapped<>("Meteor - UI Image UBO", 16, GpuBuffer.USAGE_UNIFORM, 4);
            renderer.uniform("ImageData", imageStorage.writeData(new ImageData((float) image.x1, (float) image.y1, (float) image.x2, (float) image.y2)));
        }
        renderer.end();
    }

    void renderProjectedMaterial(GpuTextureView backdrop, Matrix4f transform) {
        MeshRenderer.begin().attachments(mc.gameRenderer.mainRenderTarget())
            .pipeline(MeteorRenderPipelines.UI_MATERIAL).mesh(mesh, transform)
            .sampler("u_Texture", backdrop, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .end();
    }

    public void material(double x, double y, double width, double height, double radius, double stroke,
                         Color tint, Color border, double opacity) {
        material(x, y, width, height, radius, radius, radius, radius, stroke, tint, border, opacity);
    }

    public void material(double x, double y, double width, double height,
                         double tl, double tr, double br, double bl, double stroke, Color tint, Color border, double opacity) {
        double previousAlpha = mesh.alpha;
        mesh.alpha = 1;
        rectangle(x, y, width, height, tl, tr, br, bl, stroke, opacity, tint, border);
        mesh.alpha = previousAlpha;
    }

    // Radii are TL, TR, BR, BL. A negative stroke selects a soft shadow.
    public void rectangle(double x, double y, double width, double height,
                          double tl, double tr, double br, double bl, double stroke, double softness,
                          Color top, Color bottom) {
        if (!Double.isFinite(x + y + width + height + tl + tr + br + bl + stroke + softness)
            || width <= 0 || height <= 0) return;
        double max = Math.min(width, height) / 2;
        tl = Math.max(0, Math.min(tl, max));
        tr = Math.max(0, Math.min(tr, max));
        br = Math.max(0, Math.min(br, max));
        bl = Math.max(0, Math.min(bl, max));
        softness = Math.max(0.5, softness);
        double padding = stroke < 0 ? Math.ceil(softness * 3) : 1.5;
        mesh.ensureQuadCapacity();
        int a = vertex(x, y, -padding, -padding, width, height, tl, tr, br, bl, stroke, softness, top, bottom);
        int b = vertex(x, y, -padding, height + padding, width, height, tl, tr, br, bl, stroke, softness, top, bottom);
        int c = vertex(x, y, width + padding, height + padding, width, height, tl, tr, br, bl, stroke, softness, top, bottom);
        int d = vertex(x, y, width + padding, -padding, width, height, tl, tr, br, bl, stroke, softness, top, bottom);
        mesh.quad(a, b, c, d);
    }

    private int vertex(double x, double y, double lx, double ly, double width, double height,
                       double tl, double tr, double br, double bl, double stroke, double softness,
                       Color top, Color bottom) {
        return mesh.vec2(x + lx, y + ly).vec2(lx, ly).vec2(width, height)
            .vec2(tl, tr).vec2(br, bl).vec2(stroke, softness).color(top).color(bottom).next();
    }

    private record ImageData(float x1, float y1, float x2, float y2) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putVec4(x1, y1, x2, y2);
        }
    }
}
