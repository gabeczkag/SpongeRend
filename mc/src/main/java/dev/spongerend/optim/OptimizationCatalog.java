package dev.spongerend.optim;

import java.util.List;

/**
 * The optimization catalogue. Every entry names a concrete technique that is
 * implemented in this repository (or was already shipped in the native core).
 * It is deliberately not a wish list: {@link Status#READY} means the code and
 * tests exist but the client wiring is optional, {@link Status#ACTIVE} means
 * it runs in the 26.2 client path.
 */
public final class OptimizationCatalog {
    public enum Status {
        ACTIVE, READY, EXISTING
    }

    public record Entry(int id, String name, String category, Status status, String where) {
    }

    private OptimizationCatalog() {
    }

    public static final List<Entry> ALL = List.of(
            new Entry(1, "Packed section keys", "keys", Status.ACTIVE, "SectionKey.pack"),
            new Entry(2, "Sign-safe key unpacking", "keys", Status.ACTIVE, "SectionKey.x/y/z"),
            new Entry(3, "Morton spatial ordering", "keys", Status.ACTIVE, "SectionKey.morton"),
            new Entry(4, "Mix64 avalanche hash", "keys", Status.ACTIVE, "LongSet.mix64"),
            new Entry(5, "Power-of-two index mask", "keys", Status.ACTIVE, "LongSet.index"),
            new Entry(6, "Linear probing", "keys", Status.ACTIVE, "LongSet.find"),
            new Entry(7, "Tombstone deletion", "keys", Status.ACTIVE, "LongSet.remove"),
            new Entry(8, "Load-factor rehash", "keys", Status.ACTIVE, "LongSet.grow"),
            new Entry(9, "Primitive dirty set", "delta", Status.ACTIVE, "DeltaQueue + LongSet"),
            new Entry(10, "Dirty-key deduplication", "delta", Status.ACTIVE, "DeltaQueue.enqueue"),
            new Entry(11, "Duplicate flag merging", "delta", Status.ACTIVE, "DeltaQueue.enqueue"),
            new Entry(12, "Oldest-age retention", "delta", Status.ACTIVE, "DeltaQueue.enqueuedAt"),
            new Entry(13, "Six-face neighbour expansion", "delta", Status.ACTIVE, "DeltaQueue.enqueueNeighbors"),
            new Entry(14, "Starvation promotion", "delta", Status.ACTIVE, "DeltaQueue.select phase 1"),
            new Entry(15, "Important-update bypass", "delta", Status.ACTIVE, "DeltaController.shouldDefer"),
            new Entry(16, "Player-section priority boost", "delta", Status.ACTIVE, "DeltaQueue.priority"),
            new Entry(17, "Visible-section priority boost", "delta", Status.ACTIVE, "DeltaQueue.priority"),
            new Entry(18, "Behind-camera penalty", "delta", Status.ACTIVE, "DeltaQueue.priority"),
            new Entry(19, "Age priority boost", "delta", Status.ACTIVE, "DeltaQueue.priority"),
            new Entry(20, "Distance priority", "delta", Status.ACTIVE, "DeltaQueue.priority"),
            new Entry(21, "Bounded top-K max-heap", "delta", Status.ACTIVE, "DeltaQueue.select phase 2"),
            new Entry(22, "Per-section cooldown", "delta", Status.ACTIVE, "DeltaQueue.cooldownOk"),
            new Entry(23, "Queue capacity cap", "delta", Status.ACTIVE, "DeltaQueue.configure"),
            new Entry(24, "Farthest-request eviction", "delta", Status.ACTIVE, "DeltaQueue.evictFarthest"),
            new Entry(25, "Safe partial drain", "delta", Status.ACTIVE, "DeltaQueue.drain"),
            new Entry(26, "Teleport flush", "delta", Status.ACTIVE, "DeltaController.tick"),
            new Entry(27, "Level-epoch clear", "delta", Status.ACTIVE, "DeltaController.tick"),
            new Entry(28, "Tick-interval batching", "delta", Status.ACTIVE, "DeltaController.tick"),
            new Entry(29, "Budgeted flush", "delta", Status.ACTIVE, "DeltaController.flushBatch"),
            new Entry(30, "Replay guard", "delta", Status.ACTIVE, "DeltaController.replaying"),
            new Entry(31, "Packed block positions", "light", Status.ACTIVE, "LightBatch.packPos"),
            new Entry(32, "Light-position dedup", "light", Status.ACTIVE, "LightBatch.enqueue"),
            new Entry(33, "Near-player light bypass", "light", Status.ACTIVE, "LightBatch.near"),
            new Entry(34, "Light overflow bypass", "light", Status.ACTIVE, "LightBatch.enqueue"),
            new Entry(35, "Light age promotion", "light", Status.ACTIVE, "LightBatch.select phase 1"),
            new Entry(36, "Light distance priority", "light", Status.ACTIVE, "LightBatch.priority"),
            new Entry(37, "Light top-K max-heap", "light", Status.ACTIVE, "LightBatch.select phase 2"),
            new Entry(38, "Light budget", "light", Status.ACTIVE, "LightBatchRegistry.flush"),
            new Entry(39, "30-tick light interval", "light", Status.ACTIVE, "LightBatchRegistry.tick"),
            new Entry(40, "Light queue cap", "light", Status.ACTIVE, "LightBatch.configure"),
            new Entry(41, "Light clear on level/teleport", "light", Status.ACTIVE, "LightBatchRegistry.clear"),
            new Entry(42, "Light-engine identity registry", "light", Status.ACTIVE, "LightBatchRegistry"),
            new Entry(43, "Last-build tick cache", "cache", Status.ACTIVE, "SectionCache.markBuilt"),
            new Entry(44, "Access-tick LRU", "cache", Status.ACTIVE, "SectionCache.touch"),
            new Entry(45, "Capacity eviction", "cache", Status.ACTIVE, "SectionCache.evictIfNeeded"),
            new Entry(46, "Empty-section memo", "cache", Status.READY, "SectionCache.markEmpty"),
            new Entry(47, "Solid-section memo", "cache", Status.READY, "SectionCache.markSolid"),
            new Entry(48, "Mesh hash cache", "cache", Status.READY, "SectionCache.setHash"),
            new Entry(49, "Build-cooldown cache", "cache", Status.READY, "SectionCache.shouldBuild"),
            new Entry(50, "Cache hit/miss counters", "cache", Status.ACTIVE, "SectionCache.hits/misses"),
            new Entry(51, "Greedy quad meshing", "native", Status.EXISTING, "native/src/lib.rs"),
            new Entry(52, "Zero-allocation JNI meshing", "native", Status.EXISTING, "NativeBridge.meshSectionInto"),
            new Entry(53, "Neighbour-padded face culling", "native", Status.EXISTING, "native/src/lib.rs"),
            new Entry(54, "Greedy face merging", "native", Status.EXISTING, "native/src/lib.rs"),
            new Entry(55, "Merged-quad reduction", "native", Status.EXISTING, "NativeCoreBenchmark"),
            new Entry(56, "Solid-section collapse", "native", Status.EXISTING, "native/src/lib.rs"),
            new Entry(57, "Native frustum culling", "native", Status.EXISTING, "native/src/lib.rs"),
            new Entry(58, "Per-section mesh benchmark", "native", Status.EXISTING, "NativeCoreBenchmark"),
            new Entry(59, "Rolling FPS window", "controller", Status.EXISTING, "PerfController"),
            new Entry(60, "Adaptive rebuild budget", "controller", Status.EXISTING, "PerfController.tick")
    );

    public static int count(Status status) {
        int n = 0;
        for (Entry entry : ALL) {
            if (entry.status() == status) {
                n++;
            }
        }
        return n;
    }
}
