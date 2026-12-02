![SpongeRend — Build for being fast](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/banner.png?v=4)

```
  _____ _____   ____  _   _  _____ ______   _____  ______ _   _ _____
 / ____|  __ \ / __ \| \ | |/ ____|  ____| |  __ \|  ____| \ | |  __ \
| (___ | |__) | |  | |  \| | |  __| |__    | |__) | |__  |  \| | |  | |
 \___ \|  ___/| |  | | . ` | | |_ |  __|   |  _  /|  __| | . ` | |  | |
 ____) | |    | |__| | |\  | |__| | |____  | | \ \| |____| |\  | |__| |
|_____/|_|     \____/|_| \_|\_____|______| |_|  \_\______|_| \_|_____/
        build for being fast
```

### ![sponge](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_sponge_small.png) Two modes. One promise: **your frames belong to you.**

```
┌─ FULL USAGE ──────────────────────────────────────────────┐
│  no cap. every tick rebuilds whatever the engine can.     │
│  recompile quota 64. skip-processor armed and watching.   │
│  the world fills in. the numbers go up.                   │
└───────────────────────────────────────────────────────────┘
┌─ FPS MODE ────────────────────────────────────────────────┐
│  target 15–240 fps. a rolling frame window feeds the      │
│  controller; every tick the chunk-rebuild budget adapts.  │
│  below target → less work per frame, smoother frames.     │
│  headroom → budget climbs back. never below your floor.   │
└───────────────────────────────────────────────────────────┘
```

Press **V** in game to switch. No restart, no world reload.

---

## ![new](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_full_small.png) What's new in 1.3.1 — Greedy + delta

- ![Geometry](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_sponge_small.png) **Bundled Greedy Meshing** (MIT, Sierra) for 1.21–26.3: eligible opaque full-cube faces are merged, cutting terrain geometry. Measured **+32% loaded FPS on Sodium** (323 → 426) on the test laptop.


- ![RAM](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_ram_small.png) **Delta rebuild queue** — non-important section updates are deduplicated, aged and released in nearest-first batches (96 / 2 ticks). A burst of 200 000 updates collapses to 4 096 unique rebuilds; player edits pass through immediately.
- ![CPU](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_cpu_small.png) **Light batching** — checks within 4 blocks of the player run immediately; distant checks are released every 30 ticks with a 1024-check budget. Local torches stay responsive, explosion/fluid light bursts stop competing with the frame.
- ![FPS](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_fps_small.png) **No 30 fps idle cap** — Minecraft's `inactivityFpsLimit` is forced to `MINIMIZED`; the Skip Processor never writes `framerateLimit`. The old frame-sim step that could lock you to 30 fps is gone.
- ![Full usage](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_full_small.png) **Load-aware budget** — the initial chunk pass is never throttled; FPS MODE only starts budgeting after the world has fully rendered.
- **50+ concrete optimizations** — 46 active, 4 ready, 10 existing native/controller techniques. Full table: [docs/DELTA_RENDERING.md](https://github.com/gabeczkag/SpongeRend/blob/main/docs/DELTA_RENDERING.md).

Also in 1.2.0: RAM-tuned meshing, Anti CPU Bound in FPS MODE, SpongeShades presets (Golden Hour / Cyan Night / Noir, **J**).

---

## ![rust](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_rust_small.png) Under the hood

- ![Rust](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_rust_small.png) **Rust greedy mesher** — neighbour-padded face culling, merged quads, zero-allocation JNI bridge (`meshSectionInto`). **0.2095 ms/section** measured, ~4 773 sections/s, **1.38× faster than the same algorithm in Java**.
- ![Geometry](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_sponge_small.png) **Less geometry, same world** — greedy merging emits **4 487 quads instead of 6 244 naive faces per section (−39%)**, and a solid 16³ section collapses to 6 quads. That is the part that actually saves vertex work.
- ![FPS](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_fps_small.png) **Adaptive controller** — a rolling FPS window, not a one-frame panic. Budget moves per tick; the floor (`minBudget`) stops the world from freezing.
- ![Full usage](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_full_small.png) **FULL USAGE is truly uncapped** — no 24 rebuilds/tick ceiling, recompile quota raised 2 → 64. Throughput over instantaneous FPS, by design.

---

## ![keys](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_keys_small.png) Keys

| Key | Action |
|---|---|
| **V** | toggle FULL USAGE / FPS MODE |
| **O** | settings GUI (target FPS, budgets, RAM/GPU caps, delta/light) |
| **G** | HUD edit mode — drag the panel and the FPS graph anywhere |
| **J** | cycle SpongeShades presets |

Everything is configurable in `config/spongerend.json`; the GUI writes the same file.

---

## ![bench](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_bench_small.png) Measured, not invented

Headless mesher benchmark (Java 25 + JNI, identical synthetic sections):

| Mesher | ms/section | sections/s |
|---|---:|---:|
| Rust `mesh_greedy_into` (zero-alloc) | **0.2095** | **4 773** |
| Rust `meshSection` (allocating) | 0.2727 | 3 668 |
| Java greedy (same algorithm) | 0.2883 | 3 468 |
| Java naive (face-only, no merging) | 0.0441 | 22 681 |

In-game automated protocol (10 far waypoints, camera down, fresh fixed-seed world, FPS only after the scene is fully rendered):

| Config | first chunk | full load | loaded FPS |
|---|---:|---:|---:|
| Sodium 0.9.2 — run 1 / 2 / 3 | 2.25 s | 5.17 s | 73 |
| Sodium 0.9.2 — run 2 | 2.28 s | 5.53 s | 61 |
| Sodium 0.9.2 — run 3 | 2.29 s | 4.37 s | 80 |
| **SpongeRend FPS MODE (budget 8)** | 2.43–2.53 s | **4.61–4.74 s** | **73–74** |

Full protocol, per-waypoint tables, render-scale and render-distance experiments: **[docs/BENCHMARKS.md](https://github.com/gabeczkag/SpongeRend/blob/main/docs/BENCHMARKS.md)**.

**Queue stress (deterministic):** 200 000 dirty requests collapse to **4 096 unique rebuilds (98% merged)** at ~14–18M req/s; 200 000 light checks collapse to 4 096 at ~20M checks/s.

The teleport benchmark is dominated by server chunk generation and thermal variance (full load 3.1–6.5 s, loaded FPS 251–358 across runs), and delta/light are deliberately bypassed during bulk load. The deterministic win is the **removed 30 fps AFK cap** and the load-aware budget, not a fixed +X FPS claim.

---

## ![check](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_check_small.png) Compatibility

```
minecraft   1.20.1 → 26.3   (20 separate builds, pick your exact version)
loader      Fabric
requires    Fabric API
java        the version your Minecraft needs (26.x → Java 25)
works with  Sodium — measured on top of Sodium 0.9.2
server      loads and does nothing (client-side mod)
```

Not compatible with renderers that replace the chunk pipeline in ways that bypass Fabric’s section Renderer — the controller still works, the mesher bridge simply stays idle.

---

## ![install](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_install_small.png) Install

1. Install **Fabric Loader** for your Minecraft version.
2. Drop **Fabric API** and the matching **SpongeRend** jar into `mods/`.
3. Launch. Open **O** to set your target FPS, press **V** to pick a mode.

No config needed to start: defaults are FPS MODE, target 60, HUD on.

---

## ![links](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_link_small.png) Links

- **Source + issues:** [github.com/gabeczkag/SpongeRend](https://github.com/gabeczkag/SpongeRend)
- **Benchmarks:** [docs/BENCHMARKS.md](https://github.com/gabeczkag/SpongeRend/blob/main/docs/BENCHMARKS.md)
- **Changelog:** [CHANGELOG.md](https://github.com/gabeczkag/SpongeRend/blob/main/CHANGELOG.md)
- **License:** MIT

```
        no fake fps. no universal-jar magic claims.
        measured, documented, and honest about the limits.
                            — gabeczkag
```

> Turbo mode for builders, calm mode for everyone else.
> **SpongeRend — install it, feel the frames.**
