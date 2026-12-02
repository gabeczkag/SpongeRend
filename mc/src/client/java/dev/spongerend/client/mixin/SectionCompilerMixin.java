package dev.spongerend.client.mixin;

//? if >=26.2 {

import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.spongerend.profile.Profiler;

/** Times actual vanilla section geometry compilation (the meshing cost). */
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerMixin {
    @Unique
    private static final ThreadLocal<Long> SPONGEREND$MESH_START = ThreadLocal.withInitial(() -> 0L);

    @Inject(method = "compile", at = @At("HEAD"))
    private void spongerend$meshStart(SectionPos pos, RenderSectionRegion region,
                                      VertexSorting sorting, SectionBufferBuilderPack buffers,
                                      CallbackInfoReturnable<SectionCompiler.Results> cir) {
        SPONGEREND$MESH_START.set(System.nanoTime());
    }

    @Inject(method = "compile", at = @At("RETURN"))
    private void spongerend$meshEnd(SectionPos pos, RenderSectionRegion region,
                                    VertexSorting sorting, SectionBufferBuilderPack buffers,
                                    CallbackInfoReturnable<SectionCompiler.Results> cir) {
        long start = SPONGEREND$MESH_START.get();
        if (start != 0L) {
            Profiler.record("mesh.compile", System.nanoTime() - start);
            SPONGEREND$MESH_START.set(0L);
        }
    }
}
//?}
