# Changelog

## [Unreleased] — profiler + hot-path pass

- **SpongeMotion**: native post-chain soft-frame blend (previous raw frame +
  light blur, motion-masked, teleport cutoff). Toggle in **O** / `temporalBlend`.
  Not frame generation; it smooths motion instead of raising FPS.
- **ShaderGuard**: with Iris shaders below `shaderMinFps`, trades render
  distance first, then LowQuality; restores with headroom.
- **26.2 render-scale fix**: the new frame graph resets a resized main target
  every frame, so LowQuality/render-scale is disabled on 26.2+ (it used to
  reallocate two textures per frame and spam the log). Older nodes keep it.
- **Resource caps**: RAM in MB, GPU utilization %, and a new GPU-memory cap in
  MB (`maxVramMb`). AMD is supported through `amdgpu` sysfs (VRAM + GTT on
  APUs), NVIDIA through `nvidia-smi`; old `maxVramPct` migrates to MB. Two-second
  hysteresis and 5-second logging stop sample spikes from down-tuning the game.
- **Settings UI**: three compact cards (Performance / Visuals / World & HUD),
  short labels, disabled-state styling, mode/status readouts, and sliders that
  initialise from config instead of showing the 0.5 default (the old GPU/VRAM
  sliders displayed 63% even when the cap was OFF). "Caps off" resets limits.
- **Advanced settings page**: cap the relief ladder (`maxSkipLevel` 0–4/5),
  set the minimum adaptive render distance, the ShaderGuard FPS floor, and
  toggle delta updates / light batching / profiler without editing JSON.
- **HUD naming**: FULL USAGE/FPS MODE → Full power/FPS saver; SKIP xN → Auto
  relief step N/4–5; dQ/dF/LQ → Queue/light/scale; 1% low now actually reports
  the slowest frames (it used to keep the fastest ones and could exceed FPS).
- **Chunk prefetch (26.2+, singleplayer)**: while the player moves, load a
  3×3 chunk patch a few chunks ahead with a short-lived loading ticket, so new
  terrain is ready before it enters view. `chunkPrefetch` / `prefetchDistance`
  in config, toggle and distance in Advanced. Hides worldgen latency; raw
  generation is still vanilla.
- **Horizon-style pregen**: `/spongerend pregen <radius> [circle]` plus
  status/pause/resume/cancel. Rows of chunks are force-loaded, waited on,
  unforced and saved, so memory stays bounded; ported from Horizon's
  `pregen.rs` design, using vanilla worldgen so Fabric mods/worlds still work.
- **Headless render runner**: `mc/scripts/headless-client.sh` + private Xvfb,
  optional in-game screenshots after full load. For correctness, not FPS.
- 26.3 post-effect compatibility: requested-post-effect list instead of the
  26.2 single post-effect slot.
- **LowQuality mode** (1.20.1–26.1): forced internal render scale (default 67%
  ≈ 720p on 1080p), bilinear neighbor upscale to the window; Skip Processor can
  only lower it. Toggle/slider in settings, HUD `LQ %`.


- Bundled **Greedy Meshing Mod 0.6.3** (MIT, Sierra) for 1.21–26.3 as a nested
  jar (`META-INF/jars`); measured +32% loaded FPS on Sodium (323 → 426).
  Disable with `enabled: false` in `config/greedy_meshing.json`.


- In-game profiler: `mesh.compile`, `mesh.upload`, `queue.poll`, `light.check`,
  `light.run`, `delta.flush`, `light.flush`, `frame` and per-window GC deltas;
  JSON report in `run/spongerend-profile.json` every 30 s.
- Cached RAM samples (500 ms) instead of MXBean reads per HUD frame.
- Watchdog uses primitive `SectionNode` coordinates, no `BlockPos` per section.
- Mixin audit now checks `@Inject` callback type against the target return type;
  catches `CallbackInfo` vs `CallbackInfoReturnable` at build time.
- `SectionCompiler` early-outs: all-air sections (correct transparent visibility)
  and fully enclosed solid sections (all six neighbour boundaries opaque, no
  fluids/block entities). Measured 4–247 skips/window; check cost 1.3–3.5 ms/10 s.
- FPS_MODE adaptive render distance: 8→7→6… down to `minRenderDistance` after
  3 s below target, back up after 5 s of headroom. User distance is the ceiling;
  FULL_USAGE never changes it. Pure `AdaptiveDistance` logic + 4 tests.


## [1.3.0] - 2026-12-02 — Delta rendering: 50+ optimizations

### Dodane
- **Delta rendering**: `SectionUpdateTracker.setDirty` jest przechwytywany; nie-important
  requesty trafiają do prymitywnej kolejki long-key, są deduplikowane, starzone i wypuszczane
  w batchach 96 / 2 ticki, najbliższe najpierw. Edycje gracza przechodzą natychmiast.
- **Light batching**: sprawdzenia światła w promieniu 4 bloków idą od razu; dalsze są
  kolejkowane i wypuszczane co 30 ticków z budżetem 1024. Duże wybuchy/fluidy nie zabijają klatki.
- **50 nowych algorytmów** (46 aktywnych + 4 gotowe) plus 10 istniejących technik natywnych:
  pełna lista w `docs/DELTA_RENDERING.md`.
- **Load-aware budget**: FPS_MODE nie dusi pierwszego renderu; dopóki świat się nie dokończy,
  budżet jest maksymalny. Naprawia 20-sekundowy ogon full-load.
- **Koniec 30 fps capa po bezczynności**: `inactivityFpsLimit` wymuszony na `MINIMIZED`
  (`disableAfkFpsLimit`), a Skip Processor nie zapisuje już `framerateLimit`.

### Naprawione
- **Mixin kolejki chunków na 26.2 nie był wpisany do configu** — dotychczasowy throttle
  26.2 w ogóle nie działał. Teraz jest aktywny i objęty load-aware budgetem.
- Usunięty slider „frame sim", który potrafił zablokować FPS na 30.


## [1.2.0] - 2026-12-02 — Rendering improvements

### Dodane
- **SpongeShades** — gotowe presety wizualne (Golden Hour, Cyan Night, Noir), rysowane jako tanie
  gradienty overlay (~0 fps kosztu, działają z Sodium i vanilla). Klawisz **J**.
- **Anti CPU Bound w FPS MODE** — drabinka Skip Processor działa teraz w obu trybach
  (przełącznik `antiCpuBound`, domyślnie on): cienie entity → biome blend → particles → clouds →
  render scale → frame sim, z automatycznym powrotem przy zapasie.
- **Optymalizacje RAM** — przy zapełnieniu heapu ≥85% budżet rebuildów jest połówkowany zamiast
  dopuszczać do stutteru GC; opcjonalny cap `maxRamMb` z cooldownem. Zero alokacji w hot path.

### Zmienione
- Opis Modrinth: własne ikony PNG i banner (linkowane z repo), pełny opis 1.2.0.


## [1.1.0] - 2026-12-02 — Rendering improvements

### Zmienione
- **FULL USAGE jest teraz naprawdę pełnym użyciem**: zniesiony limit 24 rebuildów/tick
  (budżet nieograniczony) + podniesiona kwota rekompilacji 2 → 64. Więcej pracy na klatkę,
  szybsze domykanie geometrii.
- FPS MODE nie rusza kwoty rekompilacji (stabilność klatek), budżet adaptacyjny działa jak wcześniej.

### Dodane
- **Automatyczny benchmark in-game** (`-Pbench=<label>`): tworzy/otwiera świat SRBench,
  teleportuje po 10 deterministycznych waypointach (±3000), mierzy FPS w oknach
  load (3 s) i settle (5 s), zapisuje JSON w `run/spongerend-bench/` i zamyka grę.
- **Headless benchmark mesherów**: Rust vs Java (ten sam algorytm) vs naiwny face-mesher;
  Rust 1.38× szybszy od Javy przy identycznym wyniku, ~39 % mniej geometrii niż face-only.
- `docs/BENCHMARKS.md` — pełne tabele (mesher + Sodium vs SpongeRend: load/settle mean,
  median, worst min) z metodologią i zastrzeżeniami.


Wszystkie istotne zmiany SpongeRend. Format w duchu Keep a Changelog.

## [1.0.0] - 2026-12-01

### Dodane
- Rdzeń meshowania w Rust (`spongerend-core`): greedy mesher 16³ sekcji z paddingiem sąsiadów,
  culling frustum, zero-alloc JNI (`meshSectionInto`), critical regions, thread-local scratch.
- Adaptacyjny kontroler FPS: tryby **FULL USAGE** i **FPS MODE** (cel 15–240 FPS), budżet
  rebuildów chunków na tick z korektą po średniej klatek, rozgrzewka po wejściu do świata.
- **Skip Processor**: drabinka pomijania drogiej pracy (cienie → biome blend → particles →
  chmury → render scale → frame sim ×X) z detekcją CPU-bound i auto-przywracaniem.
- **Frame sim ×X** (1–10): renderowanie ułamka realnych klatek przy wspólnym blurze render scale.
- **Limity zasobów**: RAM (MB, GC z cooldownem), GPU % i VRAM % (odczyty przez nvidia-smi,
  tylko NVIDIA) z eskalacją Skip Processor po przekroczeniu.
- **Debug HUD**: tryb, FPS, 1% low, czas klatki z flagą CPU-BOUND, zużycie budżetu chunków,
  RAM/GPU/VRAM w MB, stan rdzenia Rust, wykres FPS „EKG" z linią celu. Auto-hitboxy tekstu
  (brak nakładania). Wszystkie widgety przeciągalne (tryb edycji G).
- **GUI ustawień** (klawisz O): własne widgety (suwaki, przełączniki, przyciski), suwaki
  target FPS, budżety, skala renderu, frame sim ×X, render/simulation distance, przełączniki
  tryb/Skip/HUD, strona „Zasoby...".
- Klawisze: V (tryb), O (GUI), G (edycja HUD).
- Mixiny dławiące kolejkę rebuildów bez utraty tasków (cancel na HEAD, zliczanie na RETURN)
  i pomiar czasu klatki (`Minecraft.runTick` TAIL).
- VisibilityWatchdog: per-chunk requeue przez vanilla `SectionUpdateTracker.setDirty`
  (bez globalnego re-renderu), pełny log.
- Benchmarks headless: Rust (`cargo run --release --bin bench`) i JNI end-to-end + symulacja
  kontrolera (JUnit).

### Bezpieczeństwo stabilności
- Naprawa „niewidocznych chunków": taski rebuildów nigdy nie są usuwane z kolejki bez wykonania;
  FPS_MODE nie rusza vanilla recompile quota; pełny reset render data tylko na prawdziwej
  ścieżce zmiany poziomu.
