package dev.spongerend.client.mixin;

//? if >=26.1 {

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.client.LightBatchRegistry;

/**
 * Batches distant light checks. Near-player checks and overflow pass straight
 * through, so local edits stay responsive and the queue can never starve.
 */
@Mixin(LightEngine.class)
public abstract class LightEngineMixin {
    @Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true)
    private void spongerend$deferLight(BlockPos pos, CallbackInfo ci) {
        LightEngine<?, ?> engine = (LightEngine<?, ?>) (Object) this;
        if (LightBatchRegistry.shouldDefer(engine, pos)) {
            ci.cancel();
        }
    }
}
//?}
