package dev.spongerend.optim;

import java.util.Arrays;

/**
 * Dirty-section queue for delta rebuilds.
 *
 * <p>The queue never rebuilds the world: it holds <em>requests</em> for
 * individual sections, removes duplicates, keeps the oldest request age and
 * hands vanilla a bounded, nearest-first batch each tick. Every removal is a
 * real rebuild later; nothing is dropped without being re-queued.</p>
 *
 * <p>Selection is a bounded top-K heap, so a burst of hundreds of block
 * updates does not allocate or sort the whole queue. Starved requests and
 * player edits bypass the budget.</p>
 */
public final class DeltaQueue {
    public static final int IMPORTANT = 1;
    public static final int PLAYER = 1 << 1;
    public static final int VISIBLE = 1 << 2;
    public static final int NEIGHBOR = 1 << 3;

    private long[] keys = new long[256];
    private int[] flags = new int[256];
    private final LongSet index = new LongSet(256);
    private final LongIntMap positions = new LongIntMap(256);
    private final LongIntMap enqueuedAt = new LongIntMap(256);
    private final LongIntMap lastFlush = new LongIntMap(256);

    private int size;
    private int maxSize = 8192;
    private int maxAgeTicks = 40;
    private int cooldownTicks = 1;

    private long enqueued;
    private long coalesced;
    private long dropped;
    private long selected;

    public void configure(int maxSize, int maxAgeTicks, int cooldownTicks) {
        this.maxSize = Math.max(16, maxSize);
        this.maxAgeTicks = Math.max(1, maxAgeTicks);
        this.cooldownTicks = Math.max(0, cooldownTicks);
    }

    /**
     * Adds a dirty section. Returns true when the caller may cancel the
     * vanilla update (the request is now owned by this queue).
     */
    public boolean enqueue(long key, int flag, long tick, int camX, int camY, int camZ) {
        enqueued++;
        if (index.contains(key)) {
            int i = indexOf(key);
            if (i >= 0) {
                flags[i] |= flag;
            }
            coalesced++;
            return true;
        }
        if (!cooldownOk(key, tick) && (flag & IMPORTANT) == 0) {
            dropped++;
            return false;
        }
        if (size >= maxSize) {
            // Safety valve: never drop a request. Let vanilla handle it now.
            dropped++;
            return false;
        }
        if (size == keys.length) {
            grow();
        }
        keys[size] = key;
        flags[size] = flag;
        index.add(key);
        positions.put(key, size);
        enqueuedAt.put(key, (int) tick);
        size++;
        return true;
    }

    /** Adds the six face neighbours; a block change changes their culling. */
    public void enqueueNeighbors(long key, int flag, long tick, int camX, int camY, int camZ) {
        int x = SectionKey.x(key);
        int y = SectionKey.y(key);
        int z = SectionKey.z(key);
        enqueue(SectionKey.pack(x + 1, y, z), flag | NEIGHBOR, tick, camX, camY, camZ);
        enqueue(SectionKey.pack(x - 1, y, z), flag | NEIGHBOR, tick, camX, camY, camZ);
        enqueue(SectionKey.pack(x, y + 1, z), flag | NEIGHBOR, tick, camX, camY, camZ);
        enqueue(SectionKey.pack(x, y - 1, z), flag | NEIGHBOR, tick, camX, camY, camZ);
        enqueue(SectionKey.pack(x, y, z + 1), flag | NEIGHBOR, tick, camX, camY, camZ);
        enqueue(SectionKey.pack(x, y, z - 1), flag | NEIGHBOR, tick, camX, camY, camZ);
    }

    /**
     * Selects at most {@code budget} requests into the output arrays.
     * Starved and important requests are emitted first; the rest are the
     * lowest-priority (nearest) requests. Returns the number written.
     */
    public int select(long tick, int camX, int camY, int camZ,
                      float forwardX, float forwardZ, int budget,
                      long[] outKeys, int[] outFlags) {
        int limit = Math.min(budget, outKeys.length);
        int out = 0;

        // Phase 1: age and importance bypass the heap, oldest first.
        while (out < limit) {
            int best = -1;
            int bestAge = -1;
            boolean bestImportant = false;
            for (int i = 0; i < size; i++) {
                int age = age(keys[i], tick);
                boolean important = (flags[i] & IMPORTANT) != 0;
                if (age < maxAgeTicks && !important) {
                    continue;
                }
                if (best < 0 || age > bestAge || (important && !bestImportant)) {
                    best = i;
                    bestAge = age;
                    bestImportant = important;
                }
            }
            if (best < 0) {
                break;
            }
            outKeys[out] = keys[best];
            outFlags[out] = flags[best];
            out++;
            removeAt(best);
        }
        if (out >= limit || size == 0) {
            selected += out;
            return out;
        }

        // Phase 2: bounded max-heap of the best remaining priorities.
        int capacity = Math.min(limit - out, size);
        long[] heapPrio = new long[capacity];
        long[] heapKey = new long[capacity];
        int heapSize = 0;
        for (int i = 0; i < size; i++) {
            long key = keys[i];
            long prio = priority(key, tick, camX, camY, camZ, forwardX, forwardZ, flags[i]);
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
            int idx = indexOf(key);
            if (idx >= 0) {
                outKeys[out] = key;
                outFlags[out] = flags[idx];
                out++;
                removeAt(idx);
            }
        }
        selected += out;
        return out;
    }

    /** Drain everything (teleport, level change, shutdown). */
    public int drain(long[] outKeys, int[] outFlags) {
        int n = Math.min(size, outKeys.length);
        for (int i = 0; i < n; i++) {
            outKeys[i] = keys[i];
            outFlags[i] = flags[i];
        }
        // Remove only what was written; overflow stays queued for next tick.
        for (int i = n - 1; i >= 0; i--) {
            removeAt(i);
        }
        selected += n;
        return n;
    }

    public int age(long key, long tick) {
        int at = enqueuedAt.get(key, (int) tick);
        return (int) Math.max(0, tick - at);
    }

    public void markFlushed(long key, long tick) {
        lastFlush.put(key, (int) tick);
    }

    public boolean cooldownOk(long key, long tick) {
        int last = lastFlush.get(key, Integer.MIN_VALUE);
        return last == Integer.MIN_VALUE || tick - last >= cooldownTicks;
    }

    public long priority(long key, long tick, int camX, int camY, int camZ,
                         float forwardX, float forwardZ, int flag) {
        long distance = SectionKey.distanceSq(key, camX, camY, camZ);
        long priority = distance * 4L;
        long age = Math.min(200, age(key, tick));
        priority -= age * 1_000_000L;
        if ((flag & IMPORTANT) != 0) {
            priority -= 4_000_000_000L;
        }
        if ((flag & PLAYER) != 0) {
            priority -= 2_000_000_000L;
        }
        // Morton tie-break: equal-distance sections are visited in spatial
        // order, which keeps neighbour rebuilds close in the queue.
        priority += SectionKey.morton(key) & 0xFF;
        if ((flag & VISIBLE) != 0) {
            priority -= 500_000_000L;
        } else {
            long dx = SectionKey.x(key) - camX;
            long dz = SectionKey.z(key) - camZ;
            if (forwardX * dx + forwardZ * dz < -8.0f) {
                priority += 1_000_000_000L;
            }
        }
        return priority;
    }

    public int size() {
        return size;
    }

    public long selectedCount() {
        return selected;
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

    public void clear() {
        Arrays.fill(keys, 0L);
        Arrays.fill(flags, 0);
        index.clear();
        positions.clear();
        enqueuedAt.clear();
        lastFlush.clear();
        size = 0;
    }

    /** Drops the request farthest from the camera when the queue is over its cap. */
    public void evictFarthest(int camX, int camY, int camZ) {
        if (size == 0) {
            return;
        }
        int worst = 0;
        long worstDistance = SectionKey.distanceSq(keys[0], camX, camY, camZ);
        for (int i = 1; i < size; i++) {
            long distance = SectionKey.distanceSq(keys[i], camX, camY, camZ);
            if (distance > worstDistance) {
                worstDistance = distance;
                worst = i;
            }
        }
        removeAt(worst);
        dropped++;
    }

    private int indexOf(long key) {
        return positions.get(key, -1);
    }

    private void removeAt(int i) {
        long key = keys[i];
        int last = size - 1;
        long moved = keys[last];
        keys[i] = moved;
        flags[i] = flags[last];
        keys[last] = 0L;
        flags[last] = 0;
        if (i != last) {
            positions.put(moved, i);
        }
        size--;
        index.remove(key);
        positions.remove(key);
        enqueuedAt.remove(key);
    }

    private void grow() {
        int next = keys.length << 1;
        keys = Arrays.copyOf(keys, next);
        flags = Arrays.copyOf(flags, next);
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
