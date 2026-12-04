package motioncheck;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import meteordevelopment.meteorclient.renderer.MotionBlurRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.nio.file.*;
import java.util.*;

/** Test-only timestamp probes. Never shipped in Meteor. */
public final class MotionBlurTiming {
    public static String label;
    public static int pending;
    private static GpuQueryPool frame;
    private static String frameLabel;
    private static long cpuStart;
    private static final Map<String, List<double[]>> samples = new LinkedHashMap<>();

    public static void start() {
        if (label == null) return;
        frameLabel = label;
        frame = RenderSystem.getDevice().createTimestampQueryPool(6);
        cpuStart = System.nanoTime();
        mark(0);
    }
    public static void mark(int index) {
        if (frame != null) RenderSystem.getDevice().createCommandEncoder().writeTimestamp(frame, index);
    }
    public static void end() {
        if (frame == null) return;
        mark(5);
        double cpuMs = (System.nanoTime() - cpuStart) * 1e-6;
        GpuQueryPool pool = frame;
        String key = frameLabel;
        frame = null;
        float period = RenderSystem.getDevice().getDeviceInfo().timestampPeriod();
        pending++;
        RenderSystem.queueFencedTask(() -> {
            try (pool) {
                var values = pool.getValues(0, 6);
                if (Arrays.stream(values).anyMatch(OptionalLong::isEmpty)) return;
                double gpuMs = (values[5].getAsLong() - values[0].getAsLong()) * period * 1e-6;
                double effectsMs = (values[2].getAsLong() - values[1].getAsLong()
                    + values[4].getAsLong() - values[3].getAsLong()) * period * 1e-6;
                samples.computeIfAbsent(key, unused -> new ArrayList<>()).add(new double[]{cpuMs, gpuMs, effectsMs});
            } finally { pending--; }
        });
    }
    public static void save() throws Exception {
        StringBuilder report = new StringBuilder("# Motion Blur in-game timings\n\n");
        report.append("Backend: ").append(RenderSystem.getDevice().getDeviceInfo().backendName())
            .append(". Flat world, 2-chunk render distance, rotating camera and swinging sword, Classic mode, strength 0.65.\n")
            .append("Each mode warms up for 2 seconds and samples for 10 seconds. GPU timestamps and CPU render-method wall time; excludes frame limiting/presentation. Other desktop GPU activity is not isolated.\n\n")
            .append("| Mode | Frames | CPU median ms | GPU median ms | GPU P95 ms | Effect scopes median ms |\n")
            .append("|---|---:|---:|---:|---:|---:|\n");
        for (var entry : samples.entrySet()) {
            var list = entry.getValue();
            if (list.size() < 100) throw new AssertionError("Too few timing samples: " + entry.getKey());
            double[] cpu = list.stream().mapToDouble(x -> x[0]).sorted().toArray();
            double[] gpu = list.stream().mapToDouble(x -> x[1]).sorted().toArray();
            double[] effect = list.stream().mapToDouble(x -> x[2]).sorted().toArray();
            report.append(String.format(Locale.ROOT, "| %s | %d | %.3f | %.3f | %.3f | %.3f |\n",
                entry.getKey(), list.size(), cpu[cpu.length / 2], gpu[gpu.length / 2], gpu[(int)(gpu.length * 0.95)], effect[effect.length / 2]));
        }
        if (samples.size() != 6) throw new AssertionError("Expected all six timing scenarios");
        Files.writeString(Path.of("motion-blur-performance.md"), report);
    }
}
