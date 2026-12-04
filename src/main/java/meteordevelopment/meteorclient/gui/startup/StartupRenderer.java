package meteordevelopment.meteorclient.gui.startup;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import meteordevelopment.meteorclient.mixin.GuiGraphicsExtractorAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3x2f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Uses Minecraft's normal GUI pipeline, including its Vulkan backend. */
public final class StartupRenderer implements StartupAnimation.Canvas {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("meteor-client", "textures/startup/brand.png");
    private final GuiGraphicsExtractor graphics;
    private final List<Shape> shapes = new ArrayList<>();

    private StartupRenderer(GuiGraphicsExtractor graphics) { this.graphics = graphics; }

    public static void registerTextures(TextureManager textures) {
        textures.registerProvider(ATLAS, new TextureProvider2d() {
            @Override
            public TextureContents prepareState(ResourceManager resources, Identifier id) throws IOException {
                // Resource packs and fonts have not finished loading at the first frame.
                try (var in = StartupRenderer.class.getResourceAsStream("/assets/meteor-client/" + id.getPath())) {
                    if (in == null) throw new IOException("Missing startup brand atlas");
                    return new TextureContents(NativeImage.read(in), new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0));
                }
            }
        });
    }

    public static void draw(GuiGraphicsExtractor graphics, float seconds, float progress, float alpha) {
        float scale = Math.min(graphics.guiWidth()/900f, graphics.guiHeight()/600f);
        if (scale <= 0) return;
        StartupRenderer canvas = new StartupRenderer(graphics);
        graphics.nextStratum();
        graphics.pose().pushMatrix().scale(scale);
        try {
            StartupAnimation.draw(canvas, graphics.guiWidth()/scale, graphics.guiHeight()/scale, seconds, progress, alpha);
            canvas.flush();
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @Override
    public void polygon(float[] xy, int argb) {
        if (argb >>> 24 != 0) shapes.add(new Shape(xy, argb));
    }

    @Override
    public void image(int u, int v, int sw, int sh, float x, float y, float w, float h, int argb) {
        if (argb >>> 24 == 0) return;
        flush();
        graphics.pose().pushMatrix().translate(x, y).scale(w/sw, h/sh);
        graphics.blit(GuiPipeline.TEXTURED, ATLAS, 0, 0, u, v, sw, sh, sw, sh, 1024, 512, argb);
        graphics.pose().popMatrix();
    }

    private void flush() {
        if (shapes.isEmpty()) return;
        var state = ((GuiGraphicsExtractorAccessor)graphics).getGuiRenderState();
        state.addGuiElement(new Mesh(List.copyOf(shapes), new Matrix3x2f(graphics.pose()),
            new ScreenRectangle(0, 0, graphics.guiWidth(), graphics.guiHeight())));
        shapes.clear();
    }

    private record Shape(float[] xy, int color) {}

    private record Mesh(List<Shape> shapes, Matrix3x2f pose, ScreenRectangle bounds) implements GuiElementRenderState {
        @Override public GuiPipeline pipeline() { return GuiPipeline.DEFAULT; }
        @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        @Override public ScreenRectangle scissorArea() { return null; }
        @Override public void buildVertices(VertexConsumer vertices) {
            for (Shape shape : shapes) {
                float[] p = shape.xy;
                float area = 0;
                for (int i=0; i<p.length; i+=2) {
                    int next = (i+2)%p.length;
                    area += p[i]*p[next+1]-p[next]*p[i+1];
                }
                // GUI pipelines use quads: duplicate each fan triangle's final vertex.
                // Match vanilla GUI winding regardless of how the path was constructed.
                for (int i=2; i<p.length-2; i+=2) {
                    vertex(vertices,p,0,shape.color);
                    int second = area > 0 ? i+2 : i;
                    int third = area > 0 ? i : i+2;
                    vertex(vertices,p,second,shape.color);
                    vertex(vertices,p,third,shape.color);
                    vertex(vertices,p,third,shape.color);
                }
            }
        }
        private void vertex(VertexConsumer out, float[] p, int index, int color) {
            out.addVertexWith2DPose(pose,p[index],p[index+1]).setColor(color);
        }
    }
}
