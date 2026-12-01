# SpongeRend — skrypt do InVideo AI

## 1. Prompt do wklejenia w pole „generate video"

> Create a 30-second tech promo video for "SpongeRend", a Minecraft performance mod. Style: dark cinematic tech trailer mixed with blocky Minecraft visuals, cyan and yellow accent colors, fast but readable pacing, energetic electronic music. Story: a Minecraft Steve character browses a Modrinth-style mod app, skips slow mods, installs SpongeRend, and the world builds around him in seconds; he looks around in awe at a smooth 60 FPS world. On-screen text: "Your FPS called. It wants SpongeRend." / "Rust-powered chunk meshing" / "Skip the slow mods" / "60 FPS. Locked." / "Download on Modrinth". Voiceover: confident, short sentences. End with a call to action.

## 2. Scenopis (30 s, 16:9, 1080p)

| # | Czas | Obraz | Tekst na ekranie | Voiceover |
|---|------|-------|------------------|-----------|
| 1 | 0–3 s | Ciemne tło, migające wykresy FPS spadają do 22; czerwone „LAG" | **Your FPS called.** | Your FPS called. It's not happy. |
| 2 | 3–7 s | Steve w blokowym świecie przewija panel aplikacji Modrinth; karty modów lecą, czerwone pieczątki „SKIPPED" | **Skip the slow mods.** | OptiFine? Skipped. Shaders? Skipped. |
| 3 | 7–11 s | Karta „SpongeRend" świeci na złoto; klik; pasek instalacji wypełnia się w sekundę | **Rust-powered core.** | Then he finds it. SpongeRend. A rendering core written in Rust. |
| 4 | 11–17 s | Świat wyrasta wokół Steve'a falami: trawa, drzewa, kamień — z rozmachem jak w trailerze | **Chunks rebuilt in 0.2 ms.** | Chunks rebuild in a fraction of a millisecond. The world just… appears. |
| 5 | 17–23 s | POV: Steve rozgląda się po gęstym, gładkim świecie; kamera odlatuje i pokazuje całość | **60 FPS. Locked.** | Sixty frames. Locked. Every tick. |
| 6 | 23–27 s | Steve skacze, confetti, wielki znaczek „60 FPS ✓", tryby FULL USAGE / FPS MODE | **FULL USAGE · FPS MODE** | Full usage when you want power. FPS mode when you want calm. |
| 7 | 27–30 s | Logo SpongeRend + link do Modrinth; kurz opada | **SpongeRend — Download on Modrinth** | SpongeRend. Download it on Modrinth. |

## 3. Ustawienia w InVideo

- Format: **16:9**, 1080p, ~30 s (można też zrobić 9:16 pod Shorts/TikTok — skróć do 20 s, wytnij scenę 6).
- Muzyka: energiczny synthwave / electronic tech, tempo ~120 BPM, drop w scenie 4.
- Lektor: męski, pewny, spokojny („confident, warm, tech-reviewer").
- Napisy: duże, bold, żółte akcenty (#FDE047) i cyan (#22D3EE), tło ciemne (#0A0E14).
- Przejścia: szybkie cięcia + 2–3 błyski (scena 3 i 4), zero wolnych dissolve'ów.

## 4. Ważne przy generowaniu

- InVideo nie zna moda — **wszystkie fakty są w scenopisie**; w promptcie nie każ mu „wiedzieć", tylko odegraj sceny.
- Do scen 2–5 najlepiej **wgrać własne materiały**: nagranie animacji `web/showcase.html` (nagraj ekran) albo gameplay z moda (FHD, 60 fps) — AI podmieni tylko tło/okładki, a autentyczność zostaje.
- W scenie 5 użyj prawdziwego zrzutu HUD SpongeRend (panel + wykres EKG) jeśli masz — to buduje zaufanie.
- Link CTA: https://modrinth.com/mod/spongerend (po zatwierdzeniu projektu).
- Nie obiecuj „+300% FPS" — mów konkretnie: „stable 60 FPS", „chunks in 0.2 ms", bo to mamy zmierzone.

## 5. Wersja 9:16 (Shorts/TikTok, 20 s)

| # | Czas | Obraz | Tekst |
|---|------|-------|-------|
| 1 | 0–2 s | FPS spada, czerwony lag | **POV: twoje 22 FPS** |
| 2 | 2–6 s | Steve skipuje mody | **skip. skip. skip.** |
| 3 | 6–10 s | Instalacja SpongeRend, świat wyrasta | **Rust core → 0.2 ms/chunk** |
| 4 | 10–15 s | POV po świecie, 60 FPS | **60 FPS. locked.** |
| 5 | 15–20 s | Logo + CTA | **SpongeRend — Modrinth** |

Voiceover skrócony: „Your FPS called. SpongeRend answers. Rust core, instant chunks, sixty frames. Locked. Download on Modrinth."
