package dev.spongerend.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.client.RenderThrottle;
import dev.spongerend.client.SpongeRendClient;

/**
 * Frame-time measurement: {@code Minecraft.runTick} runs once per frame,
 * so the wall-clock delta between consecutive calls is the real frame time.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftFrameTimeMixin {
    @Inject(at = @At("TAIL"), method = "runTick")
    private void spongerend$onFrameEnd(boolean renderLevel, CallbackInfo info) {
        RenderThrottle.onFrameEnd(SpongeRendClient.CONTROLLER);
    }
}
