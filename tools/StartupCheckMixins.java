package startupcheck.mixin;

import startupcheck.StartupGameCheck;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import meteordevelopment.meteorclient.gui.startup.StartupRenderer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=LoadingOverlay.class, priority=1100)
abstract class StartupOverlayCheckMixin {
    @Shadow @Final private boolean fadeIn;
    @Shadow private long fadeOutStart;
    @Inject(method="<init>",at=@At("RETURN"))
    private void record(CallbackInfo ci) { StartupGameCheck.overlay(fadeIn); }
    @Inject(method="tick",at=@At("RETURN"))
    private void completed(CallbackInfo ci) {
        StartupGameCheck.completed(fadeIn,fadeOutStart);
    }
}

@Mixin(value=StartupRenderer.class, remap=false)
abstract class StartupDrawCheckMixin {
    @Inject(method="draw",at=@At("HEAD"))
    private static void observe(GuiGraphicsExtractor graphics, float seconds, float progress, float alpha, CallbackInfo ci) {
        StartupGameCheck.observe(seconds,alpha);
    }
}

@Mixin(GameRenderer.class)
abstract class StartupFrameCheckMixin {
    @Inject(method="render",at=@At("RETURN"))
    private void capture(CallbackInfo ci) { StartupGameCheck.frame(); }
}
