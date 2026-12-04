import meteordevelopment.meteorclient.gui.startup.StartupAnimation;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Render the exact production choreography without starting Minecraft. */
public class StartupPreview implements StartupAnimation.Canvas {
    private final Graphics2D g;
    private final BufferedImage atlas;
    StartupPreview(Graphics2D g, BufferedImage atlas) { this.g=g; this.atlas=atlas; }
    public void polygon(float[] xy, int color) {
        Path2D.Float path=new Path2D.Float();
        path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
        path.closePath(); g.setColor(new Color(color,true)); g.fill(path);
    }
    public void image(int u,int v,int sw,int sh,float x,float y,float w,float h,int color) {
        if (color>>>24 == 0) return;
        BufferedImage tinted=new BufferedImage(sw,sh,BufferedImage.TYPE_INT_ARGB);
        for(int py=0;py<sh;py++) for(int px=0;px<sw;px++) {
            int p=atlas.getRGB(u+px,v+py);
            int a=(p>>>24)*(color>>>24)/255;
            int r=((p>>16)&255)*((color>>16)&255)/255;
            int b=(p&255)*(color&255)/255;
            int green=((p>>8)&255)*((color>>8)&255)/255;
            tinted.setRGB(px,py,a<<24|r<<16|green<<8|b);
        }
        AffineTransform transform=AffineTransform.getTranslateInstance(x,y);
        transform.scale(w/sw,h/sh);
        g.drawImage(tinted,transform,null);
    }
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args[0]), output=root.resolve("build/startup-preview");
        Files.createDirectories(output);
        BufferedImage atlas=ImageIO.read(root.resolve("src/main/resources/assets/meteor-client/textures/startup/brand.png").toFile());
        // Frames cover the outline, reveal, horizontal and long-load compositions.
        for(int frame=0;frame<220;frame++) {
            float seconds=frame/20f;
            BufferedImage image=new BufferedImage(900,600,BufferedImage.TYPE_INT_RGB);
            Graphics2D g=image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            StartupAnimation.draw(new StartupPreview(g,atlas),900,600,seconds,Math.min(1,seconds/10.5f),1);
            g.dispose();
            ImageIO.write(image,"png",output.resolve(String.format("frame-%03d.png",frame)).toFile());
        }
        System.out.println("Rendered 220 preview frames: "+output);
    }
}
