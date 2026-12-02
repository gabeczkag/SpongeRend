package dev.spongerend.client.mixin;

//? if >=26.2 {

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.profile.Profiler;

/** Times the render-thread GPU upload of terrain buffers. */
@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherMixin {
    @Unique
    private long spongerend$uploadStart;

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("HEAD"))
    private void spongerend$uploadStart(CallbackInfo ci) {
        spongerend$uploadStart = System.nanoTime();
    }

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("RETURN"))
    private void spongerend$uploadEnd(CallbackInfo ci) {
        long start = spongerend$uploadStart;
        if (start != 0L) {
            Profiler.record("mesh.upload", System.nanoTime() - start);
            spongerend$uploadStart = 0L;
        }
    }
}
//?}
