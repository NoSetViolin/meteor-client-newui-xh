import meteordevelopment.meteorclient.gui.startup.StartupTimeline;

/** Regression cases for skipped intro seconds; no Minecraft runtime required. */
public final class StartupTimelineCheck {
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        // Load already finished before the first frame: still begin at the opening.
        StartupTimeline fast = new StartupTimeline();
        long now = 8_000_000_000L;
        require(fast.frame(now, true) == 0, "Fast completion skipped the first frame");
        for (int i=0; i<120; i++) fast.frame(now += 16_666_667L, true);
        require(fast.fadeOut() == 0, "Fast completion truncated the outline");
        float before = fast.frame(now, true);
        float after = fast.frame(now += 3_000_000_000L, true);
        require(after-before <= .05001f, "Render stall consumed unseen animation");
        require(fast.fadeOut() == 0, "Render stall started an early fade");
        float seconds = after;
        while (seconds < 4.75f) seconds = fast.frame(now += 16_666_667L, true);
        require(fast.fadeOut() == 0, "Wordmark did not finish before fade");
        while (fast.fadeOut() < 1) fast.frame(now += 16_666_667L, true);
        float fade = fast.fadeOut();
        for (int i=0; i<100; i++) require(fast.fadeOut() == fade, "Fade queries advanced time");
        fast.frame(now += 5_000_000_000L, true);
        require(fast.fadeOut() < 1.1f, "Stall skipped the entire exit fade");
        for (int i=0; i<40; i++) fast.frame(now += 16_666_667L, true);
        require(fast.fadeOut() == 2, "Completed overlay never exits");

        // A slow reload must remain visible after the intro, then exit promptly.
        StartupTimeline slow = new StartupTimeline();
        now = 0;
        slow.frame(now, false);
        for (int i=0; i<800; i++) slow.frame(now += 16_666_667L, false);
        require(slow.fadeOut() == 0, "Slow load was hidden before completion");
        slow.frame(now += 16_666_667L, true);
        require(slow.fadeOut() == 1, "Slow load repeated the intro on completion");
        for (int i=0; i<40; i++) slow.frame(now += 16_666_667L, true);
        require(slow.fadeOut() == 2, "Slow-load overlay never exits");

        // Ordinary rendering retains real-time playback at 30, 60 and 144 FPS.
        for (int fps : new int[]{30,60,144}) {
            StartupTimeline normal = new StartupTimeline();
            normal.frame(0, false);
            float end = 0;
            for (int frame=1; frame<=fps*4; frame++) end=normal.frame(Math.round(frame*1e9/fps), false);
            require(Math.abs(end-4) < .0001, "Frame-rate dependent animation at " + fps);
        }
        System.out.println("PASS: fast/slow loads, 3s and 5s stalls, complete intro/fade, idempotent queries, 30/60/144 FPS.");
    }
}
