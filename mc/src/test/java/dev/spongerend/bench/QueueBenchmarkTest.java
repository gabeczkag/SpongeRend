package dev.spongerend.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.spongerend.optim.DeltaQueue;
import dev.spongerend.optim.LightBatch;
import dev.spongerend.optim.SectionKey;

/** Primitive queue throughput and duplicate-collapse ratio. */
class QueueBenchmarkTest {

    @Test
    void deltaQueueStress() {
        DeltaQueue queue = new DeltaQueue();
        queue.configure(8192, 40, 0);
        int requests = 200_000;
        long start = System.nanoTime();
        for (int i = 0; i < requests; i++) {
            long key = SectionKey.pack(i % 4096, 0, i % 128);
            queue.enqueue(key, 0, i / 20, 0, 0, 0);
        }
        long enqueueMs = (System.nanoTime() - start) / 1_000_000L;

        long[] keys = new long[128];
        int[] flags = new int[128];
        int selected = 0;
        long tick = requests / 20 + 1;
        while (queue.size() > 0) {
            selected += queue.select(tick++, 0, 0, 0, 0, 0, 96, keys, flags);
        }
        System.out.printf("[delta-bench] %,d requests in %d ms (%,d req/s), coalesced %,d, selected %,d%n",
                requests, enqueueMs, requests * 1000L / Math.max(1, enqueueMs),
                queue.coalescedCount(), selected);
        assertTrue(queue.coalescedCount() > requests / 2, "most requests should be duplicates");
        assertTrue(queue.size() == 0);
    }

    @Test
    void lightQueueStress() {
        LightBatch batch = new LightBatch();
        batch.configure(8192, 90, 0);
        int requests = 200_000;
        long start = System.nanoTime();
        for (int i = 0; i < requests; i++) {
            long key = LightBatch.packPos(i % 128, 64, i % 4096);
            batch.enqueue(key, i / 20, 0, 64, 0);
        }
        long enqueueMs = (System.nanoTime() - start) / 1_000_000L;

        long[] out = new long[1024];
        int selected = 0;
        long tick = requests / 20 + 1;
        while (batch.size() > 0) {
            selected += batch.select(tick++, 0, 64, 0, 1024, out);
        }
        System.out.printf("[light-bench] %,d checks in %d ms (%,d checks/s), coalesced %,d, released %,d%n",
                requests, enqueueMs, requests * 1000L / Math.max(1, enqueueMs),
                batch.coalescedCount(), selected);
        assertTrue(batch.coalescedCount() > requests / 2, "most light checks should be duplicates");
        assertEquals(0, batch.size());
    }
}
