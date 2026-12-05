# SpongeRend

Optimized chunk-meshing engine core in Rust for Minecraft **1.20.1 – 26.3** (Fabric, 20 builds), plus an adaptive FPS controller with two modes:

- **FULL USAGE** — no throttling: chunk sections rebuild as fast as the engine allows, vanilla recompile quota raised 2 → 64, trading power for maximum chunk throughput.
- **FPS MODE** (default, target 60 FPS) — the controller watches a rolling window of real frame times and adapts the chunk-rebuild budget every tick. When frames dip below target it shrinks the budget (sections rebuild more slowly, usage drops); when there is stable headroom it grows it back one step per second. It never goes below the configured floor, so the world never freezes.

## Modes & controls

| Thing | Default | Where |
|---|---|---|
| Toggle mode | key **V** | in game, shows action-bar message |
| Mode | `FPS_MODE` | `config/spongerend.json` (`"mode": "FPS_MODE" \| "FULL_USAGE"`) |
| Target FPS | `60` | `config/spongerend.json` |
| Max rebuilds/tick (FULL_USAGE budget) | `24` | `config/spongerend.json` |
| Min rebuilds/tick (FPS_MODE floor) | `2` | `config/spongerend.json` |
| HUD overlay (mode, fps, budget, rust core state) | on | `config/spongerend.json` (`"hud": true`) |

## Architecture

```
native/                    Rust core (spongerend-core)
  └─ greedy mesher: 18³ padded block grid → merged quads, 8 unit tests
mc/                        Fabric mod (Java 25, unobfuscated 26.2, Loom, no remaps)
  ├─ controller/PerfController   adaptive budget logic (pure Java, 7 unit tests)
  ├─ config/Config               JSON config (config/spongerend.json)
  ├─ nativebridge/NativeBridge   JNI bridge: extracts + System.load's the .so
  └─ client/
     ├─ mixin/MinecraftFrameTimeMixin      records real frame time (runTick TAIL)
     ├─ mixin/SectionTaskDynamicQueueMixin quota override + per-tick task budget
     ├─ RenderThrottle                     shared render-thread state
     └─ HudOverlay                         HUD element via HudElementRegistry
```

How the throttle works: vanilla `SectionTaskDynamicQueue.poll(Vec3)` hands out chunk rebuild tasks. SpongeRend counts granted tasks per client tick against the controller's budget; once the budget is spent, `poll` reports nothing left until the next tick — sections render more slowly, frame time recovers. FULL USAGE removes the throttle entirely.

## LowQuality mode

Render at a lower internal resolution and upscale to the window: 67% ≈ 720p
on a 1080p screen. The final blit uses Minecraft's linear filter, so missing
pixels are interpolated from the four surrounding samples. It is a cheap
neighbor upscale, not DLSS/FSR. Toggle/slider in **O** settings; config
`lowQuality` / `lowQualityScalePct`. Skip Processor can only lower the scale
further, never raise it above LowQuality.

**26.2+ caveat:** the new frame graph forces a window-sized main render target
on every frame. Resizing it from a tick handler is undone immediately and
caused two texture reallocations per frame, so LowQuality/render-scale is
disabled on 26.2 until the world is rendered into a separate low-res target.
Older nodes (1.20.1–26.1) still use it. This also removed the per-frame
`render scale:` log spam and the hidden reallocation cost.

## SpongeMotion (soft motion frames)

Native post-chain in SpongeRend, no shaderpack edit: it keeps the previous raw
world frame and blends a lightly blurred copy into the current one where the
image actually changed. Static scenes stay sharp; camera motion gets a softer
"in-between" look. It is a temporal blend, not real MEMC/frame generation: it
does not raise FPS and can ghost on fast pans or teleports. Toggle in **O**
settings (`SpongeMotion`) or `temporalBlend` in config. Alpha is intentionally
low (0.28) and the shader has a high-difference cutoff so teleports do not
leave a full-screen double image. It runs after Iris's final pass, so Sodium +
Iris + shaders keep working.

## Bundled Greedy Meshing (1.21–26.3)

SpongeRend builds for 1.21–26.3 bundle **Greedy Meshing Mod 0.6.3** (MIT,
Sierra) as a nested jar. It merges eligible opaque full-cube faces and gave
+32% loaded FPS on the Sodium test (323 → 426). Disable it in
`config/greedy_meshing.json`; 1.20.x builds do not bundle it.
See `THIRD_PARTY_NOTICES.md`.

## FPS_MODE adaptive render distance

In FPS_MODE, when the rolling FPS stays below the target, SpongeRend lowers
render distance one chunk at a time (down to `minRenderDistance`, default 4)
and restores it after 5 s of headroom. FULL_USAGE never changes view distance.
Disable with `adaptiveRenderDistance=false`; benchmark runs ignore it.

## Profiling

Built-in buckets for meshing, light, queue and GPU upload; JSON report every
30 s in `run/spongerend-profile.json`. See [`docs/PROFILING.md`](docs/PROFILING.md).
The first measurements show `mesh.compile` dominating; the scheduler is <1%.

## Building (20 versions: 1.20.1 → 26.3)

Requirements: Rust, any JDK to run Gradle (per-version JDKs are auto-downloaded by the toolchain), network.

One codebase, one command, one jar per Minecraft version (Stonecutter nodes):
per-version settings live in `mc/versions/<version>/gradle.properties`; version-specific
code uses `//? if` conditionals (26.x is unobfuscated, older versions ride
`fabric-loom-remap` with Mojang mappings).

```bash
cd native && cargo test && cargo build --release
cd ../mc && ./gradlew buildAndCollect   # tests + jar per version, collected into build/libs
./gradlew runClient                     # launches the ACTIVE version's client (26.2)
```

## Publishing to Modrinth

```bash
export MODRINTH_TOKEN=...   # modrinth.com/settings/pats, scope: WRITE_VERSIONS
cd mc && ../upload-modrinth.sh all        # or: ../upload-modrinth.sh 26.2
```

Each manifest entry becomes one Modrinth version with its own game_versions list
(edit `MANIFEST` in `upload-modrinth.sh` when adding version nodes).

## Resource caps (RAM / GPU memory)

Przycisk **Limity zasobów...** w GUI (O) otwiera progi:

- **Limit RAM (MB)** — twardy próg heapu w MB; po przekroczeniu mod wywołuje GC z cooldownem 30 s. Sufit heapu ustawia launcher (`-Xmx`), więc UI pokazuje `użyte / max MB`.
- **Limit GPU (%)** — utilization GPU; na NVIDIA czytany z `nvidia-smi`, na AMD z `/sys/class/drm/card*/device/gpu_busy_percent`.
- **Limit pamięci GPU (MB)** — twardy cap w MB. NVIDIA: `nvidia-smi`; AMD: `mem_info_vram_*`, a na APU także wspólny pool `mem_info_gtt_*` (np. 512 MB carve-out + ~3,6 GB GTT = ~4,1 GB budżetu). Stary `maxVramPct` jest migrowany do MB przy pierwszym otwarciu.

Przekroczenie progu przez 2 s eskaluje drabinkę odciążania (cienie → biome blend → particles → chmury), a log jest ograniczony do jednej linii na 5 s. W HUD: `RAM N% (użyte/max MB)` oraz `GPU N% · memory użyte/total MB` — czerwone, gdy poza limitem. Przycisk **Wyłącz limity** zeruje wszystkie progi.

## Sterowanie i GUI

| Klawisz | Akcja |
|---|---|
| **V** | przełącz tryb (Pełna moc / Oszczędzanie FPS) |
| **O** | **GUI ustawień** (własne widgety) |
| **G** | **tryb edycji HUD** — przeciągaj widgety myszką |

GUI ustawień (O) ma trzy karty: **Wydajność** (cel FPS, przebudowy max/min na tick, auto-odciążanie, HUD), **Obraz** (skala renderu 1.20–26.1, niższa rozdzielczość, SpongeMotion, auto shadery) i **Świat i HUD** (zasięg renderowania/symulacji, tryb oszczędny, przeciąganie HUD, limity zasobów). Przycisk **Zaawansowane...** dodaje cap drabinki odciążania (0–4/5), minimalny zasięg, próg FPS dla ShaderGuard oraz przełączniki delta/light/profiler. Wszystko aplikuje się na żywo i zapisuje do `config/spongerend.json` po zamknięciu; suwaki startują z aktualnych wartości configu, nie z domyślnych 50%.

Tryb edycji HUD (G): widgety (panel tekstowy i wykres EKG) dostają różowe obrysy — chwytasz lewym przyciskiem i przeciągasz gdzie chcesz; pozycja zapisuje się po puszczeniu (też do configu). Każdy widget niezależnie.

## Auto-odciążanie (FULL USAGE) i render scale

W FULL USAGE działa **auto-odciążanie** (dawniej Skip Processor): gdy CPU jest wąskim gardłem (czas klatki > 115% budżetu przez 3 s próby), mod **pomija** drogie per-frame prace po kolei, z logiem i auto-przywracaniem po 5 s niskiego obciążenia:

1. entity shadows off → 2. biome blend 1 → 3. particles minimal → 4. clouds off → 5. **render scale 50%** (mniej pikseli, blur upscalingu = płynność; na 26.2+ ten krok jest pomijany, bo frame graph wymusza pełny main target — patrz sekcja LowQuality).

Render scale to realna dźwignia FPS działająca jak upscaling na wersjach 1.20.1–26.1: klatka renderowana w połowie rozdzielczości i skalowana w górę. Prawdziwego *frame generation x10* (wykrywanie ruchu i generowanie klatk pośrednich na GPU) w Fabric modzie zrobić się nie da bez własnego pipeline'u shaderów — render scale + stabilny frametime to najbliższy uczciwy odpowiednik. Na 26.2+ działa **SpongeMotion** (soft blend), który oszukuje oko bez zmiany rozdzielczości.

Debug HUD (lewy górny róg, `hud: true` w configu): tryb (`Pełna moc` / `Oszczędzanie FPS`), FPS i `1% low`, czas klatki z etykietą `limit CPU`, chunki/tick, RAM, kolejka/światło, GPU i pamięć GPU (AMD/NVIDIA) oraz stan auto-odciążania (`krok 3/4`).

## Promo

- `showcase/spongerend_promo.mp4` — 20-second trailer rendered in Blender with MCprep assets
  (real 1.20.1 textures and the MCprep player rig): Steve skips slow mods, installs SpongeRend,
  the meadow builds around him, POV look, 60 FPS celebration.
- `web/showcase.html` — the interactive Three.js version (open in a browser).

## 1.3.0 — Delta rendering (50+ optimizations)

- Tylko zmienione sekcje, dedup + priorytety + batch 96/2 ticki
- Light batching: lokalne od razu, dalsze co 30 ticków
- Load-aware budget (brak 20 s ogona) i koniec 30 fps capa po bezczynności
- Pełna lista: [`docs/DELTA_RENDERING.md`](docs/DELTA_RENDERING.md)

## 1.2.0 — Rendering improvements

- **SpongeShades** — presety Golden Hour / Cyan Night / Noir (~0 fps, klawisz J)
- **Anti CPU Bound** także w FPS MODE — pełna drabinka odciążenia
- **Optymalizacje RAM** — heap-aware budżet, brak stutteru GC

## Benchmarks (pomiary)

Pełny raport: [`docs/BENCHMARKS.md`](docs/BENCHMARKS.md) — meshery (Rust vs Java: 1.38×) i gra
(Sodium 0.9.2 vs FPS MODE: +30 % settle FPS na testowym laptopie).

## Headless benchmarks

No window needed — engine-side numbers, all reproducible:

```bash
cd native && cargo run --release --bin bench                       # pure Rust core
cd mc && JAVA_HOME=... ./gradlew test --tests "dev.spongerend.bench.*"   # JNI end-to-end + controller sim
```

Measured (linux-x86_64, Ryzen desktop, deterministic input, 4000/200 sections):

| Metric | Baseline | After optimization | Δ |
|---|---|---|---|
| Rust `mesh_greedy` | 0.113 ms/section (8836/s) | 0.084 ms/section (11 885/s) | −26% |
| Java JNI end-to-end | 0.295 ms/section (3394/s) | 0.206 ms/section (4848/s) | −30% |
| Zero-alloc `meshSectionInto` vs `meshSection` | — | −27% per call | |
| Frustum `cull_quads` | 0.012 ms/section (84 000/s) | — | 10× cheaper than meshing |
| Controller sim (60 s, real mesh costs) | — | converges to 61–62 fps @ target 60 | |

Optimizations applied in the loop: single reusable mask buffer + empty-slice skip + empty-section fast path (Rust), zero-alloc JNI with critical regions and thread-local scratch reuse, and the adaptive controller driving the budget with the real measured costs. The meshing budget (480 sections/s) has ~25× headroom on this machine.

### Headless render (no window)

Do testów renderu, post-effectów i zrzutów bez pokazywania okna na pulpicie:

```bash
cd mc
scripts/install-xvfb-local.sh                 # jednorazowo, bez roota (Ubuntu/Debian)
scripts/headless-client.sh 26.2 motion_test   # benchmark + zrzuty co 10 s
HEADLESS_GAME_SHOTS=1 HEADLESS_SHOTS=0 \
  scripts/headless-client.sh 26.2 motion_test # zrzut z gry po pełnym wczytaniu
```

Skrypt uruchamia prywatny **Xvfb** + Mesa llvmpipe, więc renderuje prawdziwe
klatki, ale nie pokazuje okna. Zrzuty i log trafiają do
`mc/versions/<wersja>/run/headless/<label>-<czas>/`; zrzuty z gry (po pełnym
wczytaniu, z HUD-em) do `mc/versions/<wersja>/run/spongerend-bench/`.
To narzędzie do testów poprawności, **nie do pomiaru FPS** — llvmpipe jest
software'owym rendererem. Wydajność mierz na sprzęcie z oknem.

## Pregen (Horizon-style)

`/spongerend pregen <radius>` generuje, oświetla i zapisuje chunk w kwadracie
wokół gracza, zanim tam dojdziesz; później świat wczytuje się z dysku zamiast
generować. To port pomysłu z Horizon `crates/horizon-client/src/pregen.rs`
(strips/bands, ograniczona pamięć, postęp), ale worldgen zostaje vanilla —
Rustowy generator Horizon nie da się wpiąć do Fabric bez zastąpienia całego
serwera i modów worldgen.

```text
/spongerend pregen 512          # kwadrat, promień 512 bloków (~1k chunków)
/spongerend pregen 512 circle   # koło
/spongerend pregen status       # postęp, chunks/s, ETA
/spongerend pregen pause        # / resume, / cancel
```

Wymaga cheatów w singleplayer albo uprawnień operatora (poziom 2). Na testowym
laptopie 1089 chunków zajęło ~73 s (~15 chunków/s). Pregen nie skraca pierwszego
wejścia do świata (tam nadal dominują advancements i kompilacja shaderów), ale
usuwa pop-in podczas eksploracji i teleportów.

## Chunk prefetch (26.2+, singleplayer)

`chunkPrefetch` (domyślnie on) ładuje na serwerze integrated mały **3×3 patch**
kilka chunków przed kierunkiem ruchu gracza, z ticketem wygasającym po 5 s.
Gdy dojedziesz na miejsce, chunk jest już wygenerowany i oświetlony, więc nie
blokuje serwera. `prefetchDistance` (1–8, domyślnie 3) ustawiasz w
**O → Zaawansowane → Odległość prefetchu**; toggle **Chunk prefetch** wyłącza
całość.

To nie przyspiesza samego vanilla worldgenu — ukrywa jego latency. Surowa
generacja w teście to ~15 chunków/s; prefetch po prostu generuje z wyprzedzeniem.
Działa w singleplayer/integrated server (client-side mod); na zdalnym serwerze
musiałby być zainstalowany po stronie serwera.

## Visibility watchdog (render re-run)

Every 2 s the mod verifies the render state and logs everything:

```
chunk [12 -4 7] not rendered
render re-run: rebuilding all section geometry (3 chunk(s) not rendered)
render re-run: level-style reset (dispose + lazy re-create)   # mode switch only
render re-run complete: all 214 visible sections rendered
```

Switching modes (key **V**) is treated like a fresh level load: `resetLevelRenderData()` disposes the section dispatcher, view area and occlusion graph, and `invalidateCompiledGeometry(...)` re-creates them lazily — the same path vanilla uses after a dimension change — so nearby chunks rebuild from zero. Watchdog-triggered re-runs have a 10 s cooldown and never count legitimately-empty sections (`wasPreviouslyEmpty`), so they cannot loop.

## Honest scope notes

- The Rust greedy mesher is a complete, tested engine (quad merging, section-boundary culling via padded neighbor layers, JNI bridge, bundled in the jar). Wiring it in as a *replacement* for vanilla's whole model/texture pipeline (à la full Sodium) is the big next step; today it ships as the native core with the throttle + FPS controller doing the real in-game work.
- FPS MODE optimizes what a mod can control from outside the frame loop: chunk rebuild scheduling. It cannot undo GPU work a frame has already submitted.
- Native library is built and bundled for **linux-x86_64**; on other platforms the mod loads without the core and degrades gracefully (HUD shows `rust core: off`).
