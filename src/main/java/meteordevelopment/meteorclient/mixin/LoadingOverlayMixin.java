package meteordevelopment.meteorclient.mixin;

import meteordevelopment.meteorclient.gui.startup.StartupRenderer;
import meteordevelopment.meteorclient.gui.startup.StartupTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
    @Shadow @Final private boolean fadeIn;
    @Shadow @Final private Minecraft minecraft;
    @Shadow private float currentProgress;
    @Shadow private long fadeOutStart;
    @Shadow protected abstract float fadeOutAnim();
    @Unique private final StartupTimeline xiaohan$timeline = new StartupTimeline();
    @Unique private float xiaohan$progress;

    @Inject(method = "registerTextures", at = @At("TAIL"))
    private static void xiaohan$register(TextureManager textures, CallbackInfo ci) {
        StartupRenderer.registerTextures(textures);
    }

    @Inject(method = "fadeOutAnim", at = @At("HEAD"), cancellable = true)
    private void xiaohan$presentationFade(CallbackInfoReturnable<Float> cir) {
        // Vanilla tick still delivers completion/errors and initializes the next
        // screen immediately. Only the overlay's visual exit waits for the intro.
        if (!fadeIn && fadeOutStart >= 0) cir.setReturnValue(xiaohan$timeline.fadeOut());
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void xiaohan$draw(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        // Only the cold-start overlay: F3+T and in-game pack reloads stay vanilla.
        if (fadeIn) return;
        float time = xiaohan$timeline.frame(System.nanoTime(), fadeOutStart >= 0);
        float fade = fadeOutAnim();
        float alpha = 1-Math.clamp(fade-1,0,1);
        if (fade >= 1) {
            var screen = minecraft.gui.screen();
            if (screen != null) graphics.extractWithoutMouse(() -> screen.extractRenderStateWithTooltipAndSubtitles(graphics));
            else minecraft.gui.hud.extractDeferredSubtitles();
        }
        xiaohan$progress = Math.max(xiaohan$progress, fadeOutStart >= 0 ? 1 : currentProgress);
        StartupRenderer.draw(graphics,time,xiaohan$progress,alpha);
        ci.cancel();
    }
}
