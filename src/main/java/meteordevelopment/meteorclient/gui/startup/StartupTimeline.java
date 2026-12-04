package meteordevelopment.meteorclient.gui.startup;

/**
 * Presentation time, independent of resource-load time. A stalled render
 * thread must not consume seconds of animation that were never displayed.
 */
public final class StartupTimeline {
    public static final double INTRO_SECONDS = 4.8;
    private static final double MAX_FRAME_SECONDS = .05;
    private static final double FADE_SECONDS = .6;

    private boolean started;
    private long previousFrame;
    private double seconds;
    private double fadeStarted = -1;

    public float frame(long now, boolean loadFinished) {
        if (started) {
            double elapsed = Math.max(0, (now - previousFrame) / 1_000_000_000.0);
            seconds += Math.min(elapsed, MAX_FRAME_SECONDS);
        } else {
            started = true;
        }
        previousFrame = now;
        if (loadFinished && seconds >= INTRO_SECONDS && fadeStarted < 0) fadeStarted = seconds;
        return (float) seconds;
    }

    /**
     * Vanilla's fade protocol: below 1 keeps the overlay opaque, 1..2 reveals
     * the initialized screen underneath, and 2 lets update remove the overlay.
     * Calling this does not advance time; update and extraction may both query it.
     */
    public float fadeOut() {
        if (fadeStarted < 0) return 0;
        return 1 + (float) Math.min(1, (seconds - fadeStarted) / FADE_SECONDS);
    }
}
