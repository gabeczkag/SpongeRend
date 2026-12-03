package dev.spongerend.client;

import dev.spongerend.SpongeRend;
import dev.spongerend.config.Config;

/**
 * HUD widget geometry, drag state and edit mode.
 *
 * <p>Two independently movable widgets: the text panel and the FPS graph.
 * In HUD edit mode (toggled with G) a click picks the widget under the
 * cursor and dragging moves it; the position is written to the config when
 * the button is released. Positions are clamped to the window on render.</p>
 *
 * <p>Called from the HUD (draw + edit outlines) and from the mouse mixin.</p>
 */
public final class HudLayout {
    public enum Widget {
        PANEL(190, 112),
        GRAPH(190, 50);

        public final int width;
        public final int height;

        Widget(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }

    private static Widget dragging;
    private static int grabOffX;
    private static int grabOffY;

    private HudLayout() {
    }

    public static boolean isEditMode() {
        return SpongeRendClient.CONFIG.hudEditMode;
    }

    public static void toggleEditMode() {
        SpongeRendClient.CONFIG.hudEditMode = !SpongeRendClient.CONFIG.hudEditMode;
        dragging = null;
        if (!SpongeRendClient.CONFIG.hudEditMode) {
            SpongeRendClient.CONFIG.save();
        }
        SpongeRend.LOGGER.info("HUD edit mode {}", SpongeRendClient.CONFIG.hudEditMode ? "on (drag widgets, G to exit)" : "off");
    }

    public static int x(Widget w) {
        Config c = SpongeRendClient.CONFIG;
        return w == Widget.PANEL ? c.panelX : c.graphX;
    }

    public static int y(Widget w) {
        Config c = SpongeRendClient.CONFIG;
        return w == Widget.PANEL ? c.panelY : c.graphY;
    }

    public static void setPos(Widget w, int x, int y, int screenW, int screenH) {
        Config c = SpongeRendClient.CONFIG;
        x = Math.max(0, Math.min(x, screenW - w.width));
        y = Math.max(0, Math.min(y, screenH - w.height));
        if (w == Widget.PANEL) {
            c.panelX = x;
            c.panelY = y;
        } else {
            c.graphX = x;
            c.graphY = y;
        }
    }

    /** Mouse press while in edit mode: pick the topmost widget under the cursor. */
    public static boolean press(double mouseX, double mouseY) {
        if (!isEditMode()) {
            return false;
        }
        // Graph on top of the z-order: pick it first when overlapping.
        Widget[] order = {Widget.GRAPH, Widget.PANEL};
        for (Widget w : order) {
            int wx = x(w);
            int wy = y(w);
            if (mouseX >= wx && mouseX < wx + w.width && mouseY >= wy && mouseY < wy + w.height) {
                dragging = w;
                grabOffX = (int) (mouseX - wx);
                grabOffY = (int) (mouseY - wy);
                return true;
            }
        }
        return false;
    }

    public static boolean isDragging() {
        return dragging != null;
    }

    /** Mouse move while dragging: move the widget (live). */
    public static void move(double mouseX, double mouseY, int screenW, int screenH) {
        if (dragging == null) {
            return;
        }
        setPos(dragging, (int) mouseX - grabOffX, (int) mouseY - grabOffY, screenW, screenH);
    }

    /** Mouse release: persist the new position. */
    public static void release() {
        if (dragging != null) {
            dragging = null;
            SpongeRendClient.CONFIG.save();
            SpongeRend.LOGGER.info("HUD widget position saved");
        }
    }
}
