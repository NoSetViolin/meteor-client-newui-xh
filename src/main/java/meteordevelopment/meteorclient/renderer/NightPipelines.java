package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.*;
import meteordevelopment.meteorclient.MeteorClient;

/** Backend-neutral pipelines; no nullable blend states or raw GL. */
public final class NightPipelines {
    public static final VertexFormat CURTAIN_FORMAT = VertexFormat.builder(0)
        .addAttribute("Position", GpuFormat.RGB32_FLOAT)
        .addAttribute("Texture", GpuFormat.RG32_FLOAT)
        .addAttribute("Color", GpuFormat.RGBA8_UNORM).build();
    public static final RenderPipeline SKY = sky("night_sky", false);
    public static final RenderPipeline CURTAIN = sky("night_curtain", true);
    public static final RenderPipeline MASK = new ExtendedRenderPipelineBuilder()
        .withLocation(MeteorClient.identifier("pipeline/night_item_mask"))
        .withVertexBinding(0, MeteorVertexFormats.MOTION).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("night_item_mask"))
        .withFragmentShader(MeteorClient.identifier("night_item_mask"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER).build())
        .withDepthStencilState(DepthStencilState.DEFAULT).withColorTargetState(ColorTargetState.DEFAULT)
        .withCull(false).build();
    public static final RenderPipeline OUTLINE = post("night_hand_outline", true);
    public static final RenderPipeline WISPS = new ExtendedRenderPipelineBuilder()
        .withLocation(MeteorClient.identifier("pipeline/night_wisps"))
        .withVertexBinding(0, MeteorVertexFormats.POS2_TEXTURE_COLOR).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(MeteorClient.identifier("night_wisp")).withFragmentShader(MeteorClient.identifier("night_wisp"))
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
        .withCull(false).build();

    private static RenderPipeline sky(String shader, boolean curtain) {
        return new ExtendedRenderPipelineBuilder().withLocation(MeteorClient.identifier("pipeline/" + shader))
            .withVertexBinding(0, curtain ? CURTAIN_FORMAT : MeteorVertexFormats.POS2)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withVertexShader(MeteorClient.identifier(curtain ? shader : "passthrough"))
            .withFragmentShader(MeteorClient.identifier(shader))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("AuroraData", UniformType.UNIFORM_BUFFER).build())
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withColorTargetState(new ColorTargetState(curtain
                ? new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)
                : BlendFunction.TRANSLUCENT))
            .withCull(false).build();
    }

    private static RenderPipeline post(String shader, boolean blend) {
        return new ExtendedRenderPipelineBuilder().withLocation(MeteorClient.identifier("pipeline/" + shader))
            .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withVertexShader(MeteorClient.identifier("passthrough")).withFragmentShader(MeteorClient.identifier(shader))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("HandData", UniformType.UNIFORM_BUFFER)
                .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER).build())
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withColorTargetState(blend ? new ColorTargetState(BlendFunction.TRANSLUCENT) : ColorTargetState.DEFAULT)
            .withCull(false).build();
    }
}
