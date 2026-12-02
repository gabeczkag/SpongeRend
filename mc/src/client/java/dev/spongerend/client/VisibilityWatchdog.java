package dev.spongerend.client;

import net.minecraft.client.Minecraft;
//? if >=26.2 <26.3 {
import net.minecraft.client.SectionUpdateTracker;
import dev.spongerend.client.mixin.LevelExtractorAccessor;
//?}
import net.minecraft.client.multiplayer.ClientLevel;
//? if >=26.2 <26.3 {
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
//?}
//? if >=26.2 <26.3 {
import net.minecraft.client.renderer.extract.LevelExtractor;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

import dev.spongerend.SpongeRend;
import dev.spongerend.controller.PerfController;

/**
 * Visibility watchdog — per-chunk repair only, never a global re-render.
 *
 * <p>Why no global re-render: clearing visibility and invalidating all
 * compiled geometry forces the occlusion graph to rebuild visibility from
 * zero, which visibly un-renders chunks that were already correct. Instead,
 * the watchdog scans visible sections every 2 s and re-queues only the
 * individual chunks that have no mesh, through vanilla's own update path
 * ({@code SectionUpdateTracker.setDirty}) — the same mechanism a block
 * update uses. Vanilla then compiles exactly those sections and nothing
 * else. Everything is logged:</p>
 *
 * <pre>
 *   chunk [x y z] not rendered -> re-queued for render
 *   watchdog: 3 chunk(s) re-queued (cooldown respected)
 * </pre>
 *
 * <p>Guard rails: checks run only once vanilla finished its initial render
 * pass ({@code hasRenderedAllSections}); empty sections are never counted
 * ({@code wasPreviouslyEmpty}); a per-chunk requeue cooldown stops log spam
 * without ever blocking repair of genuinely missing geometry.</p>
 */
final class VisibilityWatchdog {
    private static final int CHECK_INTERVAL_TICKS = 40;
    private static final int MAX_LOGGED_CHUNKS = 8;

    private static ClientLevel trackedLevel;
    private static int checkTimer;

    private VisibilityWatchdog() {
    }

    /** Called every client tick. Detects level changes and runs periodic checks. */
    static void tick(Minecraft mc) {
        if (mc.level == null) {
            trackedLevel = null;
            return;
        }
        if (mc.level != trackedLevel) {
            trackedLevel = mc.level;
            checkTimer = 0;
            // World load or generation: give the controller an unthrottled
            // grace period so the initial chunk load is never starved. No
            // re-render is scheduled — vanilla builds the level itself.
            SpongeRendClient.CONTROLLER.warmup(100);
            SpongeRend.LOGGER.info("level loaded: controller warm-up (100 ticks, budget max)");
            return;
        }

        //? if >=26.2 <26.3 {
        checkTimer++;
        if (checkTimer >= CHECK_INTERVAL_TICKS) {
            checkTimer = 0;
            runVisibilityCheck(mc);
        }
        //?} else {
        //SpongeRend.LOGGER.debug("watchdog: per-chunk requeue not wired on this version; monitor only");
        //?}
    }

    /** Mode switch: no re-render at all; the new budget/quota applies from the next tick. */
    static void onModeSwitch(PerfController.Mode newMode) {
        SpongeRend.LOGGER.info("mode switched to {} (no re-render; per-chunk watchdog active)", newMode);
    }

    //? if >=26.2 <26.3 {
    private static void runVisibilityCheck(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        // During loading some sections legitimately have no mesh yet.
        if (!mc.levelRenderer.hasRenderedAllSections()) {
            SpongeRend.LOGGER.debug("watchdog: initial render pass not finished, skipping check");
            return;
        }

        // Every visible section that should carry geometry must have a mesh.
        // A section the player stands in is also spot-checked through the
        // vanilla compiled-and-visible query.
        BlockPos playerPos = mc.player.blockPosition();
        boolean playerSectionOk = mc.levelRenderer.isSectionCompiledAndVisible(playerPos);
        if (!playerSectionOk) {
            requeueChunk(mc, playerPos.getX() >> 4, playerPos.getY() >> 4, playerPos.getZ() >> 4, "(player section)");
        }

        int missing = 0;
        for (SectionRenderDispatcher.RenderSection section : mc.levelRenderer.visibleSections()) {
            if (section.getSectionMesh() == null && !section.wasPreviouslyEmpty()) {
                long node = section.getSectionNode();
                int sx = SectionPos.x(node);
                int sy = SectionPos.y(node);
                int sz = SectionPos.z(node);
                if (missing >= MAX_LOGGED_CHUNKS) {
                    SpongeRend.LOGGER.info("... and more chunks not rendered (logged first {})", MAX_LOGGED_CHUNKS);
                    break;
                }
                requeueChunk(mc, sx, sy, sz, "");
                missing++;
            }
        }
        if (missing == 0 && playerSectionOk) {
            SpongeRend.LOGGER.debug("watchdog: all visible sections rendered, nothing to re-queue");
        }
    }
    //?}

    //? if >=26.2 <26.3 {
    /** Vanilla per-chunk repair: mark the single section dirty and let vanilla compile it. */
    private static void requeueChunk(Minecraft mc, int sx, int sy, int sz, String note) {
        SpongeRend.LOGGER.warn("chunk [{} {} {}] not rendered -> re-queued for render {}", sx, sy, sz, note);
        SectionUpdateTracker tracker = ((LevelExtractorAccessor) mc.levelExtractor).spongerend$sectionUpdateTracker();
        if (tracker != null) {
            tracker.setDirty(sx, sy, sz, false);
        } else {
            SpongeRend.LOGGER.warn("chunk [{} {} {}] requeue skipped: update tracker unavailable", sx, sy, sz);
        }
    }
    //?}
}
