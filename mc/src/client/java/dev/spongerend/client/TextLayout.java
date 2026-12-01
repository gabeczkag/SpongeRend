package dev.spongerend.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;

/**
 * Auto text hitboxes (version-agnostic): {@link #place} returns coordinates
 * for a string such that it does not overlap previously placed text —
 * first one row down, then beside to the right. The caller draws the text
 * with its own Minecraft-version API. Reset once per frame.
 */
final class TextLayout {
    record Box(int x, int y, int w, int h) {
        boolean overlaps(Box o) {
            return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }
    }

    private final List<Box> placed = new ArrayList<>();

    void beginFrame() {
        placed.clear();
    }

    /** Returns {x, y} where the text can be drawn without overlapping others. */
    public int[] place(Font font, String text, int x, int y) {
        int w = font.width(text);
        int h = font.lineHeight;
        Box box = new Box(x, y, w, h);

        int shifts = 0;
        while (collides(box) && shifts < 2) {
            box = new Box(box.x, box.y + h + 1, w, h);
            shifts++;
        }
        if (collides(box)) {
            box = new Box(box.x + w + 6, box.y, w, h);
            while (collides(box) && box.x < 8192) {
                box = new Box(box.x + w + 6, box.y, w, h);
            }
        }

        placed.add(box);
        return new int[] {box.x, box.y};
    }

    private boolean collides(Box candidate) {
        for (Box b : placed) {
            if (candidate.overlaps(b)) {
                return true;
            }
        }
        return false;
    }
}
