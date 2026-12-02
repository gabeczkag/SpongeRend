package dev.spongerend.profile;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

import com.google.gson.GsonBuilder;

import dev.spongerend.SpongeRend;

/**
 * Low-overhead in-game profiler. Named buckets record count/total/max in
 * nanoseconds; a report is written every N seconds and the top buckets are
 * logged. Disabled buckets cost one volatile check and no nanoTime call.
 */
public final class Profiler {
    public record Stats(String name, long count, double totalMs, double avgMs, double maxMs) {
    }

    public record Report(long timestamp, double windowSeconds, long gcCount, long gcTimeMs,
                         List<Stats> buckets) {
    }

    private static final class Bucket {
        private final LongAdder count = new LongAdder();
        private final LongAdder total = new LongAdder();
        private final AtomicLong max = new AtomicLong();

        void add(long nanos) {
            count.increment();
            total.add(nanos);
            max.accumulateAndGet(nanos, Math::max);
        }

        Stats snapshot(String name) {
            long n = count.sum();
            long t = total.sum();
            return new Stats(name, n, t / 1_000_000.0,
                    n == 0 ? 0.0 : t / 1_000_000.0 / n, max.get() / 1_000_000.0);
        }

        void reset() {
            count.reset();
            total.reset();
            max.set(0L);
        }
    }

    private static final Map<String, Bucket> BUCKETS = new ConcurrentHashMap<>();
    private static final AtomicLong LAST_DUMP = new AtomicLong(System.currentTimeMillis());
    private static volatile boolean enabled = true;
    private static long lastGcCount;
    private static long lastGcTime;

    static {
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            long n = gc.getCollectionCount();
            long t = gc.getCollectionTime();
            if (n > 0) {
                lastGcCount += n;
            }
            if (t > 0) {
                lastGcTime += t;
            }
        }
    }

    private Profiler() {
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean enabled() {
        return enabled;
    }

    public static long begin() {
        return enabled ? System.nanoTime() : 0L;
    }

    public static void end(String name, long start) {
        if (!enabled || start == 0L) {
            return;
        }
        record(name, System.nanoTime() - start);
    }

    public static void record(String name, long nanos) {
        if (!enabled || nanos < 0L) {
            return;
        }
        BUCKETS.computeIfAbsent(name, ignored -> new Bucket()).add(nanos);
    }

    /** Called once per client tick; writes a window report when due. */
    public static void tick(Path gameDir, long intervalMs) {
        if (!enabled || intervalMs <= 0L) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = LAST_DUMP.get();
        if (now - last < intervalMs) {
            return;
        }
        if (LAST_DUMP.compareAndSet(last, now)) {
            dump(gameDir, (now - last) / 1000.0);
        }
    }

    public static void dump(Path gameDir, double windowSeconds) {
        List<Stats> stats = snapshot();
        if (stats.isEmpty()) {
            return;
        }
        long gcTotalCount = 0;
        long gcTotalTime = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            long n = gc.getCollectionCount();
            long t = gc.getCollectionTime();
            if (n > 0) {
                gcTotalCount += n;
            }
            if (t > 0) {
                gcTotalTime += t;
            }
        }
        long gcCount = Math.max(0L, gcTotalCount - lastGcCount);
        long gcTime = Math.max(0L, gcTotalTime - lastGcTime);
        lastGcCount = gcTotalCount;
        lastGcTime = gcTotalTime;
        Report report = new Report(System.currentTimeMillis(), windowSeconds, gcCount, gcTime, stats);
        try {
            Files.createDirectories(gameDir);
            Files.writeString(gameDir.resolve("spongerend-profile.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(report));
        } catch (IOException e) {
            SpongeRend.LOGGER.warn("profiler: could not write report: {}", e.toString());
        }
        SpongeRend.LOGGER.info("profiler: window {}s, top:", String.format("%.1f", windowSeconds));
        for (int i = 0; i < Math.min(8, stats.size()); i++) {
            Stats s = stats.get(i);
            SpongeRend.LOGGER.info("  {}: {} calls, {} ms total, {} ms avg, {} ms max",
                    s.name(), s.count(), fmt(s.totalMs()), fmt(s.avgMs()), fmt(s.maxMs()));
        }
        SpongeRend.LOGGER.info("  gc: {} collections, {} ms", gcCount, gcTime);
        reset();
    }

    public static List<Stats> snapshot() {
        List<Stats> out = new ArrayList<>(BUCKETS.size());
        for (Map.Entry<String, Bucket> entry : BUCKETS.entrySet()) {
            out.add(entry.getValue().snapshot(entry.getKey()));
        }
        out.sort(Comparator.comparingDouble(Stats::totalMs).reversed());
        return out;
    }

    public static Map<String, Object> asMap() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Stats s : snapshot()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("count", s.count());
            row.put("totalMs", s.totalMs());
            row.put("avgMs", s.avgMs());
            row.put("maxMs", s.maxMs());
            out.put(s.name(), row);
        }
        return out;
    }

    public static void reset() {
        for (Bucket bucket : BUCKETS.values()) {
            bucket.reset();
        }
        LAST_DUMP.set(System.currentTimeMillis());
    }

    private static String fmt(double value) {
        return String.format("%.2f", value);
    }
}
