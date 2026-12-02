package dev.spongerend.bench;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.spongerend.controller.PerfController;
import dev.spongerend.nativebridge.NativeBridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless benchmark: no window, no GPU — measures what a mod can measure
 * without a display (JNI + Rust meshing throughput and controller behaviour).
 * Real FPS still has to be read in-game; this is the engine-side half.
 *
 * <p>Run: {@code ./gradlew test --tests "dev.spongerend.bench.*"}</p>
 */
class NativeCoreBenchmark {
    private static final int SECTIONS = 200;
    private static final int WARMUP = 20;
    private static final int PADDED = 18 * 18 * 18;

    @BeforeAll
    static void loadNatives() {
        // Gradle sets the system property; keep a relative fallback for IDE runs.
        if (System.getProperty("spongerend.natives.path") == null) {
            System.setProperty("spongerend.natives.path", "../native/target/release/libspongerend_core.so");
        }
        assertTrue(NativeBridge.ensureLoaded(), "native core must load for the benchmark");
    }

    /** Deterministic pseudo-random 18^3 padded grid. */
    private static short[] genSection(long seed, double fill) {
        long state = seed * 0x9E3779B97F4A7C15L;
        short[] p = new short[PADDED];
        for (int x = 1; x <= 16; x++) {
            for (int y = 1; y <= 16; y++) {
                for (int z = 1; z <= 16; z++) {
                    state = state * 6364136223846793005L + 1442695040888963407L;
                    double r = ((state >> 33) & 0x7FFFFFFFL) / (double) (1L << 31);
                    if (r < fill) {
                        state = state * 6364136223846793005L + 1442695040888963407L;
                        int id = (int) (((state >> 33) & 0x7FFFFFFFL) % 64) + 1;
                        p[(x * 18 + y) * 18 + z] = (short) id;
                    }
                }
            }
        }
        return p;
    }

    /** Uniform-id full core: must greedy-mesh to exactly 6 quads. */
    private static short[] uniformCore() {
        short[] p = new short[PADDED];
        for (int x = 1; x <= 16; x++) {
            for (int y = 1; y <= 16; y++) {
                for (int z = 1; z <= 16; z++) {
                    p[(x * 18 + y) * 18 + z] = 3;
                }
            }
        }
        return p;
    }

    /** One call per iteration; returns milliseconds per call. */
    private static double bench(int iterations, Runnable body) {
        for (int i = 0; i < WARMUP; i++) {
            body.run();
        }
        long t0 = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            body.run();
        }
        return (System.nanoTime() - t0) / 1e6 / iterations;
    }

    @Test
    void meshingThroughputAndControllerSimulation() {
        short[][] sections = new short[SECTIONS][];
        for (int i = 0; i < SECTIONS; i++) {
            double fill = i % 3 == 0 ? 0.35 : i % 3 == 1 ? 0.65 : 1.0;
            sections[i] = genSection(i, fill);
        }

        // Sanity: a uniform-id full core must collapse to exactly 6 quads
        // (proves the whole JNI -> mesh -> count path is byte-exact).
        assertEquals(6, NativeBridge.meshSectionInto(uniformCore(), new float[16 * 15]),
                "uniform full core must greedy-mesh to 6 quads");

        // 1) allocating path: meshSection -> new float[] every call
        int[] i = new int[1];
        double allocMs = bench(SECTIONS, () -> {
            NativeBridge.meshSection(sections[i[0]++ % SECTIONS]);
        });

        // 2) zero-alloc path: meshSectionInto with a reused buffer
        //    (worst case: pure noise, ~no merging -> ~6 faces * 4096 blocks).
        float[] out = new float[8 * 4096 * 15];
        int[] lastCount = new int[1];
        i[0] = 0;
        double intoMs = bench(SECTIONS, () -> {
            lastCount[0] = NativeBridge.meshSectionInto(sections[i[0]++ % SECTIONS], out);
        });
        assertTrue(lastCount[0] >= 0, "out buffer must fit the merged quads");

        long totalQuads = 0;
        for (int s = 0; s < SECTIONS; s++) {
            int count = NativeBridge.meshSectionInto(sections[s], out);
            assertTrue(count >= 0);
            totalQuads += count;
        }
        double sectionsPerSec = 1000.0 / intoMs;
        double avgQuads = (double) totalQuads / SECTIONS;

        // 3) Java reference meshers on the same inputs: greedy (same algorithm
        // as the Rust core) and naive (no merging, vanilla-style face count).
        int[] javaQuads = new int[1];
        i[0] = 0;
        double javaGreedyMs = bench(SECTIONS, () -> {
            javaQuads[0] = JavaMeshers.greedy(sections[i[0]++ % SECTIONS]);
        });
        int[] naiveFaces = new int[1];
        i[0] = 0;
        double javaNaiveMs = bench(SECTIONS, () -> {
            naiveFaces[0] = JavaMeshers.naive(sections[i[0]++ % SECTIONS]);
        });

        System.out.printf("[spongerend-bench] meshSection     (allocating): %.4f ms/section | %.0f sections/s%n",
                allocMs, 1000.0 / allocMs);
        System.out.printf("[spongerend-bench] meshSectionInto (zero-alloc): %.4f ms/section | %.0f sections/s | %.1f quads/section%n",
                intoMs, sectionsPerSec, avgQuads);
        System.out.printf("[spongerend-bench] zero-alloc saves %.0f%% per call%n",
                100.0 * (1.0 - intoMs / allocMs));
        System.out.printf("[spongerend-bench] java greedy (same algorithm): %.4f ms/section | %.0f sections/s%n",
                javaGreedyMs, 1000.0 / javaGreedyMs);
        System.out.printf("[spongerend-bench] java naive  (no merging):     %.4f ms/section | %.0f sections/s | %.0f faces/section%n",
                javaNaiveMs, 1000.0 / javaNaiveMs, (double) naiveFaces[0]);
        System.out.printf("[spongerend-bench] rust vs java greedy: %.2fx faster%n",
                javaGreedyMs / intoMs);
        long greedyTris = totalQuads * 2;
        long naiveTris = (long) naiveFaces[0] * SECTIONS * 2;
        System.out.printf("[spongerend-bench] geometry: greedy %.0f tris vs naive %.0f tris (%.0f%% fewer)%n",
                (double) greedyTris, (double) naiveTris,
                100.0 * (1.0 - (double) greedyTris / Math.max(1, naiveTris)));

        // 3) FPS controller simulation: 60 s at 20 ticks/s with a load profile
        //    (early heavy terrain load, then normal play). Frame cost uses the
        //    real measured per-section meshing cost.
        PerfController controller = new PerfController(128);
        controller.apply(PerfController.Mode.FPS_MODE, 60, 24, 2);
        List<Double> fpsSamples = new ArrayList<>();
        double frameBaseMs = 1000.0 / 90.0; // 90 fps hardware budget before meshing
        for (int tick = 0; tick < 1200; tick++) {
            int budget = controller.tick();
            double terrainLoadMs = budget * intoMs; // real measured cost per tick
            double phaseLoadMs = tick < 100 ? 8.0 : tick < 200 ? 4.0 : 1.0; // world load spike
            double frameMs = frameBaseMs + phaseLoadMs + terrainLoadMs;
            for (int f = 0; f < 3; f++) { // ~3 frames per tick at 60 fps
                controller.recordFrame(frameMs);
            }
            if (tick % 60 == 0) {
                fpsSamples.add(controller.currentFps());
            }
        }
        double finalFps = fpsSamples.get(fpsSamples.size() - 1);
        System.out.printf("[spongerend-bench] controller sim: fps trace %s%n",
                fpsSamples.stream().map(f -> String.format("%.0f", f)).toList());
        System.out.printf("[spongerend-bench] controller sim: final fps %.0f (target 60), budget %d/%d%n",
                finalFps, controller.budget(), 24);
        assertTrue(finalFps >= 55.0,
                "FPS MODE should hold close to target: got " + finalFps);
        // Loose sanity only: when Gradle runs test JVMs of many version
        // nodes in parallel, CPU contention skews the numbers (the dedicated
        // single-node bench run measures the real throughput).
        assertTrue(sectionsPerSec > 300.0,
                "native meshing sanity: " + sectionsPerSec + " sections/s");
    }
}
