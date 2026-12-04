package meteordevelopment.meteorclient.renderer;

import java.util.ArrayList;
import java.util.List;

/** Bounded, shared-joint ribbon geometry. No game or GPU state; exercised by the GPU fixture. */
public final class NightTrailPath {
    public record Joint(NightWispMotion.Point point, long time, double nx, double ny) {}

    public static List<Joint> build(List<NightWispMotion.Sample> source, double aspect) {
        var points = new ArrayList<NightWispMotion.Sample>(source.size());
        for (var sample : source) {
            if (!points.isEmpty()) {
                var last = points.getLast().point;
                if (Math.hypot((sample.point.x - last.x) * aspect, sample.point.y - last.y) < 1e-7) {
                    points.set(points.size() - 1, sample);
                    continue;
                }
            }
            points.add(sample);
        }
        if (points.size() < 2) return List.of();
        // Two corner-cutting passes preserve endpoints, round sharp frame-to-frame turns,
        // and cannot overshoot the sampled path. <= 644 points for a 160-sample trail + head.
        for (int pass = 0; pass < 2; pass++) {
            var smooth = new ArrayList<NightWispMotion.Sample>(points.size() * 2);
            smooth.add(points.getFirst());
            for (int i = 1; i < points.size(); i++) {
                var a = points.get(i - 1); var b = points.get(i);
                smooth.add(mix(a, b, .25));
                smooth.add(mix(a, b, .75));
            }
            smooth.add(points.getLast());
            points = smooth;
        }
        var joints = new ArrayList<Joint>(points.size());
        double previousNx = 0, previousNy = 1;
        for (int i = 0; i < points.size(); i++) {
            var current = points.get(i);
            var before = points.get(Math.max(0, i - 1)).point;
            var after = points.get(Math.min(points.size() - 1, i + 1)).point;
            double ax = (current.point.x - before.x) * aspect, ay = current.point.y - before.y;
            double bx = (after.x - current.point.x) * aspect, by = after.y - current.point.y;
            double al = Math.hypot(ax, ay), bl = Math.hypot(bx, by);
            if (al < 1e-9) { ax = bx; ay = by; al = bl; }
            if (bl < 1e-9) { bx = ax; by = ay; bl = al; }
            double nx = previousNx, ny = previousNy;
            if (al > 1e-9 && bl > 1e-9) {
                double n1x = -ay / al, n1y = ax / al, n2x = -by / bl, n2y = bx / bl;
                nx = n1x + n2x; ny = n1y + n2y;
                double length = Math.hypot(nx, ny);
                if (length < 1e-5) { nx = n1x; ny = n1y; }
                else { nx /= length; ny /= length; }
                // Limit the join extension so a reversal cannot produce luminous spikes.
                double scale = Math.min(1.5, 1 / Math.max(.01, nx * n2x + ny * n2y));
                nx *= scale; ny *= scale;
            }
            previousNx = nx; previousNy = ny;
            joints.add(new Joint(current.point, current.time, nx / aspect, ny));
        }
        return joints;
    }

    private static NightWispMotion.Sample mix(NightWispMotion.Sample a, NightWispMotion.Sample b, double t) {
        return new NightWispMotion.Sample(NightWispMotion.Point.mix(a.point, b.point, t),
            a.time + (long) ((b.time - a.time) * t));
    }
}
