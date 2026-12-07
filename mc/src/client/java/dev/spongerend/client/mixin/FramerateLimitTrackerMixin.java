package dev.spongerend.client.mixin;

//? if >=26.2 {

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.spongerend.client.SpongeRendClient;

/** Allows an FPS target above the vanilla 260 slider ceiling. */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void spongerend$overrideFps(CallbackInfoReturnable<Integer> cir) {
        if (SpongeRendClient.CONFIG != null && SpongeRendClient.CONFIG.maxFpsOverride > 0) {
            cir.setReturnValue(SpongeRendClient.CONFIG.maxFpsOverride);
        }
    }
}
//?}
