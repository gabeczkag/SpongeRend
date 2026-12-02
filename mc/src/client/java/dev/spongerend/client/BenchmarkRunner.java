package dev.spongerend.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import dev.spongerend.SpongeRend;
import dev.spongerend.controller.PerfController;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

/**
 * Automated benchmark runner (enabled with -Dspongerend.benchmark=&lt;label&gt;).
 *
 * <p>Joins the pre-generated singleplayer world (quickPlay), then teleports
 * the player to deterministic random waypoints with server commands and
 * measures FPS in two windows per waypoint: {@code load} (first 3 s while
 * chunks generate/compile) and {@code settle} (next 4 s once the world is
 * quiet). Writes {@code run/spongerend-bench/<label>.json} and quits.</p>
 *
 * <p>Pair with {@code -Dspongerend.benchmark.passive=true} to run with this
 * mod's throttling and Skip Processor disabled (baseline / Sodium runs).</p>
 */
final class BenchmarkRunner {
    private static final int LOAD_TICKS = 60;   // 3 s
    private static final int SETTLE_TICKS = 120; // 5 s
    private static final int STARTUP_TICKS = 60; // let the world settle after join
    private static final int WAYPOINTS = 10;
    private static final long SEED = 20261202L;

    private static boolean finished;

    private final String label;
    private final boolean passive;
    private int ticks;
    private int wpIndex;
    private boolean requestedWorld;
    private int windowTick;
    private boolean inLoad = true;
    private boolean teleported;
    private final List<double[]> loadSamples = new ArrayList<>();
    private final List<Double> fpsLoad = new ArrayList<>();
    private final List<Double> fpsSettle = new ArrayList<>();
    private final List<long[]> waypointResults = new ArrayList<>();
    private Path outDir;

    BenchmarkRunner(String label, boolean passive) {
        this.label = label;
        this.passive = passive;
    }

    boolean isPassive() {
        return passive;
    }

    void tick(Minecraft mc) {
        if (finished) {
            return;
        }
        if (mc.level == null) {
            ticks++;
            if (ticks % 20 == 0) {
                SpongeRend.LOGGER.info("benchmark[{}]: waiting (tick {}, screen={})", label, ticks,
                        mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getSimpleName());
            }
            // Open the pre-generated benchmark world from the title screen.
            if (!requestedWorld && ticks > 60 && mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen) {
                requestedWorld = true;
                SpongeRend.LOGGER.info("benchmark[{}]: opening BenchWorld…", label);
                try {
                    var settings = new net.minecraft.world.level.LevelSettings(
                            "SRBench",
                            net.minecraft.world.level.GameType.CREATIVE,
                            net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT,
                            true,
                            net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(
                            "SRBench",
                            settings,
                            net.minecraft.world.level.levelgen.WorldOptions.defaultWithRandomSeed(),
                            provider -> net.minecraft.world.level.levelgen.presets.WorldPresets.createNormalWorldDimensions(provider),
                            mc.gui.screen());
                } catch (Throwable t) {
                    SpongeRend.LOGGER.error("benchmark[{}]: createFreshLevel threw {}", label, t.toString());
                }
            }
            return;
        }
        if (mc.player == null || !mc.hasSingleplayerServer()) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        if (outDir == null) {
            outDir = mc.gameDirectory.toPath().resolve("spongerend-bench");
            try {
                Files.createDirectories(outDir);
            } catch (IOException e) {
                SpongeRend.LOGGER.error("benchmark: cannot create output dir: {}", e.toString());
            }
            mc.options.renderDistance().set(8);
            mc.options.simulationDistance().set(8);
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack(), "gamemode spectator @p");
            SpongeRend.LOGGER.info("benchmark[{}]: joined, starting in {} ticks (passive={})",
                    label, STARTUP_TICKS, passive);
        }

        ticks++;
        if (ticks < STARTUP_TICKS) {
            return;
        }
        if (wpIndex >= WAYPOINTS) {
            finish();
            return;
        }

        if (!teleported) {
            long[] wp = waypoint(wpIndex);
            String cmd = String.format(Locale.ROOT, "tp @p %d 120 %d", wp[0], wp[1]);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd);
            double fps = SpongeRendClient.CONTROLLER.currentFps();
            SpongeRend.LOGGER.info("benchmark[{}]: waypoint {}/{} at ({}, {}) fps={}",
                    label, wpIndex + 1, WAYPOINTS, wp[0], wp[1], Math.round(fps));
            teleported = true;
            windowTick = 0;
            inLoad = true;
            return;
        }

        double fps = SpongeRendClient.CONTROLLER.currentFps();
        if (inLoad) {
            fpsLoad.add(fps);
            if (++windowTick >= LOAD_TICKS) {
                inLoad = false;
                windowTick = 0;
            }
        } else {
            fpsSettle.add(fps);
            if (++windowTick >= SETTLE_TICKS) {
                long[] wp = waypoint(wpIndex);
                waypointResults.add(new long[] { wp[0], wp[1], Math.round(avg(fpsLoad)), Math.round(min(fpsLoad)),
                        Math.round(avg(fpsSettle)), Math.round(min(fpsSettle)) });
                fpsLoad.clear();
                fpsSettle.clear();
                teleported = false;
                wpIndex++;
            }
        }
    }

    private static long[] waypoint(int index) {
        long s = SEED + index * 7919L;
        int x = (int) (((s = s * 6364136223846793005L + 1442695040888963407L) >>> 33) % 6000) - 3000;
        int z = (int) (((s = s * 6364136223846793005L + 1442695040888963407L) >>> 33) % 6000) - 3000;
        return new long[] { x, z };
    }

    private static double avg(List<Double> xs) {
        return xs.isEmpty() ? 0 : xs.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    private static double min(List<Double> xs) {
        return xs.isEmpty() ? 0 : xs.stream().mapToDouble(Double::doubleValue).min().orElse(0);
    }

    private void finish() {
        finished = true;
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        var root = new java.util.LinkedHashMap<String, Object>();
        root.put("label", label);
        root.put("passive", passive);
        root.put("mode", SpongeRendClient.CONTROLLER.mode().name());
        root.put("targetFps", SpongeRendClient.CONFIG.targetFps);
        root.put("native", dev.spongerend.nativebridge.NativeBridge.isAvailable());
        var wps = new ArrayList<Object>();
        double loadAvgAll = 0, settleAvgAll = 0;
        for (long[] w : waypointResults) {
            var m = new java.util.LinkedHashMap<String, Object>();
            m.put("x", w[0]);
            m.put("z", w[1]);
            m.put("loadAvgFps", w[2]);
            m.put("loadMinFps", w[3]);
            m.put("settleAvgFps", w[4]);
            m.put("settleMinFps", w[5]);
            wps.add(m);
            loadAvgAll += w[2];
            settleAvgAll += w[4];
        }
        root.put("waypoints", wps);
        root.put("loadAvgFps", Math.round(loadAvgAll / Math.max(1, waypointResults.size())));
        root.put("settleAvgFps", Math.round(settleAvgAll / Math.max(1, waypointResults.size())));
        try {
            Path file = outDir.resolve(label + ".json");
            Files.writeString(file, gson.toJson(root));
            SpongeRend.LOGGER.info("benchmark[{}]: report written to {}", label, file);
        } catch (IOException e) {
            SpongeRend.LOGGER.error("benchmark[{}]: write failed: {}", label, e.toString());
        }
        SpongeRend.LOGGER.info("benchmark[{}]: done (load avg {} fps, settle avg {} fps), quitting",
                label, Math.round(loadAvgAll / Math.max(1, waypointResults.size())),
                Math.round(settleAvgAll / Math.max(1, waypointResults.size())));
        System.exit(0);
    }
}
