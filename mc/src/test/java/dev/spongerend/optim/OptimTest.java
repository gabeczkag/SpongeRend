package dev.spongerend.optim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OptimTest {

    @Test
    void sectionKeyRoundTripsNegativeCoordinates() {
        long key = SectionKey.pack(-1234, -64, 9876);
        assertEquals(-1234, SectionKey.x(key));
        assertEquals(-64, SectionKey.y(key));
        assertEquals(9876, SectionKey.z(key));
    }

    @Test
    void sectionKeyRoundTripsExtremes() {
        long key = SectionKey.pack(-1_048_576, -2_097_152, 1_048_575);
        assertEquals(-1_048_576, SectionKey.x(key));
        assertEquals(-2_097_152, SectionKey.y(key));
        assertEquals(1_048_575, SectionKey.z(key));
    }

    @Test
    void sectionDistanceUsesAllAxes() {
        long key = SectionKey.pack(3, 4, 12);
        assertEquals(169, SectionKey.distanceSq(key, 0, 0, 0));
        assertEquals(153, SectionKey.horizontalDistanceSq(key, 0, 0));
    }

    @Test
    void longSetAddsContainsAndRemoves() {
        LongSet set = new LongSet(4);
        assertTrue(set.add(7));
        assertTrue(set.add(-9));
        assertFalse(set.add(7));
        assertTrue(set.contains(-9));
        assertTrue(set.remove(7));
        assertFalse(set.contains(7));
        assertTrue(set.add(7));
        assertEquals(2, set.size());
    }

    @Test
    void longSetGrowsAndSnapshots() {
        LongSet set = new LongSet(4);
        for (int i = 0; i < 10_000; i++) {
            set.add(i * 31L - 5000);
        }
        assertEquals(10_000, set.size());
        long[] out = new long[10_000];
        assertEquals(10_000, set.snapshot(out));
        for (long key : out) {
            assertTrue(set.contains(key));
        }
        set.clear();
        assertEquals(0, set.size());
    }

    @Test
    void longIntMapPutAddAndRemoveMin() {
        LongIntMap map = new LongIntMap(4);
        map.put(10, 5);
        assertEquals(5, map.get(10, -1));
        assertEquals(8, map.addTo(10, 3));
        assertEquals(3, map.addTo(11, 3));
        assertEquals(11, map.removeMin());
        map.remove(10);
        assertEquals(0, map.size());
    }

    @Test
    void deltaQueueDeduplicatesAndMergesFlags() {
        DeltaQueue queue = new DeltaQueue();
        queue.configure(64, 40, 0);
        assertTrue(queue.enqueue(1, 0, 0, 0, 0, 0));
        assertTrue(queue.enqueue(1, DeltaQueue.IMPORTANT, 0, 0, 0, 0));
        assertEquals(1, queue.size());
        assertEquals(1, queue.coalescedCount());
    }

    @Test
    void deltaQueueReleasesStarvedRequestFirst() {
        DeltaQueue queue = new DeltaQueue();
        queue.configure(64, 10, 0);
        queue.enqueue(SectionKey.pack(100, 0, 100), 0, 0, 0, 0, 0);
        queue.enqueue(SectionKey.pack(1, 0, 1), 0, 20, 0, 0, 0);
        long[] keys = new long[4];
        int[] flags = new int[4];
        int n = queue.select(30, 0, 0, 0, 0, 0, 1, keys, flags);
        assertEquals(1, n);
        assertEquals(SectionKey.pack(100, 0, 100), keys[0]);
    }

    @Test
    void deltaQueueHonoursBudgetAndKeepsOverflow() {
        DeltaQueue queue = new DeltaQueue();
        queue.configure(64, 100, 0);
        for (int i = 0; i < 5; i++) {
            queue.enqueue(SectionKey.pack(i, 0, 0), 0, 0, 0, 0, 0);
        }
        long[] keys = new long[8];
        int[] flags = new int[8];
        assertEquals(2, queue.select(1, 0, 0, 0, 0, 0, 2, keys, flags));
        assertEquals(3, queue.size());
    }

    @Test
    void deltaQueueCooldownBlocksImmediateRepeat() {
        DeltaQueue queue = new DeltaQueue();
        queue.configure(64, 100, 5);
        long key = SectionKey.pack(0, 0, 0);
        assertTrue(queue.enqueue(key, 0, 10, 0, 0, 0));
        long[] keys = new long[1];
        int[] flags = new int[1];
        assertEquals(1, queue.select(10, 0, 0, 0, 0, 0, 1, keys, flags));
        queue.markFlushed(key, 10);
        assertFalse(queue.enqueue(key, 0, 12, 0, 0, 0));
        assertTrue(queue.enqueue(key, 0, 16, 0, 0, 0));
    }

    @Test
    void deltaQueueEvictsWhenOverCapacity() {
        DeltaQueue queue = new DeltaQueue();
        queue.configure(16, 100, 0);
        for (int i = 0; i < 40; i++) {
            queue.enqueue(SectionKey.pack(i, 0, 0), 0, 0, 0, 0, 0);
        }
        assertTrue(queue.size() <= 16);
        assertTrue(queue.droppedCount() > 0);
    }

    @Test
    void deltaQueueDrainKeepsOverflow() {
        DeltaQueue queue = new DeltaQueue();
        queue.configure(64, 100, 0);
        for (int i = 0; i < 5; i++) {
            queue.enqueue(SectionKey.pack(i, 0, 0), 0, 0, 0, 0, 0);
        }
        long[] keys = new long[2];
        int[] flags = new int[2];
        assertEquals(2, queue.drain(keys, flags));
        assertEquals(3, queue.size());
    }

    @Test
    void lightBatchDeduplicatesAndBypassesNearPlayer() {
        LightBatch batch = new LightBatch();
        batch.configure(128, 90, 3);
        long near = LightBatch.packPos(1, 64, 1);
        assertFalse(batch.enqueue(near, 0, 0, 64, 0));
        long far = LightBatch.packPos(40, 64, 40);
        assertTrue(batch.enqueue(far, 0, 0, 64, 0));
        assertTrue(batch.enqueue(far, 0, 0, 64, 0));
        assertEquals(1, batch.size());
        assertEquals(1, batch.coalescedCount());
    }

    @Test
    void lightBatchSelectsBudgetAndAges() {
        LightBatch batch = new LightBatch();
        batch.configure(128, 5, 0);
        long a = LightBatch.packPos(40, 64, 40);
        long b = LightBatch.packPos(80, 64, 80);
        batch.enqueue(a, 0, 0, 64, 0);
        batch.enqueue(b, 0, 0, 64, 0);
        long[] out = new long[4];
        assertEquals(1, batch.select(1, 0, 64, 0, 1, out));
        assertEquals(1, batch.size());
        assertEquals(1, batch.select(10, 0, 64, 0, 1, out));
        assertEquals(0, batch.size());
    }

    @Test
    void lightPositionRoundTrips() {
        long key = LightBatch.packPos(-3000, -64, 7000);
        assertEquals(-3000, LightBatch.positionX(key));
        assertEquals(-64, LightBatch.positionY(key));
        assertEquals(7000, LightBatch.positionZ(key));
    }

    @Test
    void sectionCacheCooldownAndEviction() {
        SectionCache cache = new SectionCache();
        cache.configure(64, 5);
        long key = SectionKey.pack(0, 0, 0);
        assertTrue(cache.shouldBuild(key, 0));
        cache.markBuilt(key, 0);
        assertFalse(cache.shouldBuild(key, 3));
        assertTrue(cache.shouldBuild(key, 6));
        for (int i = 0; i < 200; i++) {
            cache.markBuilt(SectionKey.pack(i, 0, 0), 10 + i);
        }
        cache.maintain();
        assertTrue(cache.size() <= 64);
        assertTrue(cache.evictions() > 0);
    }
}
