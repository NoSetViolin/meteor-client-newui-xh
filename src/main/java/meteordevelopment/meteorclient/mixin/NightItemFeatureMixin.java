package meteordevelopment.meteorclient.mixin;

import meteordevelopment.meteorclient.renderer.NightHandRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemFeatureRenderer.class)
public abstract class NightItemFeatureMixin {
    @Inject(method = "prepareMainSubmit", at = @At("HEAD"))
    private void meteor$itemContext(ItemFeatureRenderer.Submit submit, CallbackInfo ci) {
        NightHandRenderer.itemSide(submit.displayContext() == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? 0 : 1);
    }
}
