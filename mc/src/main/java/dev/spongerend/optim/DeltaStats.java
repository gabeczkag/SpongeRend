package dev.spongerend.optim;

/** Cross-version counters for the HUD/benchmarks; no Minecraft imports. */
public final class DeltaStats {
    public static volatile int deltaQueue;
    public static volatile int lightQueue;
    public static volatile long deltaFlushed;
    public static volatile long deltaCoalesced;
    public static volatile long deltaDropped;
    public static volatile long lightFlushed;
    public static volatile long lightCoalesced;
    public static volatile long cacheHits;

    private DeltaStats() {
    }

    public static void reset() {
        deltaQueue = 0;
        lightQueue = 0;
        deltaFlushed = 0;
        deltaCoalesced = 0;
        deltaDropped = 0;
        lightFlushed = 0;
        lightCoalesced = 0;
        cacheHits = 0;
    }
}
