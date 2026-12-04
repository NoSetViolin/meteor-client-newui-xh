/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.render.RenderAfterWorldEvent;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.*;
import meteordevelopment.orbit.listeners.ConsumerListener;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Test-only entrypoint; uses a copied world and is never packaged in the release. */
public class ThirdPersonPlusGameCheck implements ClientModInitializer {
    private int frame;
    private final Minecraft mc = Minecraft.getInstance();

    @Override
    public void onInitializeClient() {
        CompletableFuture.delayedExecutor(12, TimeUnit.SECONDS).execute(() ->
            mc.execute(() -> MeteorClient.EVENT_BUS.subscribe(
                new ConsumerListener<>(RenderAfterWorldEvent.class, e -> {
                    try { check(); } catch (Throwable failure) {
                        failure.printStackTrace();
                        System.exit(1);
                    }
                }))));
    }

    private void check() throws Exception {
        if (mc.player == null) return;
        frame++;
        if (frame == 1) {
            mc.getSingleplayerServer().execute(() -> {
                var server = mc.getSingleplayerServer();
                for (String command : new String[] {
                    "gamemode creative CameraCheck", "tp CameraCheck 0 100 0 0 0",
                    "fill -12 99 -12 12 99 12 minecraft:stone",
                    "fill -3 100 -3 3 106 -3 minecraft:stone",
                    "time set noon", "weather clear"
                }) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            });
        }
        if (frame == 100) {
            runAssertions();
            mc.player.setXRot(15);
            mc.getSingleplayerServer().execute(() -> {
                var server = mc.getSingleplayerServer();
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                    "fill -3 100 -3 3 106 -3 minecraft:air");
            });
            System.out.println("PASS: 3rd Person+ camera assertions");
        }
        if (frame == 130) {
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                try (image) {
                    image.writeToFile(Path.of("third-person-plus.png"));
                    Files.writeString(Path.of("third-person-plus.ok"),
                        "PASS: immediate third-person enable/first-person disable from every perspective, "
                            + "camera height/distance/front/back/FOV, first-person isolation, collision, "
                            + "trailing/cap/teleport/perspective reset, CameraTweaks/Freecam/Zoom priority, disable restore.\n");
                } catch (Exception failure) { throw new RuntimeException(failure); }
            });
        }
        if (frame == 150) mc.stop();
    }

    private void runAssertions() throws Exception {
        Camera camera = mc.gameRenderer.mainCamera();
        Method align = Camera.class.getDeclaredMethod("alignWithEntity", float.class);
        align.setAccessible(true);
        Method calculateFov = Camera.class.getDeclaredMethod("calculateFov", float.class);
        calculateFov.setAccessible(true);
        Method setPosition = Camera.class.getDeclaredMethod("setPosition", Vec3.class);
        setPosition.setAccessible(true);
        ThirdPersonPlus module = Modules.get().get(ThirdPersonPlus.class);
        require(module != null && module.title.equals("3rd Person+"), "module registration/title");
        for (CameraType initial : CameraType.values()) {
            mc.options.setCameraType(initial);
            module.toggle();
            require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK,
                "enable immediately switches to rear third person from " + initial);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            module.toggle();
            require(mc.options.getCameraType() == CameraType.FIRST_PERSON,
                "disable immediately switches to first person, regardless of initial " + initial);
        }
        mc.player.setYRot(0);
        mc.player.setXRot(0);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        align.invoke(camera, 1f);
        Vec3 eye = camera.position();
        float nativeFov = (float) calculateFov.invoke(camera, 1f);
        module.toggle();
        module.motionCamera.set(false);
        module.clip.set(true);
        module.height.set(2.0);
        module.distance.set(6.0);
        module.fov.set(100);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        align.invoke(camera, 1f);
        near(camera.position().distanceTo(eye), 0, "first-person position isolation");
        near((float) calculateFov.invoke(camera, 1f), nativeFov, "first-person FOV isolation");
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        align.invoke(camera, 1f);
        near(camera.position().y - eye.y, 2, "height");
        near(camera.position().z - eye.z, -6, "back distance");
        near((float) calculateFov.invoke(camera, 1f) / nativeFov, 100.0 / mc.options.fov().get(), "custom FOV");
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        align.invoke(camera, 1f);
        near(camera.position().z - eye.z, 6, "front distance");

        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        CameraTweaks tweaks = Modules.get().get(CameraTweaks.class);
        tweaks.toggle();
        tweaks.distance = 15;
        align.invoke(camera, 1f);
        near(camera.position().z - eye.z, -6, "distance priority");
        module.clip.set(false);
        align.invoke(camera, 1f);
        require(Math.abs(camera.position().z - eye.z) < 4, "native collision overrides CameraTweaks clip: " + camera.position() + " eye=" + eye);
        module.distance.set(0.0);
        module.height.set(-4.0);
        align.invoke(camera, 1f);
        require(camera.position().y >= 100, "height collision with floor");
        module.distance.set(6.0);
        module.height.set(2.0);
        tweaks.toggle();
        module.clip.set(true);

        Freecam freecam = Modules.get().get(Freecam.class);
        freecam.toggle();
        require(!module.thirdPerson(), "Freecam priority");
        align.invoke(camera, 1f);
        near((float) calculateFov.invoke(camera, 1f), nativeFov, "Freecam FOV");
        freecam.toggle();
        Zoom zoom = Modules.get().get(Zoom.class);
        zoom.toggle();
        float zoomFov = (float) calculateFov.invoke(camera, 1f);
        near(zoomFov, nativeFov * 100.0 / mc.options.fov().get() / zoom.getScaling(), "Zoom composition");
        zoom.toggle();

        module.height.set(0.0);
        module.motionCamera.set(true);
        setPosition.invoke(camera, eye);
        module.updateAnchor(camera, mc.player);
        Field clock = ThirdPersonPlus.class.getDeclaredField("lastNanos");
        clock.setAccessible(true);
        clock.setLong(module, System.nanoTime() - 16_000_000);
        setPosition.invoke(camera, eye.add(1, 0, 0));
        Vec3 followed = module.updateAnchor(camera, mc.player);
        require(followed.x > eye.x && followed.x < eye.x + 1, "time-based follow");
        for (int i = 2; i <= 15; i++) {
            clock.setLong(module, System.nanoTime() - 1_000_000);
            Vec3 target = eye.add(i * 2 - 2, 0, 0);
            setPosition.invoke(camera, target);
            followed = module.updateAnchor(camera, mc.player);
            require(followed.distanceTo(target) <= 6.0001, "six-block trail cap");
        }
        Vec3 teleport = eye.add(100, 0, 0);
        setPosition.invoke(camera, teleport);
        near(module.updateAnchor(camera, mc.player).distanceTo(teleport), 0, "teleport reset");
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        setPosition.invoke(camera, eye);
        near(module.updateAnchor(camera, mc.player).distanceTo(eye), 0, "perspective reset");
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        module.firstPerson.set(true);
        align.invoke(camera, 1f);
        clock.setLong(module, System.nanoTime() - 16_000_000);
        mc.player.setYRot(90);
        align.invoke(camera, 1f);
        require(camera.yRot() > 0 && camera.yRot() < 90, "first-person angle easing");
        FreeLook freeLook = Modules.get().get(FreeLook.class);
        freeLook.togglePerspective.set(false);
        freeLook.toggle();
        freeLook.cameraYaw = 45;
        align.invoke(camera, 1f);
        near(camera.yRot(), 45, "FreeLook rotation priority");
        freeLook.toggle();
        module.firstPerson.set(false);
        mc.player.setYRot(0);
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        module.toggle();
        require(mc.options.getCameraType() == CameraType.FIRST_PERSON, "disable restores first-person perspective");
        align.invoke(camera, 1f);
        near(camera.position().distanceTo(eye), 0, "disable restores position");
        module.toggle();
        module.height.set(1.0);
        module.distance.set(6.0);
        require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "re-enable restores rear third person");
    }

    private static void near(double value, double expected, String label) {
        require(Math.abs(value - expected) < 0.002, label + ": " + value + " expected " + expected);
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
