package dev.spongerend.optim;

import java.util.Arrays;
import java.util.function.LongConsumer;

/**
 * Primitive open-addressing set of {@code long} keys.
 *
 * <p>Hot-path rules: no boxing, no iterators, no per-operation allocation.
 * Tombstones make removal safe; the table rehashes when used+deleted crosses
 * the load factor. Used by the delta scheduler for dirty section keys and by
 * the light batcher for packed block positions.</p>
 */
public final class LongSet {
    private static final byte EMPTY = 0;
    private static final byte USED = 1;
    private static final byte DELETED = 2;
    private static final float LOAD_FACTOR = 0.62f;

    private long[] keys;
    private byte[] states;
    private int mask;
    private int size;
    private int used;

    public LongSet() {
        this(64);
    }

    public LongSet(int expected) {
        int capacity = 1;
        while (capacity < expected / LOAD_FACTOR) {
            capacity <<= 1;
        }
        keys = new long[capacity];
        states = new byte[capacity];
        mask = capacity - 1;
    }

    /** Adds a key. Returns true when it was not present. */
    public boolean add(long key) {
        int slot = find(key);
        if (states[slot] == USED) {
            return false;
        }
        boolean wasDeleted = states[slot] == DELETED;
        keys[slot] = key;
        states[slot] = USED;
        size++;
        if (!wasDeleted) {
            used++;
            if (used > keys.length * LOAD_FACTOR) {
                grow();
            }
        }
        return true;
    }

    public boolean contains(long key) {
        return states[find(key)] == USED;
    }

    public boolean remove(long key) {
        int slot = find(key);
        if (states[slot] != USED) {
            return false;
        }
        states[slot] = DELETED;
        size--;
        return true;
    }

    public void clear() {
        Arrays.fill(states, EMPTY);
        size = 0;
        used = 0;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int capacity() {
        return keys.length;
    }

    public int tombstones() {
        int deleted = 0;
        for (byte state : states) {
            if (state == DELETED) {
                deleted++;
            }
        }
        return deleted;
    }

    public float loadFactor() {
        return keys.length == 0 ? 0f : (float) used / keys.length;
    }

    /** Visits every key; allocation-free. */
    public void forEach(LongConsumer consumer) {
        for (int i = 0; i < keys.length; i++) {
            if (states[i] == USED) {
                consumer.accept(keys[i]);
            }
        }
    }

    /** Copies keys into {@code out}; returns the number written. */
    public int snapshot(long[] out) {
        int n = 0;
        for (int i = 0; i < keys.length && n < out.length; i++) {
            if (states[i] == USED) {
                out[n++] = keys[i];
            }
        }
        return n;
    }

    /** Adds every key from another set. */
    public void addAll(LongSet other) {
        other.forEach(this::add);
    }

    private int find(long key) {
        int slot = index(key);
        while (true) {
            byte state = states[slot];
            if (state == EMPTY) {
                return slot;
            }
            if (state == USED && keys[slot] == key) {
                return slot;
            }
            slot = (slot + 1) & mask;
        }
    }

    private int index(long key) {
        return (int) mix64(key) & mask;
    }

    private void grow() {
        rehash(keys.length << 1);
    }

    private void rehash(int newCapacity) {
        long[] oldKeys = keys;
        byte[] oldStates = states;
        keys = new long[newCapacity];
        states = new byte[newCapacity];
        mask = newCapacity - 1;
        size = 0;
        used = 0;
        for (int i = 0; i < oldKeys.length; i++) {
            if (oldStates[i] == USED) {
                add(oldKeys[i]);
            }
        }
    }

    static long mix64(long value) {
        value ^= value >>> 33;
        value *= 0xff51afd7ed558ccdL;
        value ^= value >>> 33;
        value *= 0xc4ceb9fe1a85ec53L;
        value ^= value >>> 33;
        return value;
    }
}
