package dev.spongerend.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import dev.spongerend.SpongeRend;
import dev.spongerend.config.Config;
import dev.spongerend.controller.PerfController;

/**
 * ShaderGuard: Iris shaders are GPU-bound. When FPS stays below the configured
 * floor, trade view distance first, then internal resolution, and restore when
 * there is headroom. Only active in FULL_USAGE; FPS_MODE already has its own
 * adaptive distance controller.
 */
public final class ShaderGuard {
    private static final int LOW_TICKS = 60;   // 3 s
    private static final int HIGH_TICKS = 100; // 5 s

    private static Object level;
    private static int baseDistance = -1;
    private static int lowTicks;
    private static int highTicks;
    private static boolean guardLowQuality;

    private ShaderGuard() {
    }

    public static void tick(Minecraft mc, PerfController.Mode mode, double fps) {
        Config cfg = SpongeRendClient.CONFIG;
        if (cfg == null || !cfg.shaderGuard || mc.level == null
                || mode != PerfController.Mode.FULL_USAGE
                || !FabricLoader.getInstance().isModLoaded("iris")) {
            reset(mc);
            return;
        }
        if (mc.level != level) {
            reset(mc);
            level = mc.level;
            baseDistance = mc.options.renderDistance().get();
        }
        if (baseDistance < 0) {
            baseDistance = mc.options.renderDistance().get();
        }
        if (fps <= 0.0) {
            return;
        }

        if (fps < cfg.shaderMinFps - 5) {
            highTicks = 0;
            if (++lowTicks >= LOW_TICKS) {
                lowTicks = 0;
                if (mc.options.renderDistance().get() > cfg.minRenderDistance) {
                    mc.options.renderDistance().set(mc.options.renderDistance().get() - 1);
                    SpongeRend.LOGGER.info("shader guard: {} fps -> render distance {}",
                            Math.round(fps), mc.options.renderDistance().get());
                } else if (!guardLowQuality) {
                    guardLowQuality = true;
                    RenderScaleManager.setLowQuality(true, 67);
                    SpongeRend.LOGGER.info("shader guard: {} fps -> LowQuality 67%", Math.round(fps));
                }
            }
        } else if (fps > cfg.shaderMinFps + 15) {
            lowTicks = 0;
            if (++highTicks >= HIGH_TICKS) {
                highTicks = 0;
                if (guardLowQuality) {
                    guardLowQuality = false;
                    RenderScaleManager.setLowQuality(false, 67);
                    SpongeRend.LOGGER.info("shader guard: recovery -> LowQuality off");
                } else if (mc.options.renderDistance().get() < baseDistance) {
                    mc.options.renderDistance().set(mc.options.renderDistance().get() + 1);
                    SpongeRend.LOGGER.info("shader guard: recovery -> render distance {}",
                            mc.options.renderDistance().get());
                }
            }
        } else {
            lowTicks = 0;
            highTicks = 0;
        }
    }

    private static void reset(Minecraft mc) {
        if (guardLowQuality) {
            guardLowQuality = false;
            RenderScaleManager.setLowQuality(false, 67);
        }
        if (mc != null && baseDistance > 0 && mc.options.renderDistance().get() > baseDistance) {
            mc.options.renderDistance().set(baseDistance);
        }
        level = null;
        baseDistance = -1;
        lowTicks = 0;
        highTicks = 0;
    }
}
