package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import java.util.*;

/**
 * Taps the actual post-animation vertex stream while vanilla prepares ONLY the hand frame.
 * Default VertexConsumer bulk methods funnel through addVertex, including baked quads and glint.
 * No mutable entity/model render state is retained across frames.
 */
public final class HandMotionCapture {
    private static final List<HandMotionCapture> active = new ArrayList<>(2);
    private final boolean itemsOnly;
    private int itemSide;
    private final float[][] bounds = new float[2][4];
    private static final int MAX_VERTICES = 65536;
    private final Matrix4f projection = new Matrix4f();
    private final Map<BaseKey, Integer> ordinals = new HashMap<>();
    private final Set<String> reported = new HashSet<>();
    private Map<Key, Batch> previous = new LinkedHashMap<>(), current = new LinkedHashMap<>();
    private final Map<RenderType, PreparedRenderType.Texture> textures = new IdentityHashMap<>();
    private ItemStack mainItem = ItemStack.EMPTY, offItem = ItemStack.EMPTY;
    private Object selection;
    private int vertexCount;
    private boolean overflow;
    private MeshBuilder mesh;

    public HandMotionCapture() { this(false); }
    public HandMotionCapture(boolean itemsOnly) { this.itemsOnly = itemsOnly; }

    public void itemSide(int side) { itemSide = side; }

    /** Projected bounds of actual visible item geometry, split by first-person display context. */
    public float[] itemBounds(int side) { return bounds[side]; }

    public void begin(Matrix4fc projection, PlayerRenderState player, boolean reset) {
        var state = player.firstPersonHandsAndItems;
        if (state == null) {
            reset();
        } else {
            if (reset || !ItemStack.isSameItemSameComponents(mainItem, state.mainHandItem)
                || !ItemStack.isSameItemSameComponents(offItem, state.offHandItem) || selection != state.handRenderSelection) {
                previous.clear();
            }
            mainItem = state.mainHandItem.copy();
            offItem = state.offHandItem.copy();
            selection = state.handRenderSelection;
        }
        this.projection.set(projection);
        current.clear();
        textures.clear();
        ordinals.clear();
        vertexCount = 0;
        overflow = false;
        for (float[] b : bounds) {
            b[0] = b[1] = Float.POSITIVE_INFINITY;
            b[2] = b[3] = Float.NEGATIVE_INFINITY;
        }
        if (!active.contains(this)) active.add(this);
    }

    public void end() {
        active.remove(this);
    }

    public static VertexConsumer wrap(Object renderer, RenderType type, VertexConsumer delegate) {
        for (HandMotionCapture capture : active) {
            if (!capture.itemsOnly || renderer instanceof net.minecraft.client.renderer.feature.ItemFeatureRenderer
                || renderer instanceof net.minecraft.client.renderer.feature.ModelFeatureRenderer && NightHandRenderer.capturesSpecialModel()) {
                delegate = capture.consumer(renderer, type, delegate);
            }
        }
        return delegate;
    }

    private VertexConsumer consumer(Object renderer, RenderType type, VertexConsumer delegate) {
        if (overflow) return delegate;
        PrimitiveTopology topology = type.primitiveTopology();
        if (topology != PrimitiveTopology.QUADS && topology != PrimitiveTopology.TRIANGLES) {
            report("Unsupported hand topology: " + topology);
            return delegate;
        }
        var texture = textures.computeIfAbsent(type, key -> key.prepare().textures().stream()
            .filter(value -> value.name().equals("Sampler0")).findFirst().orElse(null));
        if (texture == null) {
            report("Hand material without Sampler0: " + renderer.getClass().getSimpleName());
            return delegate;
        }
        BaseKey base = new BaseKey(renderer.getClass(), type);
        Key key = new Key(base, ordinals.merge(base, 1, Integer::sum) - 1);
        Batch batch = new Batch(texture, topology, itemSide);
        current.put(key, batch);
        Matrix4f transform = new Matrix4f(projection).mul(RenderSystem.getModelViewMatrixCopy());
        return new CaptureConsumer(delegate, batch, transform, itemSide);
    }

    /** Replay only captured item geometry into a half-size alpha mask, without rerendering the game. */
    public boolean renderMask(GpuTextureView target, GpuTextureView depth) {
        if (overflow || current.isEmpty()) return false;
        if (mesh == null) mesh = new MeshBuilder(NightPipelines.MASK);
        PreparedRenderType.Texture texture = null;
        mesh.begin();
        for (Batch batch : current.values()) {
            int size = batch.topology == PrimitiveTopology.QUADS ? 4 : 3;
            if (batch.vertices.size() % size != 0) continue;
            if (!batch.texture.equals(texture)) {
                if (texture != null) {
                    mesh.end();
                    drawMask(target, depth, texture);
                    mesh.begin();
                }
                texture = batch.texture;
            }
            for (int i = 0; i < batch.vertices.size(); i++) {
                if (i % size == 0) mesh.ensureCapacity(size, size == 4 ? 6 : 3);
                Vertex v = batch.vertices.get(i);
                int index = mesh.vec2(v.clip.x, v.clip.y).vec2(v.clip.z, v.clip.w)
                    .vec2(0, 0).vec2(0, 0).vec2(v.u, v.v).vec2(v.alpha, batch.side).next();
                if (i % size == size - 1) {
                    if (size == 4) mesh.quad(index - 3, index - 2, index - 1, index);
                    else mesh.triangle(index - 2, index - 1, index);
                }
            }
        }
        mesh.end();
        if (texture != null) drawMask(target, depth, texture);
        return texture != null;
    }

    private void drawMask(GpuTextureView target, GpuTextureView depth, PreparedRenderType.Texture texture) {
        if (mesh.getIndicesCount() > 0) MeshRenderer.begin().attachments(target, depth)
            .pipeline(NightPipelines.MASK).mesh(mesh)
            .sampler("u_Texture", texture.textureView(), texture.sampler()).end();
    }

    public void render(GpuTextureView target, GpuTextureView depth, GpuBufferSlice uniform) {
        if (overflow) {
            previous.clear();
            current.clear();
            return;
        }
        if (mesh == null) mesh = new MeshBuilder(MeteorRenderPipelines.MOTION_VELOCITY);
        PreparedRenderType.Texture texture = null;
        mesh.begin();
        for (var entry : current.entrySet()) {
            Batch batch = entry.getValue(), old = previous.get(entry.getKey());
            int primitiveSize = batch.topology == PrimitiveTopology.QUADS ? 4 : 3;
            if (batch.vertices.size() % primitiveSize != 0) {
                report("Incomplete hand primitive; keeping it sharp");
                continue;
            }
            boolean match = old != null && old.vertices.size() == batch.vertices.size() && old.signature == batch.signature;
            // Most hand quads share an atlas. Coalesce their velocity draw instead of opening
            // one GPU pass per getVertexBuilder call (vanilla calls it once per baked quad).
            if (!batch.texture.equals(texture)) {
                if (texture != null) {
                    mesh.end();
                    draw(target, depth, uniform, texture);
                    mesh.begin();
                }
                texture = batch.texture;
            }
            for (int i = 0; i < batch.vertices.size(); i++) {
                if (i % primitiveSize == 0) mesh.ensureCapacity(primitiveSize, primitiveSize == 4 ? 6 : 3);
                Vertex v = batch.vertices.get(i);
                Vertex p = match ? old.vertices.get(i) : v;
                int index = mesh.vec2(v.clip.x, v.clip.y).vec2(v.clip.z, v.clip.w)
                    .vec2(p.clip.x, p.clip.y).vec2(p.clip.z, p.clip.w)
                    .vec2(v.u, v.v).vec2(v.alpha, 0).next();
                if (i % primitiveSize == primitiveSize - 1) {
                    if (primitiveSize == 4) mesh.quad(index - 3, index - 2, index - 1, index);
                    else mesh.triangle(index - 2, index - 1, index);
                }
            }
        }
        mesh.end();
        if (texture != null) draw(target, depth, uniform, texture);
        Map<Key, Batch> recycled = previous;
        previous = current;
        current = recycled;
        current.clear();
    }

    private void draw(GpuTextureView target, GpuTextureView depth, GpuBufferSlice uniform, PreparedRenderType.Texture texture) {
        if (mesh.getIndicesCount() == 0) return;
        MeshRenderer.begin().attachments(target, depth).pipeline(MeteorRenderPipelines.MOTION_VELOCITY)
            .mesh(mesh).uniform("MotionData", uniform)
            .sampler("u_Texture", texture.textureView(), texture.sampler()).end();
    }

    public void reset() {
        end();
        previous.clear();
        current.clear();
        textures.clear();
        ordinals.clear();
        mainItem = offItem = ItemStack.EMPTY;
        selection = null;
        mesh = null;
    }

    private void report(String reason) {
        if (reported.add(reason)) MeteorClient.LOG.warn("Motion Blur: {}", reason);
    }

    private record BaseKey(Class<?> renderer, RenderType type) {}
    private record Key(BaseKey base, int ordinal) {}

    private static final class Vertex {
        final Vector4f clip;
        float u, v, alpha = 1;
        Vertex(Vector4f clip) { this.clip = clip; }
    }

    private static final class Batch {
        final PreparedRenderType.Texture texture;
        final PrimitiveTopology topology;
        final int side;
        final List<Vertex> vertices = new ArrayList<>();
        long signature = 1;
        Batch(PreparedRenderType.Texture texture, PrimitiveTopology topology, int side) {
            this.texture = texture;
            this.topology = topology;
            this.side = side;
        }
    }

    private final class CaptureConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final Batch batch;
        private final Matrix4f transform;
        private final int side;
        private Vertex vertex;

        CaptureConsumer(VertexConsumer delegate, Batch batch, Matrix4f transform, int side) {
            this.delegate = delegate;
            this.batch = batch;
            this.transform = transform;
            this.side = side;
        }

        @Override
        public void putBakedQuad(PoseStack.Pose pose, BakedQuad quad, QuadInstance instance) {
            batch.signature = 31 * batch.signature + System.identityHashCode(quad);
            VertexConsumer.super.putBakedQuad(pose, quad, instance);
        }

        @Override
        public void putBakedQuadWithGlint(PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, PoseStack.Pose foilPose) {
            batch.signature = 31 * batch.signature + System.identityHashCode(quad);
            VertexConsumer.super.putBakedQuadWithGlint(pose, quad, instance, foilPose);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            if (++vertexCount <= MAX_VERTICES) {
                vertex = new Vertex(transform.transform(new Vector4f(x, y, z, 1)));
                batch.vertices.add(vertex);
                if (itemsOnly && vertex.clip.w > .001f) {
                    float px = vertex.clip.x / vertex.clip.w, py = vertex.clip.y / vertex.clip.w;
                    float[] b = bounds[side];
                    b[0] = Math.min(b[0], px); b[1] = Math.min(b[1], py);
                    b[2] = Math.max(b[2], px); b[3] = Math.max(b[3], py);
                }
            } else {
                vertex = null;
                overflow = true;
                report("Hand geometry exceeded 65536 vertices; keeping this frame sharp");
            }
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            if (vertex != null) {
                vertex.u = u;
                vertex.v = v;
                batch.signature = 31 * (31 * batch.signature + Float.floatToIntBits(u)) + Float.floatToIntBits(v);
            }
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            delegate.setColor(r, g, b, a);
            if (vertex != null) vertex.alpha = a / 255f;
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            delegate.setColor(color);
            if (vertex != null) vertex.alpha = (color >>> 24) / 255f;
            return this;
        }

        @Override public VertexConsumer setUv1(int u, int v) { delegate.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { delegate.setUv2(u, v); return this; }
        @Override public VertexConsumer setUv3(float u, float v) { delegate.setUv3(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { delegate.setNormal(x, y, z); return this; }
        @Override public VertexConsumer setLineWidth(float width) { delegate.setLineWidth(width); return this; }
    }
}
