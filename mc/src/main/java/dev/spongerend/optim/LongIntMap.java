package dev.spongerend.optim;

import java.util.Arrays;

/**
 * Primitive open-addressing {@code long -> int} map (ages, cooldowns,
 * last-build ticks). Same allocation rules as {@link LongSet}.
 */
public final class LongIntMap {
    private static final byte EMPTY = 0;
    private static final byte USED = 1;
    private static final byte DELETED = 2;
    private static final float LOAD_FACTOR = 0.62f;

    private long[] keys;
    private int[] values;
    private byte[] states;
    private int mask;
    private int size;
    private int used;

    public LongIntMap() {
        this(64);
    }

    public LongIntMap(int expected) {
        int capacity = 1;
        while (capacity < expected / LOAD_FACTOR) {
            capacity <<= 1;
        }
        keys = new long[capacity];
        values = new int[capacity];
        states = new byte[capacity];
        mask = capacity - 1;
    }

    public void put(long key, int value) {
        int slot = find(key);
        if (states[slot] == USED) {
            values[slot] = value;
            return;
        }
        boolean wasDeleted = states[slot] == DELETED;
        keys[slot] = key;
        values[slot] = value;
        states[slot] = USED;
        size++;
        if (!wasDeleted) {
            used++;
            if (used > keys.length * LOAD_FACTOR) {
                grow();
            }
        }
    }

    public int get(long key, int fallback) {
        int slot = find(key);
        return states[slot] == USED ? values[slot] : fallback;
    }

    public boolean containsKey(long key) {
        return states[find(key)] == USED;
    }

    /** Adds {@code delta} to the current value (0 when absent); returns the new value. */
    public int addTo(long key, int delta) {
        int slot = find(key);
        if (states[slot] == USED) {
            values[slot] += delta;
            return values[slot];
        }
        put(key, delta);
        return delta;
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

    /** Removes and returns the key with the smallest value; {@code Long.MIN_VALUE} when empty. */
    public long removeMin() {
        long bestKey = Long.MIN_VALUE;
        int bestValue = Integer.MAX_VALUE;
        int bestSlot = -1;
        for (int i = 0; i < keys.length; i++) {
            if (states[i] == USED && values[i] < bestValue) {
                bestValue = values[i];
                bestKey = keys[i];
                bestSlot = i;
            }
        }
        if (bestSlot >= 0) {
            states[bestSlot] = DELETED;
            size--;
        }
        return bestKey;
    }

    private int find(long key) {
        int slot = (int) LongSet.mix64(key) & mask;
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

    private void grow() {
        long[] oldKeys = keys;
        int[] oldValues = values;
        byte[] oldStates = states;
        keys = new long[oldKeys.length << 1];
        values = new int[oldKeys.length << 1];
        states = new byte[oldKeys.length << 1];
        mask = keys.length - 1;
        size = 0;
        used = 0;
        for (int i = 0; i < oldKeys.length; i++) {
            if (oldStates[i] == USED) {
                put(oldKeys[i], oldValues[i]);
            }
        }
    }
}
