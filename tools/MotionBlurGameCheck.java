import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.renderer.MotionBlurRenderer;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.orbit.listeners.ConsumerListener;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import motioncheck.MotionBlurTiming;

/** Disposable-world integration check, including actual half-float GPU velocity readback. */
public class MotionBlurGameCheck implements ClientModInitializer {
    private static final boolean BENCHMARK = Boolean.parseBoolean(System.getProperty("motion.check.benchmark", "true"));
    private int stage = -1, ticks, total, checks, pending;
    private MotionBlur blur;
    private Object renderer;
    private boolean movingPixels, stationaryPixels;
    private boolean failed;
    private final List<String> results = new ArrayList<>();

    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        // A one-pixel black/white UI pattern makes accidental GUI filtering measurable.
        MeteorClient.EVENT_BUS.subscribe(new ConsumerListener<>(Render2DEvent.class, event -> {
            for (int x = 10; x < 50; x++) event.graphics.fill(x, 60, x + 1, 80, x % 2 == 0 ? 0xffffffff : 0xff000000);
        }));
    }
    private void next() { stage++; ticks = 0; System.out.println("MOTION stage " + stage); }

    private void tick(Minecraft mc) {
        try {
            if (failed) return;
            if (++total > 5000) throw new AssertionError("Timeout stage " + stage);
            if (stage == -1) {
                if (++ticks < 30 || mc.gui.overlay() != null || mc.gui.screen() == null) return;
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance().set(2);
                mc.getTutorial().setStep(TutorialSteps.NONE);
                next();
                var settings = new LevelSettings("Motion Blur Check", GameType.CREATIVE,
                    new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("motion-check", settings, new WorldOptions(12345L, false, false),
                    r -> r.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.gui.screen());
                return;
            }
            if (mc.level == null || mc.player == null || mc.gui.overlay() != null) return;
            mc.getFramerateLimitTracker().onInputReceived();
            ticks++;
            switch (stage) {
                case 0 -> {
                    if (ticks == 60) capture(mc, "00-disabled-baseline");
                    if (ticks < 70) return;
                    Modules.get().disableAll();
                    for (var f : mc.gameRenderer.getClass().getDeclaredFields()) {
                        if (f.getType() == MotionBlurRenderer.class) { f.setAccessible(true); renderer = f.get(mc.gameRenderer); }
                    }
                    check(renderer != null, "renderer injected");
                    blur = Modules.get().get(MotionBlur.class);
                    check(!blur.isActive(), "disabled by default");
                    check(blur.mode.get() == MotionBlur.Mode.Classic, "Classic is the default");
                    blur.mode.set(MotionBlur.Mode.Velocity);
                    blur.strength.set(1.0);
                    blur.enable();
                    equip(mc, Items.DIAMOND_SWORD, Items.AIR);
                    mc.player.setXRot(15);
                    next();
                }
                case 1 -> {
                    if (ticks == 50) {
                        readVelocity(false); capture(mc, "01-stationary");
                        readColor((GpuTextureView) field(renderer, "scene"), "scene");
                        readColor((GpuTextureView) field(renderer, "handColor"), "hand");
                    }
                    if (ticks < 65 || pending > 0) return;
                    check(stationaryPixels, "stationary hand velocity is zero");
                    next();
                }
                case 2 -> {
                    mc.player.setYRot(mc.player.getYRot() + 4);
                    if (ticks == 25) capture(mc, "02-camera-motion");
                    if (ticks < 45) return;
                    check(field(renderer, "scene") != null, "world snapshot allocated");
                    next();
                }
                case 3 -> {
                    if (ticks % 10 == 0) mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
                    if (ticks == 13 || ticks == 23 || ticks == 33) readVelocity(true);
                    if (ticks == 23) capture(mc, "03-sword-swing");
                    if (ticks < 50 || pending > 0) return;
                    check(movingPixels, "stationary-camera swing has nonzero GPU velocity");
                    equip(mc, Items.BREAD, Items.AIR);
                    mc.player.startUsingItem(InteractionHand.MAIN_HAND);
                    next();
                }
                case 4 -> {
                    if (ticks == 16) capture(mc, "04-eating");
                    if (ticks < 35) return;
                    mc.player.stopUsingItem();
                    equip(mc, Items.BOW, Items.ARROW);
                    mc.player.startUsingItem(InteractionHand.MAIN_HAND);
                    next();
                }
                case 5 -> {
                    if (ticks == 18) capture(mc, "05-bow");
                    if (ticks < 35) return;
                    mc.player.stopUsingItem();
                    equip(mc, Items.FILLED_MAP, Items.SHIELD);
                    next();
                }
                case 6 -> {
                    if (ticks % 10 == 0) mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
                    if (ticks == 20) capture(mc, "06-map-offhand");
                    if (ticks < 35) return;
                    equip(mc, Items.AIR, Items.AIR);
                    next();
                }
                case 7 -> {
                    if (ticks % 10 == 0) mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
                    if (ticks == 13) capture(mc, "07-empty-hand");
                    if (ticks < 35) return;
                    Modules.get().get(NightMode.class).enable();
                    Modules.get().get(HandView.class).enable();
                    equip(mc, Items.DIAMOND_SWORD, Items.SHIELD);
                    next();
                }
                case 8 -> {
                    mc.player.setYRot(mc.player.getYRot() + 3);
                    if (ticks % 10 == 0) mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
                    if (ticks == 23) capture(mc, "08-night-handview-dual");
                    if (ticks < 40) return;
                    blur.hands.set(false);
                    next();
                }
                case 9 -> {
                    if (ticks < 10) return;
                    check(field(renderer, "handColor") == null, "hands off releases hand targets");
                    blur.hands.set(true);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    next();
                }
                case 10 -> {
                    if (ticks == 10) capture(mc, "09-third-person");
                    if (ticks < 20) return;
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    org.lwjgl.sdl.SDLVideo.SDL_SetWindowSize(mc.getWindow().handle(), 854, 480);
                    next();
                }
                case 11 -> {
                    if (ticks < 20) return;
                    var color = (GpuTextureView) field(renderer, "handColor");
                    check(color != null && color.getWidth(0) == mc.getWindow().getWidth(), "resize rebuilds targets");
                    capture(mc, "10-resized");
                    blur.disable();
                    next();
                }
                case 12 -> {
                    if (ticks < 10) return;
                    check(field(renderer, "scene") == null && field(renderer, "handColor") == null, "disable releases all targets");
                    blur.enable();
                    mc.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
                    next();
                }
                case 13 -> {
                    if (ticks < 15) return;
                    check(field(renderer, "scene") == null, "pausing clears history and resources");
                    mc.gui.setScreen(null);
                    next();
                }
                case 14 -> {
                    if (ticks < 15) return;
                    check(field(renderer, "scene") != null, "resume reinitializes effect");
                    mc.gui.setScreen(new meteordevelopment.meteorclient.gui.screens.ModuleScreen(
                        meteordevelopment.meteorclient.gui.GuiThemes.get(), blur));
                    next();
                }
                case 15 -> {
                    if (ticks == 10) capture(mc, "11-settings-ui");
                    if (ticks < 20) return;
                    mc.gui.setScreen(null);
                    if (pending > 0) return;
                    Modules.get().get(NightMode.class).disable();
                    Modules.get().get(HandView.class).disable();
                    blur.mode.set(MotionBlur.Mode.Classic);
                    blur.strength.set(0.65);
                    equip(mc, Items.DIAMOND_SWORD, Items.AIR);
                    next();
                }
                case 16, 17, 18, 19, 20, 21 -> {
                    int mode = (stage - 16) % 3;
                    if (ticks == 1) {
                        int w = stage < 19 ? 1920 : 2560, h = stage < 19 ? 1080 : 1440;
                        org.lwjgl.sdl.SDLVideo.SDL_SetWindowSize(mc.getWindow().handle(), w, h);
                        if (mode == 0) blur.disable(); else blur.enable();
                        blur.hands.set(mode == 2);
                    }
                    mc.player.setYRot(mc.player.getYRot() + 3);
                    if (ticks % 10 == 0) mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
                    if (ticks == 40 && BENCHMARK) MotionBlurTiming.label = (stage < 19 ? "1080p Classic " : "1440p Classic ") + new String[]{"disabled", "world", "world + hands"}[mode];
                    if (ticks == 60 && mode > 0) {
                        check(field(renderer, "worldHistory") != null, "Classic has separate world history");
                        check(field(renderer, "velocity") == null, "Classic skips geometry velocity passes");
                        if (mode == 2) check(field(renderer, "handHistory") != null, "Classic has separate transparent hand history");
                        capture(mc, "classic-" + stage);
                    }
                    if (ticks < (BENCHMARK ? 240 : 80)) return;
                    MotionBlurTiming.label = null;
                    next();
                }
                case 22 -> {
                    if (MotionBlurTiming.pending > 0 || pending > 0) return;
                    if (BENCHMARK) MotionBlurTiming.save();
                    Files.writeString(Path.of("motion-blur-game.ok"), String.join("\n", results) + "\nPASS: " + checks
                        + " assertions; backend " + RenderSystem.getDevice().getDeviceInfo().backendName() + "\n");
                    System.out.println("MOTION ALL_PASS");
                    mc.stop();
                }
            }
        } catch (Throwable e) { fail(e); }
    }

    private static void equip(Minecraft mc, Item main, Item off) {
        mc.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(main));
        mc.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(off));
        if (mc.getSingleplayerServer() != null) mc.getSingleplayerServer().execute(() -> {
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (player != null) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(main));
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(off));
            }
        });
    }

    private void readVelocity(boolean moving) throws Exception {
        var view = (GpuTextureView) field(renderer, "velocity");
        check(view != null, "velocity target exists");
        int size = view.getWidth(0) * view.getHeight(0) * 8;
        GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Motion test readback", 9, size);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(view.texture(), buffer, 0, 0);
        pending++;
        RenderSystem.queueFencedTask(() -> {
            try (buffer; var mapped = buffer.map(true, false)) {
                ByteBuffer bytes = mapped.data().order(ByteOrder.nativeOrder());
                int covered = 0, nonzero = 0;
                for (int i = 0; i < size; i += 8) {
                    if ((bytes.getShort(i + 4) & 0x7fff) == 0) continue;
                    covered++;
                    // Half float 0x1000 = 0.000488 UV (~0.6 px at this resolution).
                    if ((bytes.getShort(i) & 0x7fff) > 0x1000 || (bytes.getShort(i + 2) & 0x7fff) > 0x1000) nonzero++;
                }
                System.out.println("MOTION GPU covered=" + covered + " moving=" + nonzero + " expectedMoving=" + moving);
                check(covered > 50, "hand geometry reaches GPU velocity buffer");
                if (moving) movingPixels |= nonzero > 20;
                else stationaryPixels |= nonzero < covered / 100 + 1;
            } catch (Throwable e) { fail(e); }
            finally { pending--; }
        });
    }

    private void capture(Minecraft mc, String name) {
        pending++;
        int guiScale = mc.getWindow().getGuiScale();
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Files.createDirectories(Path.of("screenshots"));
                image.writeToFile(Path.of("screenshots", name + ".png"));
                if (!name.equals("11-settings-ui")) {
                    for (int x = 10 * guiScale; x < 50 * guiScale; x++) {
                        int expected = (x / guiScale) % 2 == 0 ? 0xffffffff : 0xff000000;
                        if (image.getPixel(x, 70 * guiScale) != expected) throw new AssertionError("UI pattern filtered: " + name + " at " + x);
                    }
                    check(true, "UI pixels unchanged: " + name);
                }
            } catch (Throwable e) { fail(e); }
            finally { pending--; }
        });
    }
    private void readColor(GpuTextureView view, String name) {
        int w = view.getWidth(0), h = view.getHeight(0);
        GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Motion color check", 9, (long) w * h * 4);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(view.texture(), buffer, 0, 0);
        pending++;
        RenderSystem.queueFencedTask(() -> {
            try (buffer; var mapped = buffer.map(true, false);
                 var image = new com.mojang.blaze3d.platform.NativeImage(w, h, false)) {
                ByteBuffer bytes = mapped.data().order(ByteOrder.nativeOrder());
                long sum = 0, alpha = 0;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int rgba = bytes.getInt((x + y * w) * 4);
                    image.setPixelABGR(x, h - y - 1, rgba | 0xff000000);
                    if (x < w / 2) { sum += (rgba & 255) + (rgba >> 8 & 255) + (rgba >> 16 & 255); alpha += rgba >>> 24; }
                }
                Files.createDirectories(Path.of("screenshots"));
                image.writeToFile(Path.of("screenshots", "debug-" + name + ".png"));
                System.out.println("MOTION COLOR " + name + " rgbSum=" + sum + " alphaSum=" + alpha);
                if (name.equals("scene")) check(sum > w * h, "world input is not black");
                if (name.equals("hand")) check(alpha == 0, "uncovered hand target clears to transparent, not opaque black");
            } catch (Throwable e) { fail(e); }
            finally { pending--; }
        });
    }
    private static Object field(Object object, String name) throws Exception {
        var f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object);
    }
    private void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++; results.add("PASS: " + message); System.out.println("MOTION PASS " + message);
    }
    private void fail(Throwable e) {
        failed = true; e.printStackTrace();
        try { Files.writeString(Path.of("motion-blur-game.failed"), e.toString()); } catch (Exception ignored) {}
        Minecraft.getInstance().stop();
    }
}
