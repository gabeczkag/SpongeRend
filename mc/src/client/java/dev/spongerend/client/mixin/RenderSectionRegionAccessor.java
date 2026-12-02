package dev.spongerend.client.mixin;

//? if >=26.2 {

import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the 3x3x3 section copies for the all-air compile early-out. */
@Mixin(RenderSectionRegion.class)
public interface RenderSectionRegionAccessor {
    @Accessor("sections")
    SectionCopy[] spongerend$sections();

    @Accessor("minSectionX")
    int spongerend$minSectionX();

    @Accessor("minSectionY")
    int spongerend$minSectionY();

    @Accessor("minSectionZ")
    int spongerend$minSectionZ();
}
//?}
