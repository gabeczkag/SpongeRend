package dev.spongerend.controller;

/**
 * Adaptive FPS controller.
 *
 * <p>Two modes:</p>
 * <ul>
 *   <li>{@link Mode#FULL_USAGE} — spend everything: the meshing budget is
 *       always the configured maximum, chunk sections rebuild as fast as the
 *       engine can, trading power for frames.</li>
 *   <li>{@link Mode#FPS_MODE} — hold a stable target FPS (default 60): frame
 *       times are tracked over a rolling window and the chunk-rebuild budget
 *       is tuned one step at a time. When frames dip below the target the
 *       budget shrinks (sections render more slowly); when there is headroom
 *       it grows back, never above the max and never below the floor.</li>
 * </ul>
 *
 * <p>Pure logic, no Minecraft imports, so it is unit-testable.</p>
 */
public final class PerfController {

    public enum Mode {
        /** Maximum workload: meshing budget is always {@code maxBudget}. */
        FULL_USAGE,
        /** Adaptive: tune the meshing budget to hold the target FPS. */
        FPS_MODE
    }

    /** Ring buffer of recent frame times, milliseconds. */
    private final double[] frameTimes;
    private int frameCursor;
    private int windowCount;
    private double frameSum;
    private long frameCount;

    private Mode mode = Mode.FPS_MODE;

    private int targetFps = 60;
    private int maxBudget = 24;
    private int minBudget = 2;
    private int budget = 12;

    /** Consecutive ticks with headroom before the budget may grow again. */
    private int stableTicks;
    /** Ticks of unthrottled operation after a level change (world load/gen). */
    private int warmupTicks;

    /** Frame times are also kept as a snapshot source for 1% low. */
    private double cachedLow1Fps;
    private long low1FrameStamp = Long.MIN_VALUE;
    private double[] lowScratch = new double[0];

    public PerfController() {
        this(128);
    }

    public PerfController(int frameHistorySize) {
        this.frameTimes = new double[Math.max(16, frameHistorySize)];
    }

    /** Apply user settings from the config file. */
    public void apply(Mode mode, int targetFps, int maxBudget, int minBudget) {
        if (maxBudget < 1) {
            maxBudget = 1;
        }
        if (minBudget < 1) {
            minBudget = 1;
        }
        if (minBudget > maxBudget) {
            minBudget = maxBudget;
        }
        if (targetFps < 15) {
            targetFps = 15;
        }
        this.mode = mode;
        this.targetFps = targetFps;
        this.maxBudget = maxBudget;
        this.minBudget = minBudget;
        clampBudget();
    }

    /** Record one rendered frame. Call from the frame loop. */
    public void recordFrame(double frameTimeMs) {
        if (frameTimeMs <= 0.0 || Double.isNaN(frameTimeMs) || Double.isInfinite(frameTimeMs)) {
            return;
        }
        if (windowCount == frameTimes.length) {
            frameSum -= frameTimes[frameCursor];
        } else {
            windowCount++;
        }
        frameTimes[frameCursor] = frameTimeMs;
        frameSum += frameTimeMs;
        frameCursor = (frameCursor + 1) % frameTimes.length;
        frameCount++;
    }

    /** Average FPS over the rolling window (whole window until it fills). */
    public double currentFps() {
        if (windowCount == 0) {
            return 0.0;
        }
        double avgMs = frameSum / windowCount;
        return avgMs <= 0.0 ? 0.0 : 1000.0 / avgMs;
    }

    /** Approximate 1% low: mean of the worst eighth of the frame window. */
    public double low1Fps() {
        if (windowCount == 0) {
            return 0.0;
        }
        // The HUD asks for this every frame; recompute at most every 20 frames.
        if (low1FrameStamp != Long.MIN_VALUE && frameCount - low1FrameStamp < 20) {
            return cachedLow1Fps;
        }
        low1FrameStamp = frameCount;
        int n = windowCount;
        int capacity = n / 8 + 1;
        if (lowScratch.length < capacity) {
            lowScratch = new double[capacity];
        }
        double[] worst = lowScratch;
        int worstLen = 0;
        for (int i = 0; i < n; i++) {
            double v = frameTimes[i];
            // Keep `worst` sorted ascending, capacity n/8+1.
            if (worstLen < capacity) {
                int j = worstLen++;
                while (j > 0 && worst[j - 1] > v) {
                    worst[j] = worst[j - 1];
                    j--;
                }
                worst[j] = v;
            } else if (v < worst[worstLen - 1]) {
                int j = worstLen - 1;
                while (j > 0 && worst[j - 1] > v) {
                    worst[j] = worst[j - 1];
                    j--;
                }
                worst[j] = v;
            }
        }
        double sum = 0.0;
        for (int i = 0; i < worstLen; i++) {
            sum += worst[i];
        }
        double avgMs = sum / worstLen;
        cachedLow1Fps = avgMs <= 0.0 ? 0.0 : 1000.0 / avgMs;
        return cachedLow1Fps;
    }

    /**
     * Advance the controller one client tick (20 Hz). Returns the number of
     * chunk section rebuilds the renderer may start this tick.
     */
    public int tick() {
        if (mode == Mode.FULL_USAGE || warmupTicks > 0) {
            if (warmupTicks > 0) {
                warmupTicks--;
            }
            budget = maxBudget;
            stableTicks = 0;
            return budget;
        }

        double fps = currentFps();
        // Ignore the first seconds: the window is still filling.
        if (frameCount < frameTimes.length / 2) {
            return budget;
        }

        double error = fps - targetFps;
        if (error < -2.0) {
            // Below target: shrink one step, faster when badly below.
            int step = error < -10.0 ? 3 : 1;
            budget = Math.max(minBudget, budget - step);
            stableTicks = 0;
        } else if (error > 2.0) {
            // Above target with margin: grow back one step per second.
            if (++stableTicks >= 20) {
                stableTicks = 0;
                budget = Math.min(maxBudget, budget + 1);
            }
        } else {
            stableTicks = 0;
        }
        return budget;
    }

    public int budget() {
        return budget;
    }

    public Mode mode() {
        return mode;
    }

    public void setMode(Mode mode) {
        this.mode = mode;
        stableTicks = 0;
        if (mode == Mode.FULL_USAGE) {
            budget = maxBudget;
        }
    }

    public int targetFps() {
        return targetFps;
    }

    /** Unthrottled for the next {@code ticks} client ticks (world load/gen). */
    public void warmup(int ticks) {
        warmupTicks = Math.max(warmupTicks, ticks);
    }

    /**
     * Snapshot of the most recent frame times in chronological order
     * (oldest first, at most {@code maxSamples} of them, ms). Used by the
     * HUD's FPS history graph ("heartbeat" sparkline).
     */
    public double[] recentFrameTimes(int maxSamples) {
        int n = (int) Math.min(Math.min(frameCount, frameTimes.length), Math.max(1, maxSamples));
        double[] out = new double[n];
        recentFrameTimesInto(out, n);
        return out;
    }

    /** Allocation-free variant: fills {@code out}, returns the sample count. */
    public int recentFrameTimesInto(double[] out, int maxSamples) {
        int n = (int) Math.min(Math.min(frameCount, frameTimes.length),
                Math.min(Math.max(1, maxSamples), out.length));
        for (int i = 0; i < n; i++) {
            int idx = (frameCursor - n + i + frameTimes.length) % frameTimes.length;
            out[i] = frameTimes[idx];
        }
        return n;
    }

    private void clampBudget() {
        budget = Math.max(minBudget, Math.min(maxBudget, budget));
    }
}
