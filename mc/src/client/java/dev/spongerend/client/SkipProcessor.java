package dev.spongerend.client;

import dev.spongerend.SpongeRend;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
//? if >=1.21.2 {
import net.minecraft.server.level.ParticleStatus;
//?}
//? if <1.21.2 {
//import net.minecraft.client.ParticleStatus;
//?}

/**
 * Skip Processor — CPU-bottleneck relief for FULL USAGE.
 *
 * <p>"Skip" means: when the CPU is the bottleneck (frame time above the
 * budget), heavy per-frame CPU work is skipped entirely instead of
 * throttled. A relief ladder is applied one step at a time, every step
 * logged, and reverted one step back once the frame budget has enough
 * headroom:</p>
 *
 * <ol>
 *   <li>entity shadows off (per-entity depth passes)</li>
 *   <li>biome blend 1 (per-block color sampling)</li>
 *   <li>particles minimal (per-frame particle simulation)</li>
 *   <li>clouds off (large translucent geometry, per-frame)</li>
 *   <li>render scale 50% (fewer pixels, upscale blur = perceived smoothness
 *       — the honest "fake frames" equivalent available without a custom
 *       shader pipeline)</li>
 * </ol>
 *
 * <p>Detection: the smoothed frame time is compared against the target
 * budget. CPU-bound = frame time over 115% of budget for
 * {@link #ESCALATE_AFTER_TICKS} consecutive ticks. Headroom = below 90% for
 * {@link #RECOVER_AFTER_TICKS} ticks reverts one step.</p>
 */
final class SkipProcessor {
    private static final int CHECK_INTERVAL_TICKS = 20;
    private static final int ESCALATE_AFTER_TICKS = 3;
    private static final int RECOVER_AFTER_TICKS = 100; // 5 s of headroom

    private int level;
    private int boundTicks;
    private int freeTicks;
    private int resourceTicks;
    private boolean userEntityShadows = true;
    private boolean userEntityShadowsKnown;
    private int userFramerateLimit = -1;
    private int userBiomeBlend = -1;
    private ParticleStatus userParticles;
    private CloudStatus userClouds;
    private int[] userMainTargetSize;

    SkipProcessor() {
    }

    boolean isActive() {
        return level > 0;
    }

    int level() {
        return level;
    }

    double renderScale() {
        return level >= 5 ? SpongeRendClient.CONFIG.topRenderScale() : 1.0;
    }

    /** Called every client tick. {@code enabled} = FULL_USAGE and feature on. */
    void tick(Minecraft mc, boolean enabled, double avgFrameMs, double budgetMs, boolean resourceBound) {
        if (!enabled || mc.level == null) {
            if (level > 0) {
                restoreAll(mc, "skip processor disabled");
            }
            boundTicks = 0;
            freeTicks = 0;
            resourceTicks = 0;
            return;
        }

        // Resource caps (GPU %, VRAM): same ladder as frame-time pressure,
        // escalated at most one step per second while over the cap.
        int maxLevel = Math.max(5, SpongeRendClient.CONFIG.frameSimX > 1 ? 6 : 5);
        if (resourceBound && level < maxLevel) {
            freeTicks = 0;
            if (++resourceTicks >= 20) {
                resourceTicks = 0;
                escalate(mc, avgFrameMs, budgetMs);
            }
            return;
        }
        resourceTicks = 0;

        boolean bound = avgFrameMs > budgetMs * 1.15;
        boolean free = level > 0 && avgFrameMs <= budgetMs * 0.90 && !resourceBound;

        if (level < maxLevel && bound) {
            freeTicks = 0;
            if (++boundTicks >= ESCALATE_AFTER_TICKS) {
                boundTicks = 0;
                escalate(mc, avgFrameMs, budgetMs);
            }
        } else if (free) {
            boundTicks = 0;
            if (++freeTicks >= RECOVER_AFTER_TICKS) {
                freeTicks = 0;
                deescalate(mc, avgFrameMs, budgetMs);
            }
        } else {
            boundTicks = 0;
            freeTicks = 0;
        }
    }

    private void escalate(Minecraft mc, double frameMs, double budgetMs) {
        level++;
        String frame = String.format("%.0f ms (budget %.0f ms)", frameMs, budgetMs);
        switch (level) {
            case 1 -> {
                if (!userEntityShadowsKnown) {
                    userEntityShadows = mc.options.entityShadows().get();
                    userEntityShadowsKnown = true;
                }
                mc.options.entityShadows().set(false);
                SpongeRend.LOGGER.warn("skip processor: CPU-bound {} -> entity shadows OFF", frame);
            }
            case 2 -> {
                userBiomeBlend = mc.options.biomeBlendRadius().get();
                mc.options.biomeBlendRadius().set(1);
                SpongeRend.LOGGER.warn("skip processor: still CPU-bound {} -> biome blend -> 1", frame);
            }
            case 3 -> {
                userParticles = mc.options.particles().get();
                mc.options.particles().set(ParticleStatus.MINIMAL);
                SpongeRend.LOGGER.warn("skip processor: still CPU-bound {} -> particles MINIMAL", frame);
            }
            case 4 -> {
                userClouds = mc.options.cloudStatus().get();
                mc.options.cloudStatus().set(CloudStatus.OFF);
                SpongeRend.LOGGER.warn("skip processor: still CPU-bound {} -> clouds OFF", frame);
            }
            case 5 -> {
                double topScale = SpongeRendClient.CONFIG.topRenderScale();
                applyRenderScale(mc, topScale);
                SpongeRend.LOGGER.warn("skip processor: still CPU-bound {} -> render scale {}% (upscale blur for smoothness)",
                        frame, (int) (topScale * 100));
            }
            case 6 -> {
                // Frame sim ×X: render target/X real frames, let the render
                // scale blur carry perceived smoothness. Off unless X > 1.
                int x = Math.max(1, SpongeRendClient.CONFIG.frameSimX);
                if (userFramerateLimit < 0) {
                    userFramerateLimit = mc.options.framerateLimit().get();
                }
                mc.options.framerateLimit().set(Math.max(30, SpongeRendClient.CONFIG.targetFps / x));
                SpongeRend.LOGGER.warn("skip processor: still CPU-bound {} -> frame sim x{} (renders {} real frames, target {})",
                        frame, x, SpongeRendClient.CONFIG.targetFps / x, SpongeRendClient.CONFIG.targetFps);
            }
            default -> level = 5;
        }
    }

    private void deescalate(Minecraft mc, double frameMs, double budgetMs) {
        level--;
        switch (level) {
            case 5 -> {
                if (userFramerateLimit >= 0) {
                    mc.options.framerateLimit().set(userFramerateLimit);
                }
                SpongeRend.LOGGER.info("skip processor: headroom {} -> frame sim back to real frames", String.format("%.0f ms", frameMs));
            }
            case 4 -> {
                restoreRenderScale(mc);
                SpongeRend.LOGGER.info("skip processor: headroom {} -> render scale back to 100%", String.format("%.0f ms", frameMs));
            }
            case 3 -> {
                mc.options.cloudStatus().set(userClouds);
                SpongeRend.LOGGER.info("skip processor: clouds restored");
            }
            case 2 -> {
                mc.options.particles().set(userParticles);
                SpongeRend.LOGGER.info("skip processor: particles restored");
            }
            case 1 -> {
                mc.options.biomeBlendRadius().set(userBiomeBlend);
                SpongeRend.LOGGER.info("skip processor: biome blend restored");
            }
            case 0 -> {
                mc.options.entityShadows().set(userEntityShadows);
                SpongeRend.LOGGER.info("skip processor: entity shadows restored, all skipped work back");
            }
            default -> level = 0;
        }
        if (level == 5) {
            userFramerateLimit = -1;
        }
        if (level == 0) {
            userEntityShadowsKnown = false;
            userBiomeBlend = -1;
            userParticles = null;
            userClouds = null;
        }
    }

    private void restoreAll(Minecraft mc, String reason) {
        while (level > 0) {
            deescalate(mc, 0, 1);
        }
        SpongeRend.LOGGER.info("skip processor: full restore ({})", reason);
    }

    private void applyRenderScale(Minecraft mc, double scale) {
        //? if >=26.1 {
        var target = mc.gameRenderer.mainRenderTarget();
        //?} else {
        //var target = mc.getMainRenderTarget();
        //?}
        if (target == null) {
            return;
        }
        if (userMainTargetSize == null) {
            userMainTargetSize = new int[] {target.width, target.height};
        }
        int w = (int) (userMainTargetSize[0] * scale);
        int h = (int) (userMainTargetSize[1] * scale);
        if (w != target.width || h != target.height) {
            SpongeRend.LOGGER.info("skip processor: main render target {}x{} -> {}x{}", target.width, target.height, w, h);
            //? if >=1.21.2 {
            target.resize(w, h);
            //?} else {
            //target.resize(w, h, true);
            //?}
        }
    }

    private void restoreRenderScale(Minecraft mc) {
        //? if >=26.1 {
        var target = mc.gameRenderer.mainRenderTarget();
        //?} else {
        //var target = mc.getMainRenderTarget();
        //?}
        if (target != null && userMainTargetSize != null
                && (target.width != userMainTargetSize[0] || target.height != userMainTargetSize[1])) {
            SpongeRend.LOGGER.info("skip processor: main render target {}x{} -> {}x{}",
                    target.width, target.height, userMainTargetSize[0], userMainTargetSize[1]);
            //? if >=1.21.2 {
            target.resize(userMainTargetSize[0], userMainTargetSize[1]);
            //?} else {
            //target.resize(userMainTargetSize[0], userMainTargetSize[1], true);
            //?}
        }
        userMainTargetSize = null;
    }
}
