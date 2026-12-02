package dev.spongerend.client.mixin;

//? if >=26.2 {

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.client.LightBatchRegistry;
import dev.spongerend.profile.Profiler;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Batches distant light checks. Near-player checks and overflow pass straight
 * through, so local edits stay responsive and the queue can never starve.
 */
@Mixin(LightEngine.class)
public abstract class LightEngineMixin {
    @Unique
    private long spongerend$checkStart;
    @Unique
    private long spongerend$runStart;

    @Inject(method = "checkBlock", at = @At("HEAD"))
    private void spongerend$checkStart(BlockPos pos, CallbackInfo ci) {
        spongerend$checkStart = System.nanoTime();
    }

    @Inject(method = "checkBlock", at = @At("RETURN"))
    private void spongerend$checkEnd(BlockPos pos, CallbackInfo ci) {
        long start = spongerend$checkStart;
        if (start != 0L) {
            Profiler.record("light.check", System.nanoTime() - start);
            spongerend$checkStart = 0L;
        }
    }

    @Inject(method = "runLightUpdates", at = @At("HEAD"))
    private void spongerend$runStart(CallbackInfoReturnable<Integer> cir) {
        spongerend$runStart = System.nanoTime();
    }

    @Inject(method = "runLightUpdates", at = @At("RETURN"))
    private void spongerend$runEnd(CallbackInfoReturnable<Integer> cir) {
        long start = spongerend$runStart;
        if (start != 0L) {
            Profiler.record("light.run", System.nanoTime() - start);
            spongerend$runStart = 0L;
        }
    }

    @Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true)
    private void spongerend$deferLight(BlockPos pos, CallbackInfo ci) {
        LightEngine<?, ?> engine = (LightEngine<?, ?>) (Object) this;
        if (LightBatchRegistry.shouldDefer(engine, pos)) {
            ci.cancel();
        }
    }
}
//?}
