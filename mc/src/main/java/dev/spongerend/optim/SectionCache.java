package dev.spongerend.optim;

/**
 * Small per-section metadata cache: last build tick, last access tick, mesh
 * hash and empty/solid bits. It never stores block arrays or meshes; the
 * point is to make the delta scheduler's decisions cheap.
 */
public final class SectionCache {
    private final LongIntMap lastBuild = new LongIntMap(512);
    private final LongIntMap lastAccess = new LongIntMap(512);
    private final LongIntMap meshHash = new LongIntMap(512);
    private final LongSet empty = new LongSet(128);
    private final LongSet solid = new LongSet(128);

    private int capacity = 4096;
    private int cooldownTicks = 1;
    private long hits;
    private long misses;
    private long evictions;

    public void configure(int capacity, int cooldownTicks) {
        this.capacity = Math.max(64, capacity);
        this.cooldownTicks = Math.max(0, cooldownTicks);
    }

    /** True when the section may be rebuilt now. */
    public boolean shouldBuild(long key, long tick) {
        int last = lastBuild.get(key, Integer.MIN_VALUE);
        if (last == Integer.MIN_VALUE) {
            misses++;
            return true;
        }
        if (tick - last < cooldownTicks) {
            hits++;
            return false;
        }
        return true;
    }

    public void markBuilt(long key, long tick) {
        lastBuild.put(key, (int) tick);
        touch(key, tick);
        // Eviction is intentionally not per-insert: with thousands of
        // sections each insert would scan the whole LRU map. The controller
        // calls maintain() a few times per second instead.
    }

    /** Amortised maintenance: evict only when the cache is over capacity. */
    public void maintain() {
        if (lastBuild.size() > capacity) {
            evictIfNeeded();
        }
    }

    public void touch(long key, long tick) {
        lastAccess.put(key, (int) tick);
    }

    public long lastBuild(long key) {
        return lastBuild.get(key, Integer.MIN_VALUE);
    }

    public void setHash(long key, int hash) {
        meshHash.put(key, hash);
    }

    public int hash(long key) {
        return meshHash.get(key, 0);
    }

    public void markEmpty(long key, boolean value) {
        if (value) {
            empty.add(key);
        } else {
            empty.remove(key);
        }
    }

    public boolean isKnownEmpty(long key) {
        return empty.contains(key);
    }

    public void markSolid(long key, boolean value) {
        if (value) {
            solid.add(key);
        } else {
            solid.remove(key);
        }
    }

    public boolean isKnownSolid(long key) {
        return solid.contains(key);
    }

    public void invalidate(long key) {
        lastBuild.remove(key);
        lastAccess.remove(key);
        meshHash.remove(key);
        empty.remove(key);
        solid.remove(key);
    }

    public void clear() {
        lastBuild.clear();
        lastAccess.clear();
        meshHash.clear();
        empty.clear();
        solid.clear();
    }

    public int size() {
        return lastBuild.size();
    }

    public long hits() {
        return hits;
    }

    public long misses() {
        return misses;
    }

    public long evictions() {
        return evictions;
    }

    private void evictIfNeeded() {
        while (lastBuild.size() > capacity) {
            long oldest = lastAccess.removeMin();
            if (oldest == Long.MIN_VALUE) {
                return;
            }
            invalidate(oldest);
            evictions++;
        }
    }
}
