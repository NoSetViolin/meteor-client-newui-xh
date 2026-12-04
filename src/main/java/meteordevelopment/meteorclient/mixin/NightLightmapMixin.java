package meteordevelopment.meteorclient.mixin;

import meteordevelopment.meteorclient.renderer.NightAtmosphere;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class NightLightmapMixin {
    @Shadow private boolean needsUpdate;
    @Unique private boolean meteor$wasTinted;

    @Inject(method = "extract", at = @At("HEAD"))
    private void meteor$refresh(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
        // Re-extract native values; never tint a previously tinted state repeatedly.
        boolean tint = NightAtmosphere.amount() > 0 && NightAtmosphere.overworld();
        if (tint || meteor$wasTinted) needsUpdate = true;
        meteor$wasTinted = tint;
    }

    @Inject(method = "extract", at = @At("TAIL"))
    private void meteor$tint(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
        if (!meteor$wasTinted || !state.needsUpdate || state.skyLightColor == null) return;
        var s = NightAtmosphere.settings();
        float strength = NightAtmosphere.amount() * s.skyLight.get().floatValue();
        var c = s.auroraColor.get();
        // Multiplicative chromatic adaptation only: no new light in unlit caves.
        Vector3f tint = new Vector3f(c.r / 255f, c.g / 255f, c.b / 255f);
        state.skyLightColor = new Vector3f(state.skyLightColor).mul(
            1 + (tint.x - 1) * strength, 1 + (tint.y - 1) * strength, 1 + (tint.z - 1) * strength);
    }
}
