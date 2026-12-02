# In-game profiler

SpongeRend records named time buckets while the game runs and writes a JSON
window report to `run/spongerend-profile.json`. The report is also logged
(top 8 buckets) every `profileIntervalSeconds`.

## Enable

```json
{
  "profiler": true,
  "profileIntervalSeconds": 30,
  "sectionEarlyOuts": true
}
```

`sectionEarlyOuts` is the kill switch for the all-air/fully-solid
`SectionCompiler` fast paths.

`profiler` defaults to `true`. Disable it for zero profiler overhead.

## Buckets

| Bucket | What it measures | Thread |
|---|---|---|
| `frame` | wall time between two `Minecraft.runTick` calls | render |
| `mesh.compile` | `SectionCompiler.compile` — actual vanilla terrain meshing | worker pool |
| `mesh.upload` | `SectionRenderDispatcher.uploadTerrainBuffersToGpu` | render |
| `queue.poll` | `SectionTaskDynamicQueue.poll` | render |
| `light.check` | `LightEngine.checkBlock` | client/server |
| `light.run` | `LightEngine.runLightUpdates` | client/server |
| `delta.flush` | our dirty-section batch into `SectionUpdateTracker` | client |
| `light.flush` | our batched `checkBlock` replay | client |
| `mesh.solidCheck` | fast fully-enclosed-solid test before compile | worker |
| `mesh.skip.air` | all-air section returned empty (count only) | worker |
| `mesh.skip.solid` | fully enclosed solid section returned empty (count only) | worker |

`mesh.compile` runs on the chunk worker pool: its total can exceed wall time.
`frame` is the only wall-clock bucket. GC values are deltas for the window,
not cumulative JVM totals.

## Sample: 26.2, FULL_USAGE, no Sodium, render distance 8

Two consecutive 10 s windows during the automated waypoint benchmark:

| Bucket | calls | total | avg | max |
|---|---:|---:|---:|---:|
| `frame` | 2054 / 2770 | 10.0 s / 10.0 s | 4.87 / 3.63 ms | 42.27 / 40.60 ms |
| `mesh.compile` | 736 / 782 | **4548 ms / 2923 ms** | **6.18 / 3.74 ms** | 47.55 / 26.11 ms |
| `light.run` | 5344 / 7056 | 159 / 174 ms | 0.03 ms | 3.36 / 2.06 ms |
| `mesh.upload` | 2054 / 2770 | 54 / 34 ms | 0.03 / 0.01 ms | 1.51 / 2.69 ms |
| `queue.poll` | 1472 / 1564 | 1.46 / 1.26 ms | ~0 ms | 0.01–0.02 ms |
| `light.check` | 2886 / 2654 | 0.90 / 0.92 ms | ~0 ms | <0.01 ms |
| `delta.flush` | 28 / 47 | 0.48 / 0.65 ms | ~0.02 ms | 0.04 ms |
| `light.flush` | 2 / 3 | 0.14 / 0.03 ms | 0.07 / 0.01 ms | 0.14 ms |
| GC (delta) | 6 / 6 | 106 / 95 ms | — | — |

## Section early-outs

Before vanilla compiles, the mixin checks the section palette:

- **all air** → return an empty result with `visibilitySet.setAll(true)` (air does not occlude);
- **fully solid and enclosed** → all six neighbour boundary layers are full
  opaque cubes, no fluids, no block entities; return an empty result with the
  default all-occluding visibility set.

The checks cost `mesh.solidCheck` = 1.3–3.5 ms per 10 s in this scene. They
skipped 4–247 solid sections per 10 s window depending on the waypoint; the
count is visible in the JSON as `mesh.skip.solid`. This is a small win on the
surface, larger underground, and not a substitute for the native mesher.

## Reading

- **`mesh.compile` is the dominant cost** by an order of magnitude. Across
  the windows it consumed 2.9–4.5 s of worker time per 10 s of play while the
  entire delta/light scheduler consumed well under 2 ms.
- `mesh.upload` and light are small on this machine; GC delta is ~1% of wall
  time in these windows.
- This is the evidence for the next architectural step: wire the Rust greedy
  mesher into `SectionCompiler` (39% fewer quads) instead of tuning the
  scheduler further.

## Reproduce

```bash
cd mc
./gradlew :26.2:runClient -Pbench=profile_run
# report: versions/26.2/run/spongerend-profile.json
```
