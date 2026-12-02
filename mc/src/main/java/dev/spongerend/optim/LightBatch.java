package dev.spongerend.optim;

import java.util.Arrays;

/**
 * Deferred light-check queue. Light engines call {@code checkBlock} for each
 * changed block; during a burst (explosion, fluid, large build) that becomes
 * thousands of checks per frame. This queue deduplicates positions, keeps the
 * oldest request age and releases a bounded nearest-first batch on a fixed
 * interval (default 30 client ticks). Positions near the camera always pass
 * through immediately, so local edits never feel delayed.
 */
public final class LightBatch {
    private long[] positions = new long[256];
    private final LongSet index = new LongSet(256);
    private final LongIntMap positionsIndex = new LongIntMap(256);
    private final LongIntMap enqueuedAt = new LongIntMap(256);

    private int size;
    private int maxSize = 8192;
    private int maxAgeTicks = 90;
    private int nearRadius = 3;

    private long enqueued;
    private long coalesced;
    private long dropped;
    private long flushed;

    public void configure(int maxSize, int maxAgeTicks, int nearRadius) {
        this.maxSize = Math.max(64, maxSize);
        this.maxAgeTicks = Math.max(1, maxAgeTicks);
        this.nearRadius = Math.max(0, nearRadius);
    }

    /**
     * Returns true when vanilla should skip the check (the queue owns it),
     * false when it must pass through now (near camera, overflow, disabled).
     */
    public boolean enqueue(long posKey, long tick, int camX, int camY, int camZ) {
        enqueued++;
        if (index.contains(posKey)) {
            coalesced++;
            return true;
        }
        if (near(posKey, camX, camY, camZ)) {
            dropped++;
            return false;
        }
        if (size >= maxSize) {
            dropped++;
            return false;
        }
        if (size == positions.length) {
            positions = Arrays.copyOf(positions, positions.length << 1);
        }
        positions[size] = posKey;
        index.add(posKey);
        positionsIndex.put(posKey, size);
        enqueuedAt.put(posKey, (int) tick);
        size++;
        return true;
    }

    public int select(long tick, int camX, int camY, int camZ, int budget, long[] out) {
        int limit = Math.min(Math.min(budget, out.length), size);
        int count = 0;

        for (int i = size - 1; i >= 0 && count < limit; i--) {
            long key = positions[i];
            if (age(key, tick) >= maxAgeTicks) {
                out[count++] = key;
                removeAt(i);
            }
        }
        if (count >= limit || size == 0) {
            flushed += count;
            return count;
        }

        int capacity = Math.min(limit - count, size);
        long[] heapPrio = new long[capacity];
        long[] heapKey = new long[capacity];
        int heapSize = 0;
        for (int i = 0; i < size; i++) {
            long key = positions[i];
            long prio = priority(key, tick, camX, camY, camZ);
            if (heapSize < capacity) {
                heapPrio[heapSize] = prio;
                heapKey[heapSize] = key;
                siftUp(heapPrio, heapKey, heapSize++);
            } else if (prio < heapPrio[0]) {
                heapPrio[0] = prio;
                heapKey[0] = key;
                siftDown(heapPrio, heapKey, 0, heapSize);
            }
        }
        for (int i = heapSize - 1; i >= 0; i--) {
            long key = heapKey[i];
            int at = indexOf(key);
            if (at >= 0) {
                out[count++] = key;
                removeAt(at);
            }
        }
        flushed += count;
        return count;
    }

    /** Removes up to {@code out.length} positions (level change/teleport). */
    public int drain(long[] out) {
        int n = Math.min(size, out.length);
        for (int i = 0; i < n; i++) {
            out[i] = positions[i];
        }
        for (int i = n - 1; i >= 0; i--) {
            removeAt(i);
        }
        flushed += n;
        return n;
    }

    public int age(long posKey, long tick) {
        int at = enqueuedAt.get(posKey, (int) tick);
        return (int) Math.max(0, tick - at);
    }

    public long priority(long posKey, long tick, int camX, int camY, int camZ) {
        long dx = positionX(posKey) - camX;
        long dy = positionY(posKey) - camY;
        long dz = positionZ(posKey) - camZ;
        long distance = dx * dx + dy * dy + dz * dz;
        return distance - Math.min(120, age(posKey, tick)) * 64L;
    }

    public int size() {
        return size;
    }

    public long enqueuedCount() {
        return enqueued;
    }

    public long coalescedCount() {
        return coalesced;
    }

    public long droppedCount() {
        return dropped;
    }

    public long flushedCount() {
        return flushed;
    }

    public void clear() {
        Arrays.fill(positions, 0L);
        index.clear();
        positionsIndex.clear();
        enqueuedAt.clear();
        size = 0;
    }

    public static long packPos(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38)
                | ((long) (z & 0x3FFFFFF) << 12)
                | (y & 0xFFF);
    }

    public static int positionX(long key) {
        return (int) (key >> 38);
    }

    public static int positionY(long key) {
        return (int) (key << 52 >> 52);
    }

    public static int positionZ(long key) {
        return (int) (key << 26 >> 38);
    }

    public static long sectionOf(long posKey) {
        return SectionKey.pack(positionX(posKey) >> 4, positionY(posKey) >> 4, positionZ(posKey) >> 4);
    }

    private boolean near(long posKey, int camX, int camY, int camZ) {
        if (nearRadius <= 0) {
            return false;
        }
        int dx = Math.abs(positionX(posKey) - camX);
        int dy = Math.abs(positionY(posKey) - camY);
        int dz = Math.abs(positionZ(posKey) - camZ);
        return dx <= nearRadius && dy <= nearRadius && dz <= nearRadius;
    }

    private int indexOf(long key) {
        return positionsIndex.get(key, -1);
    }

    private void removeAt(int i) {
        long key = positions[i];
        int last = size - 1;
        long moved = positions[last];
        positions[i] = moved;
        positions[last] = 0L;
        if (i != last) {
            positionsIndex.put(moved, i);
        }
        size--;
        index.remove(key);
        positionsIndex.remove(key);
        enqueuedAt.remove(key);
    }

    private static void siftUp(long[] priority, long[] key, int i) {
        while (i > 0) {
            int parent = (i - 1) >>> 1;
            if (priority[parent] >= priority[i]) {
                return;
            }
            swap(priority, key, parent, i);
            i = parent;
        }
    }

    private static void siftDown(long[] priority, long[] key, int i, int size) {
        while (true) {
            int left = (i << 1) + 1;
            if (left >= size) {
                return;
            }
            int right = left + 1;
            int larger = right < size && priority[right] > priority[left] ? right : left;
            if (priority[i] >= priority[larger]) {
                return;
            }
            swap(priority, key, i, larger);
            i = larger;
        }
    }

    private static void swap(long[] priority, long[] key, int a, int b) {
        long p = priority[a];
        priority[a] = priority[b];
        priority[b] = p;
        long k = key[a];
        key[a] = key[b];
        key[b] = k;
    }
}
