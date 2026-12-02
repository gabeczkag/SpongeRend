package dev.spongerend.client.mixin;

//? if >=26.2 {

import java.util.Map;

import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Section palette + block-entity map for the all-air fast path. */
@Mixin(SectionCopy.class)
public interface SectionCopyAccessor {
    @Accessor("section")
    PalettedContainer<BlockState> spongerend$section();

    @Accessor("blockEntities")
    Map<BlockPos, BlockEntity> spongerend$blockEntities();
}
//?}
