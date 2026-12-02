package dev.spongerend.client;

import net.minecraft.client.Minecraft;

import dev.spongerend.SpongeRend;

/**
 * Central render-target scale. LowQuality supplies the base scale (for
 * example 67%: 720p internal → 1080p window); Skip Processor can only lower
 * it further. The final blit uses Minecraft's linear filter, so the missing
 * pixels are reconstructed from the four surrounding samples — no DLSS/FSR
 * shader, just a cheap neighbor upscale.
 */
public final class RenderScaleManager {
    private static double lowQualityScale = 1.0;
    private static double skipScale = 1.0;

    private RenderScaleManager() {
    }

    public static void setLowQuality(boolean enabled, int percent) {
        int pct = Math.max(25, Math.min(100, percent));
        lowQualityScale = enabled ? pct / 100.0 : 1.0;
        apply(Minecraft.getInstance());
    }

    public static void setSkipScale(double scale) {
        skipScale = Math.max(0.25, Math.min(1.0, scale));
        apply(Minecraft.getInstance());
    }

    public static void tick(Minecraft mc) {
        apply(mc);
    }

    public static double effectiveScale() {
        return Math.min(lowQualityScale, skipScale);
    }

    public static boolean lowQualityActive() {
        return lowQualityScale < 0.999;
    }

    private static void apply(Minecraft mc) {
        if (mc == null || mc.level == null) {
            return; // never resize the title screen/menu
        }
        //? if >=26.2 {
        var target = mc.gameRenderer.mainRenderTarget();
        //?} else {
        //var target = mc.getMainRenderTarget();
        //?}
        if (target == null) {
            return;
        }
        double scale = effectiveScale();
        int w = Math.max(1, (int) Math.round(mc.getWindow().getWidth() * scale));
        int h = Math.max(1, (int) Math.round(mc.getWindow().getHeight() * scale));
        if (w != target.width || h != target.height) {
            SpongeRend.LOGGER.info("render scale: {}x{} -> {}x{} ({}%)",
                    target.width, target.height, w, h, Math.round(scale * 100));
            //? if >=1.21.2 {
            target.resize(w, h);
            //?} else {
            //target.resize(w, h, true);
            //?}
        }
    }
}
