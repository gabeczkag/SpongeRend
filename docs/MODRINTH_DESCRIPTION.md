![SpongeRend — Rust core, adaptive FPS, Minecraft 26.2](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/banner.png)

```
   _____                        _____            _
  / ____|                      |  __ \          | |
 | (___  _ __   ___  _ __   __ _| |__) |___ _ __ | |_
  \___ \| '_ \ / _ \| '_ \ / _` |  _  // _ \ '_ \| __|
  ____) | |_) | (_) | | | | (_| | | \ \  __/ | | | |_
 |_____/| .__/ \___/|_| |_|\__, |_|  \_\___|_| |_|\__|
        | |                 __/ |
        |_|                |___/   rust core · adaptive fps · 1.2.0
```

### ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_sponge_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_sponge_small.png) Two modes. One promise: **your frames belong to you.**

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

## ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_full_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_full_small.png) What's new in 1.2.0 — Rendering Improvements

- ![Rust core](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_ram_small.png) **RAM-tuned meshing** — when the heap passes 85%, the rebuild budget is halved instead of letting the GC stutter. Optional `maxRamMb` cap adds a cooldown-limited GC. No per-frame allocations in the hot path.
- ![Anti CPU bound](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_cpu_small.png) **Anti CPU Bound in FPS MODE too** — the Skip Processor ladder now runs in both modes (toggleable): entity shadows → biome blend → particles → clouds → render scale → frame sim. It escalates one rung at a time and climbs back when there is headroom.
- ![SpongeShades](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_shades_small.png) **SpongeShades presets** — premade screen looks (**Golden Hour**, **Cyan Night**, **Noir**) drawn as cheap overlay gradients. Cinematic colour for ~0 fps, not 10. Press **J** to cycle.

---

## ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_rust_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_rust_small.png) Under the hood

- ![Rust](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_rust_small.png) **Rust greedy mesher** — neighbour-padded face culling, merged quads, zero-allocation JNI bridge (`meshSectionInto`). **0.2095 ms/section** measured, ~4 773 sections/s, **1.38× faster than the same algorithm in Java**.
- ![Geometry](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_sponge_small.png) **Less geometry, same world** — greedy merging emits **4 487 quads instead of 6 244 naive faces per section (−39%)**, and a solid 16³ section collapses to 6 quads. That is the part that actually saves vertex work.
- ![FPS](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_fps_small.png) **Adaptive controller** — a rolling FPS window, not a one-frame panic. Budget moves per tick; the floor (`minBudget`) stops the world from freezing.
- ![Full usage](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_full_small.png) **FULL USAGE is truly uncapped** — no 24 rebuilds/tick ceiling, recompile quota raised 2 → 64. Throughput over instantaneous FPS, by design.

---

## ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_keys_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_keys_small.png) Keys

| Key | Action |
|---|---|
| **V** | toggle FULL USAGE / FPS MODE |
| **O** | settings GUI (target FPS, budgets, RAM/GPU caps, frame sim) |
| **G** | HUD edit mode — drag the panel and the FPS graph anywhere |
| **J** | cycle SpongeShades presets |

Everything is configurable in `config/spongerend.json`; the GUI writes the same file.

---

## ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_bench_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_bench_small.png) Measured, not invented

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

> The honest line: on the test laptop (AMD iGPU, 720p, 8 chunks) the loaded-FPS gap sits inside run-to-run noise, first-chunk time is a tie, and full-load completes faster in the best runs. Halving render resolution changed nothing, so this scene is vertex/CPU bound — not fill-rate bound. No fake “+200 FPS” screenshots here.

---

## ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_check_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_check_small.png) Compatibility

```
minecraft   1.20.1 · 1.21.1 · 26.2   (separate jars, pick yours)
loader      Fabric
requires    Fabric API
java        the version your Minecraft needs (26.2 → Java 25)
works with  Sodium — measured on top of Sodium 0.9.2
server      loads and does nothing (client-side mod)
```

Not compatible with renderers that replace the chunk pipeline in ways that bypass Fabric’s section Renderer — the controller still works, the mesher bridge simply stays idle.

---

## ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_install_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_install_small.png) Install

1. Install **Fabric Loader** for your Minecraft version.
2. Drop **Fabric API** and the matching **SpongeRend** jar into `mods/`.
3. Launch. Open **O** to set your target FPS, press **V** to pick a mode.

No config needed to start: defaults are FPS MODE, target 60, HUD on.

---

## ![https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_link_small.png](https://raw.githubusercontent.com/gabeczkag/SpongeRend/main/web/modrinth/e_link_small.png) Links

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
