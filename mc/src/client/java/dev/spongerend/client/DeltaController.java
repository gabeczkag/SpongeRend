package dev.spongerend.client;

//? if >=26.2 {

import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import dev.spongerend.client.mixin.LevelExtractorAccessor;
import net.minecraft.world.phys.Vec3;

import dev.spongerend.SpongeRend;
import dev.spongerend.config.Config;
import dev.spongerend.optim.DeltaQueue;
import dev.spongerend.optim.DeltaStats;
import dev.spongerend.optim.SectionCache;
import dev.spongerend.optim.SectionKey;
import dev.spongerend.profile.Profiler;

/**
 * Delta rendering controller: owns the dirty-section queue and releases it in
 * bounded, nearest-first batches. Vanilla still compiles the sections; this
 * layer only decides when a request reaches vanilla, so a burst of block
 * updates cannot drown the render thread.
 *
 * <p>Every released request goes back through
 * {@link SectionUpdateTracker#setDirty}, exactly like a vanilla block update.
 * The replay guard stops the mixin from re-queueing it.</p>
 */
public final class DeltaController {
    private static final int TELEPORT_SECTIONS = 8;
    private static final int WARMUP_TICKS = 100;

    private static final DeltaQueue QUEUE = new DeltaQueue();
    private static final SectionCache CACHE = new SectionCache();
    private static final long[] OUT_KEYS = new long[512];
    private static final int[] OUT_FLAGS = new int[512];

    private static boolean replaying;
    private static long tick;
    private static int warmup;
    private static Object level;
    private static int lastCamX;
    private static int lastCamY;
    private static int lastCamZ;
    private static boolean hasLastCam;
    private static long deferred;
    private static long flushed;
    private static long teleports;
    private static int camX;
    private static int camY;
    private static int camZ;
    private static int camBlockX;
    private static int camBlockY;
    private static int camBlockZ;
    private static float viewX;
    private static float viewZ;
    private static boolean hasCamera;
    private static boolean renderComplete;

    private DeltaController() {
    }

    public static void applyConfig() {
        Config cfg = SpongeRendClient.CONFIG;
        if (cfg == null) {
            return;
        }
        QUEUE.configure(cfg.deltaQueueCap, cfg.deltaMaxAgeTicks, cfg.deltaCooldownTicks);
        CACHE.configure(cfg.deltaCacheCap, cfg.deltaCooldownTicks);
        LightBatchRegistry.applyConfig(cfg);
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            if (level != null) {
                clearAll();
                level = null;
            }
            return;
        }
        if (level != mc.level) {
            level = mc.level;
            clearAll();
            warmup = WARMUP_TICKS;
            SpongeRend.LOGGER.info("delta: level change, warm-up {} ticks", warmup);
            return;
        }
        if (mc.player == null) {
            return;
        }
        if (warmup > 0) {
            warmup--;
            return;
        }
        if (!mc.levelRenderer.hasRenderedAllSections()) {
            // The delta queue must not compete with the initial render pass.
            warmup = 20;
            return;
        }

        tick++;
        net.minecraft.core.BlockPos cameraPos = mc.player.blockPosition();
        camBlockX = cameraPos.getX();
        camBlockY = cameraPos.getY();
        camBlockZ = cameraPos.getZ();
        camX = cameraPos.getX() >> 4;
        camY = cameraPos.getY() >> 4;
        camZ = cameraPos.getZ() >> 4;
        Vec3 view = mc.player.getViewVector(1.0f);
        float fx = (float) view.x;
        float fz = (float) view.z;
        float length = (float) Math.sqrt(fx * fx + fz * fz);
        if (length > 1e-4f) {
            viewX = fx / length;
            viewZ = fz / length;
        } else {
            viewX = 0.0f;
            viewZ = 0.0f;
        }
        hasCamera = true;

        if (!hasLastCam) {
            hasLastCam = true;
            lastCamX = camX;
            lastCamY = camY;
            lastCamZ = camZ;
        } else if (Math.abs(camX - lastCamX) > TELEPORT_SECTIONS
                || Math.abs(camZ - lastCamZ) > TELEPORT_SECTIONS
                || Math.abs(camY - lastCamY) > TELEPORT_SECTIONS) {
            teleports++;
            SpongeRend.LOGGER.info("delta: camera jumped {} sections -> flushing queues",
                    Math.max(Math.abs(camX - lastCamX), Math.abs(camZ - lastCamZ)));
            SectionUpdateTracker tracker = tracker(mc);
            flushAll(mc, tracker);
            LightBatchRegistry.flushAll(mc);
            // Teleport is a bulk load, not a local edit. Let vanilla build the
            // new area; batching resumes only after the render pass settles.
            warmup = Math.max(warmup, WARMUP_TICKS);
            renderComplete = false;
            lastCamX = camX;
            lastCamY = camY;
            lastCamZ = camZ;
        }

        Config cfg = SpongeRendClient.CONFIG;
        boolean backlog = QUEUE.size() > 512;
        if (cfg.deltaUpdates && cfg.deltaIntervalTicks > 0
                && (backlog || tick % Math.max(1, cfg.deltaIntervalTicks) == 0)) {
            flushBatch(mc, camX, camY, camZ);
        }
        LightBatchRegistry.tick(mc, tick, camBlockX, camBlockY, camBlockZ);

        DeltaStats.deltaQueue = QUEUE.size();
        DeltaStats.lightQueue = LightBatchRegistry.size();
        DeltaStats.deltaFlushed = flushed;
        DeltaStats.deltaCoalesced = QUEUE.coalescedCount();
        DeltaStats.deltaDropped = QUEUE.droppedCount();
        DeltaStats.cacheHits = CACHE.hits();
        if (tick % 200 == 0) {
            CACHE.maintain();
            SpongeRend.LOGGER.info("delta: q={} flushed={} coalesced={} dropped={} light={}",
                    QUEUE.size(), flushed, QUEUE.coalescedCount(), QUEUE.droppedCount(),
                    LightBatchRegistry.size());
        }
    }

    /**
     * Called from the {@code SectionUpdateTracker.setDirty} mixin. Returns
     * true when the update is now owned by the queue and vanilla must skip it.
     */
    public static boolean shouldDefer(SectionUpdateTracker tracker, int x, int y, int z, boolean important) {
        Config cfg = SpongeRendClient.CONFIG;
        if (cfg == null || !cfg.deltaUpdates || replaying || warmup > 0 || !renderComplete) {
            return false;
        }
        if (important) {
            return false; // player edits are never delayed
        }
        if (!hasCamera) {
            return false;
        }
        long key = SectionKey.pack(x, y, z);
        int flag = 0;
        if (x == camX && y == camY && z == camZ) {
            flag |= DeltaQueue.PLAYER;
        } else if (Math.abs(x - camX) <= 4 && Math.abs(z - camZ) <= 4) {
            flag |= DeltaQueue.VISIBLE;
        }
        boolean accepted = QUEUE.enqueue(key, flag, tick, camX, camY, camZ);
        if (accepted) {
            deferred++;
            DeltaStats.deltaQueue = QUEUE.size();
        }
        return accepted;
    }

    public static boolean isWarmup() {
        return warmup > 0;
    }

    public static boolean isRenderComplete() {
        return renderComplete;
    }

    public static long currentTick() {
        return tick;
    }

    public static int cameraX() {
        return camX;
    }

    public static int cameraY() {
        return camY;
    }

    public static int cameraZ() {
        return camZ;
    }

    public static int cameraBlockX() {
        return camBlockX;
    }

    public static int cameraBlockY() {
        return camBlockY;
    }

    public static int cameraBlockZ() {
        return camBlockZ;
    }

    public static boolean hasCamera() {
        return hasCamera;
    }

    private static void flushBatch(Minecraft mc, int camX, int camY, int camZ) {
        long prof = Profiler.begin();
        SectionUpdateTracker tracker = tracker(mc);
        if (tracker == null) {
            Profiler.end("delta.flush", prof);
            return;
        }
        int budget = SpongeRendClient.CONFIG.deltaBudget;
        int pending = QUEUE.size();
        if (pending > 2048) {
            budget = Math.max(budget, 1024);
        } else if (pending > 512) {
            budget = Math.max(budget, 256);
        }
        if (SpongeRendClient.CONTROLLER.mode() == dev.spongerend.controller.PerfController.Mode.FULL_USAGE) {
            budget = Math.max(budget, 512);
        }
        int n = QUEUE.select(tick, camX, camY, camZ, viewX, viewZ,
                budget, OUT_KEYS, OUT_FLAGS);
        if (n == 0) {
            Profiler.end("delta.flush", prof);
            return;
        }
        replaying = true;
        try {
            for (int i = 0; i < n; i++) {
                long key = OUT_KEYS[i];
                tracker.setDirty(SectionKey.x(key), SectionKey.y(key), SectionKey.z(key),
                        (OUT_FLAGS[i] & DeltaQueue.IMPORTANT) != 0);
                QUEUE.markFlushed(key, tick);
                CACHE.markBuilt(key, tick);
                flushed++;
            }
        } finally {
            replaying = false;
            Profiler.end("delta.flush", prof);
        }
    }

    private static void flushAll(Minecraft mc, SectionUpdateTracker tracker) {
        long prof = Profiler.begin();
        if (tracker == null || QUEUE.size() == 0) {
            Profiler.end("delta.flush", prof);
            return;
        }
        replaying = true;
        try {
            while (QUEUE.size() > 0) {
                int n = QUEUE.drain(OUT_KEYS, OUT_FLAGS);
                if (n == 0) {
                    break;
                }
                for (int i = 0; i < n; i++) {
                    long key = OUT_KEYS[i];
                    tracker.setDirty(SectionKey.x(key), SectionKey.y(key), SectionKey.z(key),
                            (OUT_FLAGS[i] & DeltaQueue.IMPORTANT) != 0);
                    QUEUE.markFlushed(key, tick);
                    CACHE.markBuilt(key, tick);
                    flushed++;
                }
            }
        } finally {
            replaying = false;
            Profiler.end("delta.flush", prof);
        }
    }

    private static SectionUpdateTracker tracker(Minecraft mc) {
        if (mc == null || mc.levelExtractor == null) {
            return null;
        }
        return ((LevelExtractorAccessor) mc.levelExtractor).spongerend$sectionUpdateTracker();
    }

    private static void clearAll() {
        QUEUE.clear();
        CACHE.clear();
        LightBatchRegistry.clear();
        hasLastCam = false;
        hasCamera = false;
        renderComplete = false;
        tick = 0;
        DeltaStats.reset();
    }

    public static int queueSize() {
        return QUEUE.size();
    }

    public static long deferredCount() {
        return deferred;
    }

    public static long flushedCount() {
        return flushed;
    }

    public static long teleportCount() {
        return teleports;
    }

    public static SectionCache cache() {
        return CACHE;
    }
}
//?}
