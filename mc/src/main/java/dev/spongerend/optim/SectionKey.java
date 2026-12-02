package dev.spongerend.optim;

/**
 * Packed section coordinates and spatial keys used by the delta scheduler.
 *
 * <p>All hot-path keys are primitive {@code long}s: no {@code SectionPos}
 * allocation, no boxing, no iterator garbage. 21 bits for X, 22 for Y and
 * 21 for Z is enough for any Minecraft world (X/Z ±1,048,576, Y ±2,097,152)
 * and leaves the sign bits correct for negative coordinates.</p>
 */
public final class SectionKey {
    private static final int X_BITS = 21;
    private static final int Y_BITS = 22;
    private static final int Z_BITS = 21;
    private static final int Z_SHIFT = 0;
    private static final int Y_SHIFT = Z_BITS;
    private static final int X_SHIFT = Z_BITS + Y_BITS;
    private static final long X_MASK = (1L << X_BITS) - 1;
    private static final long Y_MASK = (1L << Y_BITS) - 1;
    private static final long Z_MASK = (1L << Z_BITS) - 1;

    private SectionKey() {
    }

    public static long pack(int x, int y, int z) {
        return ((long) (x & X_MASK) << X_SHIFT)
                | ((long) (y & Y_MASK) << Y_SHIFT)
                | ((long) (z & Z_MASK) << Z_SHIFT);
    }

    public static int x(long key) {
        return (int) (key >> X_SHIFT);
    }

    public static int y(long key) {
        return (int) ((key << (64 - Y_BITS - Y_SHIFT)) >> (64 - Y_BITS));
    }

    public static int z(long key) {
        return (int) ((key << (64 - Z_BITS - Z_SHIFT)) >> (64 - Z_BITS));
    }

    /** Squared distance from a section key to a section coordinate. */
    public static long distanceSq(long key, int cx, int cy, int cz) {
        long dx = x(key) - cx;
        long dy = y(key) - cy;
        long dz = z(key) - cz;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Squared horizontal distance only (vertical work is cheaper to defer). */
    public static long horizontalDistanceSq(long key, int cx, int cz) {
        long dx = x(key) - cx;
        long dz = z(key) - cz;
        return dx * dx + dz * dz;
    }

    /** Morton code for spatial locality in the pending queue. */
    public static long morton(long key) {
        return (spread3(x(key) & X_MASK) << 2)
                | (spread3(y(key) & Y_MASK) << 1)
                | spread3(z(key) & Z_MASK);
    }

    private static long spread3(long value) {
        long v = value & 0x1FFFFF;
        v = (v | (v << 32)) & 0x1F00000000FFFFL;
        v = (v | (v << 16)) & 0x1F0000FF0000FFL;
        v = (v | (v << 8)) & 0x100F00F00F00F00FL;
        v = (v | (v << 4)) & 0x10C30C30C30C30C3L;
        v = (v | (v << 2)) & 0x1249249249249249L;
        return v;
    }
}
