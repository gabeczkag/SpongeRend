package dev.spongerend.client;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import dev.spongerend.SpongeRend;

/**
 * Resource monitor for the HUD and the resource caps.
 *
 * <ul>
 *   <li><b>RAM</b> — JVM heap used/max from the MemoryMXBean (always available).
 *       The heap ceiling itself is set by the launcher ({@code -Xmx}); a mod
 *       cannot raise or lower it at runtime, so the cap works by triggering GC
 *       when usage crosses the configured MB threshold.</li>
 *   <li><b>GPU %, GPU memory</b> — NVIDIA via {@code nvidia-smi}, AMD via
 *       {@code /sys/class/drm/cardN/device} ({@code gpu_busy_percent},
 *       {@code mem_info_vram_*}, {@code mem_info_gtt_*}); polled every 2 s.
 *       On APUs the shared GTT pool is added to the small VRAM carve-out so the
 *       MB cap reflects real GPU memory pressure instead of a 512 MB slice.</li>
 * </ul>
 */
public final class ResourceMonitor {
    private static final long SAMPLE_INTERVAL_MS = 2000;
    private static final long MB = 1024L * 1024L;
    private static final int MAX_NVIDIA_FAILURES = 3;

    private static final MemoryMXBean MEMORY = ManagementFactory.getMemoryMXBean();
    private static final AtomicBoolean running = new AtomicBoolean();

    private static volatile boolean gpuAvailable;
    private static volatile boolean gpuUtilAvailable;
    private static volatile String gpuVendor = "none";
    private static volatile int gpuUtilPct;
    private static volatile long vramUsedMb;
    private static volatile long vramTotalMb;
    private static volatile long ramUsedMb;
    private static volatile long ramMaxMb;

    private static volatile Path amdDevice;
    private static boolean loggedGpu;

    /** Starts the sampler thread once. */
    public static void ensureStarted() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        Thread t = new Thread(ResourceMonitor::loop, "spongerend-resource-monitor");
        t.setDaemon(true);
        t.start();
    }

    public static boolean isGpuAvailable() {
        return gpuAvailable;
    }

    /** Backwards-compatible alias; use {@link #isGpuAvailable()} in new code. */
    public static boolean isNvidiaAvailable() {
        return gpuAvailable && "NVIDIA".equals(gpuVendor);
    }

    public static String gpuVendor() {
        return gpuVendor;
    }

    public static boolean isGpuUtilAvailable() {
        return gpuUtilAvailable;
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

    /** GPU memory usage percent of the card's total (0 when unavailable). */
    public static int vramUsedPct() {
        return vramTotalMb <= 0 ? 0 : (int) (vramUsedMb * 100 / vramTotalMb);
    }

    private static void loop() {
        int failures = 0;
        int tick = 0;
        while (true) {
            try {
                sampleRam();
                // GPU sampling is more expensive than RAM (a sysfs read or a
                // short-lived nvidia-smi process); 2 s is plenty for caps.
                if ((tick & 3) == 0) {
                    if (!sampleAmd() && !sampleNvidia()) {
                        failures++;
                        if (failures >= MAX_NVIDIA_FAILURES) {
                            gpuAvailable = false;
                            gpuVendor = "none";
                            gpuUtilAvailable = false;
                        }
                    } else {
                        failures = 0;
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
        ramUsedMb = heap.getUsed() / MB;
        ramMaxMb = heap.getMax() / MB;
    }

    /** AMD/amdgpu sysfs; also covers APUs where VRAM is a small carve-out. */
    private static boolean sampleAmd() {
        Path dev = amdDevice;
        if (dev == null) {
            dev = findAmdDevice();
            if (dev == null) {
                return false;
            }
            amdDevice = dev;
        }
        long vramUsed = readLong(dev.resolve("mem_info_vram_used"), -1L);
        long vramTotal = readLong(dev.resolve("mem_info_vram_total"), -1L);
        long gttUsed = readLong(dev.resolve("mem_info_gtt_used"), 0L);
        long gttTotal = readLong(dev.resolve("mem_info_gtt_total"), 0L);
        if (vramTotal <= 0 && gttTotal <= 0) {
            amdDevice = null;
            return false;
        }
        // APU: the 512 MB VRAM carve-out is not the whole story; include the
        // shared GTT pool so the MB cap tracks real GPU memory pressure.
        if (vramTotal < 1024L * MB && gttTotal > 0) {
            vramUsed += gttUsed;
            vramTotal += gttTotal;
        }
        if (vramUsed < 0) {
            vramUsed = 0;
        }
        vramUsedMb = vramUsed / MB;
        vramTotalMb = vramTotal / MB;
        int busy = readInt(dev.resolve("gpu_busy_percent"), -1);
        gpuUtilPct = Math.max(0, busy);
        gpuUtilAvailable = busy >= 0;
        gpuVendor = "AMD";
        gpuAvailable = true;
        logDetected();
        return true;
    }

    private static Path findAmdDevice() {
        Path drm = Path.of("/sys/class/drm");
        if (!Files.isDirectory(drm)) {
            return null;
        }
        try (Stream<Path> cards = Files.list(drm)) {
            List<Path> amd = cards
                    .filter(p -> p.getFileName().toString().matches("card\\d+"))
                    .map(p -> p.resolve("device"))
                    .filter(d -> "0x1002".equals(readString(d.resolve("vendor"))))
                    .filter(d -> Files.exists(d.resolve("mem_info_vram_total"))
                            || Files.exists(d.resolve("mem_info_gtt_total")))
                    .toList();
            return amd.stream()
                    .max(Comparator.comparingLong(d -> readLong(d.resolve("mem_info_vram_total"), 0L)))
                    .orElse(null);
        } catch (Exception e) {
            return null;
        }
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
            gpuUtilAvailable = true;
            gpuVendor = "NVIDIA";
            gpuAvailable = true;
            logDetected();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void logDetected() {
        if (!loggedGpu) {
            loggedGpu = true;
            SpongeRend.LOGGER.info("resource monitor: {} GPU detected ({} MB total)",
                    gpuVendor, vramTotalMb);
        }
    }

    private static String readString(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static long readLong(Path path, long fallback) {
        String s = readString(path);
        if (s.isEmpty()) {
            return fallback;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int readInt(Path path, int fallback) {
        long v = readLong(path, fallback);
        return v == fallback ? fallback : (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v));
    }

    private ResourceMonitor() {
    }
}
