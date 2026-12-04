package meteordevelopment.meteorclient.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import meteordevelopment.meteorclient.renderer.HandMotionCapture;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderTypeFeatureRenderer.class)
public abstract class HandMotionCaptureMixin {
    @Inject(method = "getVertexBuilder", at = @At("RETURN"), cancellable = true)
    private void meteor$captureHandVertices(RenderType type, CallbackInfoReturnable<VertexConsumer> cir) {
        cir.setReturnValue(HandMotionCapture.wrap(this, type, cir.getReturnValue()));
    }
}
