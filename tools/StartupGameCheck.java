package startupcheck;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.LoadingOverlay;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Isolated test mod; excluded from the shipped client. */
public final class StartupGameCheck {
    public static long started;
    public static boolean reloadSeen, reloadRequested, finished;
    private static final float[] TIMES={.8f,1.9f,3.0f,4.4f,5.05f};
    private static int next;
    private static final AtomicInteger saved=new AtomicInteger();
    private static final StringBuilder frames=new StringBuilder("wallSeconds,animationSeconds,alpha\n");
    private static float animation=-1, maxStep, completionTime=-1;
    private static boolean stalled;
    private static int brandDraws, drawsBeforeReload;
    public static float elapsed() { return started==0 ? 0 : (System.nanoTime()-started)/1e9f; }
    public static void overlay(boolean fadeIn) {
        if (fadeIn) reloadSeen=true;
    }
    public static void completed(boolean fadeIn, long fadeOutStart) {
        if (!fadeIn && fadeOutStart>=0 && completionTime<0) completionTime=animation;
    }
    public static void observe(float seconds, float alpha) {
        if (started==0) started=System.nanoTime();
        if (animation<0 && seconds != 0) throw new AssertionError("First frame skipped: "+seconds);
        if (animation>=0) {
            float step=seconds-animation;
            maxStep=Math.max(maxStep,step);
            if (step<0 || step>.05001f) throw new AssertionError("Skipped animation time: "+step);
        }
        if (seconds<4.8f && alpha<1) throw new AssertionError("Fade truncated the intro at "+seconds);
        animation=seconds;
        brandDraws++;
        frames.append(elapsed()).append(',').append(seconds).append(',').append(alpha).append('\n');
    }
    public static void frame() {
        if(finished) return;
        Minecraft mc=Minecraft.getInstance();
        if(started==0) {
            if(!(mc.gui.overlay() instanceof LoadingOverlay)) return;
            started=System.nanoTime();
        }
        if(next<TIMES.length && animation>=TIMES[next] && mc.gui.overlay() instanceof LoadingOverlay) {
            String name="startup-"+next+++".png";
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(),image -> {
                try { image.writeToFile(Path.of(name)); saved.incrementAndGet(); }
                catch(Exception e) { throw new RuntimeException(e); }
                finally { image.close(); }
            });
        }
        // Reproduce expensive resource work without changing the actual reload lifecycle.
        if (!stalled && animation>=.7f) {
            stalled=true;
            try { Thread.sleep(2200); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); }
        }
        if(mc.gui.overlay()==null && !reloadRequested) {
            if(saved.get()!=TIMES.length) throw new AssertionError("Missing startup frame captures");
            if(mc.gui.screen()==null) throw new AssertionError("Startup did not restore a screen");
            if(animation<5.4f) throw new AssertionError("Overlay removed before intro/fade finished: "+animation);
            if(!stalled) throw new AssertionError("Stall regression was not exercised");
            if(completionTime<0 || completionTime>=4.8f) throw new AssertionError("Fast-completion case not exercised: "+completionTime);
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(),image -> {
                try { image.writeToFile(Path.of("title-screen.png")); }
                catch(Exception e) { throw new RuntimeException(e); }
                finally { image.close(); }
            });
            drawsBeforeReload=brandDraws;
            reloadRequested=true;
            mc.execute(mc::reloadResourcePacks);
        }
        if(reloadRequested && reloadSeen && mc.gui.overlay()==null) {
            if(brandDraws!=drawsBeforeReload) throw new AssertionError("Resource reload replayed branded intro");
            finished=true;
            try {
                Files.writeString(Path.of("startup-frames.csv"),frames);
                Files.writeString(Path.of("startup-check.ok"),
                    "PASS: full intro despite early completion and 2.2s render stall; five GPU captures; screen handoff; resource reload without replay.\n"
                    +"maxFrameStep="+maxStep+", completionAt="+completionTime+", finalAnimation="+animation+"\n");
            } catch(Exception e) { throw new RuntimeException(e); }
            mc.stop();
        }
        if(elapsed()>75) throw new AssertionError("Startup/reload timeout");
    }
}
