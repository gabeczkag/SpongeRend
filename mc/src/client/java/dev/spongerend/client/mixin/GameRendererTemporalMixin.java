package dev.spongerend.client.mixin;

//? if >=26.2 <26.3 {

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.SpongeRend;
import dev.spongerend.client.SpongeRendClient;

/** 26.2 route: a single vanilla post effect slot. */
@Mixin(GameRenderer.class)
public abstract class GameRendererTemporalMixin {
    private static boolean spongerend$logged;

    @Shadow
    private void setPostEffect(Identifier id) {
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void spongerend$temporalBlend(DeltaTracker tracker, boolean renderLevel, CallbackInfo ci) {
        if (SpongeRendClient.CONFIG == null) {
            return;
        }
        Identifier id = Identifier.fromNamespaceAndPath(SpongeRend.MOD_ID, "spongemotion");
        GameRenderer self = (GameRenderer) (Object) this;
        try {
            Identifier current = self.currentPostEffect();
            if (SpongeRendClient.CONFIG.temporalBlend) {
                // Do not stomp entity effects (creeper/spider/enderman); re-apply
                // ours as soon as vanilla clears them.
                if (current == null) {
                    setPostEffect(id);
                    if (!spongerend$logged) {
                        spongerend$logged = true;
                        SpongeRend.LOGGER.info("SpongeMotion temporal blend enabled");
                    }
                }
            } else if (id.equals(current)) {
                self.clearPostEffect();
            }
        } catch (Throwable t) {
            SpongeRend.LOGGER.warn("SpongeMotion post effect unavailable: {}", t.toString());
        }
    }
}
//?}
