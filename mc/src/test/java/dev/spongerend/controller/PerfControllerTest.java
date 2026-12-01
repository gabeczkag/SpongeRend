package dev.spongerend.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PerfControllerTest {

    private static final double SLOW_FRAME_MS = 1000.0 / 25.0;  // 25 fps
    private static final double TARGET_FRAME_MS = 1000.0 / 60.0; // 60 fps
    private static final double FAST_FRAME_MS = 1000.0 / 120.0; // 120 fps

    private static PerfController controller(PerfController.Mode mode, int history) {
        PerfController c = new PerfController(history);
        c.apply(mode, 60, 24, 2);
        return c;
    }

    private static void recordFrames(PerfController c, double frameMs, int frames) {
        for (int i = 0; i < frames; i++) {
            c.recordFrame(frameMs);
        }
    }

    @Test
    void fullUsageAlwaysReturnsMaxBudget() {
        PerfController c = controller(PerfController.Mode.FULL_USAGE, 32);
        recordFrames(c, SLOW_FRAME_MS, 64);
        for (int i = 0; i < 50; i++) {
            assertEquals(24, c.tick(), "FULL_USAGE must never throttle");
        }
    }

    @Test
    void fpsModeShrinksBudgetWhenBelowTarget() {
        PerfController c = controller(PerfController.Mode.FPS_MODE, 32);
        recordFrames(c, SLOW_FRAME_MS, 32); // window full at 25 fps

        int previous = c.tick();
        for (int i = 0; i < 20; i++) {
            int budget = c.tick();
            assertTrue(budget <= previous, "budget must not grow at 25 fps: " + budget + " > " + previous);
            previous = budget;
        }
        assertEquals(2, previous, "budget must floor at minBudget");
    }

    @Test
    void fpsModeGrowsBudgetBackWhenAboveTarget() {
        PerfController c = controller(PerfController.Mode.FPS_MODE, 32);
        c.apply(PerfController.Mode.FPS_MODE, 60, 24, 2);
        recordFrames(c, FAST_FRAME_MS, 32); // 120 fps, window full

        // Simulate a previous throttle state by ticking down first.
        recordFrames(c, SLOW_FRAME_MS, 32);
        for (int i = 0; i < 30; i++) {
            c.tick();
        }
        int depressed = c.budget();
        assertTrue(depressed < 24, "sanity: controller is throttled at 25 fps, got " + depressed);

        recordFrames(c, FAST_FRAME_MS, 32);
        int last = 0;
        // Growth is deliberately slow: +1 per second of stable headroom, so
        // recovering from 2 to 24 takes ~22 s of simulated frames.
        for (int i = 0; i < 500; i++) {
            last = c.tick();
        }
        assertEquals(24, last, "budget must recover to maxBudget at 120 fps");
    }

    @Test
    void fpsModeHoldsBudgetWhenNearTarget() {
        PerfController c = controller(PerfController.Mode.FPS_MODE, 32);
        recordFrames(c, TARGET_FRAME_MS, 32); // exactly at target

        int first = c.tick();
        for (int i = 0; i < 10; i++) {
            assertEquals(first, c.tick(), "at-target FPS must hold the budget steady");
        }
    }

    @Test
    void budgetFrozenWhileWindowFills() {
        PerfController c = controller(PerfController.Mode.FPS_MODE, 128);
        recordFrames(c, SLOW_FRAME_MS, 16); // less than half the window
        int initial = c.budget();
        c.tick();
        assertEquals(initial, c.budget(), "no decisions before the window is half full");
    }

    @Test
    void rejectsInvalidFrameTimes() {
        PerfController c = controller(PerfController.Mode.FPS_MODE, 32);
        c.recordFrame(0);
        c.recordFrame(-5);
        c.recordFrame(Double.NaN);
        c.recordFrame(Double.POSITIVE_INFINITY);
        assertEquals(0.0, c.currentFps(), "invalid frame times must be ignored");
    }

    @Test
    void warmupRunsUnthrottledThenResumesAdaptation() {
        PerfController c = controller(PerfController.Mode.FPS_MODE, 32);
        recordFrames(c, SLOW_FRAME_MS, 32); // 25 fps: would throttle hard
        c.warmup(10);
        for (int i = 0; i < 10; i++) {
            assertEquals(24, c.tick(), "warmup must run at max budget");
        }
        assertTrue(c.tick() < 24, "after warmup, low FPS must throttle again");
    }

    @Test
    void configClamping() {
        PerfController c = new PerfController(32);
        c.apply(PerfController.Mode.FPS_MODE, 10, 4, 9); // min > max, target too low
        assertEquals(15, c.targetFps(), "target below 15 clamps to 15");
        c.setMode(PerfController.Mode.FPS_MODE);
        int budget = c.tick();
        assertTrue(budget >= 1 && budget <= 4, "budget must sit within [1, maxBudget], got " + budget);
    }
}
