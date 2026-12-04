/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import meteordevelopment.meteorclient.renderer.NightSkyRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.world.Ambience;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Unique private final NightSkyRenderer meteor$nightSky = new NightSkyRenderer();

    @Inject(method = "prepare", at = @At("HEAD"))
    private void meteor$prepareAurora(SkyRenderState state, CallbackInfo ci) {
        meteor$nightSky.prepare(state);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void meteor$renderAurora(SkyRenderState state, RenderPass pass, org.joml.Vector4f fogColor, CallbackInfo ci) {
        meteor$nightSky.render(pass);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void meteor$closeAurora(CallbackInfo ci) {
        meteor$nightSky.close();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void updateRenderState(ClientLevel level, float partialTicks, Camera camera, SkyRenderState state, CallbackInfo ci) {
        Ambience ambience = Modules.get().get(Ambience.class);
        if (!ambience.isActive()) return;

        if (ambience.endSky.get()) state.skybox = DimensionType.Skybox.END;
        if (ambience.customSkyColor.get()) state.skyColor = ambience.skyColor().getVec3f();
    }

    @WrapOperation(method = "renderEndSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private GpuBufferSlice modifyEndSkyColor(DynamicGpuData instance, Matrix4f modelView, Operation<GpuBufferSlice> original) {
        Ambience ambience = Modules.get().get(Ambience.class);

        if (ambience.isActive() && ambience.endSky.get() && ambience.customSkyColor.get()) {
            var colorModulator = ambience.skyColor().getVec4f();
            return instance.writeTransform(modelView, colorModulator);
        } else {
            return original.call(instance, modelView);
        }
    }
}
