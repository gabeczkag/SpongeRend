package dev.spongerend.client;

import net.minecraft.client.gui.Font;

/**
 * Auto text hitboxes (version-agnostic): {@link #placePacked} returns
 * coordinates for a string such that it does not overlap previously placed
 * text — first one row down, then beside to the right. Primitive arrays and a
 * packed long result: zero allocation per text per frame.
 */
final class TextLayout {
    private int[] xs = new int[16];
    private int[] ys = new int[16];
    private int[] ws = new int[16];
    private int[] hs = new int[16];
    private int size;

    void beginFrame() {
        size = 0;
    }

    /** Returns packed {@code (x << 32) | (y & 0xFFFFFFFF)}. */
    long placePacked(Font font, String text, int x, int y) {
        int w = font.width(text);
        int h = font.lineHeight;
        int bx = x;
        int by = y;

        int shifts = 0;
        while (collides(bx, by, w, h) && shifts < 2) {
            by += h + 1;
            shifts++;
        }
        if (collides(bx, by, w, h)) {
            bx += w + 6;
            while (collides(bx, by, w, h) && bx < 8192) {
                bx += w + 6;
            }
        }

        add(bx, by, w, h);
        return ((long) bx << 32) | (by & 0xFFFFFFFFL);
    }

    /** Legacy array form; kept for callers that still need separate values. */
    int[] place(Font font, String text, int x, int y) {
        long packed = placePacked(font, text, x, y);
        return new int[] {(int) (packed >> 32), (int) packed};
    }

    private void add(int x, int y, int w, int h) {
        if (size == xs.length) {
            int next = size << 1;
            xs = java.util.Arrays.copyOf(xs, next);
            ys = java.util.Arrays.copyOf(ys, next);
            ws = java.util.Arrays.copyOf(ws, next);
            hs = java.util.Arrays.copyOf(hs, next);
        }
        xs[size] = x;
        ys[size] = y;
        ws[size] = w;
        hs[size] = h;
        size++;
    }

    private boolean collides(int x, int y, int w, int h) {
        for (int i = 0; i < size; i++) {
            if (x < xs[i] + ws[i] && xs[i] < x + w
                    && y < ys[i] + hs[i] && ys[i] < y + h) {
                return true;
            }
        }
        return false;
    }
}
