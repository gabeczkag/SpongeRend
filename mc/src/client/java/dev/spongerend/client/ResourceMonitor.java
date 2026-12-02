package dev.spongerend.client;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.spongerend.SpongeRend;

/**
 * Resource monitor for the HUD and the resource caps.
 *
 * <ul>
 *   <li><b>RAM</b> — JVM heap used/max from the MemoryMXBean (always available).
 *       The heap ceiling itself is set by the launcher ({@code -Xmx}); a mod
 *       cannot raise or lower it at runtime, so the cap here works by
 *       triggering GC when usage crosses the configured percent.</li>
 *   <li><b>GPU %, VRAM</b> — real readings via {@code nvidia-smi} (NVIDIA only,
 *       polled every 2 s from a daemon thread). If the tool is missing the
 *       gauges are simply hidden and the caps have no effect.</li>
 * </ul>
 */
public final class ResourceMonitor {
    private static final long SAMPLE_INTERVAL_MS = 2000;
    private static final int MAX_NVIDIA_FAILURES = 3;

    private static final MemoryMXBean MEMORY = ManagementFactory.getMemoryMXBean();
    private static final AtomicBoolean running = new AtomicBoolean();

    private static volatile boolean nvidiaAvailable;
    private static volatile int gpuUtilPct;
    private static volatile long vramUsedMb;
    private static volatile long vramTotalMb;
    private static volatile long ramUsedMb;
    private static volatile long ramMaxMb;

    /** Starts the sampler thread once. */
    public static void ensureStarted() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        Thread t = new Thread(ResourceMonitor::loop, "spongerend-resource-monitor");
        t.setDaemon(true);
        t.start();
    }

    public static boolean isNvidiaAvailable() {
        return nvidiaAvailable;
    }

    public static int gpuUtilPct() {
        return gpuUtilPct;
    }

    public static long vramUsedMb() {
        return vramUsedMb;
    }

    public static long vramTotalMb() {
        return vramTotalMb;
    }

    /** Heap used in MB, sampled by the monitor thread (no MXBean call per HUD frame). */
    public static long ramUsedMb() {
        return ramUsedMb;
    }

    /** Heap max in MB (the launcher's -Xmx), sampled with the used value. */
    public static long ramMaxMb() {
        return ramMaxMb;
    }

    public static int ramUsedPct() {
        long max = ramMaxMb();
        return max <= 0 ? 0 : (int) (ramUsedMb() * 100 / max);
    }

    /** VRAM usage percent of the card's total (0 when unavailable). */
    public static int vramUsedPct() {
        return vramTotalMb <= 0 ? 0 : (int) (vramUsedMb * 100 / vramTotalMb);
    }

    private static void loop() {
        int failures = 0;
        int tick = 0;
        while (true) {
            try {
                sampleRam();
                // GPU sampling is expensive (process spawn); keep it at 2 s
                // while RAM is refreshed every 500 ms for the HUD.
                if ((tick & 3) == 0 && (nvidiaAvailable || failures < MAX_NVIDIA_FAILURES)) {
                    if (sampleNvidia()) {
                        nvidiaAvailable = true;
                        failures = 0;
                    } else {
                        failures++;
                        if (failures >= MAX_NVIDIA_FAILURES) {
                            nvidiaAvailable = false;
                            SpongeRend.LOGGER.info("resource monitor: nvidia-smi unavailable, GPU/VRAM gauges disabled");
                        }
                    }
                }
            } catch (Throwable t) {
                SpongeRend.LOGGER.debug("resource monitor: sample failed: {}", t.toString());
            }
            tick++;
            try {
                Thread.sleep(SAMPLE_INTERVAL_MS / 4);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static void sampleRam() {
        var heap = MEMORY.getHeapMemoryUsage();
        ramUsedMb = heap.getUsed() / (1024 * 1024);
        ramMaxMb = heap.getMax() / (1024 * 1024);
    }

    private static boolean sampleNvidia() {
        try {
            Process proc = new ProcessBuilder(
                    "nvidia-smi",
                    "--query-gpu=utilization.gpu,memory.used,memory.total",
                    "--format=csv,noheader,nounits")
                    .redirectErrorStream(true)
                    .start();
            String line;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                line = reader.readLine();
            }
            proc.waitFor();
            if (line == null) {
                return false;
            }
            String[] parts = line.trim().split("\\s*,\\s*");
            if (parts.length < 3) {
                return false;
            }
            gpuUtilPct = Integer.parseInt(parts[0].trim());
            vramUsedMb = Long.parseLong(parts[1].trim());
            vramTotalMb = Long.parseLong(parts[2].trim());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private ResourceMonitor() {
    }
}
