package dev.spongerend.nativebridge;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

import dev.spongerend.SpongeRend;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Bridge to the Rust native core ({@code spongerend-core}, greedy mesher).
 *
 * <p>The shared library is bundled in the mod jar under
 * {@code assets/spongerend/native/<os>-<arch>/} and extracted into the game
 * directory before {@link System#load}. If the library is missing for this
 * platform or fails to load, the mod degrades gracefully: callers must check
 * {@link #isAvailable()} and fall back to vanilla behaviour.
 */
public final class NativeBridge {
    private static final String LIB_BASE_NAME = "spongerend_core";

    private static volatile boolean loaded;
    private static volatile String loadError;

    private NativeBridge() {
    }

    /** Extracts (if needed) and loads the native library. Idempotent. */
    public static synchronized boolean ensureLoaded() {
        if (loaded) {
            return true;
        }
        try {
            // Headless benchmark/testing path: load an explicit library file
            // directly, no jar extraction and no FabricLoader dependency.
            String explicit = System.getProperty("spongerend.natives.path");
            if (explicit != null && !explicit.isBlank()) {
                System.load(Path.of(explicit).toAbsolutePath().toString());
                loaded = true;
                SpongeRend.LOGGER.info("SpongeRend native core loaded from explicit path: {}", explicit);
                return true;
            }

            Path lib = extractLibrary();
            System.load(lib.toAbsolutePath().toString());
            loaded = true;
            SpongeRend.LOGGER.info("SpongeRend native core loaded from {}", lib);
            return true;
        } catch (Throwable t) {
            loadError = t.toString();
            SpongeRend.LOGGER.warn(
                    "SpongeRend native core unavailable on this platform ({}): {}. Falling back to vanilla meshing.",
                    platformDir(), loadError);
            return false;
        }
    }

    public static boolean isAvailable() {
        return loaded;
    }

    public static String loadError() {
        return loadError;
    }

    /**
     * Greedy-meshes one 16x16x16 section. {@code padded} must be an 18x18x18
     * grid of block ids (0 = air), core at offset 1..=16 plus one neighbor
     * layer per side. Returns a flat float array of quads, 15 floats each:
     * {@code [x0,y0,z0, x1,y1,z1, x2,y2,z2, x3,y3,z3, face, width, height]}.
     */
    public static native float[] meshSection(short[] padded);

    /**
     * Zero-allocation variant of {@link #meshSection(short[])}: meshes into
     * {@code out} and returns the quad count ({@code count * 15} floats
     * written). Returns -1 when {@code out} is too small.
     */
    public static native int meshSectionInto(short[] padded, float[] out);

    public static String platformDir() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        String osDir;
        if (os.contains("linux")) {
            osDir = "linux";
        } else if (os.contains("windows")) {
            osDir = "windows";
        } else if (os.contains("mac") || os.contains("darwin")) {
            osDir = "macos";
        } else {
            osDir = os.replace(' ', '-');
        }
        String archDir = arch.contains("aarch64") || arch.contains("arm64") ? "arm64" : "x86_64";
        return osDir + "-" + archDir;
    }

    private static Path extractLibrary() throws IOException {
        String dir = platformDir();
        String fileName = System.mapLibraryName(LIB_BASE_NAME);
        String resource = "assets/spongerend/native/" + dir + "/" + fileName;

        Path target = FabricLoader.getInstance().getGameDir()
                .resolve("spongerend")
                .resolve("natives")
                .resolve(dir)
                .resolve(fileName);

        if (Files.notExists(target)) {
            try (InputStream in = NativeBridge.class.getClassLoader().getResourceAsStream(resource)) {
                if (in == null) {
                    throw new IOException("native library not bundled in jar: " + resource);
                }
                Files.createDirectories(target.getParent());
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return target;
    }
}
