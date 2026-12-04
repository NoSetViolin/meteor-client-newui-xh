import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import meteordevelopment.meteorclient.renderer.NightPipelines;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Test-only Fabric entrypoint packaged by check-night-mode-startup.ps1.
 * Exercises real class initialization, mixins and backend pipeline compilation.
 * Never included in the distributable Meteor jar.
 */
public class NightModeStartupCheck implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CompletableFuture.delayedExecutor(12, TimeUnit.SECONDS).execute(() ->
            Minecraft.getInstance().execute(() -> {
                try {
                    if (Boolean.getBoolean("nightmode.auroraCheck")) {
                        NightAuroraWorldCheck.start();
                        return;
                    }
                    if (Boolean.getBoolean("nightmode.worldCheck")) {
                        NightModeWorldCheck.start();
                        return;
                    }
                    Minecraft client = Minecraft.getInstance();
                    var target = client.gameRenderer.mainRenderTarget();
                    var layout = RenderPassLayout.simple("NightMode startup check", target.getColorTexture().getFormat());
                    for (RenderPipeline pipeline : new RenderPipeline[]{
                        NightPipelines.SKY, NightPipelines.CURTAIN, NightPipelines.MASK,
                        NightPipelines.OUTLINE, NightPipelines.WISPS
                    }) {
                        var actualLayout = pipeline == NightPipelines.MASK
                            ? RenderPassLayout.simple("NightMode mask", target.getColorTexture().getFormat(),
                                target.getDepthTexture().getFormat()) : layout;
                        if (RenderSystem.getCompiledPipeline(pipeline, actualLayout.subpass(0)) == null) {
                            throw new AssertionError("Aurora pipeline failed: " + pipeline.getLocation());
                        }
                    }
                    for (RenderPipeline pipeline : new RenderPipeline[]{
                        MeteorRenderPipelines.NIGHT_MODE_COPY, MeteorRenderPipelines.NIGHT_MODE
                    }) {
                        if (pipeline.getColorTargetStates().size() != 1) throw new AssertionError("Expected one color target");
                        ColorTargetState color = pipeline.getColorTargetStates().getFirst();
                        if (color.blendFunction().isPresent() || color.writeMask() != ColorTargetState.WRITE_ALL) {
                            throw new AssertionError("NightMode must replace all RGBA channels without blending");
                        }
                        if (RenderSystem.getCompiledPipeline(pipeline, layout.subpass(0)) == null) {
                            throw new AssertionError("Pipeline compilation failed: " + pipeline.getLocation());
                        }
                    }
                    String result = "PASS: NightMode class initialization, mixins, copy/effect color state and "
                        + RenderSystem.getDevice().getDeviceInfo().backendName() + " pipeline compilation.";
                    System.out.println(result);
                    Files.writeString(Path.of("night-mode-startup.ok"), result + System.lineSeparator());
                    client.stop();
                } catch (Throwable failure) {
                    failure.printStackTrace();
                    System.exit(1);
                }
            })
        );
    }
}
