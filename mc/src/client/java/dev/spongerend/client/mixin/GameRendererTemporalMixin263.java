package dev.spongerend.client.mixin;

//? if >=26.3 {

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.SpongeRend;
import dev.spongerend.client.SpongeRendClient;

/** 26.3+ route: post effects are a per-frame requested list. */
@Mixin(GameRenderer.class)
public abstract class GameRendererTemporalMixin263 {
    private static boolean spongerend$logged;

    @Inject(method = "update", at = @At("TAIL"))
    private void spongerend$temporalBlend(DeltaTracker tracker, CallbackInfo ci) {
        if (SpongeRendClient.CONFIG == null || !SpongeRendClient.CONFIG.temporalBlend) {
            return;
        }
        try {
            GameRenderer self = (GameRenderer) (Object) this;
            Identifier id = Identifier.fromNamespaceAndPath(SpongeRend.MOD_ID, "spongemotion");
            // Reflective because this file is also compiled by the 26.2 VCS
            // node, which has no getRequestedPostEffects() yet.
            var getter = GameRenderer.class.getMethod("getRequestedPostEffects");
            @SuppressWarnings("unchecked")
            var requested = (java.util.List<Identifier>) getter.invoke(self);
            if (!requested.contains(id)) {
                requested.add(id);
            }
            if (!spongerend$logged) {
                spongerend$logged = true;
                SpongeRend.LOGGER.info("SpongeMotion temporal blend enabled");
            }
        } catch (Throwable t) {
            SpongeRend.LOGGER.warn("SpongeMotion post effect unavailable: {}", t.toString());
        }
    }
}
//?}
