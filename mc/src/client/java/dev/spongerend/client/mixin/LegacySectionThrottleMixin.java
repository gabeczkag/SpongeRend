//? if <26.1 {
package dev.spongerend.client.mixin;

//? if =1.20.1 {
//import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
//?} else {
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
//?}

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.client.RenderThrottle;

/**
 * Legacy (1.20.1/1.21.1) budget gate: cancelling {@code rebuildChunkAsync}
 * at HEAD skips the whole rebuild — the section stays dirty, so vanilla
 * retries it next frame once the budget allows. Work is deferred,
 * never dropped (the same contract as the 26.x queue gate).
 */
//? if =1.20.1 {
//@Mixin(ChunkRenderDispatcher.RenderChunk.class)
//?} else {
@Mixin(SectionRenderDispatcher.RenderSection.class)
//?}
public abstract class LegacySectionThrottleMixin {
    //? if =1.20.1 {
    //@Inject(at = @At("HEAD"), method = "rebuildChunkAsync", cancellable = true)
    //private void spongerend$gateRebuild(ChunkRenderDispatcher dispatcher,
    //        net.minecraft.client.renderer.chunk.RenderRegionCache cache, CallbackInfo ci) {
    //    if (!RenderThrottle.tryAcquireSlot()) {
    //        ci.cancel();
    //    }
    //}
    //?} else {
    //? if >=1.21.6 {
    @Inject(at = @At("HEAD"), method = "rebuildSectionAsync", cancellable = true)
    private void spongerend$gateRebuild(net.minecraft.client.renderer.chunk.RenderRegionCache cache,
            CallbackInfo ci) {
        if (!RenderThrottle.tryAcquireSlot()) {
            ci.cancel();
        }
    }
    //?} else {
    @Inject(at = @At("HEAD"), method = "rebuildSectionAsync", cancellable = true)
    private void spongerend$gateRebuild(SectionRenderDispatcher dispatcher,
            net.minecraft.client.renderer.chunk.RenderRegionCache cache, CallbackInfo ci) {
        if (!RenderThrottle.tryAcquireSlot()) {
            ci.cancel();
        }
    }
    //?}
    //?}
}
//?}
