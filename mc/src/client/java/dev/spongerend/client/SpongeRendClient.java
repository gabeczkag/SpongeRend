package dev.spongerend.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?}
//? if <26.1 {
//import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
//?}
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
//? if >=26.1 {
import net.minecraft.resources.Identifier;
//?}
//? if >=1.21.11 <26.1 {
//import net.minecraft.resources.Identifier;
//?}
//? if <1.21.11 {
//import net.minecraft.resources.ResourceLocation;
//?}
import com.mojang.blaze3d.platform.InputConstants;

import dev.spongerend.SpongeRend;
import dev.spongerend.client.gui.SpongeRendSettingsScreen;
import dev.spongerend.client.ResourceMonitor;
import dev.spongerend.config.Config;
import dev.spongerend.controller.PerfController;
import dev.spongerend.controller.AdaptiveDistance;
import dev.spongerend.nativebridge.NativeBridge;
import dev.spongerend.profile.Profiler;

public class SpongeRendClient implements ClientModInitializer {
    public static final PerfController CONTROLLER = new PerfController();
    public static Config CONFIG;
    static final SkipProcessor SKIPPER = new SkipProcessor();

    private static KeyMapping toggleModeKey;
    //? if >=26.2 <26.3 {
    private static BenchmarkRunner BENCH;
    //?}
    private static KeyMapping settingsKey;
    private static KeyMapping hudEditKey;
    private static KeyMapping shadesKey;
    private static long lastRamGcAt;
    private static long capOverSince;
    private static long lastCapLogAt;
    private static boolean fastTuned;
    private static final AdaptiveDistance ADAPTIVE_DISTANCE = new AdaptiveDistance();
    private static int userRenderDistance = -1;
    private static boolean adaptiveDistanceActive;
    private static Object adaptiveLevel;
    //? if >=26.1 {
    private static boolean afkLimitApplied;
    //?}

    /** Enforces the resource caps; returns true when GPU/VRAM is over cap. */
    private static boolean checkResourceCaps(Minecraft mc) {
        boolean overNow = false;
        if (CONFIG.maxGpuPct > 0 && ResourceMonitor.isGpuAvailable()
                && ResourceMonitor.isGpuUtilAvailable()
                && ResourceMonitor.gpuUtilPct() > CONFIG.maxGpuPct) {
            overNow = true;
        }
        if (CONFIG.maxVramMb > 0 && ResourceMonitor.isGpuAvailable()
                && ResourceMonitor.vramUsedMb() > CONFIG.maxVramMb) {
            overNow = true;
        }
        if (CONFIG.maxVramPct > 0 && ResourceMonitor.isGpuAvailable()
                && ResourceMonitor.vramUsedPct() > CONFIG.maxVramPct) {
            overNow = true;
        }

        // Two seconds over the cap before escalating, so a single spike in a
        // sysfs/nvidia-smi sample does not down-tune the game; log at most
        // every 5 s instead of once per tick.
        long now = System.currentTimeMillis();
        if (overNow) {
            if (capOverSince == 0) {
                capOverSince = now;
            }
            if (now - capOverSince >= 2000 && now - lastCapLogAt > 5000) {
                lastCapLogAt = now;
                SpongeRend.LOGGER.info("resource cap: GPU {}% / memory {}/{} MB (caps {}% / {} MB)",
                        ResourceMonitor.gpuUtilPct(), ResourceMonitor.vramUsedMb(),
                        ResourceMonitor.vramTotalMb(), CONFIG.maxGpuPct, CONFIG.maxVramMb);
            }
        } else {
            capOverSince = 0;
        }

        if (CONFIG.maxRamMb > 0 && ResourceMonitor.ramUsedMb() > CONFIG.maxRamMb) {
            if (now - lastRamGcAt > 30_000) {
                lastRamGcAt = now;
                SpongeRend.LOGGER.warn("resource cap: RAM {} MB > {} MB -> requesting GC",
                        ResourceMonitor.ramUsedMb(), CONFIG.maxRamMb);
                System.gc();
            }
        }
        return overNow && capOverSince != 0 && now - capOverSince >= 2000;
    }

    @Override
    public void onInitializeClient() {
        CONFIG = Config.load();
        Profiler.setEnabled(CONFIG.profiler);
        applyConfigToController();
        //? if >=26.2 {
        DeltaController.applyConfig();
        //?}

        boolean nativeCore = NativeBridge.ensureLoaded();
        //? if >=26.2 <26.3 {
        String benchLabel = System.getProperty("spongerend.benchmark");
        if (benchLabel != null && !benchLabel.isBlank()) {
            BENCH = new BenchmarkRunner(benchLabel, Boolean.getBoolean("spongerend.benchmark.passive"));
            SpongeRend.LOGGER.info("SpongeRend benchmark mode: {} (passive={})", benchLabel, BENCH.isPassive());
        }
        //?}
        //? if >=26.1 {
        applyAfkLimit();
        //?}
        ResourceMonitor.ensureStarted();
        //? if >=26.2 {
        ChunkPrefetch.register();
        //?}
        SpongeRend.LOGGER.info("SpongeRend client init: native core {} (mode {}, target {} fps)",
                nativeCore ? "loaded" : "unavailable",
                CONFIG.modeEnum(), CONFIG.targetFps);

        //? if >=26.1 {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(SpongeRend.MOD_ID, "main"));
        toggleModeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spongerend.toggle", InputConstants.KEY_V, category));
        settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spongerend.settings", InputConstants.KEY_O, category));
        hudEditKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spongerend.editHud", InputConstants.KEY_G, category));
        shadesKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spongerend.shades", InputConstants.KEY_J, category));
        //?} else {
        //? if >=1.21.11 {
        //KeyMapping.Category category = KeyMapping.Category.register(
        //        Identifier.fromNamespaceAndPath(SpongeRend.MOD_ID, "main"));
        //toggleModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.toggle", InputConstants.KEY_V, category));
        //settingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.settings", InputConstants.KEY_O, category));
        //hudEditKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.editHud", InputConstants.KEY_G, category));
        //shadesKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.shades", InputConstants.KEY_J, category));
        //?} else {
        //? if >=1.21.9 {
        //KeyMapping.Category category = KeyMapping.Category.register(
        //        ResourceLocation.fromNamespaceAndPath(SpongeRend.MOD_ID, "main"));
        //toggleModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.toggle", InputConstants.KEY_V, category));
        //settingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.settings", InputConstants.KEY_O, category));
        //hudEditKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.editHud", InputConstants.KEY_G, category));
        //shadesKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.shades", InputConstants.KEY_J, category));
        //?} else {
        //toggleModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.toggle", InputConstants.KEY_V, "key.categories.spongerend"));
        //settingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.settings", InputConstants.KEY_O, "key.categories.spongerend"));
        //hudEditKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.editHud", InputConstants.KEY_G, "key.categories.spongerend"));
        //shadesKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
        //        "key.spongerend.shades", InputConstants.KEY_J, "key.categories.spongerend"));
        //?}
        //?}
        //?}

                ClientTickEvents.END_CLIENT_TICK.register(client -> {
            //? if >=26.2 {
            FastTest.tick(client);
            //?}
            if (Boolean.getBoolean("spongerend.fasttest") && client.player != null && !fastTuned) {
                fastTuned = true;
                int rd = Integer.getInteger("spongerend.fasttest.rd", 8);
                client.options.renderDistance().set(Math.max(2, Math.min(16, rd)));
                client.options.simulationDistance().set(6);
                client.options.framerateLimit().set(260);
                if (!Boolean.getBoolean("spongerend.fasttest.pure")) {
                    client.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    client.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL);
                }
                client.options.ambientOcclusion().set(false);
                client.options.entityShadows().set(false);
                SpongeRend.LOGGER.info("fasttest: tuned render distance to {} (clouds off, particles minimal)",
                        client.options.renderDistance().get());
            }
            if (Boolean.getBoolean("spongerend.autowalk") && client.player != null) {
                boolean active = client.gui.screen() == null;
                client.options.keyUp.setDown(active);
                client.options.keySprint.setDown(active);
                client.options.keyJump.setDown(active && client.player.tickCount % 10 == 0);
                if (active) {
                    client.player.setSprinting(true);
                }
            }
            //? if >=26.1 {
            applyAfkLimit();
            //?}
            //? if >=26.2 <26.3 {
            if (BENCH != null) {
                BENCH.tick(client);
                if (BENCH.isPassive()) {
                    // baseline/Sodium runs: keep this mod out of the rendering path
                    RenderThrottle.beginTick(Integer.MAX_VALUE, -1);
                    return;
                }
            }
            //?}
            PerfController.Mode mode = CONTROLLER.mode();
            // FPS_MODE keeps vanilla's recompile quota: starving recompiles is
            // what leaves sections invisible. Throttling is budget-only.
            int quota = mode == PerfController.Mode.FULL_USAGE ? 64 : -1;
            // FULL USAGE means no cap at all: unlimited task budget + raised
            // recompile quota. FPS_MODE uses the adaptive per-tick budget.
            int budget;
            if (mode == PerfController.Mode.FULL_USAGE) {
                budget = Integer.MAX_VALUE;
            } else {
                //? if >=26.1 {
                // Load-aware budget: never throttle the initial chunk pass.
                // FPS_MODE is for steady state; starving the first render is
                // what turns a 3 s load into a 20 s one.
                if (client.level != null && !client.levelRenderer.hasRenderedAllSections()) {
                    // Hard load override: maxBudget is an FPS_MODE steady-state
                    // value (users may set 8); it must not throttle first load.
                    CONTROLLER.warmup(20);
                    budget = Integer.MAX_VALUE;
                } else {
                    budget = CONTROLLER.tick();
                }
                //?} else {
                //budget = CONTROLLER.tick();
                //?}
            }
            // RAM optimization: under heap pressure halve the meshing budget
            // (less garbage per tick) instead of letting the GC stutter.
            if (ResourceMonitor.ramUsedPct() >= 85 && budget != Integer.MAX_VALUE) {
                budget = Math.max(1, budget / 2);
            }
            RenderThrottle.beginTick(budget, quota);

            // Skip Processor (FULL_USAGE): when the CPU is the bottleneck,
            // skip heavy per-frame work instead of throttling. Resource caps
            // (GPU %, VRAM %) feed the same ladder; RAM cap runs GC itself.
            double budgetMs = 1000.0 / CONFIG.targetFps;
            boolean resourceBound = checkResourceCaps(client);
            double currentFps = CONTROLLER.currentFps();
            SKIPPER.tick(client, (mode == PerfController.Mode.FULL_USAGE || CONFIG.antiCpuBound) && CONFIG.skipProcessor,
                    currentFps > 0 ? 1000.0 / currentFps : 0, budgetMs,
                    resourceBound);
            updateAdaptiveRenderDistance(client, mode);
            ShaderGuard.tick(client, mode, currentFps);
            RenderScaleManager.tick(client);

            VisibilityWatchdog.tick(client);
            //? if >=26.2 {
            DeltaController.tick(client);
            //?}
            Profiler.tick(client.gameDirectory.toPath(), CONFIG.profileIntervalSeconds * 1000L);

            while (toggleModeKey.consumeClick()) {
                PerfController.Mode next = mode == PerfController.Mode.FULL_USAGE
                        ? PerfController.Mode.FPS_MODE
                        : PerfController.Mode.FULL_USAGE;
                CONTROLLER.setMode(next);
                CONFIG.mode = next.name();
                CONFIG.save();
                VisibilityWatchdog.onModeSwitch(next);
                showMode(next);
            }

            while (settingsKey.consumeClick()) {
                openScreen(client, new SpongeRendSettingsScreen(null));
            }

            while (hudEditKey.consumeClick()) {
                HudLayout.toggleEditMode();
            }

            while (shadesKey.consumeClick()) {
                SpongeShades.Preset preset = SpongeShades.cycle();
                if (client.player != null) {
                    //? if >=26.1 {
                    client.player.sendOverlayMessage(Component.literal("SpongeShades: " + preset.name()));
                    //?} else {
                    //client.player.displayClientMessage(Component.literal("SpongeShades: " + preset.name()), true);
                    //?}
                }
            }
        });

        HudOverlay.register();
    }

    public static void applyConfigToController() {
        Minecraft mc = Minecraft.getInstance();
        if (adaptiveDistanceActive && userRenderDistance > 0 && mc != null) {
            mc.options.renderDistance().set(userRenderDistance);
        }
        adaptiveDistanceActive = false;
        userRenderDistance = -1;
        ADAPTIVE_DISTANCE.reset();
        CONTROLLER.apply(CONFIG.modeEnum(), CONFIG.targetFps, CONFIG.maxBudget, CONFIG.minBudget);
        RenderScaleManager.setLowQuality(CONFIG.lowQuality, CONFIG.lowQualityScalePct);
        Profiler.setEnabled(CONFIG.profiler);
        //? if >=26.2 {
        DeltaController.applyConfig();
        //?}
        //? if >=26.1 {
        afkLimitApplied = false;
        applyAfkLimit();
        //?}
    }

    //? if >=26.1 {
    /** Minecraft's AFK limiter is the source of the 30 fps lock after idle. */
    private static void applyAfkLimit() {
        if (afkLimitApplied) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || CONFIG == null) {
            return;
        }
        try {
            var mode = CONFIG.disableAfkFpsLimit
                    ? net.minecraft.client.InactivityFpsLimit.MINIMIZED
                    : net.minecraft.client.InactivityFpsLimit.AFK;
            mc.options.inactivityFpsLimit().set(mode);
            afkLimitApplied = true;
            SpongeRend.LOGGER.info("AFK FPS limit: {} (30 fps idle lock {})",
                    mode.getSerializedName(), CONFIG.disableAfkFpsLimit ? "disabled" : "enabled");
        } catch (Throwable t) {
            SpongeRend.LOGGER.debug("afk fps limit: {}", t.toString());
        }
    }
    //?}

    /** FPS_MODE only: trade view distance for the target frame rate. */
    private static void updateAdaptiveRenderDistance(Minecraft mc, PerfController.Mode mode) {
        if (System.getProperty("spongerend.benchmark") != null) {
            return;
        }
        if (mc.level != adaptiveLevel) {
            if (adaptiveDistanceActive && userRenderDistance > 0) {
                mc.options.renderDistance().set(userRenderDistance);
            }
            adaptiveLevel = mc.level;
            adaptiveDistanceActive = false;
            userRenderDistance = -1;
            ADAPTIVE_DISTANCE.reset();
        }
        boolean wanted = CONFIG.adaptiveRenderDistance && mode == PerfController.Mode.FPS_MODE;
        if (!wanted) {
            if (adaptiveDistanceActive) {
                if (userRenderDistance > 0) {
                    mc.options.renderDistance().set(userRenderDistance);
                }
                adaptiveDistanceActive = false;
                ADAPTIVE_DISTANCE.reset();
            }
            return;
        }
        int current = mc.options.renderDistance().get();
        if (!adaptiveDistanceActive) {
            userRenderDistance = current;
            adaptiveDistanceActive = true;
            ADAPTIVE_DISTANCE.reset();
        }
        int max = Math.max(userRenderDistance, current);
        int min = Math.min(CONFIG.minRenderDistance, max);
        int next = ADAPTIVE_DISTANCE.tick(CONTROLLER.currentFps(), CONFIG.targetFps, current, min, max);
        if (next != current) {
            mc.options.renderDistance().set(next);
        }
    }

    private static void showMode(PerfController.Mode mode) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            String text = Component.translatable(mode == PerfController.Mode.FULL_USAGE
                    ? "hud.spongerend.toast.full"
                    : "hud.spongerend.toast.saver", CONFIG.targetFps).getString();
            //? if >=26.1 {
            mc.player.sendOverlayMessage(Component.literal(text));
            //?} else {
            //mc.player.displayClientMessage(Component.literal(text), true);
            //?}
        }
    }
    /** Screen opening differs between Minecraft versions. */
    private static void openScreen(Minecraft mc, net.minecraft.client.gui.screens.Screen screen) {
        //? if >=26.1 {
        mc.setScreenAndShow(screen);
        //?} else {
        //mc.setScreen(screen);
        //?}
    }

}
