import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.gui.renderer.ModuleToggleNotifications;
import meteordevelopment.meteorclient.gui.screens.ModuleScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.Module;

import java.nio.file.*;
import java.util.List;

/** Test-only Fabric entrypoint; run in a disposable game directory, never packaged with the client. */
public class ModuleNotificationsCheck implements ClientModInitializer {
    private int stage = -1, ticks, total;
    private long started;
    private MeteorGuiTheme theme;
    private Module module;
    private double initialRemaining;
    private int initialChatSize;
    private Object themeEntry;
    private long themeEntryCreated;
    private double defaultWidth;

    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void advance() {
        stage++;
        ticks = 0;
        started = System.nanoTime();
    }

    private void tick(Minecraft mc) {
        try {
            if (++total > 2400) throw new AssertionError("Timeout at stage " + stage);
            if (stage == -1) {
                if (++ticks < 30 || mc.gui.overlay() != null || mc.gui.screen() == null) return;
                theme = (MeteorGuiTheme) GuiThemes.get();
                theme.uiSize.set(MeteorGuiTheme.UiSize.Default);
                theme.modernLightMode.set(false);
                theme.applyModernPalette();
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance().set(2);
                mc.getTutorial().setStep(TutorialSteps.NONE);
                var settings = new LevelSettings("Notification Check", GameType.CREATIVE,
                    new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                advance();
                mc.createWorldOpenFlows().createFreshLevel("notifications-" + System.currentTimeMillis(), settings,
                    new WorldOptions(12345L, false, false),
                    r -> r.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    mc.gui.screen());
                return;
            }
            if (mc.level == null || mc.player == null || mc.gui.overlay() != null) return;
            mc.getFramerateLimitTracker().onInputReceived();
            ticks++;
            double elapsed = (System.nanoTime() - started) / 1e9;
            switch (stage) {
                case 0 -> {
                    if (ticks < 70) return;
                    Modules.get().disableAll();
                    module = Modules.get().get("scaffold");
                    Config.get().chatFeedback.set(true);
                    module.chatFeedback = true;
                    initialChatSize = ((List<?>) field(mc.gui.hud.getChat(), "allMessages")).size();
                    module.enable();
                    module.sendToggledMsg();
                    check(entries().size() == 1, "toggle produces one notification");
                    advance();
                }
                case 1 -> {
                    if (elapsed < 0.30) return;
                    check(entries().size() == 1, "notification survives entrance");
                    initialRemaining = number(entries().getFirst(), "remaining");
                    capture(mc, "01-enabled");
                    module.disable();
                    module.sendToggledMsg();
                    advance();
                }
                case 2 -> {
                    if (elapsed < 0.30) return;
                    check(entries().size() == 2, "rapid toggles preserve both events");
                    Object older = entries().getFirst(), newer = entries().getLast();
                    check(number(older, "y") + 58 <= number(newer, "y"), "older card stacks above newer without overlap");
                    check(number(older, "remaining") < initialRemaining, "progress decreases with elapsed time");
                    check((boolean) field(older, "enabled") && !(boolean) field(newer, "enabled"), "enabled/disabled states captured at toggle time");
                    capture(mc, "02-stacked");
                    advance();
                }
                case 3 -> {
                    if (elapsed < 1.60) return;
                    check(entries().isEmpty(), "notifications expire after 1.5 seconds");
                    check(staticField("backdrop") == null, "idle notification blur resources released");
                    Config.get().chatFeedback.set(false);
                    module.sendToggledMsg();
                    check(entries().isEmpty(), "global feedback preference respected");
                    Config.get().chatFeedback.set(true);
                    module.chatFeedback = false;
                    module.sendToggledMsg();
                    check(entries().isEmpty(), "per-module preference respected");
                    module.chatFeedback = true;
                    mc.gui.setScreen(new ModuleScreen(theme, module));
                    advance();
                }
                case 4 -> {
                    if (ticks < 12) return;
                    // Invoke the actual detail-page button handler, including its notification routing.
                    var buttonClass = Class.forName("meteordevelopment.meteorclient.gui.screens.ModuleScreen$WActiveButton");
                    var constructor = buttonClass.getDeclaredConstructor(ModuleScreen.class);
                    constructor.setAccessible(true);
                    Object button = constructor.newInstance(mc.gui.screen());
                    var pressed = buttonClass.getDeclaredMethod("onPressed", int.class);
                    pressed.setAccessible(true);
                    pressed.invoke(button, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                    check(entries().size() == 1 && module.isActive(), "menu toggle emits exactly one notification");
                    advance();
                }
                case 5 -> {
                    if (elapsed < 0.35) return;
                    capture(mc, "03-over-menu");
                    check(number(entries().getFirst(), "opacity") == 1, "card is fully visible after entrance");
                    module.disable();
                    ModuleToggleNotifications.clear();
                    theme.uiAnimations.set(false);
                    theme.uiEffects.set(MeteorGuiTheme.UiEffects.Off);
                    org.lwjgl.sdl.SDLVideo.SDL_SetWindowSize(mc.getWindow().handle(), 854, 480);
                    mc.gui.setScreen(null);
                    advance();
                }
                case 6 -> {
                    if (ticks < 15) return;
                    ModuleToggleNotifications.show("中文通知测试 Long Module Name With Extra Text", false);
                    ModuleToggleNotifications.show("Scaffold", true);
                    advance();
                }
                case 7 -> {
                    if (elapsed < 0.25) return;
                    check(number(entries().getFirst(), "opacity") == 1, "animation preference respected");
                    check(staticField("backdrop") == null, "effects off avoids blur allocation");
                    for (Object entry : entries()) {
                        check(number(entry, "x") >= 0 && number(entry, "x") + number(entry, "width") <= mc.getWindow().getWidth(),
                            "card fits resized window");
                    }
                    capture(mc, "04-small-window");
                    ModuleToggleNotifications.clear();
                    for (int i = 0; i < 40; i++) ModuleToggleNotifications.show("Module " + i, i % 2 == 0);
                    check(entries().size() == 32, "burst queue is bounded");
                    advance();
                }
                case 8 -> {
                    if (elapsed < 0.20) return;
                    check(entries().size() <= 6, "burst trimmed to viewport capacity");
                    for (Object entry : entries()) check(number(entry, "y") >= 0, "stack stays onscreen");
                    capture(mc, "05-burst");
                    advance();
                }
                case 9 -> {
                    if (elapsed < 1.60) return;
                    check(entries().isEmpty(), "burst fully expires");
                    check(((List<?>) field(mc.gui.hud.getChat(), "allMessages")).size() == initialChatSize, "no module toggle messages added to chat");
                    theme.uiEffects.set(MeteorGuiTheme.UiEffects.High);
                    theme.uiSize.set(MeteorGuiTheme.UiSize.Default);
                    ModuleToggleNotifications.show("Scaffold", true);
                    ModuleToggleNotifications.show("Scaffold", false);
                    themeEntry = entries().getLast();
                    themeEntryCreated = (long) field(themeEntry, "created");
                    advance();
                }
                case 10 -> {
                    if (elapsed < 0.20) return;
                    defaultWidth = number(themeEntry, "width");
                    checkSize(mc, 1);
                    capture(mc, "06-dark-100");
                    theme.uiSize.set(MeteorGuiTheme.UiSize.Large);
                    advance();
                }
                case 11 -> {
                    if (elapsed < 0.20) return;
                    checkSize(mc, 1.25);
                    capture(mc, "07-dark-125");
                    theme.modernLightMode.set(true);
                    theme.applyModernPalette();
                    advance();
                }
                case 12 -> {
                    if (elapsed < 0.20) return;
                    checkSize(mc, 1.25);
                    capture(mc, "08-light-125");
                    theme.uiSize.set(MeteorGuiTheme.UiSize.Default);
                    advance();
                }
                case 13 -> {
                    if (elapsed < 0.20) return;
                    checkSize(mc, 1);
                    capture(mc, "09-light-100");
                    theme.modernLightMode.set(false);
                    theme.applyModernPalette();
                    advance();
                }
                case 14 -> {
                    if (elapsed < 0.20) return;
                    checkSize(mc, 1);
                    capture(mc, "10-return-dark-100");
                    advance();
                }
                case 15 -> {
                    if (elapsed < 0.70) return;
                    check(entries().isEmpty(), "theme and size changes do not extend notification lifetime");
                    System.out.println("NOTIFICATIONS_CHECK ALL_PASS");
                    mc.stop();
                }
            }
        } catch (Throwable e) {
            System.out.println("NOTIFICATIONS_CHECK FAIL " + e);
            e.printStackTrace();
            mc.stop();
        }
    }

    private void checkSize(Minecraft mc, double scale) throws Exception {
        check(entries().size() == 2 && entries().getLast() == themeEntry, "existing stack survives theme/size change");
        check((long) field(themeEntry, "created") == themeEntryCreated, "theme/size change preserves creation time");
        check(Math.abs(number(themeEntry, "width") - defaultWidth * scale) < 0.01, "card width follows UI scale " + scale);
        check(Math.abs(number(themeEntry, "y") - number(entries().getFirst(), "y") - 66 * scale) < 0.01,
            "card height and stack spacing follow UI scale " + scale);
        check(Math.abs(mc.getWindow().getHeight() - number(themeEntry, "y") - 76 * scale) < 0.01,
            "bottom anchoring follows UI scale " + scale);
        check(number(themeEntry, "x") >= 0 && number(themeEntry, "x") + number(themeEntry, "width") < mc.getWindow().getWidth(),
            "scaled card stays within small window");
    }

    private static Object staticField(String name) throws Exception {
        var f = ModuleToggleNotifications.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    private static List<?> entries() throws Exception { return (List<?>) staticField("ENTRIES"); }

    private static Object field(Object object, String name) throws Exception {
        var f = object.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(object);
    }

    private static double number(Object object, String name) throws Exception { return ((Number) field(object, name)).doubleValue(); }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("NOTIFICATIONS_CHECK PASS " + message);
    }

    private static void capture(Minecraft mc, String name) {
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try {
                Path dir = mc.gameDirectory.toPath().resolve("screenshots");
                Files.createDirectories(dir);
                image.writeToFile(dir.resolve(name + ".png"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                image.close();
            }
        });
    }
}
