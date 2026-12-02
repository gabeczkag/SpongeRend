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
import dev.spongerend.client.SpongeRendClient;
import net.minecraft.client.renderer.chunk.SectionCopy;

/** Times actual vanilla section geometry compilation (the meshing cost). */
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerMixin {
    @Unique
    private static final ThreadLocal<Long> SPONGEREND$MESH_START = ThreadLocal.withInitial(() -> 0L);

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void spongerend$meshStart(SectionPos pos, RenderSectionRegion region,
                                      VertexSorting sorting, SectionBufferBuilderPack buffers,
                                      CallbackInfoReturnable<SectionCompiler.Results> cir) {
        if (SpongeRendClient.CONFIG.sectionEarlyOuts && spongerend$allAir(region)) {
            Profiler.record("mesh.skip.air", 0L);
            SectionCompiler.Results empty = new SectionCompiler.Results();
            empty.visibilitySet.setAll(true);
            cir.setReturnValue(empty);
            return;
        }
        long solidStart = Profiler.begin();
        boolean fullySolid = SpongeRendClient.CONFIG.sectionEarlyOuts && spongerend$fullySolidEnclosed(region);
        Profiler.end("mesh.solidCheck", solidStart);
        if (fullySolid) {
            Profiler.record("mesh.skip.solid", 0L);
            cir.setReturnValue(new SectionCompiler.Results());
            return;
        }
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

    @Unique
    private static boolean spongerend$isFullySolid(net.minecraft.world.level.block.state.BlockState state) {
        return state.isSolidRender() && state.getFluidState().isEmpty();
    }

    @Unique
    private static boolean spongerend$fullySolidEnclosed(RenderSectionRegion region) {
        RenderSectionRegionAccessor accessor = (RenderSectionRegionAccessor) region;
        SectionCopy[] sections = accessor.spongerend$sections();
        if (sections == null || sections.length < 27) {
            return false;
        }
        int minX = accessor.spongerend$minSectionX();
        int minY = accessor.spongerend$minSectionY();
        int minZ = accessor.spongerend$minSectionZ();
        int center = RenderSectionRegion.index(minX, minY, minZ, minX + 1, minY + 1, minZ + 1);
        SectionCopy copy = sections[center];
        if (copy == null) {
            return false;
        }
        SectionCopyAccessor copyAccessor = (SectionCopyAccessor) copy;
        var blockEntities = copyAccessor.spongerend$blockEntities();
        if (blockEntities != null && !blockEntities.isEmpty()) {
            return false;
        }
        if (copyAccessor.spongerend$section().maybeHas(state -> !spongerend$isFullySolid(state))) {
            return false;
        }
        int[][] dirs = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int[] dir : dirs) {
            int dx = dir[0], dy = dir[1], dz = dir[2];
            int ni = center + dx + dy * 3 + dz * 9;
            SectionCopy neighbour = sections[ni];
            if (neighbour == null) {
                return false;
            }
            var palette = ((SectionCopyAccessor) neighbour).spongerend$section();
            for (int u = 0; u < 16; u++) {
                for (int v = 0; v < 16; v++) {
                    int x = dx != 0 ? (dx > 0 ? 0 : 15) : u;
                    int y = dy != 0 ? (dy > 0 ? 0 : 15) : (dx != 0 ? u : v);
                    int z = dz != 0 ? (dz > 0 ? 0 : 15) : v;
                    if (!spongerend$isFullySolid(palette.get(x, y, z))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @Unique
    private static boolean spongerend$allAir(RenderSectionRegion region) {
        RenderSectionRegionAccessor accessor = (RenderSectionRegionAccessor) region;
        SectionCopy[] sections = accessor.spongerend$sections();
        if (sections == null || sections.length < 27) {
            return false;
        }
        int index = RenderSectionRegion.index(
                accessor.spongerend$minSectionX(),
                accessor.spongerend$minSectionY(),
                accessor.spongerend$minSectionZ(),
                accessor.spongerend$minSectionX() + 1,
                accessor.spongerend$minSectionY() + 1,
                accessor.spongerend$minSectionZ() + 1);
        SectionCopy copy = sections[index];
        if (copy == null) {
            return false;
        }
        SectionCopyAccessor copyAccessor = (SectionCopyAccessor) copy;
        var blockEntities = copyAccessor.spongerend$blockEntities();
        if (blockEntities != null && !blockEntities.isEmpty()) {
            return false;
        }
        return !copyAccessor.spongerend$section().maybeHas(state -> !state.isAir());
    }
}
//?}
