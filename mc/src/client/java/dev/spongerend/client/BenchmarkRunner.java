//? if >=26.2 <26.3 {
package dev.spongerend.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import dev.spongerend.SpongeRend;
import dev.spongerend.client.ChunkPrefetch;
import dev.spongerend.client.gui.AdvancedSettingsScreen;
import dev.spongerend.client.gui.ResourceSettingsScreen;
import dev.spongerend.client.gui.SpongeRendSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;

/**
 * Automated benchmark runner (-Dspongerend.benchmark=<label>).
 *
 * <p>Creates/opens the SRBench flat-ish world, then per waypoint:</p>
 * <ol>
 *   <li>teleports the player to a deterministic far coordinate with the
 *       camera looking straight down ({@code /tp ... 0 90});</li>
 *   <li>measures <b>time to first chunk</b>: ticks until the section under
 *       the player is compiled and visible;</li>
 *   <li>measures <b>time to full load</b>: ticks until the render queue is
 *       empty ({@code hasRenderedAllSections});</li>
 *   <li>records FPS for 3 s <em>after</em> the world is fully rendered, so the
 *       number reflects a completely loaded scene, not missing geometry.</li>
 * </ol>
 *
 * <p>Reports per-waypoint JSON in {@code run/spongerend-bench/<label>.json}
 * and quits. Passive mode keeps this mod out of the render path.</p>
 */
final class BenchmarkRunner {
    private static final int FIRST_CHUNK_CAP = 300;  // 15 s
    private static final int FULL_LOAD_CAP = 400;    // 20 s
    private static final int LOADED_FPS_TICKS = 100; // 5 s
    private static final int STARTUP_TICKS = 60;
    private static final int WAYPOINTS = 10;
    private static final long SEED = 20261202L;

    private static boolean finished;

    private final String label;
    private final boolean passive;
    private boolean requestedWorld;
    private int ticks;
    private int wpIndex;
    private boolean teleported;
    private int stage; // 0 tp'd/wait first chunk, 1 wait full load, 2 fps window
    private int stableTicks;
    private int stageTicks;
    private int firstChunkTicks;
    private int fullLoadTicks;
    private boolean shotDone;
    private boolean uiPreview;
    private boolean pregenStarted;
    private boolean uiOpened;
    private int uiTicks;
    private final List<Double> fpsLoaded = new ArrayList<>();
    private final List<long[]> results = new ArrayList<>();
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
            if (ticks % 40 == 0) {
                SpongeRend.LOGGER.info("benchmark[{}]: waiting (tick {}, screen={})", label, ticks,
                        mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getSimpleName());
            }
            if (!requestedWorld && ticks > 60 && mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen) {
                requestedWorld = true;
                SpongeRend.LOGGER.info("benchmark[{}]: creating SRBench world…", label);
                try {
                    var settings = new net.minecraft.world.level.LevelSettings(
                            "SRBench",
                            net.minecraft.world.level.GameType.SPECTATOR,
                            net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT,
                            true,
                            net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(
                            "SRBench",
                            settings,
                            new net.minecraft.world.level.levelgen.WorldOptions(SEED, true, false),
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
            uiPreview = Boolean.getBoolean("spongerend.benchmark.ui");
            try {
                Files.createDirectories(outDir);
            } catch (IOException e) {
                SpongeRend.LOGGER.error("benchmark[{}]: cannot create output dir: {}", label, e.toString());
            }
            int rd = Integer.getInteger("spongerend.benchmark.renderDistance", 8);
            mc.options.renderDistance().set(rd);
            mc.options.simulationDistance().set(8);
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            double forcedScale = Double.parseDouble(System.getProperty("spongerend.benchmark.renderScale", "0"));
            if (forcedScale > 0.1 && forcedScale < 1.0) {
                var target = mc.gameRenderer.mainRenderTarget();
                int w = Math.max(1, (int) (target.width * forcedScale));
                int h = Math.max(1, (int) (target.height * forcedScale));
                target.resize(w, h);
                SpongeRend.LOGGER.info("benchmark[{}]: forced render scale {} ({}x{})", label, forcedScale, w, h);
            }
            SpongeRend.LOGGER.info("benchmark[{}]: joined SRBench (passive={})", label, passive);
            if (System.getProperty("spongerend.prefetch.test") != null) {
                var players = server.getPlayerList().getPlayers();
                if (!players.isEmpty()) {
                    ChunkPrefetch.testTicket(server.overworld(), players.get(0), 3);
                }
            }
        }
        String pregenRadius = System.getProperty("spongerend.pregen.test");
        if (pregenRadius != null && !pregenStarted) {
            pregenStarted = true;
            String cmd = "spongerend pregen " + pregenRadius;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd);
            SpongeRend.LOGGER.info("benchmark[{}]: pregen test '{}'", label, cmd);
        }

        if (ticks++ < STARTUP_TICKS) {
            return;
        }
        if (uiPreview) {
            uiTicks++;
            if (!uiOpened) {
                uiOpened = true;
                mc.setScreenAndShow(new SpongeRendSettingsScreen(null));
                SpongeRend.LOGGER.info("benchmark[{}]: UI preview opened", label);
            } else if (uiTicks == 6) {
                File file = outDir.resolve(label + "-ui.png").toFile();
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                    try {
                        image.writeToFile(file);
                        SpongeRend.LOGGER.info("benchmark[{}]: UI screenshot {}", label, file);
                    } catch (IOException e) {
                        SpongeRend.LOGGER.warn("benchmark[{}]: UI screenshot failed: {}", label, e.toString());
                    } finally {
                        image.close();
                    }
                });
            } else if (uiTicks == 8) {
                mc.setScreenAndShow(new ResourceSettingsScreen(null));
            } else if (uiTicks == 14) {
                File file = outDir.resolve(label + "-resources.png").toFile();
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                    try {
                        image.writeToFile(file);
                        SpongeRend.LOGGER.info("benchmark[{}]: resource screenshot {}", label, file);
                    } catch (IOException e) {
                        SpongeRend.LOGGER.warn("benchmark[{}]: resource screenshot failed: {}", label, e.toString());
                    } finally {
                        image.close();
                    }
                });
                mc.setScreenAndShow(new AdvancedSettingsScreen(null));
            } else if (uiTicks == 20) {
                File file = outDir.resolve(label + "-advanced.png").toFile();
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                    try {
                        image.writeToFile(file);
                        SpongeRend.LOGGER.info("benchmark[{}]: advanced screenshot {}", label, file);
                    } catch (IOException e) {
                        SpongeRend.LOGGER.warn("benchmark[{}]: advanced screenshot failed: {}", label, e.toString());
                    } finally {
                        image.close();
                    }
                });
            } else if (uiTicks >= 24) {
                mc.setScreenAndShow(null);
                uiPreview = false;
            }
            return;
        }
        if (wpIndex >= WAYPOINTS) {
            finish();
            return;
        }

        if (!teleported) {
            long[] wp = waypoint(wpIndex);
            // look straight down: pitch 90 standardizes the view on the terrain below
            String cmd = String.format(Locale.ROOT, "tp @p %d 120 %d 0 90", wp[0], wp[1]);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd);
            teleported = true;
            stage = 0;
            stageTicks = 0;
            stableTicks = 0;
            firstChunkTicks = -1;
            fullLoadTicks = -1;
            shotDone = false;
            fpsLoaded.clear();
            SpongeRend.LOGGER.info("benchmark[{}]: waypoint {}/{} at ({}, {})", label, wpIndex + 1, WAYPOINTS, wp[0], wp[1]);
            return;
        }

        stageTicks++;
        if (stage == 0) {
            boolean first = mc.levelRenderer.isSectionCompiledAndVisible(mc.player.blockPosition());
            if (first || stageTicks >= FIRST_CHUNK_CAP) {
                firstChunkTicks = first ? stageTicks : FIRST_CHUNK_CAP;
                stage = 1;
                stageTicks = 0;
                SpongeRend.LOGGER.info("benchmark[{}]: first chunk after {} ticks ({} ms)",
                        label, firstChunkTicks, firstChunkTicks * 50);
            }
        } else if (stage == 1) {
            // The dispatcher queue is briefly empty right after a teleport, so
            // "fully loaded" requires the scene to stay quiet for a full second:
            // empty queue AND no visible section missing its mesh.
            boolean busy = !mc.levelRenderer.hasRenderedAllSections()
                    || missingSections(mc) > 0;
            if (!busy) {
                stableTicks++;
            } else {
                stableTicks = 0;
            }
            if (stableTicks >= 20 || stageTicks >= FULL_LOAD_CAP) {
                fullLoadTicks = stageTicks;
                stage = 2;
                stageTicks = 0;
                SpongeRend.LOGGER.info("benchmark[{}]: full load after {} ticks ({} ms), missing={}",
                        label, fullLoadTicks, fullLoadTicks * 50, missingSections(mc));
                if (!shotDone && Boolean.getBoolean("spongerend.benchmark.screenshot")) {
                    shotDone = true;
                    File file = outDir.resolve(label + "-wp" + (wpIndex + 1) + ".png").toFile();
                    Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                        try {
                            image.writeToFile(file);
                            SpongeRend.LOGGER.info("benchmark[{}]: screenshot {}", label, file);
                        } catch (IOException e) {
                            SpongeRend.LOGGER.warn("benchmark[{}]: screenshot failed: {}", label, e.toString());
                        } finally {
                            image.close();
                        }
                    });
                }
            }
        } else {
            fpsLoaded.add(SpongeRendClient.CONTROLLER.currentFps());
            if (stageTicks >= LOADED_FPS_TICKS) {
                long[] wp = waypoint(wpIndex);
                results.add(new long[] { wp[0], wp[1], firstChunkTicks, fullLoadTicks,
                        Math.round(avg(fpsLoaded)), Math.round(min(fpsLoaded)), missingSections(mc) });
                teleported = false;
                wpIndex++;
            }
        }
    }

    private static int missingSections(Minecraft mc) {
        int miss = 0;
        for (var section : mc.levelRenderer.visibleSections()) {
            if (section.getSectionMesh() == null && !section.wasPreviouslyEmpty()) {
                miss++;
            }
        }
        return miss;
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
        root.put("native", dev.spongerend.nativebridge.NativeBridge.isAvailable());
        var wps = new ArrayList<Object>();
        double firstMs = 0, fullMs = 0, loaded = 0;
        long missing = 0;
        for (long[] r : results) {
            var m = new java.util.LinkedHashMap<String, Object>();
            m.put("x", r[0]);
            m.put("z", r[1]);
            m.put("firstChunkMs", r[2] * 50);
            m.put("fullLoadMs", r[3] * 50);
            m.put("loadedAvgFps", r[4]);
            m.put("loadedMinFps", r[5]);
            m.put("missingSections", r[6]);
            wps.add(m);
            firstMs += r[2] * 50;
            fullMs += r[3] * 50;
            loaded += r[4];
            missing += r[6];
        }
        int n = Math.max(1, results.size());
        root.put("waypoints", wps);
        root.put("firstChunkMsAvg", Math.round(firstMs / n));
        root.put("fullLoadMsAvg", Math.round(fullMs / n));
        root.put("loadedAvgFps", Math.round(loaded / n));
        root.put("missingSectionsTotal", missing);
        try {
            Files.writeString(outDir.resolve(label + ".json"), gson.toJson(root));
        } catch (IOException e) {
            SpongeRend.LOGGER.error("benchmark[{}]: write failed: {}", label, e.toString());
        }
        SpongeRend.LOGGER.info("benchmark[{}]: done — first chunk {} ms, full load {} ms, loaded {} fps, missing {}",
                label, Math.round(firstMs / n), Math.round(fullMs / n), Math.round(loaded / n), missing);
        System.exit(0);
    }
}
//?}
