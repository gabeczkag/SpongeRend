package dev.spongerend.client;

import java.util.concurrent.atomic.AtomicInteger;

import dev.spongerend.controller.PerfController;
import dev.spongerend.profile.Profiler;

/**
 * Shared state between SpongeRend systems and the render-thread mixins.
 *
 * <p>Task budget model: the HEAD hook in {@code poll} asks
 * {@link #tryAcquireSlot()} — when the per-tick budget is spent, the whole
 * vanilla call is cancelled <em>before</em> the body runs, so no task is ever
 * removed from the queue without being executed (cancelling at RETURN instead
 * would swallow tasks and leave sections uncompiled — the "invisible chunk"
 * bug). Each task that vanilla actually hands out is counted by the RETURN
 * hook via {@link #markGranted()}. Both hooks run inside the queue's monitor,
 * so the sequence is race-free.</p>
 */
public final class RenderThrottle {
    private static final AtomicInteger granted = new AtomicInteger();
    private static volatile int budget = Integer.MAX_VALUE;
    private static volatile int sectionQuota = -1; // -1 = leave vanilla alone
    private static volatile long lastFrameNanos;
    private RenderThrottle() {
    }

    /** Called once per client tick: reset the granted-task counter and load the new budget. */
    public static void beginTick(int newBudget, int newSectionQuota) {
        granted.set(0);
        budget = newBudget;
        sectionQuota = newSectionQuota;
    }

    /**
     * Gate for the HEAD hook: when false, the poll must cancel before running
     * the vanilla body, leaving queued tasks untouched.
     */
    public static boolean tryAcquireSlot() {
        return granted.get() < budget;
    }

    /** Metering hook: vanilla handed out one task; count it against the budget. */
    public static void markGranted() {
        granted.incrementAndGet();
    }

    /** Tasks actually granted this tick (for the debug HUD). */
    public static int grantedLastTick() {
        return granted.get();
    }

    /**
     * Vanilla recompile quota override for {@code SectionTaskDynamicQueue}.
     * Returns -1 to keep vanilla behaviour untouched (FPS_MODE keeps the
     * vanilla quota — starving recompiles is what leaves chunks invisible).
     */
    public static int sectionQuota() {
        return sectionQuota;
    }

    /** Called from the frame loop; records frame time into the controller. */
    public static void onFrameEnd(PerfController controller) {
        long now = System.nanoTime();
        long last = lastFrameNanos;
        lastFrameNanos = now;
        if (last != 0L) {
            double ms = (now - last) / 1_000_000.0;
            controller.recordFrame(ms);
            Profiler.record("frame", (long) (ms * 1_000_000.0));
        }
    }
}
