package dev.spongerend.controller;

/**
 * Hysteresis for adaptive render distance in FPS_MODE.
 *
 * <p>Below target for 3 s: one chunk down. Above target + margin for 5 s: one
 * chunk up. The user's configured distance is the ceiling; the configured
 * minimum is the floor. FULL_USAGE never calls this.</p>
 */
public final class AdaptiveDistance {
    private static final int BELOW_STEP_TICKS = 60;   // 3 s at 20 Hz
    private static final int ABOVE_STEP_TICKS = 100;  // 5 s
    private static final double BELOW_MARGIN = 8.0;
    private static final double ABOVE_MARGIN = 12.0;

    private int belowTicks;
    private int aboveTicks;

    public int tick(double fps, int targetFps, int current, int min, int max) {
        if (fps <= 0.0 || targetFps <= 0 || max <= min) {
            return current;
        }
        int floor = Math.max(1, min);
        int ceiling = Math.max(floor, max);
        if (fps < targetFps - BELOW_MARGIN) {
            aboveTicks = 0;
            if (++belowTicks >= BELOW_STEP_TICKS && current > floor) {
                belowTicks = 0;
                return current - 1;
            }
        } else if (fps > targetFps + ABOVE_MARGIN) {
            belowTicks = 0;
            if (++aboveTicks >= ABOVE_STEP_TICKS && current < ceiling) {
                aboveTicks = 0;
                return current + 1;
            }
        } else {
            belowTicks = 0;
            aboveTicks = 0;
        }
        return current;
    }

    public void reset() {
        belowTicks = 0;
        aboveTicks = 0;
    }
}
