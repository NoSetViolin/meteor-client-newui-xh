package meteordevelopment.meteorclient.renderer;

import meteordevelopment.meteorclient.MixinPlugin;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.NightMode;
import meteordevelopment.meteorclient.systems.modules.render.Xray;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Shared time/fade, independent of how many sky, lightmap and hand draws a frame contains. */
public final class NightAtmosphere {
    private static ClientLevel level;
    private static long previous;
    private static float fade;
    private static double animation;
    private static boolean failed;

    public static NightMode settings() {
        return Modules.get() == null ? null : Modules.get().get(NightMode.class);
    }

    public static float amount() {
        if (mc == null) return 0; // The loading screen renders before Meteor initializes.
        if (mc.level != level) {
            reset();
            level = mc.level;
        }
        long now = System.nanoTime();
        double dt = previous == 0 ? 0 : Math.min(0.1, (now - previous) * 1e-9);
        previous = now;
        NightMode s = settings();
        boolean supported = !failed && mc.level != null && s != null
            && !(MixinPlugin.isIrisPresent && RenderUtils.isShaderPackInUse());
        float target = supported && s.isActive() && s.mode.get() == NightMode.Mode.Aurora
            && s.strength.get() > 0 ? 1 : 0;
        fade = target > fade ? Math.min(target, fade + (float) dt / .3f) : Math.max(target, fade - (float) dt / .3f);
        if (supported && !mc.isPaused()) animation += dt * s.auroraSpeed.get();
        // Unsupported renderers never consume resources, even during fade out.
        return supported ? fade * fade * (3 - 2 * fade) * s.strength.get().floatValue() : 0;
    }

    public static float time() { return (float) animation; }

    public static boolean overworld() {
        return mc != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD
            && !Modules.get().isActive(Xray.class);
    }

    public static void fail(Throwable error) {
        if (!failed) meteordevelopment.meteorclient.MeteorClient.LOG.error("NightMode Aurora disabled until world/resource reload", error);
        failed = true;
    }

    public static void reset() {
        level = null;
        previous = 0;
        fade = 0;
        animation = 0;
        failed = false;
    }
}
