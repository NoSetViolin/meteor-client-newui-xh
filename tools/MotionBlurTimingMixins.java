package motioncheck.mixin;
import motioncheck.MotionBlurTiming;
import meteordevelopment.meteorclient.renderer.MotionBlurRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class FrameTimingMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void start(CallbackInfo ci) { MotionBlurTiming.start(); }
    @Inject(method = "render", at = @At("RETURN"))
    private void end(CallbackInfo ci) { MotionBlurTiming.end(); }
}

@Mixin(value = MotionBlurRenderer.class, remap = false)
abstract class EffectTimingMixin {
    @Inject(method = "renderWorld", at = @At("HEAD"))
    private void worldStart(CallbackInfo ci) { MotionBlurTiming.mark(1); }
    @Inject(method = "renderWorld", at = @At("RETURN"))
    private void worldEnd(CallbackInfo ci) { MotionBlurTiming.mark(2); }
    // beginHand's allocation/clear/capture setup is included in the hand scope.
    @Inject(method = "beginHand", at = @At("HEAD"))
    private void handStart(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) { MotionBlurTiming.mark(3); }
    @Inject(method = "finishHand", at = @At("RETURN"))
    private void handEnd(CallbackInfo ci) { MotionBlurTiming.mark(4); }
    @Inject(method = "beginHand", at = @At("RETURN"))
    private void noHand(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) MotionBlurTiming.mark(4);
    }
}
