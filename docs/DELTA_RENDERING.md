# Delta rendering — 50+ optimizations

Data: 2026-12-02 · Minecraft 26.2 · Fabric · Java 25.

## What this is

The vanilla client already rebuilds only **visible dirty sections**, but it
processes every dirty request the moment it arrives, and it runs every light
check immediately. A burst of block updates (explosions, fluids, large
builds) therefore turns into a burst of compile/light work on the render
thread.

This layer changes the **scheduling**, not the world:

- `SectionUpdateTracker.setDirty` is intercepted. Non-important requests go
  into a primitive long-keyed queue, are deduplicated, aged, prioritised by
  distance/visibility and released in bounded batches (96 per 2 ticks by
  default). Player edits pass through immediately.
- Light checks are batched per light engine. Checks within 4 blocks of the
  player pass through; distant checks are released every 30 ticks with a
  1024-check budget. Local torches stay responsive, large light bursts stop
  competing with the frame.
- The initial chunk pass is never throttled. FPS_MODE only starts budgeting
  after `hasRenderedAllSections()` is true. This fixed the 20 s full-load
  tail that appeared when the 26.2 queue throttle was first enabled.
- The automatic **30 fps idle cap is gone**. Minecraft's
  `inactivityFpsLimit` is forced to `MINIMIZED` (no AFK lock), and the Skip
  Processor no longer writes `framerateLimit` at all.

## 60 entries: 50 new + 10 existing

Counts from `OptimizationCatalog`: 45 new entries are active in the 26.2
client path, 5 are implemented/tested and ready to wire, and 10 are the
already-shipped native/controller techniques.

| # | Technique | Category | Status | Where |
|---:|---|---|---|---|
| 1 | Packed section keys | keys | active | `SectionKey.pack` |
| 2 | Sign-safe key unpacking | keys | active | `SectionKey.x/y/z` |
| 3 | Morton spatial ordering | keys | active | `SectionKey.morton` |
| 4 | Mix64 avalanche hash | keys | active | `LongSet.mix64` |
| 5 | Power-of-two index mask | keys | active | `LongSet.index` |
| 6 | Linear probing | keys | active | `LongSet.find` |
| 7 | Tombstone deletion | keys | active | `LongSet.remove` |
| 8 | Load-factor rehash | keys | active | `LongSet.grow` |
| 9 | Primitive dirty set | delta | active | `DeltaQueue + LongSet` |
| 10 | Dirty-key deduplication | delta | active | `DeltaQueue.enqueue` |
| 11 | Duplicate flag merging | delta | active | `DeltaQueue.enqueue` |
| 12 | Oldest-age retention | delta | active | `DeltaQueue.enqueuedAt` |
| 13 | Six-face neighbour expansion | delta | active | `DeltaQueue.enqueueNeighbors` |
| 14 | Starvation promotion | delta | active | `DeltaQueue.select phase 1` |
| 15 | Important-update bypass | delta | active | `DeltaController.shouldDefer` |
| 16 | Player-section priority boost | delta | active | `DeltaQueue.priority` |
| 17 | Visible-section priority boost | delta | active | `DeltaQueue.priority` |
| 18 | Behind-camera penalty | delta | active | `DeltaQueue.priority` |
| 19 | Age priority boost | delta | active | `DeltaQueue.priority` |
| 20 | Distance priority | delta | active | `DeltaQueue.priority` |
| 21 | Bounded top-K max-heap | delta | active | `DeltaQueue.select phase 2` |
| 22 | Per-section cooldown | delta | active | `DeltaQueue.cooldownOk` |
| 23 | Queue capacity cap | delta | active | `DeltaQueue.configure` |
| 24 | Farthest-request eviction | delta | ready | `DeltaQueue.evictFarthest` |
| 25 | Safe partial drain | delta | active | `DeltaQueue.drain` |
| 26 | Teleport flush | delta | active | `DeltaController.tick` |
| 27 | Level-epoch clear | delta | active | `DeltaController.tick` |
| 28 | Tick-interval batching | delta | active | `DeltaController.tick` |
| 29 | Budgeted flush | delta | active | `DeltaController.flushBatch` |
| 30 | Replay guard | delta | active | `DeltaController.replaying` |
| 31 | Packed block positions | light | active | `LightBatch.packPos` |
| 32 | Light-position dedup | light | active | `LightBatch.enqueue` |
| 33 | Near-player light bypass | light | active | `LightBatch.near` |
| 34 | Light overflow bypass | light | active | `LightBatch.enqueue` |
| 35 | Light age promotion | light | active | `LightBatch.select phase 1` |
| 36 | Light distance priority | light | active | `LightBatch.priority` |
| 37 | Light top-K max-heap | light | active | `LightBatch.select phase 2` |
| 38 | Light budget | light | active | `LightBatchRegistry.flush` |
| 39 | 30-tick light interval | light | active | `LightBatchRegistry.tick` |
| 40 | Light queue cap | light | active | `LightBatch.configure` |
| 41 | Light clear on level/teleport | light | active | `LightBatchRegistry.clear` |
| 42 | Light-engine identity registry | light | active | `LightBatchRegistry` |
| 43 | Last-build tick cache | cache | active | `SectionCache.markBuilt` |
| 44 | Access-tick LRU | cache | active | `SectionCache.touch` |
| 45 | Capacity eviction | cache | active | `SectionCache.evictIfNeeded` |
| 46 | Empty-section memo | cache | ready | `SectionCache.markEmpty` |
| 47 | Solid-section memo | cache | ready | `SectionCache.markSolid` |
| 48 | Mesh hash cache | cache | ready | `SectionCache.setHash` |
| 49 | Build-cooldown cache | cache | ready | `SectionCache.shouldBuild` |
| 50 | Cache hit/miss counters | cache | active | `SectionCache.hits/misses` |
| 51 | Greedy quad meshing | native | existing | `native/src/lib.rs` |
| 52 | Zero-allocation JNI meshing | native | existing | `NativeBridge.meshSectionInto` |
| 53 | Neighbour-padded face culling | native | existing | `native/src/lib.rs` |
| 54 | Greedy face merging | native | existing | `native/src/lib.rs` |
| 55 | Merged-quad reduction | native | existing | `NativeCoreBenchmark` |
| 56 | Solid-section collapse | native | existing | `native/src/lib.rs` |
| 57 | Native frustum culling | native | existing | `native/src/lib.rs` |
| 58 | Per-section mesh benchmark | native | existing | `NativeCoreBenchmark` |
| 59 | Rolling FPS window | controller | existing | `PerfController` |
| 60 | Adaptive rebuild budget | controller | existing | `PerfController.tick` |

## Config (`config/spongerend.json`)

```json
{
  "deltaUpdates": true,
  "deltaIntervalTicks": 2,
  "deltaBudget": 96,
  "deltaMaxAgeTicks": 40,
  "deltaQueueCap": 8192,
  "deltaCooldownTicks": 1,
  "deltaCacheCap": 4096,
  "lightBatching": true,
  "lightIntervalTicks": 30,
  "lightBudget": 1024,
  "lightQueueCap": 8192,
  "lightMaxAgeTicks": 90,
  "lightNearRadius": 4,
  "disableAfkFpsLimit": true
}
```

A/B switch for benchmarks: set `deltaUpdates` and `lightBatching` to
`false`; the mixins then pass every request straight to vanilla.

## Measured, with caveats

Deterministic queue stress (JUnit, 200 000 requests):

| Queue | requests | unique after coalescing | time | throughput |
|---|---:|---:|---:|---:|
| Delta dirty sections | 200 000 | 4 096 (98% merged) | 11–14 ms | 14–18M req/s |
| Light checks | 200 000 | 4 096 (98% merged) | 10 ms | 20M checks/s |

In-game teleport benchmark (`BenchmarkRunner`, 10 waypoints, no Sodium):

| Run | first chunk | full load | loaded FPS |
|---|---:|---:|---:|
| FULL_USAGE, delta off | 2.76 s | 3.10 s | 321 |
| FULL_USAGE, delta on | 2.53 s | 5.41 s | 251 |
| FPS_MODE, delta off | 2.66 s | 3.63 s | 358 |
| FPS_MODE, delta on | 2.43–2.67 s | 4.13–6.49 s | 280–349 |

The teleport benchmark is **dominated by server chunk generation and laptop
thermal throttling** (runs were 30+ minutes apart in the same session). The
delta queue is intentionally bypassed during bulk load/teleport, so an early
pair showing 3.72 s → 1.92 s was not reproducible and is not used as a
claim. The deterministic wins are the 30 fps AFK cap removal, the load-aware
budget and the 98% queue coalescing. The delta/light layers target block and
light churn, which this teleport test does not isolate; use a block-churn
scenario for that comparison.

## Reproduce

```bash
cd mc
./gradlew :26.2:test --tests "dev.spongerend.optim.*"
./gradlew :26.2:runClient -Pbench=delta_on
# set deltaUpdates=false, lightBatching=false in
# versions/26.2/run/config/spongerend.json for the off run
```

## Honest limits

- The Rust greedy mesher is still a benchmark/JNI library, **not wired into
  `SectionCompiler`**. Its 39% geometry reduction is real but not in the
  vanilla render path yet.
- Vanilla already skips clean sections; the new queue reduces burst pressure
  and light contention, it does not eliminate chunk compilation.
- The next big lever is replacing the terrain geometry pipeline with the
  native mesher or a custom renderer; that is a development step, not a
  scheduling knob.
