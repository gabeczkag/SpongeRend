package dev.spongerend.client.mixin;

//? if >=26.1 {

import net.minecraft.client.SectionUpdateTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.client.DeltaController;

/**
 * Intercepts vanilla's dirty-section entry point. Non-important requests go
 * into the delta queue; the controller replays them through this same method
 * with a guard, so no request is ever lost.
 */
@Mixin(SectionUpdateTracker.class)
public abstract class SectionUpdateTrackerMixin {
    @Inject(method = "setDirty", at = @At("HEAD"), cancellable = true)
    private void spongerend$deferDirty(int x, int y, int z, boolean important, CallbackInfo ci) {
        if (DeltaController.shouldDefer((SectionUpdateTracker) (Object) this, x, y, z, important)) {
            ci.cancel();
        }
    }
}
//?}
