package meteordevelopment.meteorclient.mixin;

import meteordevelopment.meteorclient.renderer.NightHandRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Include special held-item models (shield/trident), excluding avatar/arm model submits. */
@Mixin(ModelFeatureRenderer.class)
public abstract class NightModelFeatureMixin {
    @Inject(method = "prepareModel", at = @At("HEAD"))
    private void meteor$itemModel(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        NightHandRenderer.specialModel(!(submit.state() instanceof EntityRenderState));
    }
    @Inject(method = "prepareModel", at = @At("RETURN"))
    private void meteor$endItemModel(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        NightHandRenderer.specialModel(false);
    }
}
