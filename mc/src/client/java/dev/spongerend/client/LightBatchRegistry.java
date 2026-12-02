package dev.spongerend.client;

//? if >=26.2 {

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.lighting.LightEngine;

import dev.spongerend.config.Config;
import dev.spongerend.optim.DeltaStats;
import dev.spongerend.optim.LightBatch;
import dev.spongerend.profile.Profiler;

/**
 * Owns one {@link LightBatch} per light engine (block and sky). The mixin
 * intercepts {@code LightEngine.checkBlock}; local edits pass straight
 * through, distant checks wait for the next batch (30 ticks by default).
 *
 * <p>Client-thread only. The mixin first rejects every non-client thread
 * (the integrated server has its own LightEngine instances), so no lock is
 * needed on the hot checkBlock path.</p>
 */
public final class LightBatchRegistry {
    private static final long[] OUT = new long[4096];
    private static final Map<LightEngine<?, ?>, LightBatch> BATCHES = new IdentityHashMap<>();

    private static LightEngine<?, ?> replayEngine;
    private static int maxSize = 8192;
    private static int maxAge = 90;
    private static int nearRadius = 4;

    private LightBatchRegistry() {
    }

    public static void applyConfig(Config cfg) {
        maxSize = Math.max(64, cfg.lightQueueCap);
        maxAge = Math.max(1, cfg.lightMaxAgeTicks);
        nearRadius = Math.max(0, cfg.lightNearRadius);
        for (LightBatch batch : BATCHES.values()) {
            batch.configure(maxSize, maxAge, nearRadius);
        }
    }

    /** Called from the LightEngine.checkBlock mixin. */
    public static boolean shouldDefer(LightEngine<?, ?> engine, BlockPos pos) {
        Config cfg = SpongeRendClient.CONFIG;
        if (cfg == null || !cfg.lightBatching || replayEngine == engine
                || DeltaController.isWarmup() || !DeltaController.isRenderComplete()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        // The integrated server has its own LightEngine instances. Those must
        // never enter this client-only queue: flushing them from the render
        // thread corrupts ThreadedLevelLightEngine's worker queues.
        if (mc == null || !mc.isSameThread()) {
            return false;
        }
        if (!DeltaController.hasCamera()) {
            return false;
        }
        LightBatch batch = BATCHES.computeIfAbsent(engine, ignored -> {
            LightBatch created = new LightBatch();
            created.configure(maxSize, maxAge, nearRadius);
            return created;
        });
        int camX = DeltaController.cameraBlockX();
        int camY = DeltaController.cameraBlockY();
        int camZ = DeltaController.cameraBlockZ();
        long key = LightBatch.packPos(pos.getX(), pos.getY(), pos.getZ());
        boolean queued = batch.enqueue(key, DeltaController.currentTick(), camX, camY, camZ);
        DeltaStats.lightQueue = size();
        return queued;
    }

    public static void tick(Minecraft mc, long tick, int camX, int camY, int camZ) {
        Config cfg = SpongeRendClient.CONFIG;
        if (cfg == null) {
            return;
        }
        if (!cfg.lightBatching) {
            if (size() > 0) {
                flushAll(mc);
            }
            return;
        }
        int queued = size();
        int interval = Math.max(1, cfg.lightIntervalTicks);
        if (queued > Math.max(64, cfg.lightQueueCap / 2)) {
            interval = 1; // backlog: do not wait another 30 ticks
        }
        if (tick % interval != 0) {
            return;
        }
        int budget = Math.max(1, Math.min(cfg.lightBudget, OUT.length));
        if (queued > Math.max(64, cfg.lightQueueCap / 2)) {
            budget = Math.min(OUT.length, Math.max(budget, 2048));
        }
        long prof = Profiler.begin();
        for (Map.Entry<LightEngine<?, ?>, LightBatch> entry : BATCHES.entrySet()) {
            LightBatch batch = entry.getValue();
            if (batch.size() == 0) {
                continue;
            }
            int n = batch.select(tick, camX, camY, camZ, budget, OUT);
            if (n == 0) {
                continue;
            }
            replayEngine = entry.getKey();
            try {
                for (int i = 0; i < n; i++) {
                    long key = OUT[i];
                    entry.getKey().checkBlock(new BlockPos(
                            LightBatch.positionX(key),
                            LightBatch.positionY(key),
                            LightBatch.positionZ(key)));
                }
            } finally {
                replayEngine = null;
            }
            DeltaStats.lightQueue = size();
        }
        Profiler.end("light.flush", prof);
    }

    public static void flushAll(Minecraft mc) {
        for (Map.Entry<LightEngine<?, ?>, LightBatch> entry : BATCHES.entrySet()) {
            LightBatch batch = entry.getValue();
            replayEngine = entry.getKey();
            try {
                while (batch.size() > 0) {
                    int n = batch.drain(OUT);
                    if (n == 0) {
                        break;
                    }
                    for (int i = 0; i < n; i++) {
                        long key = OUT[i];
                        entry.getKey().checkBlock(new BlockPos(
                                LightBatch.positionX(key),
                                LightBatch.positionY(key),
                                LightBatch.positionZ(key)));
                    }
                }
            } finally {
                replayEngine = null;
            }
        }
        DeltaStats.lightQueue = 0;
    }

    public static void clear() {
        BATCHES.clear();
        replayEngine = null;
        DeltaStats.lightQueue = 0;
    }

    public static int size() {
        int total = 0;
        for (LightBatch batch : BATCHES.values()) {
            total += batch.size();
        }
        return total;
    }
}
//?}
