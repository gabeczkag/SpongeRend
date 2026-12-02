package dev.spongerend.client;

/**
 * SpongeShades — premade screen-space looks rendered as cheap overlay
 * gradients (work on top of Sodium and vanilla, ~0 fps cost).
 */
public final class SpongeShades {
    public enum Preset {
        OFF, GOLDEN, CYAN, NOIR
    }

    private SpongeShades() {
    }

    public static Preset current() {
        try {
            return Preset.valueOf(SpongeRendClient.CONFIG.shades);
        } catch (IllegalArgumentException e) {
            return Preset.OFF;
        }
    }

    public static Preset cycle() {
        Preset[] all = Preset.values();
        Preset next = all[(current().ordinal() + 1) % all.length];
        SpongeRendClient.CONFIG.shades = next.name();
        SpongeRendClient.CONFIG.save();
        return next;
    }

    /**
     * Paints the preset. Call from the HUD layer; draws only flat fills so it
     * is identical on every supported Minecraft version.
     */
    public static void paint(Object gui, int w, int h) {
        Preset p = current();
        if (p == Preset.OFF) {
            return;
        }
        // The caller routes these through its per-version draw adapter.
        Painter painter = (x1, y1, x2, y2, color) -> HudOverlay.fillRect(gui, x1, y1, x2, y2, color);
        switch (p) {
            case GOLDEN -> {
                // warm top light + soft bottom shade + edge vignette
                painter.fill(0, 0, w, h / 3, 0x14FFB35C);
                painter.fill(0, h * 2 / 3, w, h, 0x180B1A2E);
                edgeVignette(painter, w, h, 0x24000000);
            }
            case CYAN -> {
                painter.fill(0, 0, w, h / 2, 0x1022D3EE);
                painter.fill(0, h / 2, w, h, 0x101B2A44);
                edgeVignette(painter, w, h, 0x2A000000);
            }
            case NOIR -> {
                painter.fill(0, 0, w, h, 0x18000000);
                edgeVignette(painter, w, h, 0x50000000);
            }
            default -> {
            }
        }
    }

    private static void edgeVignette(Painter painter, int w, int h, int color) {
        int band = Math.max(24, Math.min(w, h) / 6);
        // simple four-edge falloff (three steps each side)
        for (int i = 0; i < 3; i++) {
            int t = band / 3;
            int a = ((color >>> 24) & 0xFF) / (i + 1);
            int c = (a << 24) | (color & 0x00FFFFFF);
            painter.fill(0, i * t, w, (i + 1) * t, c);
            painter.fill(0, h - (i + 1) * t, w, h - i * t, c);
            painter.fill(i * t, 0, (i + 1) * t, h, c);
            painter.fill(w - (i + 1) * t, 0, w - i * t, h, c);
        }
    }

    interface Painter {
        void fill(int x1, int y1, int x2, int y2, int color);
    }
}
