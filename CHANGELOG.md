# Changelog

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
