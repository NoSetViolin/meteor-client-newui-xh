package nightcheck.mixin;
import nightcheck.NightAuroraTiming;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class FrameTimingMixin {
    @Inject(method="render",at=@At("HEAD"))
    private void start(CallbackInfo ci){NightAuroraTiming.start();}
    @Inject(method="render",at=@At("RETURN"))
    private void end(CallbackInfo ci){NightAuroraTiming.end();}
}

@Mixin(GameRenderer.class)
abstract class CameraLockMixin {
    @Inject(method="extractCamera",at=@At("HEAD"))
    private void lock(CallbackInfo ci){nightcheck.NightAuroraCamera.lock();}
}
