package dev.spongerend.client;

import net.minecraft.client.Minecraft;

import dev.spongerend.SpongeRend;

/**
 * Central render-target scale. LowQuality supplies the base scale (for
 * example 67%: 720p internal → 1080p window); Skip Processor can only lower
 * it further. The final blit uses Minecraft's linear filter, so the missing
 * pixels are reconstructed from the four surrounding samples — no DLSS/FSR
 * shader, just a cheap neighbor upscale.
 *
 * <p>26.2 rewrote the frame graph: {@code GameRenderer.render} enforces a
 * window-sized main target on every frame, so resizing it from a tick handler
 * is undone immediately and only causes two texture reallocations per frame.
 * Until the world is rendered into a separate low-res target and blitted up,
 * scaling is disabled on 26.2+ to avoid making performance worse.</p>
 */
public final class RenderScaleManager {
    private static double lowQualityScale = 1.0;
    private static double skipScale = 1.0;
    private static boolean warnedUnsupported;

    private RenderScaleManager() {
    }

    public static boolean supported() {
        //? if >=26.2 {
        return false;
        //?} else {
        //return true;
        //?}
    }

    public static void setLowQuality(boolean enabled, int percent) {
        int pct = Math.max(25, Math.min(100, percent));
        double next = enabled ? pct / 100.0 : 1.0;
        if (Math.abs(next - lowQualityScale) < 1.0e-6) {
            return;
        }
        lowQualityScale = next;
        warnUnsupported();
        apply(Minecraft.getInstance());
    }

    public static void setSkipScale(double scale) {
        double next = Math.max(0.25, Math.min(1.0, scale));
        if (Math.abs(next - skipScale) < 1.0e-6) {
            return;
        }
        skipScale = next;
        warnUnsupported();
        apply(Minecraft.getInstance());
    }

    public static void tick(Minecraft mc) {
        if (supported()) {
            apply(mc);
        }
    }

    public static double effectiveScale() {
        return supported() ? Math.min(lowQualityScale, skipScale) : 1.0;
    }

    public static boolean lowQualityActive() {
        return supported() && lowQualityScale < 0.999;
    }

    private static void warnUnsupported() {
        if (!supported() && !warnedUnsupported && (lowQualityScale < 0.999 || skipScale < 0.999)) {
            warnedUnsupported = true;
            SpongeRend.LOGGER.warn("render scaling is disabled on this Minecraft version: "
                    + "the 26.2 frame graph forces a window-sized main target, so resizing it "
                    + "only reallocates textures every frame");
        }
    }

    private static void apply(Minecraft mc) {
        if (!supported() || mc == null || mc.level == null) {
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
