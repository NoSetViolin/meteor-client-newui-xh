package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.MixinPlugin;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.MotionBlur;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jspecify.annotations.NonNull;

import java.nio.ByteBuffer;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Classic temporal trails or per-pixel velocity blur. Both histories exclude GUI pixels. */
public final class MotionBlurRenderer implements AutoCloseable {
    // JOML's no-arg Vector4f constructor sets w=1; an offscreen hand must clear alpha to zero.
    private static final Vector4f CLEAR = new Vector4f(0, 0, 0, 0);
    private final Data data = new Data();
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f previousView = new Matrix4f();
    private final HandMotionCapture handCapture = new HandMotionCapture();
    private GpuTextureView scene, handColor, velocity, velocityDepth, tiles;
    private GpuTextureView worldHistory, worldNext, handHistory, handNext;
    private boolean worldHistoryValid, handHistoryValid, handDrawn;
    private MotionBlur.Mode mode;
    private ItemStack mainItem = ItemStack.EMPTY, offItem = ItemStack.EMPTY;
    private Object handSelection;
    private FixedUniformStorage<Data> uniforms;
    private GpuBufferSlice frameUniform;
    private ClientLevel level;
    private Object cameraType, cameraEntity;
    private Vec3 previousPosition = Vec3.ZERO;
    private long previousTime;
    private float previousFov;
    private boolean ready, handsThisFrame, renderingHand;

    private static MotionBlur settings() {
        Modules modules = Modules.get();
        return modules == null ? null : modules.get(MotionBlur.class);
    }

    private static boolean enabled() {
        MotionBlur settings = settings();
        return settings != null && settings.isActive() && settings.strength.get() > 0
            && !(MixinPlugin.isIrisPresent && RenderUtils.isShaderPackInUse());
    }

    public boolean needsWorldDepth() {
        return enabled() && settings().mode.get() == MotionBlur.Mode.Velocity;
    }

    /** Called even on frames without a world, so disconnects and disabling release resources. */
    public void beginFrame() {
        ready = false;
        handsThisFrame = false;
        if (!enabled() || mc.level == null || mc.isPaused()) close();
    }

    public void renderWorld(Matrix4fc projection, CameraRenderState camera) {
        if (!enabled() || mc.level == null || mc.isPaused()) return;
        var target = mc.gameRenderer.mainRenderTarget();
        var color = target.getColorTextureView();
        if (color == null || color.getWidth(0) <= 0 || color.getHeight(0) <= 0) return;
        MotionBlur settings = settings();
        if (level != mc.level || mode != settings.mode.get()) {
            close();
            level = mc.level;
        }
        ensureBuffers(color);
        mode = settings.mode.get();
        long now = System.nanoTime();
        double elapsed = (now - previousTime) * 1e-9;
        var type = mc.options.getCameraType();
        var entity = mc.getCameraEntity();
        float fov = camera.projectionMatrix.m11();
        boolean continuous = previousTime != 0 && elapsed > 0 && elapsed < 0.1
            && cameraType == type && cameraEntity == entity
            && previousPosition.distanceToSqr(camera.pos) < 64
            && Math.abs(fov - previousFov) < 0.25f
            // Dot product of view forward axes. A cut over 90 degrees gets no history.
            && camera.viewRotationMatrix.m02() * previousView.m02()
                + camera.viewRotationMatrix.m12() * previousView.m12()
                + camera.viewRotationMatrix.m22() * previousView.m22() > 0;
        if (!continuous) {
            handCapture.reset();
            worldHistoryValid = handHistoryValid = false;
        }

        data.inverse.set(projection).mul(camera.viewRotationMatrix).invert();
        data.previous.set(previousViewProjection);
        data.dx = (float) (camera.pos.x - previousPosition.x);
        data.dy = (float) (camera.pos.y - previousPosition.y);
        data.dz = (float) (camera.pos.z - previousPosition.z);
        data.scale = continuous ? (float) (settings.strength.get() / (60 * elapsed)) : 0;
        data.width = color.getWidth(0);
        data.height = color.getHeight(0);
        data.radius = Math.max(1, 32 * data.height / 1080f);
        data.samples = settings.quality.get().samples;
        data.zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1 : 0;
        data.tileSize = (float) Math.ceil(data.radius);
        // A 60ms half-life at full strength. Decay follows real time, not the number of frames.
        data.retention = continuous ? (float) Math.pow(0.5, elapsed / (0.06 * settings.strength.get())) : 0;
        uniforms.clear();
        frameUniform = uniforms.write(data);
        ready = true;
        handsThisFrame = settings.hands.get();
        if (!handsThisFrame) {
            handCapture.reset();
            releaseHandBuffers();
        }

        previousViewProjection.set(projection).mul(camera.viewRotationMatrix);
        previousView.set(camera.viewRotationMatrix);
        previousPosition = camera.pos;
        previousTime = now;
        previousFov = fov;
        cameraType = type;
        cameraEntity = entity;

        Profiler.get().push("meteor_motion_blur_world");
        try {
            if (mode == MotionBlur.Mode.Classic) {
                renderClassicWorld(color);
                return;
            }
            var depth = target.getDepthTextureView();
            if (data.scale == 0 || depth == null) return;
            copy(color, scene);
            MeshRenderer.begin().attachments(color, null)
                .pipeline(MeteorRenderPipelines.MOTION_WORLD).fullscreen()
                .uniform("MotionData", frameUniform)
                .sampler("u_Texture", scene, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                .sampler("u_Depth", depth, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST))
                .end();
        } finally {
            Profiler.get().pop();
        }
    }

    public boolean beginHand(Matrix4fc projection, PlayerRenderState player) {
        if (!ready || !handsThisFrame) return false;
        ensureHandBuffers();
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(handColor.texture(), CLEAR);
        handDrawn = false;
        if (mode == MotionBlur.Mode.Velocity) {
            handCapture.begin(projection, player, data.scale == 0);
        } else {
            var state = player.firstPersonHandsAndItems;
            if (!ItemStack.isSameItemSameComponents(mainItem, state.mainHandItem)
                || !ItemStack.isSameItemSameComponents(offItem, state.offHandItem) || handSelection != state.handRenderSelection) {
                handHistoryValid = false;
                mainItem = state.mainHandItem.copy();
                offItem = state.offHandItem.copy();
                handSelection = state.handRenderSelection;
            }
        }
        renderingHand = true;
        return true;
    }

    /** Redirect just the original "Item in hand" color attachment, preserving its depth. */
    public GpuTextureView handTarget(GpuTextureView original) {
        if (renderingHand) handDrawn = true;
        return renderingHand ? handColor : original;
    }

    public void finishHand(boolean success) {
        if (!renderingHand) return;
        renderingHand = false;
        handCapture.end();
        if (!success || !handDrawn) {
            handCapture.reset();
            handHistoryValid = false;
            return;
        }
        Profiler.get().push("meteor_motion_blur_hands");
        try {
            if (mode == MotionBlur.Mode.Classic) {
                if (!handHistoryValid) {
                    copy(handColor, handHistory);
                    handHistoryValid = true;
                } else {
                    accumulate(handColor, handHistory, handNext);
                    var swap = handHistory; handHistory = handNext; handNext = swap;
                }
                MeshRenderer.begin().attachments(mc.gameRenderer.mainRenderTarget().getColorTextureView(), null)
                    .pipeline(MeteorRenderPipelines.MOTION_COMPOSITE).fullscreen()
                    .sampler("u_Texture", handHistory, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)).end();
                return;
            }
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.clearColorTexture(velocity.texture(), CLEAR);
            encoder.clearDepthTexture(velocityDepth.texture(), 0);
            handCapture.render(velocity, velocityDepth, frameUniform);
            var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            MeshRenderer.begin().attachments(tiles, null).pipeline(MeteorRenderPipelines.MOTION_TILES).fullscreen()
                .uniform("MotionData", frameUniform).sampler("u_Texture", velocity, nearest).end();
            MeshRenderer.begin().attachments(mc.gameRenderer.mainRenderTarget().getColorTextureView(), null)
                .pipeline(MeteorRenderPipelines.MOTION_HAND).fullscreen().uniform("MotionData", frameUniform)
                .sampler("u_Texture", handColor, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                .sampler("u_Velocity", velocity, nearest).sampler("u_Tiles", tiles, nearest).end();
        } finally {
            Profiler.get().pop();
        }
    }

    private void renderClassicWorld(GpuTextureView color) {
        if (worldHistory == null) {
            try {
                worldHistory = texture("world history", GpuFormat.RGBA16_FLOAT, color.getWidth(0), color.getHeight(0));
                worldNext = texture("world history next", GpuFormat.RGBA16_FLOAT, color.getWidth(0), color.getHeight(0));
            } catch (RuntimeException e) {
                close();
                throw e;
            }
        }
        if (!worldHistoryValid) {
            copy(color, worldHistory);
            worldHistoryValid = true;
            return;
        }
        accumulate(color, worldHistory, worldNext);
        var swap = worldHistory; worldHistory = worldNext; worldNext = swap;
        copy(worldHistory, color);
    }

    private void accumulate(GpuTextureView current, GpuTextureView history, GpuTextureView destination) {
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        MeshRenderer.begin().attachments(destination, null).pipeline(MeteorRenderPipelines.MOTION_ACCUMULATE).fullscreen()
            .uniform("MotionData", frameUniform).sampler("u_Texture", current, sampler).sampler("u_History", history, sampler).end();
    }

    private void ensureBuffers(GpuTextureView source) {
        if (scene != null && scene.getWidth(0) == source.getWidth(0) && scene.getHeight(0) == source.getHeight(0)
            && scene.texture().getFormat() == source.texture().getFormat()) return;
        close();
        level = mc.level;
        try {
            scene = texture("scene", source.texture().getFormat(), source.getWidth(0), source.getHeight(0));
            uniforms = new FixedUniformStorage<>("Motion Blur", 176, 1);
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    private void ensureHandBuffers() {
        if (handColor != null) return;
        int width = scene.getWidth(0), height = scene.getHeight(0);
        int tileSize = (int) data.tileSize;
        try {
            handColor = texture("hands", scene.texture().getFormat(), width, height);
            if (mode == MotionBlur.Mode.Classic) {
                handHistory = texture("hand history", GpuFormat.RGBA16_FLOAT, width, height);
                handNext = texture("hand history next", GpuFormat.RGBA16_FLOAT, width, height);
                return;
            }
            velocity = texture("velocity", GpuFormat.RGBA16_FLOAT, width, height);
            velocityDepth = texture("velocity depth", GpuFormat.D32_FLOAT, width, height);
            tiles = texture("velocity tiles", GpuFormat.RGBA16_FLOAT,
                (width + tileSize - 1) / tileSize, (height + tileSize - 1) / tileSize);
        } catch (RuntimeException e) {
            releaseHandBuffers();
            throw e;
        }
    }

    private static GpuTextureView texture(String name, GpuFormat format, int width, int height) {
        var texture = RenderSystem.getDevice().createTexture("Motion Blur " + name, 15, format, width, height, 1, 1);
        try {
            return RenderSystem.getDevice().createTextureView(texture);
        } catch (RuntimeException e) {
            texture.close();
            throw e;
        }
    }

    private static void copy(GpuTextureView source, GpuTextureView destination) {
        MeshRenderer.begin().attachments(destination, null).pipeline(MeteorRenderPipelines.NIGHT_MODE_COPY).fullscreen()
            .sampler("u_Texture", source, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)).end();
    }

    private static void release(GpuTextureView view) {
        if (view == null) return;
        var texture = view.texture();
        view.close();
        texture.close();
    }

    private void releaseHandBuffers() {
        release(handColor); handColor = null;
        release(velocity); velocity = null;
        release(velocityDepth); velocityDepth = null;
        release(tiles); tiles = null;
        release(handHistory); handHistory = null;
        release(handNext); handNext = null;
        handHistoryValid = false;
        mainItem = offItem = ItemStack.EMPTY;
        handSelection = null;
    }

    @Override
    public void close() {
        handCapture.reset();
        releaseHandBuffers();
        release(scene); scene = null;
        release(worldHistory); worldHistory = null;
        release(worldNext); worldNext = null;
        worldHistoryValid = false;
        mode = null;
        if (uniforms != null) { uniforms.close(); uniforms = null; }
        frameUniform = null;
        level = null;
        previousTime = 0;
        ready = handsThisFrame = renderingHand = false;
    }

    private static final class Data implements DynamicGpuDataStorage.DynamicGpuData {
        final Matrix4f inverse = new Matrix4f(), previous = new Matrix4f();
        float dx, dy, dz, scale, width, height, radius, samples, zeroToOne, tileSize, retention;

        @Override
        public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putMat4f(inverse).putMat4f(previous)
                .putVec4(dx, dy, dz, scale).putVec4(width, height, radius, samples)
                .putVec4(zeroToOne, tileSize, retention, 0);
        }
    }
}
