package dev.spongerend.client.mixin;

//? if >=26.2 {

import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Accessor for the private section-update tracker. This replaces the old
 * access widener, which was 26.2-only and broke the 26.1 validation.
 */
@Mixin(LevelExtractor.class)
public interface LevelExtractorAccessor {
    @Accessor("sectionUpdateTracker")
    SectionUpdateTracker spongerend$sectionUpdateTracker();
}
//?}
