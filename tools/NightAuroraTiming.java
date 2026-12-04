package nightcheck;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import java.nio.file.*;
import java.util.*;

/** Test-only whole-game-render timestamps; no instrumentation ships in Meteor. */
public final class NightAuroraTiming {
    public static String label;
    public static int pending;
    private static GpuQueryPool query;
    private static String key;
    private static long began, previousFrame;
    private static double interval;
    private static final Map<String,List<double[]>> samples=new LinkedHashMap<>();
    public static void start() {
        long now=System.nanoTime();
        interval=previousFrame==0?0:(now-previousFrame)*1e-6;
        previousFrame=now;
        if(label==null)return;
        query=RenderSystem.getDevice().createTimestampQueryPool(2);
        key=label;began=now;
        RenderSystem.getDevice().createCommandEncoder().writeTimestamp(query,0);
    }
    public static void end() {
        if(query==null)return;
        RenderSystem.getDevice().createCommandEncoder().writeTimestamp(query,1);
        var pool=query;var name=key;double cpu=(System.nanoTime()-began)*1e-6,frame=interval;
        query=null;
        float period=RenderSystem.getDevice().getDeviceInfo().timestampPeriod();
        pending++;
        RenderSystem.queueFencedTask(()->{
            try(pool) {
                var values=pool.getValues(0,2);
                if(values[0].isPresent()&&values[1].isPresent())
                    samples.computeIfAbsent(name,k->new ArrayList<>()).add(new double[]{
                        cpu,(values[1].getAsLong()-values[0].getAsLong())*period*1e-6,frame});
            }finally{pending--;}
        });
    }
    public static void save() throws Exception {
        StringBuilder out=new StringBuilder("# NightMode Aurora Vulkan world timing\n\n");
        out.append("Device: ").append(RenderSystem.getDevice().getDeviceInfo()).append("\n\n");
        out.append("Fixed test scene, 12-chunk view distance, diamond sword. Default Aurora, white fog, glow and wisps. ")
            .append("MotionBlur disabled. Each case warms up for 3 seconds and samples for 60 seconds. ")
            .append("GPU timestamps enclose GameRenderer.render; CPU render wall time excludes presentation. ")
            .append("Frame intervals include frame limiting and desktop scheduling; other desktop GPU activity is not isolated.\n\n");
        out.append("| Case | Frames | CPU render median ms | GPU median ms | GPU P95 ms | Frame interval median ms | Frame P95 ms |\n")
            .append("|---|---:|---:|---:|---:|---:|---:|\n");
        Map<String,Double> medians=new LinkedHashMap<>();
        for(var entry:samples.entrySet()){
            var list=entry.getValue();if(list.size()<100)throw new AssertionError("Insufficient samples");
            double[] cpu=list.stream().mapToDouble(x->x[0]).sorted().toArray();
            double[] gpu=list.stream().mapToDouble(x->x[1]).sorted().toArray();
            double[] frame=list.stream().mapToDouble(x->x[2]).sorted().toArray();
            medians.put(entry.getKey(),gpu[gpu.length/2]);
            out.append(String.format(Locale.ROOT,"| %s | %d | %.3f | %.3f | %.3f | %.3f | %.3f |\n",
                entry.getKey(),list.size(),cpu[cpu.length/2],gpu[gpu.length/2],gpu[(int)(gpu.length*.95)],
                frame[frame.length/2],frame[(int)(frame.length*.95)]));
        }
        if(medians.size()!=4)throw new AssertionError("Expected four timing cases");
        out.append(String.format(Locale.ROOT,"\nWhole-render GPU median delta: 1080p **%.3f ms**, 1440p **%.3f ms**.\n",
            medians.get("1080p on")-medians.get("1080p off"),medians.get("1440p on")-medians.get("1440p off")));
        Files.writeString(Path.of("night-aurora-performance.md"),out);
    }
}
