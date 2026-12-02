# SpongeRend — Modrinth

Body opisu projektu (wklej na stronę projektu Modrinth, sekcja *Description*).
Kategorie: **optimization**, **utility**. Environment: client + server (client-only funkcje
degradują łagodnie). Licencja: MIT.

---

## SpongeRend

Adaptive FPS controller with a Rust-powered chunk meshing core for Minecraft 26.2 (Fabric).

Two modes:

- **FULL USAGE** — no throttling. Chunk sections rebuild as fast as the engine allows and the
  **Skip Processor** watches for CPU bottlenecks: instead of slowing down, it *skips* heavy
  per-frame work step by step (entity shadows → biome blend → particles → clouds → 50% render
  scale → frame sim ×X), with everything logged and automatically restored when there is headroom.
- **FPS MODE** — holds a stable target FPS (15–240, default 60). Frame times feed a rolling
  window; the chunk-rebuild budget adapts every tick: dips shrink it (sections rebuild more
  slowly), stable headroom grows it back. Never below the configured floor.

### Features

- **Rust native core** — greedy chunk-section mesher with neighbor-padding culling,
  frustum culling, zero-allocation JNI bridge. ~4,800 sections/s measured end-to-end
  (0.21 ms/section, ~4,500 quads/section) — 25× headroom over the default budget.
- **FPS heartbeat** — live per-frame graph in the HUD (green/yellow/red vs target), with
  1% low, frame ms, CPU-BOUND flag and chunk-budget usage.
- **Resource caps** — max RAM (MB, GC at threshold), max GPU % and VRAM % (readings via
  nvidia-smi on NVIDIA). Exceeding a cap escalates Skip Processor automatically.
- **Frame sim ×X** (1–10) — renders a fraction of real frames and leans on render-scale blur
  for perceived smoothness. Honest note: this is not GPU frame interpolation.
- **Movable HUD** — press G and drag every widget anywhere; positions persist.
- **Native settings GUI** — press O: sliders for target FPS, rebuild budgets, render scale,
  render/simulation distance; toggles for mode, Skip Processor, HUD.
- Visibility watchdog: chunks that end up without a mesh (mode switches, world generation)
  are re-queued individually through vanilla's own update path — never a global re-render.

### Keys

| Key | Action |
|---|---|
| V | toggle FULL USAGE / FPS MODE |
| O | settings GUI |
| G | HUD edit mode (drag widgets) |

### Compatibility

- Minecraft **26.2**, Fabric Loader ≥ 0.20.1, Fabric API, Java 25.
- Server-safe: on dedicated servers it loads and does nothing.
- Without a bundled native library for your platform the mod degrades gracefully
  (HUD shows `rust core: off`); GPU/VRAM gauges need `nvidia-smi` (NVIDIA).

### Building from source

```bash
cd native && cargo test && cargo build --release
cd ../mc && ./gradlew build
```

## Sugestie na stronę projektu (Modrinth)

- **Ikona**: repo `mc/src/main/resources/assets/spongerend/icon.png` (wygenerowana, 1:1).
- **Galeria**: promo video (render Blender/MCPrep — `showcase/spongerend_promo.mp4`), zrzut ekranu HUD w grze (panel + EKG), okno GUI ustawień, strona Zasoby.
- **Kategorie**: optimization, utility. **Version name**: `1.0.0 (MC 26.2)`.
- **Required dependencies**: Fabric API. **Client-side**: tak (funkcje), **server-side**: ładowany, bierny.
- **Changelog**: wklej `CHANGELOG.md`.
