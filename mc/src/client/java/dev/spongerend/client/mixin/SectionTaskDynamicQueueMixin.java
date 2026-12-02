package dev.spongerend.client.mixin;

//? if >=26.2 {

import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.spongerend.client.RenderThrottle;
import dev.spongerend.profile.Profiler;
import dev.spongerend.client.SpongeRendClient;
import dev.spongerend.controller.PerfController;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionTaskDynamicQueue;

/**
 * SpongeRend's two levers on the chunk-rebuild pipeline, both driven by
 * {@link RenderThrottle}: quota override (HEAD: FULL_USAGE raises vanilla's
 * recompile quota; FPS_MODE leaves vanilla's quota alone — starving
 * recompiles is what leaves sections invisible) and budget enforcement
 * (HEAD gate: once the per-tick budget is spent, the whole {@code poll}
 * call is cancelled before the vanilla body runs — tasks stay in the queue
 * and are served next tick, never removed-and-dropped; the RETURN hook only
 * counts what vanilla granted).
 */
@Mixin(SectionTaskDynamicQueue.class)
public abstract class SectionTaskDynamicQueueMixin {
    @Shadow
    private int recompileQuota;

    @Unique
    private static final int SPONGEREND$FULL_USAGE_QUOTA = 64;

    @Unique
    private long spongerend$pollStart;

    @Inject(at = @At("HEAD"), method = "poll", cancellable = true)
    private void spongerend$gateAndQuota(Vec3 camera, CallbackInfoReturnable<SectionRenderDispatcher.RenderSection.SectionTask> cir) {
        spongerend$pollStart = System.nanoTime();
        int quota = RenderThrottle.sectionQuota();
        if (quota >= 0) {
            this.recompileQuota = quota;
        } else if (SpongeRendClient.CONTROLLER.mode() == PerfController.Mode.FULL_USAGE) {
            this.recompileQuota = SPONGEREND$FULL_USAGE_QUOTA;
        }
        if (!RenderThrottle.tryAcquireSlot()) {
            /* Budget spent for this tick: cancel before the body. Vanilla
               removes tasks inside poll, and a removed-but-unexecuted task
               would be lost forever (sections left without a mesh). */
            cir.setReturnValue(null);
        }
    }

    @Inject(at = @At("RETURN"), method = "poll")
    private void spongerend$measure(Vec3 camera, CallbackInfoReturnable<SectionRenderDispatcher.RenderSection.SectionTask> cir) {
        long start = spongerend$pollStart;
        if (start != 0L) {
            Profiler.record("queue.poll", System.nanoTime() - start);
        }
        if (cir.getReturnValue() != null) {
            RenderThrottle.markGranted();
        }
    }
}
//?}
