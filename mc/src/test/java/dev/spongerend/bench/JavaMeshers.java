package dev.spongerend.bench;

/**
 * Java reference meshers used in the benchmark (test-only).
 *
 * <p>{@link #greedy} is a line-by-line Java port of the Rust greedy mesher
 * (same padded 18^3 input, same rectangle merging) — it measures what the
 * native core gains over an equivalent Java implementation. {@link #naive}
 * culls hidden faces but never merges, approximating the classic
 * per-block-face approach used by many Java renderers — it measures the
 * algorithmic win of greedy merging on top.</p>
 */
final class JavaMeshers {
    static final int DIM = 18;
    static final int CORE = 16;

    private JavaMeshers() {
    }

    private static int idx(int x, int y, int z) {
        return (x * DIM + y) * DIM + z;
    }

    /** Returns the number of merged quads (Rust mesh_greedy equivalent). */
    static int greedy(short[] padded) {
        int quads = 0;
        short[] mask = new short[CORE * CORE];
        int[] x = new int[3];
        int[] q = new int[3];
        for (int axis = 0; axis < 3; axis++) {
            int du = (axis + 1) % 3;
            int dv = (axis + 2) % 3;
            q[axis] = 1;
            for (int slice = -1; slice < CORE; slice++) {
                java.util.Arrays.fill(mask, (short) 0);
                x[axis] = slice;
                for (int j = 0; j < CORE; j++) {
                    for (int k = 0; k < CORE; k++) {
                        x[du] = j;
                        x[dv] = k;
                        short a = padded[idx(x[0] + 1, x[1] + 1, x[2] + 1)];
                        short b = padded[idx(x[0] + q[0] + 1, x[1] + q[1] + 1, x[2] + q[2] + 1)];
                        short m = 0;
                        if (a != 0 && b == 0) {
                            m = a;
                        } else if (a == 0 && b != 0) {
                            m = (short) -b;
                        }
                        mask[j * CORE + k] = m;
                    }
                }
                boolean any = false;
                for (short m : mask) {
                    if (m != 0) { any = true; break; }
                }
                if (!any) {
                    continue;
                }
                for (int j = 0; j < CORE; j++) {
                    for (int k = 0; k < CORE; k++) {
                        short m = mask[j * CORE + k];
                        if (m == 0) {
                            continue;
                        }
                        int w = 1;
                        while (j + w < CORE && mask[(j + w) * CORE + k] == m) {
                            w++;
                        }
                        int h = 1;
                        outer:
                        while (k + h < CORE) {
                            for (int jj = j; jj < j + w; jj++) {
                                if (mask[jj * CORE + k + h] != m) {
                                    break outer;
                                }
                            }
                            h++;
                        }
                        for (int jj = j; jj < j + w; jj++) {
                            for (int kk = k; kk < k + h; kk++) {
                                mask[jj * CORE + kk] = 0;
                            }
                        }
                        quads++;
                    }
                }
            }
            q[axis] = 0;
        }
        return quads;
    }

    /** Returns the number of visible block faces without merging (vanilla-style). */
    static int naive(short[] padded) {
        int faces = 0;
        int[] p = new int[3];
        for (int x = 0; x < CORE; x++) {
            for (int y = 0; y < CORE; y++) {
                for (int z = 0; z < CORE; z++) {
                    short a = padded[idx(x + 1, y + 1, z + 1)];
                    if (a == 0) {
                        continue;
                    }
                    p[0] = x; p[1] = y; p[2] = z;
                    if (padded[idx(x + 2, y + 1, z + 1)] == 0) faces++;
                    if (padded[idx(x, y + 1, z + 1)] == 0) faces++;
                    if (padded[idx(x + 1, y + 2, z + 1)] == 0) faces++;
                    if (padded[idx(x + 1, y, z + 1)] == 0) faces++;
                    if (padded[idx(x + 1, y + 1, z + 2)] == 0) faces++;
                    if (padded[idx(x + 1, y + 1, z)] == 0) faces++;
                }
            }
        }
        return faces;
    }
}
