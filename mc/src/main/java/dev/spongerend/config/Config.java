package dev.spongerend.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import dev.spongerend.SpongeRend;
import dev.spongerend.controller.PerfController;
import net.fabricmc.loader.api.FabricLoader;

/** User configuration, stored as JSON in {@code config/spongerend.json}. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** "FULL_USAGE" or "FPS_MODE". */
    public String mode = PerfController.Mode.FPS_MODE.name();
    /** FPS_MODE target in frames per second. */
    public int targetFps = 60;
    /** Maximum section rebuilds per tick (FULL_USAGE budget). */
    public int maxBudget = 24;
    /** Lower bound for FPS_MODE so the world never freezes. */
    public int minBudget = 2;
    /** Show the HUD overlay with mode, FPS graph and budget. */
    public boolean hud = true;
    /** Draw the FPS heartbeat graph (the text panel stays). */
    public boolean hudGraph = true;
    /** FPS_MODE also runs the Skip Processor ladder (anti CPU-bound relief). */
    public boolean antiCpuBound = true;
    /** Disable Minecraft's "reduce FPS when AFK" limiter (30 fps after minutes idle). */
    public boolean disableAfkFpsLimit = true;

    // Delta rendering: rebuild only sections that changed, in bounded batches.
    /** Coalesce/defer non-important section dirty updates. */
    public boolean deltaUpdates = true;
    /** Flush the delta queue every N client ticks. */
    public int deltaIntervalTicks = 2;
    /** Maximum section rebuild requests released per flush. */
    public int deltaBudget = 96;
    /** Requests older than this bypass the budget (starvation guard). */
    public int deltaMaxAgeTicks = 40;
    /** Pending-request cap; farthest requests are evicted first. */
    public int deltaQueueCap = 8192;
    /** Do not re-request the same section more often than this. */
    public int deltaCooldownTicks = 1;
    /** Metadata cache capacity (last build/access, hash, flags). */
    public int deltaCacheCap = 4096;

    // Light batching: far light checks are released every N ticks.
    /** Defer non-local light checks instead of running all of them per frame. */
    public boolean lightBatching = true;
    /** Release queued light checks every N client ticks. */
    public int lightIntervalTicks = 30;
    /** Maximum light checks released per flush. */
    public int lightBudget = 1024;
    /** Pending light-check cap; overflow passes through to vanilla. */
    public int lightQueueCap = 8192;
    /** Starved light checks are released even outside the nearest batch. */
    public int lightMaxAgeTicks = 90;
    /** Block radius around the player where light updates are never deferred. */
    public int lightNearRadius = 4;

    // In-game profiler: named time buckets for meshing, light, queue, upload.
    /** Record timings and write a periodic JSON report. */
    public boolean profiler = true;
    /** Report window in seconds. */
    public int profileIntervalSeconds = 30;
    /** Skip all-air and fully enclosed solid sections before vanilla compile. */
    public boolean sectionEarlyOuts = true;

    // FPS_MODE only: trade view distance for frame rate, never in FULL_USAGE.
    /** Let FPS_MODE lower render distance when below target. */
    public boolean adaptiveRenderDistance = true;
    /** Lowest render distance adaptive mode may choose. */
    public int minRenderDistance = 4;

    // LowQuality: render at a lower internal resolution and upscale.
    /** Force a lower internal render target (for example 67% = 720p on 1080p). */
    public boolean lowQuality = false;
    /** Internal resolution percentage used by LowQuality. */
    public int lowQualityScalePct = 67;

    /** Native temporal frame blend (SpongeMotion x2-ish); slight ghosting. */
    public boolean temporalBlend = false;

    // ShaderGuard (FULL_USAGE + Iris): trade view distance/resolution for FPS.
    public boolean shaderGuard = true;
    public int shaderMinFps = 30;
    /** Screen look preset: OFF, GOLDEN, CYAN, NOIR. */
    public String shades = "OFF";
    /** FULL_USAGE: auto-offload the CPU when it is the bottleneck (Skip Processor). */
    public boolean skipProcessor = true;
    /** Highest relief step the auto-tuner may use (0 = off, 5 = render scale on 1.20–26.1). */
    public int maxSkipLevel = 5;
    /** Load a small patch of chunks ahead of the player's movement (26.2+). */
    public boolean chunkPrefetch = true;
    /** How many chunks ahead the prefetch patch is placed (1–8). */
    public int prefetchDistance = 3;
    /** Hard FPS cap override (0 = use the vanilla 10–260 option). */
    public int maxFpsOverride = 0;
    /** How low the Skip Processor may scale the main render target, percent. */
    public int renderScalePct = 50;

    // Resource caps. 0 = no cap. GPU/VRAM caps need NVIDIA (nvidia-smi).
    /** Heap MB above which the mod runs GC (cooldown-limited). 0 = off. */
    public int maxRamMb = 0;
    /** GPU utilization percent above which Skip Processor escalates. */
    public int maxGpuPct = 0;
    /** VRAM/GPU memory used percent above which Skip Processor escalates. */
    public int maxVramPct = 0;
    /** GPU memory cap in MB (0 = off); works on NVIDIA and AMD. */
    public int maxVramMb = 0;
    /**
     * Legacy frame-sim multiplier. Kept for config compatibility; the
     * automatic framerate cap was removed because it produced a hard 30 fps
     * lock after idle. 1 = every frame real.
     */
    public int frameSimX = 1;

    // HUD widget positions (top-left corners, screen pixels). Draggable in
    // HUD edit mode (G) and settable from the settings GUI (O).
    public int panelX = 4;
    public int panelY = 4;
    public int graphX = 4;
    public int graphY = 126;

    /** Live-only: HUD edit mode (drag widgets with the mouse). Never persisted. */
    public transient boolean hudEditMode;

    public static Config load() {
        Path file = path();
        if (Files.notExists(file)) {
            Config fresh = new Config();
            fresh.save();
            return fresh;
        }
        try {
            String json = Files.readString(file);
            return GSON.fromJson(json, Config.class);
        } catch (Exception e) {
            SpongeRend.LOGGER.warn("Could not read {}, using defaults: {}", file, e.toString());
            return new Config();
        }
    }

    public void save() {
        Path file = path();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this));
        } catch (IOException e) {
            SpongeRend.LOGGER.warn("Could not write {}: {}", file, e.toString());
        }
    }

    public PerfController.Mode modeEnum() {
        try {
            return PerfController.Mode.valueOf(mode);
        } catch (IllegalArgumentException e) {
            return PerfController.Mode.FPS_MODE;
        }
    }

    /** Skip Processor's lowest allowed render scale, as a fraction (0.25..1). */
    public double topRenderScale() {
        return Math.max(0.25, Math.min(1.0, renderScalePct / 100.0));
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("spongerend.json");
    }
}
