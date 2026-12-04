/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.render;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.mixininterface.ICamera;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.world.HighwayBuilder;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Time-based trailing and optional first-person smoothing adapted from NeoRaven CameraModule.
 * See META-INF/licenses/NeoRaven-ThirdPersonPlus.md for source and license.
 */
public class ThirdPersonPlus extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgMotion = settings.createGroup("Motion Camera");

    public final Setting<Double> height = sgGeneral.add(new DoubleSetting.Builder()
        .name("height").description("Vertical offset from the player's eye height, in blocks.")
        .defaultValue(0).range(-4, 4).sliderRange(-4, 4).build());
    public final Setting<Double> distance = sgGeneral.add(new DoubleSetting.Builder()
        .name("distance").description("Third-person camera distance in blocks.")
        .defaultValue(4).range(0, 32).sliderRange(0, 16).build());
    public final Setting<Boolean> customFov = sgGeneral.add(new BoolSetting.Builder()
        .name("custom-fov").description("Use a separate third-person field of view.")
        .defaultValue(true).build());
    public final Setting<Integer> fov = sgGeneral.add(new IntSetting.Builder()
        .name("fov").description("Base third-person field of view. Zoom and vanilla FOV effects still apply.")
        .defaultValue(70).range(30, 150).sliderRange(30, 150).visible(customFov::get).build());
    public final Setting<Boolean> clip = sgGeneral.add(new BoolSetting.Builder()
        .name("clip").description("Allow the camera to pass through blocks.")
        .defaultValue(false).build());
    public final Setting<Boolean> motionCamera = sgMotion.add(new BoolSetting.Builder()
        .name("motion-camera").description("Smoothly trail behind movement using NeoRaven's action camera.")
        .defaultValue(true).onChanged(value -> reset()).build());
    public final Setting<Double> smoothing = sgMotion.add(new DoubleSetting.Builder()
        .name("smoothing").description("Follow delay: 95% corresponds to a 380 ms time constant.")
        .defaultValue(95).range(0, 100).sliderRange(0, 100).visible(motionCamera::get).build());
    public final Setting<Boolean> firstPerson = sgMotion.add(new BoolSetting.Builder()
        .name("first-person").description("Also smooth the first-person camera's look direction.")
        .defaultValue(false).visible(motionCamera::get).onChanged(value -> reset()).build());
    public final Setting<Boolean> smoothPitch = sgMotion.add(new BoolSetting.Builder()
        .name("smooth-pitch").description("Smooth vertical looking in first person as well as horizontal looking.")
        .defaultValue(true).visible(() -> motionCamera.get() && firstPerson.get()).build());

    private Entity lastEntity;
    private Level lastLevel;
    private CameraType lastPerspective;
    private Vec3 lastAnchor;
    private Vec3 trail;
    private long lastNanos;
    private float yaw;
    private float pitch;

    public ThirdPersonPlus() {
        super(Categories.Render, "3rd-person+", "Adjust third-person height, distance and FOV with a smooth motion camera.", "third-person", "thirdperson");
    }

    @Override
    public void onActivate() {
        reset();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    @Override
    public void onDeactivate() {
        reset();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        reset();
    }

    private void reset() {
        lastEntity = null;
        lastLevel = null;
        lastPerspective = null;
        lastAnchor = null;
        trail = null;
        lastNanos = 0;
    }

    public boolean ownsCamera() {
        return isActive() && mc.level != null && mc.getCameraEntity() != null
            && !Modules.get().isActive(Freecam.class) && !Modules.get().isActive(HighwayBuilder.class);
    }

    public boolean thirdPerson() {
        return ownsCamera() && !mc.options.getCameraType().isFirstPerson();
    }

    public int baseFov(int original) {
        return thirdPerson() && customFov.get() ? fov.get() : original;
    }

    // Called once per camera update, after the native eye anchor (including minecart interpolation)
    // has been established and before mirroring and the native third-person collision sweep.
    public Vec3 updateAnchor(Camera camera, Entity entity) {
        if (!ownsCamera()) {
            reset();
            return camera.position();
        }

        Vec3 anchor = camera.position();
        CameraType perspective = mc.options.getCameraType();
        long now = System.nanoTime();
        double elapsed = (now - lastNanos) / 1_000_000.0;
        boolean snap = lastNanos == 0 || lastEntity != entity || lastLevel != mc.level
            || lastPerspective != perspective || elapsed > 250 || mc.isPaused()
            || lastAnchor == null || anchor.distanceToSqr(lastAnchor) > 64;
        double rate = smoothing.get() <= 0 ? 1
            : 1 - Math.exp(-Math.min(100, elapsed) / (Math.max(1, smoothing.get()) * 4));
        if (snap) {
            trail = anchor;
            yaw = camera.yRot();
            pitch = camera.xRot();
        }
        lastNanos = now;
        lastEntity = entity;
        lastLevel = mc.level;
        lastPerspective = perspective;
        lastAnchor = anchor;

        if (perspective.isFirstPerson()) {
            trail = anchor;
            if (motionCamera.get() && firstPerson.get() && !Modules.get().isActive(FreeLook.class)) {
                yaw += Mth.wrapDegrees(camera.yRot() - yaw) * (float) rate;
                pitch = smoothPitch.get() ? pitch + (camera.xRot() - pitch) * (float) rate : camera.xRot();
                ((ICamera) camera).meteor$setRot(yaw, pitch);
            } else {
                yaw = camera.yRot();
                pitch = camera.xRot();
            }
            return anchor;
        }

        trail = motionCamera.get() ? trail.add(anchor.subtract(trail).scale(rate)) : anchor;
        Vec3 offset = trail.subtract(anchor);
        if (offset.lengthSqr() > 36) offset = offset.normalize().scale(6);
        // Keep the state bounded too, so high-speed travel cannot create a long recovery tail.
        trail = anchor.add(offset);
        Vec3 desired = trail.add(0, height.get(), 0);
        return clip.get() ? desired : collide(anchor, desired, entity);
    }

    private Vec3 collide(Vec3 start, Vec3 end, Entity entity) {
        Vec3 movement = end.subtract(start);
        double length = movement.length();
        if (length < 1.0e-6) return end;
        double allowed = 1;
        // Match the native camera's small cube sweep; test the height/trailing leg before zoom.
        for (int i = 0; i < 8; i++) {
            Vec3 corner = new Vec3(((i & 1) * 2 - 1) * 0.1,
                (((i >> 1) & 1) * 2 - 1) * 0.1, (((i >> 2) & 1) * 2 - 1) * 0.1);
            Vec3 from = start.add(corner);
            var hit = entity.level().clip(new ClipContext(from, end.add(corner),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
            if (hit.getType() != HitResult.Type.MISS) {
                allowed = Math.min(allowed, Math.max(0, (from.distanceTo(hit.getLocation()) - 0.05) / length));
            }
        }
        return start.add(movement.scale(allowed));
    }
}
