package nightcheck;

import net.minecraft.client.Minecraft;

/** Test-only camera orientation: desktop mouse input must not corrupt paired image assertions. */
public final class NightAuroraCamera {
    public static boolean enabled;
    public static float yaw, pitch = -22;
    public static void lock() {
        var player = Minecraft.getInstance().player;
        if (!enabled || player == null) return;
        player.setYRot(yaw); player.yRotO = yaw;
        player.setXRot(pitch); player.xRotO = pitch;
    }
}
