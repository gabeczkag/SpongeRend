# Decisions

## 2026-12-01 — Auto-hitboxy tekstu + release 1.0.0 pod Modrinth
- Wybór: `TextLayout` (per-frame tracker prostokątów tekstu; kolizja → linia w dół, potem w prawo) dla HUD, własna reguła zawijania wartości suwaka pod etykietę przy kolizji; release 1.0.0: wygenerowana ikona 256px PNG, LICENSE (MIT), CHANGELOG.md, docs/MODRINTH.md (body opisu + checklist publikacji).
- Dlaczego: użytkownik zgłosił nakładanie się tekstów i chęć wyjścia na Modrinth; hitboxy rozwiązują klasę bugów nakładania niezależnie od języka/treści.
- Odrzucone: hardkodowane pozycje (łamie się przy tłumaczeniach i zmianach rozmiaru).


## 2026-12-01 — Przesuwalny HUD + natywne GUI ustawień
- Wybór: drag HUD przez mixin w `MouseHandler#onButton`/`#onMove` (tylko w trybie edycji G, pozycje w configu, zapis na release) + ekran ustawień na vanilla widgetach (`AbstractSliderButton`, `CycleButton.onOffBuilder`, natywne suwaki `OptionInstance.createButton` dla render/simulation distance), otwierany klawiszem O.
- Dlaczego: użytkownik chciał przesuwać każdy element i „native gui z kreską do ilu" — vanilla widgety wyglądają natywnie i dostały darmową logikę suwaka; mixin w MouseHandler daje realny drag bez własnego systemu zdarzeń.
- Odrzucone: drag bez trybu edycji (kolizje z klikami w świat), własny framework GUI.
- Uwaga: w 26.2 `setScreen` nazywa się `setScreenAndShow`; kategoria keybindów rejestruje się raz (duplikat = crash entrypointa).


## 2026-12-01 — Skip Processor i „fake frames"
- Wybór: Skip Processor (drabinka pomijania pracy: shadows → biome blend → particles → clouds → render scale 50%) z detekcją CPU-bound (frametime > 115% budżetu przez 60 ticków) i auto-revertem po 5 s zapasu.
- Dlaczego: użytkownik chciał „omijania CPU" — pomijanie drogiej pracy jest uczciwe i mierzalne; render scale to realny zysk FPS + naturalny blur upscalingu (płynność).
- Odrzucone: prawdziwy frame generation x10 — wymaga własnego pipeline'u shaderów na GPU (warp + blend klatek); nie da się tego uczciwie dostarczyć w Fabric modzie na Blaze3D bez przepisywania renderera (wariant B). HUD nie fałszuje licznika FPS.

## 2026-12-01 — Benchmark loop headless (pomiar, nie wrażenia)
- Wybór: deterministyczny bench w Rust (`cargo run --release --bin bench`) + benchmark JNI end-to-end i symulacja kontrolera jako test JUnit odpalany `gradlew test` (natives ładowane przez system property `spongerend.natives.path`, bez FabricLoadera).
- Dlaczego: użytkownik poprosił o prace headless z pomiarami; meshing to dominujący koszt renderowania chunków, który da się mierzyć bez okna. Realne FPS GPU nadal weryfikuje się w grze.
- Odrzucone: fabric-client-gametest-api (pełna symulacja klienta) — duży koszt poznawczy API 26.x, na razie niepotrzebne.

## 2026-12-01 — Optymalizacje rdzenia (iteracja pomiarowa)
- Wybór: reuse maski + skip pustych płaszczyzn + fast-path pustych sekcji (Rust: −26%); JNI zero-alloc `meshSectionInto` z critical regions i thread-local scratch (end-to-end: −30%, 4848 sections/s).
- Dlaczego: pomiary pokazały, że koszt jest w samym meshowaniu (4487 quadów/sekcję), nie w JNI; kolejne mikrooptymalizacje dawały <2% — stop.
- Odrzucone: rayon/SIMD — złożoność zależności vs <2% zysku przy obecnym profilu wejścia.

## 2026-12-01 — Culling frustum w rdzeniu
- Wybór: `cull_quads(quads, planes)` — konserwatywny test 6 płaszczyzn (wyrzuca quad tylko gdy wszystkie 4 rogi są poza jedną płaszczyzną), 84k sections/s.
- Dlaczego: "typowe rzeczy dla optymalizacji" — culling frustum to standard; konserwatywny test nigdy nie usuwa widocznej geometrii (klasy culling-bugów z poprzednich zmian nie dotyczą geometrii w Rust).


## 2026-12-01 — Target: Minecraft 26.2, Fabric, unobfuscated
- Wybór: Fabric Loader 0.20.1, Fabric API 0.161.0+26.2, Java 25, Loom `net.fabricmc.fabric-loom` (bez remapów — gra od 26.1 jest niezaciemniona).
- Dlaczego: wersja podana przez użytkownika ("26.2 fabric"); potwierdzone przez researchera (meta.fabricmc.net, Modrinth) i oficjalny szablon fabric-example-mod gałąź 26.2.
- Odrzucone: NeoForge (użytkownik wskazał Fabric), 26.3/26.4 (prośba mówi 26.2).

## 2026-12-01 — Podejście A, nie pełny zamiennik renderera
- Wybór: Fabric mod + rdzeń meshowania w Rust (JNI) + adaptacyjny kontroler FPS; brak pełnego zamiennika pipeline'u renderującego.
- Dlaczego: pełny renderer (wariant B) to miesiące pracy i niestabilny, eksperymentalny backend Vulkan w 26.2 — nie da się tego dostarczyć uczciwie w tej sesji. Podejście A daje działający, weryfikowalny mod.
- Odrzucone: czysto adaptacyjny mod bez Rust (wariant C) — traci sens prośby.

## 2026-12-01 — Punkty integracji: sekcja task queue, nie tekstury/modeli
- Wybór: dławienie na `SectionTaskDynamicQueue.poll(Vec3)` (RETURN + quota override) i pomiar czasu klatki na `Minecraft.runTick` TAIL.
- Dlaczego: to realne dźwignie przepustowości odbudowy chunków zgodne z opisem użytkownika ("FPS MODE obniża usage, chunki renderują się wolniej"); `MAX_RECOMPILE_QUOTA` jest inlinowany jako `iconst_2`, więc zamiast static accessor nadpisujemy instancję `recompileQuota` na HEAD poll.
- Odrzucone: mixin w `SectionCompiler` (meshowanie modeli/tekstur) — wymaga przepisania całego pipeline'u modeli; zaplanowane jako kolejny krok, opisane w README.

## 2026-12-01 — Naprawa buga „chunk niewidoczny" — cancel na HEAD, nie RETURN
- Wybór: budżet enforce'owany przez @Inject(HEAD, cancellable) w `SectionTaskDynamicQueue.poll` (cancel zanim vanilla usunie task), zliczanie na RETURN.
- Dlaczego: wcześniejszy inject na RETURN zamieniał wynik na null PO tym, jak vanilla usunął task z kolejki — task ginął bez wykonania i sekcja zostawała bez mesha. Cancel na HEAD zostawia taski w kolejce; HEAD i RETURN działają w obrębie monitora metody synchronized, więc sekwencja jest race-free.
- Dodatkowo: FPS_MODE nie rusza już vanilla recompile quota (-1) — głodzenie rekompilacji to druga przyczyna niewidocznych chunków; quota 64 tylko w FULL_USAGE.

## 2026-12-01 — VisibilityWatchdog z pełnym logiem
- Wybór: co 2 s skan `visibleSections()` (mesh == null && !wasPreviouslyEmpty → chunk not rendered), sprawdzenie sekcji gracza `isSectionCompiledAndVisible`, wymuszony pełny re-render `invalidateCompiledGeometry` z logiem „render re-run: ... (powód)" i potwierdzeniem „render re-run complete: all N visible sections rendered".
- Dlaczego: użytkownik zgłosił, że po zmianie trybu i po generacji świata chunki bywają niewidoczne i chce tego dowód w logach.
- Zabezpieczenia: check tylko gdy `hasRenderedAllSections()` (bez fałszywych trafień w trakcie ładowania), puste sekcje nie liczone, cooldown 10 s dla rebuildów z watchdogiem (przełącznik trybu zawsze rebuilduje).
- Wybór: FULL_USAGE buduje budżet = max (bez limitu tasków, quota 64), FPS_MODE trzyma budżet w [min, max] korygowany o średnią FPS z okna kroczącego (spadek natychmiastowy, wzrost 1 krok/s przy stabilnym zapasie).
- Dlaczego: spadek musi reagować szybko (oszczędza klatki), wzrost wolno (brak oscylacji).
- Odrzucone: PID regulator — przestrzeń stanów za mała, step logic wystarcza i jest testowalne.

## 2026-12-01 — Rdzeń Rust: 18³ padded greedy mesher
- Wybór: wejście to padded grid (rdzeń 16³ + warstwa sąsiadów), wyjście to scalone quady 15 floatów.
- Dlaczego: padding załatwia culling na granicach sekcji bez zależności od struktur Minecrafta; format quadów jest agnosticzny względem backendu (Blaze3D GL/Vulkan).
- Odrzucone: meshowanie z odpytywaniem świata przez JNI per block (kosztowne cross-boundary calls).

## 2026-12-01 — jni crate 0.22, eksport przez EnvUnowned
- Wybór: `EnvUnowned::with_env_no_catch` + `ThrowRuntimeExAndDefault.resolve`.
- Dlaczego: wymusza to API jni 0.22 (metody tablicowe są na `Env`, nie na `EnvUnowned`), catch_unwind chroni przed unwind przez granicę JNI.
