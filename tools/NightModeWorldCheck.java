import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.NightModeRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.NightMode;
import meteordevelopment.orbit.listeners.ConsumerListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.state.GameRenderState;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.lang.reflect.Field;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/** Test-only world/depth capture. All server commands target the isolated copied world. */
public class NightModeWorldCheck {
    private static int frame;
    private static NightMode settings;

    public static void start() {
        MeteorClient.EVENT_BUS.subscribe(new ConsumerListener<>(Render3DEvent.class, event -> {
            try {
                onWorldFrame();
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.exit(1);
            }
        }));
    }

    private static void onWorldFrame() throws Exception {
        Minecraft client = Minecraft.getInstance();
        frame++;
        if (frame == 1) {
            settings = Modules.get().get(NightMode.class);
            settings.mode.set(NightMode.Mode.Classic);
            if (!settings.isActive()) settings.toggle();
            settings.fog.set(false);
            settings.fogSpeed.set(0.0);
            var server = client.getSingleplayerServer();
            server.execute(() -> {
                for (int x = -5; x <= 5; x++) for (int z : new int[]{1, 5, 10}) {
                    server.overworld().getChunk(x, z);
                }
                for (String command : new String[]{
                    "gamemode spectator NightModeCheck",
                    "tp NightModeCheck 0 256 0 0 0",
                    "time set noon", "weather clear",
                    "fill -80 220 160 80 290 160 minecraft:white_concrete",
                    "fill -10 252 16 -4 260 16 minecraft:white_concrete",
                    "fill 15 246 80 45 268 80 minecraft:white_concrete"
                }) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            });
        }
        if (frame == 240) {
            capture("world-grading");
            settings.fog.set(true);
        }
        if (frame == 270) {
            capture("world-fog");
            inspect();
            settings.fogStart.set(0.0);
            settings.fogDensity.set(2.0);
        }
        if (frame == 300) capture("world-fog-dense");
        if (frame == 330) {
            verifyWorldImages();
            client.stop();
        }
    }

    private static void capture(String name) {
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(Path.of(name + ".png"));
                System.out.println("NIGHT WORLD captured " + name);
            } catch (Exception e) { throw new RuntimeException(e); }
        });
    }

    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    private static void verifyWorldImages() throws Exception {
        try (var beforeBytes = Files.newInputStream(Path.of("world-grading.png"));
             var afterBytes = Files.newInputStream(Path.of("world-fog.png"));
             var before = NativeImage.read(beforeBytes);
             var after = NativeImage.read(afterBytes)) {
            if (Math.abs(brightness(before.getPixel(550, 250)) - brightness(after.getPixel(550, 250))) > 2) {
                throw new AssertionError("Near fixture at 16 blocks must stay clear");
            }
            if (brightness(after.getPixel(310, 240)) - brightness(before.getPixel(310, 240)) < 20) {
                throw new AssertionError("Middle fixture at 80 blocks must receive visible fog");
            }
            int far = after.getPixel(440, 240);
            if (brightness(far) < 185 || brightness(far) - brightness(before.getPixel(440, 240)) < 70) {
                throw new AssertionError("Far fixture at 160 blocks must be visibly covered in white fog");
            }
            int r = far >> 16 & 255, g = far >> 8 & 255, b = far & 255;
            if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 20) {
                throw new AssertionError("Distant fog must remain nearly neutral white");
            }
            String result = "PASS: Vulkan world render: clear near field, visible middle fog, dense white far fog.\n";
            Files.writeString(Path.of("night-mode-world-capture.ok"), result);
            System.out.println(result);
        }
    }

    private static double brightness(int rgba) {
        return ((rgba >> 16 & 255) + (rgba >> 8 & 255) + (rgba & 255)) / 3.0;
    }

    private static void inspect() throws Exception {
        Minecraft client = Minecraft.getInstance();
        Object renderer = null;
        for (Field f : client.gameRenderer.getClass().getDeclaredFields()) {
            if (f.getType() == NightModeRenderer.class) {
                f.setAccessible(true);
                renderer = f.get(client.gameRenderer);
            }
        }
        Object data = field(renderer, "data");
        for (String name : new String[]{"fog", "depth", "start", "end", "zeroToOne", "strength"}) {
            System.out.println("NIGHT WORLD " + name + "=" + field(data, name));
        }
        GameRenderState game = (GameRenderState) field(client.gameRenderer, "gameRenderState");
        var camera = game.levelRenderState.cameraRenderState;
        System.out.println("NIGHT WORLD fogType=" + camera.fogType + " skyBlocked="
            + camera.entityRenderState.doesMobEffectBlockSky + " dimension=" + client.level.dimension()
            + " camera=" + camera.pos + " viewDistance=" + client.options.getEffectiveRenderDistance());
        Matrix4f inverse = new Matrix4f((Matrix4f) field(data, "inverseViewProjection"));
        boolean z01 = (float) field(data, "zeroToOne") != 0;
        var target = client.gameRenderer.mainRenderTarget();
        int width = target.width, height = target.height;
        var readback = RenderSystem.getDevice().createBuffer(() -> "Night world depth readback",
            GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, (long) width * height * 4);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(target.getDepthTexture(), readback, 0, 0);
        RenderSystem.queueFencedTask(() -> {
            try (readback; var mapped = readback.map(true, false)) {
                var buffer = mapped.data().order(ByteOrder.nativeOrder());
                int positive = 0;
                float min = Float.POSITIVE_INFINITY, max = 0;
                for (int i = 0; i < width * height; i++) {
                    float value = buffer.getFloat(i * 4);
                    if (value > 0) positive++;
                    min = Math.min(min, value);
                    max = Math.max(max, value);
                }
                float center = buffer.getFloat(((height / 2) * width + width / 2) * 4);
                Vector4f p = new Vector4f(0, 0, z01 ? center : center * 2 - 1, 1).mul(inverse);
                p.div(p.w);
                System.out.println("NIGHT WORLD depth min=" + min + " max=" + max + " positive=" + positive
                    + "/" + width * height + " center=" + center + " reconstructed=" + p);
            }
        });
    }
}
