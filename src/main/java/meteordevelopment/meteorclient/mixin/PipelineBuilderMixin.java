/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import meteordevelopment.meteorclient.mixininterface.IRenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PipelineBuilder.class)
public abstract class PipelineBuilderMixin {
    @ModifyReturnValue(
        method = "compilePipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;Lcom/mojang/blaze3d/pipeline/ShaderSource;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline$Pending;",
        at = @At("RETURN")
    )
    private CompiledRenderPipeline.Pending compilePipeline$lineSmooth(CompiledRenderPipeline.Pending original, RenderPipeline pipeline) {
        return () -> {
            CompiledRenderPipeline compiled = original.finishCompile();
            if (compiled instanceof FrontendRenderPipeline frontend && frontend.backendRenderPipeline() instanceof IRenderPipeline backend) {
                backend.meteor$setLineSmooth(((IRenderPipeline) pipeline).meteor$getLineSmooth());
            }
            return compiled;
        };
    }
}
